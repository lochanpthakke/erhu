package com.erhu.erhu.core.playback.transition

import android.content.Context
import androidx.annotation.StringRes
import androidx.media3.common.Player
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.dispatcher.DispatcherProvider
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.playback.Cancellable
import com.erhu.erhu.core.playback.toMediaItem
import com.erhu.erhu.core.sound.dsp.TransitionAutomation
import com.erhu.erhu.core.sound.repository.SoundRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the editor shows about a preview. */
sealed interface PreviewState {
    data object Idle : PreviewState

    /**
     * Playing. [durationMs] is the effective transition duration; live 60 fps cursor position is
     * exposed separately on [TransitionPreview.playheadMs] so UI screens do not recompose at 60 fps.
     */
    data class Playing(
        val durationMs: Int,
        val soloRole: TransitionRole? = null,
    ) : PreviewState

    data class Unavailable(
        @param:StringRes val reasonRes: Int,
    ) : PreviewState
}

/**
 * Plays one transition on two private players, exactly as the engine would: the outgoing track from
 * a few seconds before the transition point with its automation, the incoming track started at
 * that point with its own. The user's queue, position, repeat and shuffle are never touched; if
 * the main player was playing it is paused for the preview and resumed afterwards (only if the
 * user did not start or change playback meanwhile). Main thread only.
 */
@Singleton
class TransitionPreview
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val player: Player,
        private val soundRepository: SoundRepository,
        private val mediaSources: com.erhu.erhu.core.playback.RemoteMediaSources,
        dispatchers: DispatcherProvider,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
        private val _state = MutableStateFlow<PreviewState>(PreviewState.Idle)
        val state: StateFlow<PreviewState> = _state.asStateFlow()

        /** High-frequency 60 fps playhead position (ms relative to transition start), or null when not playing. */
        private val _playheadMs = MutableStateFlow<Long?>(null)
        val playheadMs: StateFlow<Long?> = _playheadMs.asStateFlow()

        private val _looping = MutableStateFlow(false)
        val looping: StateFlow<Boolean> = _looping.asStateFlow()

        /** DAW-style solo monitor: when non-null, only that track is audible (mutes the other without starting/stopping playback). */
        private val _soloRole = MutableStateFlow<TransitionRole?>(null)
        val soloRole: StateFlow<TransitionRole?> = _soloRole.asStateFlow()

        private var outgoing: ExoTailPlayer? = null
        private var incoming: ExoTailPlayer? = null
        private var outTempoDriver: TempoRampDriver? = null
        private var inTempoDriver: TempoRampDriver? = null
        private var startIncoming: Cancellable? = null
        private var delayedIncomingJob: Job? = null
        private var outReadySub: Cancellable? = null
        private var inReadySub: Cancellable? = null
        private var inPrewarmSub: Cancellable? = null
        private var readyTimeoutJob: Job? = null
        private var ticker: Job? = null
        private var retryJob: Job? = null
        private var resumeMain = false
        private var mainItemAtStart: Any? = null
        private var lastRequest: PreviewRequest? = null
        private var outStartRequestedAtMs = 0L
        private var incomingStartRequestedAtMs = 0L
        /** Rolling estimate of AudioTrack start latency (ms), self-calibrated from outPlayer & inPlayer onAudible(). */
        private var measuredIncomingLeadMs = DEFAULT_INCOMING_LEAD_MS
        private var leadCalibrated = false

        private data class PreviewRequest(
            val from: Song,
            val to: Song,
            val spec: TransitionSpec,
            val startOffsetMs: Long?,
            val maxLeadInMs: Long,
            val maxTailOutMs: Long,
        )

        fun setLooping(enabled: Boolean) {
            _looping.value = enabled
        }

        /** Sets DAW-style solo monitor (mutes the other track live without starting/stopping playback). */
        fun setSoloRole(role: TransitionRole?) {
            _soloRole.value = role
            outgoing?.setVolume(trackVolume(TransitionRole.OUTGOING))
            incoming?.setVolume(trackVolume(TransitionRole.INCOMING))
        }

        private fun trackVolume(role: TransitionRole): Float {
            val solo = _soloRole.value
            return if (solo != null && solo != role) 0f else player.volume
        }

        /** The user started the main player during a preview: the preview yields at once. */
        private val mainListener =
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying && outgoing != null) {
                        resumeMain = false
                        stop()
                    }
                }
            }

        fun start(
            from: Song,
            to: Song,
            spec: TransitionSpec,
            startOffsetMs: Long? = null,
            maxLeadInMs: Long = LEAD_IN_MS,
            maxTailOutMs: Long = TAIL_OUT_MS,
        ) {
            startInternal(from, to, spec, startOffsetMs, maxLeadInMs, maxTailOutMs, preserveMainResume = false)
        }

        private fun startInternal(
            from: Song,
            to: Song,
            spec: TransitionSpec,
            startOffsetMs: Long?,
            maxLeadInMs: Long,
            maxTailOutMs: Long,
            preserveMainResume: Boolean,
            retryCount: Int = 0,
        ) {
            retryJob?.cancel()
            retryJob = null
            if (preserveMainResume) {
                releasePlayersOnly()
            } else {
                stop()
            }
            val clean = spec.sanitized()
            val duration = clean.effectiveDurationMs(from.durationMs, to.durationMs)
            if (from.uri.isBlank() || to.uri.isBlank() || duration < TransitionPlanner.MIN_EFFECTIVE_MS) {
                _state.value = PreviewState.Unavailable(R.string.transition_preview_tracks_unavailable)
                return
            }
            val boundedTailOut = maxTailOutMs.coerceIn(100L, MAX_VISIBLE_TAIL_MS)
            lastRequest = PreviewRequest(from, to, clean, startOffsetMs, maxLeadInMs, boundedTailOut)
            val startAt = (clean.outgoingEndMs(from.durationMs) - duration).coerceAtLeast(0L)
            val rawIncomingStart = clean.incomingStartMs.toLong()
            val entryDelayMs = if (rawIncomingStart < 0L) (-rawIncomingStart).coerceAtMost((duration - 50).toLong().coerceAtLeast(0L)) else 0L
            val incomingStart = rawIncomingStart.coerceAtLeast(0L).coerceAtMost((to.durationMs - 200L).coerceAtLeast(0L))
            val maxLeadIn = minOf(maxLeadInMs.coerceAtLeast(0L), startAt)
            val requestedOffset = startOffsetMs?.coerceIn(-maxLeadIn, duration.toLong() + boundedTailOut - 100L) ?: -maxLeadIn
            if (!preserveMainResume) captureAndPauseMainIfNeeded()
            mediaSources.setSmbPlaybackBuffering(true)

            val settings = soundRepository.soundSettings.value
            val inPlayer = ExoTailPlayer(context, settings, mediaSourceFactory = mediaSources.mediaSourceFactory()).also { incoming = it }
            var onOutgoingAudible: (() -> Unit)? = null
            val failed =
                object : TailListener {
                    override fun onAudible() {
                        val startedAt = outStartRequestedAtMs
                        if (startedAt > 0L) {
                            outStartRequestedAtMs = 0L
                            val actual = (android.os.SystemClock.elapsedRealtime() - startedAt).coerceIn(MIN_INCOMING_LEAD_MS, MAX_INCOMING_LEAD_MS)
                            measuredIncomingLeadMs =
                                if (!leadCalibrated) {
                                    leadCalibrated = true
                                    actual
                                } else {
                                    ((measuredIncomingLeadMs * 2L + actual * 3L) / 5L).coerceIn(MIN_INCOMING_LEAD_MS, MAX_INCOMING_LEAD_MS)
                                }
                        }
                        onOutgoingAudible?.invoke()
                    }

                    override fun onFinished() = Unit

                    override fun onError() = handlePreviewError(retryCount)
                }
            val onDone =
                object : TailListener {
                    override fun onAudible() {
                        val startedAt = incomingStartRequestedAtMs
                        if (startedAt > 0L) {
                            incomingStartRequestedAtMs = 0L
                            val actual = (android.os.SystemClock.elapsedRealtime() - startedAt).coerceIn(MIN_INCOMING_LEAD_MS, MAX_INCOMING_LEAD_MS)
                            leadCalibrated = true
                            measuredIncomingLeadMs = ((measuredIncomingLeadMs * 2L + actual * 3L) / 5L).coerceIn(MIN_INCOMING_LEAD_MS, MAX_INCOMING_LEAD_MS)
                        }
                    }

                    override fun onFinished() {
                        val req = lastRequest
                        if (_looping.value && req != null) {
                            startInternal(
                                req.from,
                                req.to,
                                req.spec,
                                req.startOffsetMs,
                                req.maxLeadInMs,
                                req.maxTailOutMs,
                                preserveMainResume = true,
                            )
                        } else {
                            stop()
                        }
                    }

                    override fun onError() = handlePreviewError(retryCount)
                }

            if (requestedOffset < entryDelayMs) {
                val outPlayer = ExoTailPlayer(context, settings, mediaSourceFactory = mediaSources.mediaSourceFactory()).also { outgoing = it }
                val outSeekMs = (startAt + requestedOffset).coerceIn(0L, (from.durationMs - 200L).coerceAtLeast(0L))
                val outLeadInMs = (-requestedOffset).toInt()
                val outTrack = clean.effectiveTrack(TransitionRole.OUTGOING)
                val inTrack = clean.effectiveTrack(TransitionRole.INCOMING)
                val outInitT = (requestedOffset.toFloat() / duration.coerceAtLeast(1)).coerceIn(0f, 1f)
                val outInitRatio = if (outTrack.hasTempoRamp) outTrack.tempoRatioAt(outInitT) else 1f
                val inInitRatio = if (inTrack.hasTempoRamp) inTrack.tempoRatioAt(0f) else 1f
                outPlayer.prepareSegment(
                    from.toMediaItem(),
                    outSeekMs,
                    TransitionAutomation(TransitionRole.OUTGOING, clean, duration, leadInMs = outLeadInMs),
                    outInitRatio,
                    trackVolume(TransitionRole.OUTGOING),
                    (startAt + duration).coerceAtMost(from.durationMs.coerceAtLeast(outSeekMs + 100L)),
                    failed,
                )
                inPlayer.prepareSegment(
                    to.toMediaItem(),
                    incomingStart,
                    TransitionAutomation(TransitionRole.INCOMING, clean, duration, leadInMs = -entryDelayMs.toInt()),
                    inInitRatio,
                    trackVolume(TransitionRole.INCOMING),
                    (incomingStart + (duration - entryDelayMs) + boundedTailOut).coerceAtMost(to.durationMs.coerceAtLeast(incomingStart + 100L)),
                    onDone,
                )
                if (outTrack.hasTempoRamp && !outTrack.keyLock) {
                    outPlayer.setSpeedAndPitch(outInitRatio, outInitRatio)
                }
                if (inTrack.hasTempoRamp && !inTrack.keyLock) {
                    inPlayer.setSpeedAndPitch(inInitRatio, inInitRatio)
                }
                outTempoDriver =
                    TempoRampDriver(
                        role = TransitionRole.OUTGOING,
                        track = outTrack,
                        baseSpeed = 1f,
                        basePitch = 1f,
                        startMediaMs = startAt,
                        durationMs = duration,
                        positionProvider = { outPlayer.positionMs },
                        applySpeedPitch = { s, p -> outPlayer.setSpeedAndPitch(s, p) },
                    )
                inTempoDriver =
                    TempoRampDriver(
                        role = TransitionRole.INCOMING,
                        track = inTrack,
                        baseSpeed = 1f,
                        basePitch = 1f,
                        startMediaMs = incomingStart - entryDelayMs,
                        durationMs = duration,
                        positionProvider = { inPlayer.positionMs },
                        applySpeedPitch = { s, p -> inPlayer.setSpeedAndPitch(s, p) },
                        onRestore = { inPlayer.setSpeedAndPitch(1f, 1f) },
                    )
                _state.value = PreviewState.Playing(duration)
                _playheadMs.value = requestedOffset
                val timeUntilCollisionMs = (entryDelayMs - requestedOffset).coerceAtLeast(0L)
                val waitForIncomingReady = timeUntilCollisionMs < READY_WAIT_THRESHOLD_MS
                var started = false
                var outReady = false
                var inReady = !waitForIncomingReady
                var incomingTriggered = false
                val triggerIncoming = {
                    if (!incomingTriggered && incoming === inPlayer) {
                        incomingTriggered = true
                        startIncoming?.cancel()
                        startIncoming = null
                        delayedIncomingJob?.cancel()
                        delayedIncomingJob = null
                        incomingStartRequestedAtMs = android.os.SystemClock.elapsedRealtime()
                        inPlayer.start()
                        inTempoDriver?.start(delayFirstTick = true)
                    }
                }
                val scheduleIncomingAtLead = {
                    if (!incomingTriggered && outgoing === outPlayer && incoming === inPlayer) {
                        startIncoming?.cancel()
                        val triggerAt = (startAt + entryDelayMs - measuredIncomingLeadMs).coerceAtLeast(outSeekMs)
                        if (outPlayer.positionMs >= triggerAt) {
                            triggerIncoming()
                        } else {
                            startIncoming = outPlayer.atPosition(triggerAt) { triggerIncoming() }
                        }
                    }
                }
                val startPlayback = {
                    if (!started && outgoing === outPlayer && incoming === inPlayer) {
                        started = true
                        readyTimeoutJob?.cancel()
                        readyTimeoutJob = null
                        outReadySub?.cancel()
                        outReadySub = null
                        inReadySub?.cancel()
                        inReadySub = null
                        inPrewarmSub?.cancel()
                        inPrewarmSub = null
                        outStartRequestedAtMs = android.os.SystemClock.elapsedRealtime()
                        if (timeUntilCollisionMs < measuredIncomingLeadMs) {
                            // Collision is closer than AudioTrack startup latency: start incoming timeUntilCollisionMs
                            // after outgoing so both players' startup latencies cancel out cleanly!
                            delayedIncomingJob =
                                scope.launch {
                                    delay(timeUntilCollisionMs)
                                    triggerIncoming()
                                }
                        } else {
                            // Re-schedule using the live latency measured the instant outPlayer becomes audible.
                            onOutgoingAudible = { scheduleIncomingAtLead() }
                            scheduleIncomingAtLead()
                        }
                        outPlayer.start()
                        outTempoDriver?.start(delayFirstTick = true)
                        startTicker(startAt, incomingStart, entryDelayMs, requestedOffset, duration)
                    }
                }
                outReadySub =
                    outPlayer.whenReady {
                        outReady = true
                        if (inReady) startPlayback()
                    }
                if (waitForIncomingReady) {
                    inReadySub =
                        inPlayer.whenReady {
                            inReady = true
                            if (outReady && !started) startPlayback()
                        }
                }
                readyTimeoutJob =
                    scope.launch {
                        delay(READY_TIMEOUT_MS)
                        startPlayback()
                    }
                return
            } else {
                // Auditioning from at/after incoming entry: start incoming (and outgoing if still in overlap) immediately.
                val offset = requestedOffset
                if (offset < duration) {
                    val outPlayer = ExoTailPlayer(context, settings, mediaSourceFactory = mediaSources.mediaSourceFactory()).also { outgoing = it }
                    val outSeekMs = (startAt + offset).coerceIn(0L, (from.durationMs - 200L).coerceAtLeast(0L))
                    outPlayer.prepareSegment(
                        from.toMediaItem(),
                        outSeekMs,
                        TransitionAutomation(TransitionRole.OUTGOING, clean, duration, leadInMs = -offset.toInt()),
                        1f,
                        trackVolume(TransitionRole.OUTGOING),
                        (startAt + duration).coerceAtMost(from.durationMs.coerceAtLeast(outSeekMs + 100L)),
                        failed,
                    )
                    outPlayer.start()
                    outTempoDriver =
                        TempoRampDriver(
                            role = TransitionRole.OUTGOING,
                            track = clean.effectiveTrack(TransitionRole.OUTGOING),
                            baseSpeed = 1f,
                            basePitch = 1f,
                            startMediaMs = startAt,
                            durationMs = duration,
                            positionProvider = { outPlayer.positionMs },
                            applySpeedPitch = { s, p -> outPlayer.setSpeedAndPitch(s, p) },
                        ).also { it.start() }
                }
                val inSeekMs = (incomingStart + (offset - entryDelayMs)).coerceIn(0L, (to.durationMs - 200L).coerceAtLeast(0L))
                inPlayer.prepareSegment(
                    to.toMediaItem(),
                    inSeekMs,
                    TransitionAutomation(TransitionRole.INCOMING, clean, duration, leadInMs = -offset.toInt()),
                    1f,
                    trackVolume(TransitionRole.INCOMING),
                    (incomingStart + (duration - entryDelayMs) + boundedTailOut).coerceAtMost(to.durationMs.coerceAtLeast(inSeekMs + 100L)),
                    onDone,
                )
                inPlayer.start()
                inTempoDriver =
                    TempoRampDriver(
                        role = TransitionRole.INCOMING,
                        track = clean.effectiveTrack(TransitionRole.INCOMING),
                        baseSpeed = 1f,
                        basePitch = 1f,
                        startMediaMs = incomingStart - entryDelayMs,
                        durationMs = duration,
                        positionProvider = { inPlayer.positionMs },
                        applySpeedPitch = { s, p -> inPlayer.setSpeedAndPitch(s, p) },
                        onRestore = { inPlayer.setSpeedAndPitch(1f, 1f) },
                    ).also { it.start() }
                _state.value = PreviewState.Playing(duration)
                _playheadMs.value = offset
            }
            startTicker(startAt, incomingStart, entryDelayMs, requestedOffset, duration)
        }

        private fun startTicker(
            startAt: Long,
            incomingStart: Long,
            entryDelayMs: Long,
            requestedOffset: Long,
            duration: Int,
        ) {
            ticker?.cancel()
            var lastReportedPos = requestedOffset
            var handedOff = requestedOffset >= entryDelayMs
            ticker =
                scope.launch {
                    while (isActive && (outgoing != null || incoming != null)) {
                        val inc = incoming?.positionMs ?: 0L
                        val inPos = (inc - incomingStart) + entryDelayMs
                        val rawPos =
                            if (handedOff) {
                                inPos
                            } else {
                                val out = outgoing
                                val outPos = if (out != null) out.positionMs - startAt else Long.MAX_VALUE
                                val incomingRunning = inc > incomingStart
                                if (incomingRunning && (outPos >= duration || inPos >= outPos)) {
                                    handedOff = true
                                    inPos
                                } else if (out != null && outPos <= duration) {
                                    outPos
                                } else {
                                    inPos
                                }
                            }
                        // Guard against tiny backward jumps from AudioTrack clock jitter without locking in a permanent offset.
                        val monotonicPos = maxOf(rawPos, lastReportedPos)
                        lastReportedPos = monotonicPos
                        _playheadMs.value = monotonicPos
                        delay(TICK_MS)
                    }
                }
        }

        private fun captureAndPauseMainIfNeeded() {
            if (outgoing == null && incoming == null) {
                resumeMain = player.playWhenReady
                mainItemAtStart = player.currentMediaItem
                if (resumeMain) player.pause()
                player.addListener(mainListener)
            }
        }

        private fun releasePlayersOnly() {
            ticker?.cancel()
            ticker = null
            outTempoDriver?.stop(restore = false)
            outTempoDriver = null
            inTempoDriver?.stop(restore = false)
            inTempoDriver = null
            startIncoming?.cancel()
            startIncoming = null
            delayedIncomingJob?.cancel()
            delayedIncomingJob = null
            outReadySub?.cancel()
            outReadySub = null
            inReadySub?.cancel()
            inReadySub = null
            inPrewarmSub?.cancel()
            inPrewarmSub = null
            readyTimeoutJob?.cancel()
            readyTimeoutJob = null
            outStartRequestedAtMs = 0L
            incomingStartRequestedAtMs = 0L
            outgoing?.release()
            incoming?.release()
            outgoing = null
            incoming = null
        }

        /** Stops the preview and frees both players; resumes the main player if the preview paused it. */
        fun stop() {
            val hadPreview = outgoing != null || incoming != null
            retryJob?.cancel()
            retryJob = null
            releasePlayersOnly()
            mediaSources.setSmbPlaybackBuffering(false)
            lastRequest = null
            player.removeListener(mainListener)
            _playheadMs.value = null
            _state.value = PreviewState.Idle
            if (hadPreview && shouldResumeMain()) player.play()
            resumeMain = false
            mainItemAtStart = null
        }

        /** Only if the preview paused it and the user has not changed what is playing since. */
        private fun shouldResumeMain(): Boolean = resumeMain && !player.playWhenReady && player.currentMediaItem == mainItemAtStart

        private fun handlePreviewError(retryCount: Int) {
            val req = lastRequest
            if (req != null && retryCount < MAX_ERROR_RETRIES) {
                releasePlayersOnly()
                retryJob?.cancel()
                retryJob =
                    scope.launch {
                        delay(RETRY_DELAY_MS)
                        if (lastRequest == req) {
                            startInternal(
                                req.from,
                                req.to,
                                req.spec,
                                req.startOffsetMs,
                                req.maxLeadInMs,
                                req.maxTailOutMs,
                                preserveMainResume = true,
                                retryCount = retryCount + 1,
                            )
                        }
                    }
            } else {
                fail()
            }
        }

        private fun fail() {
            stop()
            _state.value = PreviewState.Unavailable(R.string.transition_preview_failed)
        }

        private companion object {
            /** Outgoing audio heard before the transition starts (up to 6s when playhead is parked earlier). */
            const val LEAD_IN_MS = 6_000L

            /** Incoming audio heard after the transition ends (capped to visible timeline tail). */
            const val TAIL_OUT_MS = 3_000L
            const val MAX_VISIBLE_TAIL_MS = 16_000L

            /** Initial & bounds for self-calibrated AudioTrack startup latency compensation. */
            const val DEFAULT_INCOMING_LEAD_MS = 160L
            const val MIN_INCOMING_LEAD_MS = 40L
            const val MAX_INCOMING_LEAD_MS = 900L
            const val READY_WAIT_THRESHOLD_MS = 1_200L
            const val READY_TIMEOUT_MS = 2_500L
            /** 60fps smooth DAW playhead cursor updates. */
            const val TICK_MS = 16L
            const val MAX_ERROR_RETRIES = 1
            const val RETRY_DELAY_MS = 250L
        }
    }
