package com.erhu.erhu.core.sound.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.erhu.erhu.core.model.FilterSetting
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * One track's side of a transition, in content time from the start of the audio that follows a
 * flush, so it lines up with the music itself whatever the output latency is.
 *
 * [leadInMs] of audio play before the transition starts (used by previews): the outgoing track at
 * its starting level, the incoming one silent. [entryRampMs] rises from silence at the very start
 * (the outgoing tail taking over from the main player, so the hand-over does not click). After the
 * transition the outgoing track stays silent; the incoming one plays on at full level unchanged.
 */
data class TransitionAutomation(
    val role: TransitionRole,
    val spec: TransitionSpec,
    /** Effective duration (the spec's, shortened to fit both tracks). */
    val durationMs: Int,
    val entryRampMs: Int = 0,
    val leadInMs: Int = 0,
) {
    private fun progress(ms: Double): Float = ((ms - leadInMs) / durationMs.coerceAtLeast(1)).toFloat()

    fun gainAt(ms: Double): Float {
        val t = progress(ms)
        val shaped =
            when {
                t < 0f -> if (role == TransitionRole.OUTGOING) spec.gain(role, 0f) else 0f
                else -> spec.gain(role, t)
            }
        val entry = if (entryRampMs > 0) (ms / entryRampMs).toFloat().coerceIn(0f, 1f) else 1f
        return (shaped * entry).coerceIn(0f, 1f)
    }

    private val track get() = spec.effectiveTrack(role)

    val hasBass: Boolean get() = track.hasBassCut || spec.bassSwap
    val hasMidDuck: Boolean get() = track.midDuck
    val hasFilter: Boolean get() = track.hasFilter || spec.filter.affects(role)
    val hasEcho: Boolean get() = track.echoOut
    val echoDelayMs: Int get() = track.echoDelayMs

    /** Low-shelf gain in dB at [ms]; 0 without a bass cut/swap. */
    fun bassDbAt(ms: Double): Float = if (!hasBass) 0f else spec.bassDb(role, progress(ms).coerceIn(0f, 1f))

    /** Mid/vocal duck gain in dB at [ms] (works independently on either track). */
    fun midDuckDbAt(ms: Double): Float {
        if (!track.midDuck) return 0f
        val t = progress(ms).coerceIn(0f, 1f)
        val depth = if (role == TransitionRole.OUTGOING) t else 1f - t
        return TransitionSpec.MID_DUCK_DB * depth
    }

    /** Normalized transition progress 0..1 (negative during lead-in). */
    fun normalizedProgress(ms: Double): Float = progress(ms)

    /** The filter sweep on this track at [ms], or null when this track is not filtered. */
    fun filterAt(ms: Double): FilterSetting? = spec.filterSettingAt(role, progress(ms))

    /** True once an incoming automation is over and the audio plays unchanged again. */
    fun isFinished(ms: Double): Boolean = role == TransitionRole.INCOMING && progress(ms) >= 1f
}

/**
 * Applies one [TransitionAutomation] to 16-bit or float PCM, sample-accurately in content time:
 * the volume curve, and for a bass swap a low-shelf filter whose gain follows the swap (its
 * coefficients are updated every few frames from the same running filter, so the change is smooth).
 * Idle (the normal case) it copies audio unchanged. Each player has its own instance, so two
 * overlapping tracks never share filter state; it never touches the player's volume or the user's
 * equalizer settings.
 *
 * [arm] from any thread; the automation starts at the next flush (the seek that starts the new
 * track, or the start of a prepared player). A later flush cancels a running automation (the user
 * skipped or seeked), except within the first [restartWindowMs] of it, where the player may flush
 * again while starting the same track; then it restarts from zero.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class TransitionGainProcessor(
    private val restartWindowMs: Int = DEFAULT_RESTART_WINDOW_MS,
    private val cancelOnLaterFlush: Boolean = true,
) : BaseAudioProcessor() {
    private sealed interface State {
        data object Idle : State

        data class Armed(
            val automation: TransitionAutomation,
        ) : State

        data class Running(
            val automation: TransitionAutomation,
        ) : State
    }

    private val state = AtomicReference<State>(State.Idle)

    /** Frames processed in the running automation (playback thread only). */
    private var frame = 0L
    private var filters: Array<BiquadFilter> = emptyArray()
    private var filterDb = 0f
    private var midFilters: Array<BiquadFilter> = emptyArray()
    private var midFilterDb = 0f
    private var passFilters: Array<PassFilter> = emptyArray()
    private var passSetting: FilterSetting? = null
    private var echoBuffer: FloatArray = FloatArray(0)
    private var echoLpState: FloatArray = FloatArray(0)
    private var echoWriteFrame = 0
    private var echoDelayFrames = 0

    /** True while an automation is waiting for its flush or still shaping the audio. */
    val isEngaged: Boolean get() = state.get() != State.Idle

    /** True once the armed automation has started (its flush arrived). */
    val hasStarted: Boolean get() = state.get() is State.Running

    fun arm(automation: TransitionAutomation) {
        state.set(State.Armed(automation))
    }

    /** Back to unity gain at once. */
    fun cancel() {
        state.set(State.Idle)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }

    override fun onFlush() {
        val current = state.get()
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val startingUp = frame * MS_PER_S < restartWindowMs.toLong() * sampleRate
        val next =
            when (current) {
                is State.Armed -> State.Running(current.automation)
                is State.Running -> if (startingUp || !cancelOnLaterFlush) current else State.Idle
                State.Idle -> State.Idle
            }
        frame = 0L
        filters = emptyArray()
        filterDb = 0f
        midFilters = emptyArray()
        midFilterDb = 0f
        passFilters = emptyArray()
        passSetting = null
        echoBuffer = FloatArray(0)
        echoLpState = FloatArray(0)
        echoWriteFrame = 0
        echoDelayFrames = 0
        state.compareAndSet(current, next)
    }

    override fun onReset() {
        state.set(State.Idle)
        frame = 0L
        filters = emptyArray()
        midFilters = emptyArray()
        passFilters = emptyArray()
        passSetting = null
        echoBuffer = FloatArray(0)
        echoLpState = FloatArray(0)
        echoWriteFrame = 0
        echoDelayFrames = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining).order(ByteOrder.nativeOrder())
        val running = state.get() as? State.Running
        if (running == null) {
            output.put(inputBuffer)
        } else {
            apply(running, inputBuffer, output)
        }
        output.flip()
    }

    @Suppress("LongMethod")
    private fun apply(
        running: State.Running,
        input: ByteBuffer,
        output: ByteBuffer,
    ) {
        val format = inputAudioFormat
        val channels = format.channelCount.coerceAtLeast(1)
        val sampleRate = format.sampleRate.coerceAtLeast(1)
        val msPerFrame = MS_PER_S.toDouble() / sampleRate
        val float = format.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerFrame = channels * if (float) Float.SIZE_BYTES else Short.SIZE_BYTES
        val automation = running.automation
        val bass = automation.hasBass
        val midDuck = automation.hasMidDuck
        val echo = automation.hasEcho
        val sweep = automation.hasFilter
        prepareFilters(channels, sampleRate, bass, midDuck, sweep, echo, automation.echoDelayMs)
        val source = input.order(ByteOrder.nativeOrder())
        // Update gain every ~0.67 ms (32 frames at 48 kHz, 1 frame at 1 kHz test rate) with linear per-frame ramp.
        val gainBlockFrames = (sampleRate / GAIN_BLOCK_RATE_HZ).toLong().coerceIn(1L, FILTER_UPDATE_FRAMES)
        var blockGain = automation.gainAt(frame * msPerFrame)
        var gainStep = 0f
        var blockT = automation.normalizedProgress(frame * msPerFrame)
        var tStep = 0f
        while (source.remaining() >= bytesPerFrame) {
            if (frame % gainBlockFrames == 0L) {
                val ms = frame * msPerFrame
                val nextMs = (frame + gainBlockFrames) * msPerFrame
                blockGain = automation.gainAt(ms)
                gainStep = (automation.gainAt(nextMs) - blockGain) / gainBlockFrames
                blockT = automation.normalizedProgress(ms)
                tStep = (automation.normalizedProgress(nextMs) - blockT) / gainBlockFrames
            }
            if (frame % FILTER_UPDATE_FRAMES == 0L) {
                val ms = frame * msPerFrame
                if (bass) updateFilters(automation.bassDbAt(ms), sampleRate)
                if (midDuck) updateMidFilters(automation.midDuckDbAt(ms), sampleRate)
                if (sweep) updatePassFilters(automation.filterAt(ms), sampleRate)
            }
            val gain = blockGain
            val t = blockT
            val echoTailEnv = if (echo && t >= 0f) ((1f - t) / ECHO_END_FADE).coerceIn(0f, 1f) else 0f
            for (channel in 0 until channels) {
                val x = if (float) source.float else source.short / PCM16_SCALE
                val dry = shape(channel, x, sweep, bass, midDuck) * gain
                val outSample = if (echo && echoDelayFrames > 0) processEcho(channel, channels, dry, t, echoTailEnv) else dry
                write(output, float, outSample)
            }
            if (echo && echoDelayFrames > 0) {
                echoWriteFrame = (echoWriteFrame + 1) % echoDelayFrames
            }
            blockGain += gainStep
            blockT += tStep
            frame++
        }
        // A partial frame cannot occur with valid PCM; pass any stray bytes through unchanged.
        while (source.hasRemaining()) output.put(source.get())
        if (automation.isFinished(frame * msPerFrame)) state.compareAndSet(running, State.Idle)
    }

    /** One filter (and bass shelf / mid duck / echo ring buffer) per channel, made once per automation and format. */
    @Suppress("LongParameterList")
    private fun prepareFilters(
        channels: Int,
        sampleRate: Int,
        bass: Boolean,
        midDuck: Boolean,
        sweep: Boolean,
        echo: Boolean,
        echoDelayMs: Int,
    ) {
        if (bass && filters.size != channels) {
            filters = Array(channels) { BiquadFilter() }
            filterDb = Float.NaN
        }
        if (midDuck && midFilters.size != channels) {
            midFilters = Array(channels) { BiquadFilter() }
            midFilterDb = Float.NaN
        }
        if (sweep && passFilters.size != channels) {
            passFilters = Array(channels) { PassFilter() }
            passSetting = null
        }
        if (echo) {
            val neededFrames = ((echoDelayMs.toLong() * sampleRate) / MS_PER_S).toInt().coerceIn(64, sampleRate)
            if (echoDelayFrames != neededFrames || echoBuffer.size != neededFrames * channels) {
                echoDelayFrames = neededFrames
                echoBuffer = FloatArray(neededFrames * channels)
                echoLpState = FloatArray(channels)
                echoWriteFrame = 0
            }
        }
    }

    /** Filter sweep first, then bass shelf, then mid/vocal duck. */
    private fun shape(
        channel: Int,
        x: Float,
        sweep: Boolean,
        bass: Boolean,
        midDuck: Boolean,
    ): Float {
        val swept = if (sweep) passFilters[channel].process(x) else x
        val bassed = if (bass) filters[channel].processSample(swept) else swept
        return if (midDuck) midFilters[channel].processSample(bassed) else bassed
    }

    /** Warm stereo feedback echo tail: feeds dry signal in, damps repeats with a gentle 1-pole low-pass. */
    private fun processEcho(
        channel: Int,
        channels: Int,
        dry: Float,
        t: Float,
        tailEnv: Float,
    ): Float {
        val idx = echoWriteFrame * channels + channel
        val delayed = echoBuffer[idx]
        // Gentle low-pass damping (~3.5 kHz warmth) on repeats
        val lp = echoLpState[channel] + ECHO_LP_COEF * (delayed - echoLpState[channel])
        echoLpState[channel] = if (lp.isFinite()) lp else 0f
        // Feed outgoing audio into the delay line as the transition progresses
        val send = if (t >= -0.05f) dry else 0f
        val next = (send + echoLpState[channel] * ECHO_FEEDBACK).coerceIn(-1.5f, 1.5f)
        echoBuffer[idx] = if (next.isFinite()) next else 0f
        return (dry + echoLpState[channel] * ECHO_WET * tailEnv).coerceIn(-1f, 1f)
    }

    private fun updateMidFilters(
        db: Float,
        sampleRate: Int,
    ) {
        if (!midFilterDb.isNaN() && abs(db - midFilterDb) < FILTER_STEP_DB) return
        midFilterDb = db
        midFilters.forEach { it.configure(TransitionSpec.MID_DUCK_HZ, sampleRate, db, MID_DUCK_Q, FilterType.PEAKING) }
    }

    private fun write(
        output: ByteBuffer,
        float: Boolean,
        y: Float,
    ) {
        if (float) {
            output.putFloat(y)
        } else {
            output.putShort(Math.round(y * PCM16_SCALE).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
    }

    /** Moves the sweep's cutoff in steps under 1 % (inaudible as steps), keeping the filter state. */
    private fun updatePassFilters(
        setting: FilterSetting?,
        sampleRate: Int,
    ) {
        if (setting == null || isSmallStep(passSetting, setting)) return
        passSetting = setting
        passFilters.forEach { it.configure(setting.type, setting.hz, sampleRate) }
    }

    private fun isSmallStep(
        current: FilterSetting?,
        next: FilterSetting,
    ): Boolean = current != null && current.type == next.type && abs(next.hz / current.hz - 1f) < CUTOFF_STEP

    private fun updateFilters(
        db: Float,
        sampleRate: Int,
    ) {
        if (!filterDb.isNaN() && abs(db - filterDb) < FILTER_STEP_DB) return
        filterDb = db
        filters.forEach { it.configure(TransitionSpec.BASS_SHELF_HZ, sampleRate, db, SHELF_SLOPE, FilterType.LOW_SHELF) }
    }

    private companion object {
        const val DEFAULT_RESTART_WINDOW_MS = 60
        const val MS_PER_S = 1_000L
        const val PCM16_SCALE = 32_768f

        /** Coefficients follow the automation every 32 frames (under 1 ms) in steps of at most 0.05 dB. */
        const val FILTER_UPDATE_FRAMES = 32L
        const val GAIN_BLOCK_RATE_HZ = 1_500
        const val FILTER_STEP_DB = 0.05f
        const val SHELF_SLOPE = 0.707f
        const val MID_DUCK_Q = 0.8f
        const val CUTOFF_STEP = 0.005f
        const val ECHO_FEEDBACK = 0.56f
        const val ECHO_WET = 0.65f
        const val ECHO_LP_COEF = 0.35f
        const val ECHO_END_FADE = 0.15f
    }
}
