package com.erhu.erhu.feature.library.transition

import com.erhu.erhu.core.model.BandLevels
import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.Waveform
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** One beat grid marker in track time: [beatInBar] is 1..4 (1 = downbeat, 3 = half-bar). */
internal data class BeatMarker(
    val trackMs: Float,
    val beatInBar: Int,
)

/**
 * Pure musical analysis helpers for Transition Studio:
 * - BPM-synced 4/4 beat grid with low-band onset phase anchoring (highlighting 1st & 3rd beats)
 * - 1-tap silence/outro/intro auto-trim cue estimation
 * - 1-tap kick-drum transient cross-correlation ("Snap Beats")
 * - RMS loudness delta estimation between outgoing and incoming windows
 */
internal object BeatGridHelper {
    private const val MS_PER_MINUTE = 60_000.0
    private const val BEATS_PER_BAR = 4
    private const val SILENCE_THRESHOLD = 0.06f
    private const val MIN_RMS = 1e-5f

    fun beatPeriodMs(bpm: Int): Double = MS_PER_MINUTE / bpm.coerceIn(40, 240)

    /** Musical beat-locked duration presets (in ms) for a given BPM, clamped to valid engine range. */
    fun beatDurationPresetsMs(bpm: Int): List<Pair<String, Int>> {
        val beatMs = beatPeriodMs(bpm)
        return listOf(2, 4, 8, 16, 32).mapNotNull { beats ->
            val ms = (beatMs * beats).roundToInt()
            if (ms in com.erhu.erhu.core.model.TransitionSpec.MIN_DURATION_MS..com.erhu.erhu.core.model.TransitionSpec.MAX_DURATION_MS) {
                "$beats beats" to com.erhu.erhu.core.model.TransitionSpec.clampDuration(ms)
            } else {
                null
            }
        }
    }

    /**
     * Estimates the track-time anchor (in ms) of a Beat 1 (downbeat) within [window] for a track at
     * [bpm], by aligning a periodic pulse comb against the positive slope of the low-frequency
     * (kick) band. Also distinguishes beats 1 & 3 from 2 & 4 by picking the stronger alternating pair.
     */
    @Suppress("MagicNumber")
    fun estimateBeatAnchorMs(
        window: LaneWindow,
        bpm: Int,
    ): Double {
        val levels = (window.load as? BandWaveformLoad.Ready)?.levels ?: return 0.0
        val low = levels.low
        if (low.size < 8 || window.lengthMs <= 0L) return 0.0
        val binMs = window.lengthMs.toDouble() / low.size
        val beatMs = beatPeriodMs(bpm)
        val beatBins = beatMs / binMs
        if (beatBins < 2.0) return 0.0

        // Half-wave rectified low-band onset envelope (kick transients).
        val onset = FloatArray(low.size)
        for (i in 1 until low.size) {
            onset[i] = max(0f, low[i] - low[i - 1])
        }

        // Search candidate beat phases in 1-bin steps across one beat period.
        val phaseSteps = beatBins.roundToInt().coerceIn(2, 200)
        var bestPhaseBins = 0.0
        var bestScore = -1.0
        for (step in 0 until phaseSteps) {
            val phase = step * beatBins / phaseSteps
            var score = 0.0
            var pos = phase
            while (pos < onset.size - 1) {
                val idx = pos.roundToInt().coerceIn(0, onset.lastIndex)
                score += onset[idx] + 0.4 * onset[(idx - 1).coerceAtLeast(0)] + 0.4 * onset[(idx + 1).coerceAtMost(onset.lastIndex)]
                pos += beatBins
            }
            if (score > bestScore) {
                bestScore = score
                bestPhaseBins = phase
            }
        }

        // Choose whether even beats (0, 2, 4...) or odd beats (1, 3, 5...) carry heavier low-end energy
        // so that Beat 1 & Beat 3 land on the strongest kicks.
        var evenEnergy = 0.0
        var oddEnergy = 0.0
        var beatIdx = 0
        var pos = bestPhaseBins
        while (pos < low.size) {
            val idx = pos.roundToInt().coerceIn(0, low.lastIndex)
            val e = low[idx].toDouble() + onset[idx].toDouble()
            if (beatIdx % 2 == 0) evenEnergy += e else oddEnergy += e
            beatIdx++
            pos += beatBins
        }
        val downbeatOffsetBins = if (oddEnergy > evenEnergy) bestPhaseBins + beatBins else bestPhaseBins
        return window.startMs + downbeatOffsetBins * binMs
    }

    /** Generates all beat markers visible in [minTrackMs, maxTrackMs] given [bpm] and [anchorTrackMs]. */
    fun beatMarkersInRange(
        minTrackMs: Float,
        maxTrackMs: Float,
        bpm: Int,
        anchorTrackMs: Double,
    ): List<BeatMarker> {
        if (bpm !in 40..240 || maxTrackMs <= minTrackMs) return emptyList()
        val beatMs = beatPeriodMs(bpm)
        val firstIndex = floor((minTrackMs - anchorTrackMs) / beatMs).toLong()
        val lastIndex = floor((maxTrackMs - anchorTrackMs) / beatMs).toLong() + 1L
        val count = (lastIndex - firstIndex).coerceIn(0L, 400L).toInt()
        return buildList(count) {
            for (i in 0 until count) {
                val beatNum = firstIndex + i
                val trackMs = (anchorTrackMs + beatNum * beatMs).toFloat()
                if (trackMs in minTrackMs..maxTrackMs) {
                    val mod = ((beatNum % BEATS_PER_BAR) + BEATS_PER_BAR) % BEATS_PER_BAR
                    add(BeatMarker(trackMs, mod.toInt() + 1))
                }
            }
        }
    }

    /**
     * Scans the full-track overview waveforms to trim leading silence/quiet intro on Incoming and
     * trailing silence/fade-out on Outgoing. Returns (outgoingCutMs, incomingStartMs).
     */
    fun findSilenceTrimCues(
        outgoing: Waveform?,
        incoming: Waveform?,
        outgoingDurationMs: Long,
        incomingDurationMs: Long,
    ): Pair<Int, Int> {
        val outCut =
            if (outgoing != null && outgoing.size > 0 && outgoingDurationMs > 0L) {
                val levels = outgoing.levels
                val lastActive = levels.indexOfLast { it >= SILENCE_THRESHOLD }
                if (lastActive in 0 until levels.lastIndex) {
                    val endFrac = (lastActive + 1).toDouble() / levels.size
                    val endMs = (endFrac * outgoingDurationMs).roundToLong()
                    (outgoingDurationMs - endMs).coerceIn(0L, (outgoingDurationMs - TransitionEditing.MIN_PLAYED_MS).coerceAtLeast(0L)).toInt()
                } else {
                    0
                }
            } else {
                0
            }

        val inStart =
            if (incoming != null && incoming.size > 0 && incomingDurationMs > 0L) {
                val levels = incoming.levels
                val firstActive = levels.indexOfFirst { it >= SILENCE_THRESHOLD }
                if (firstActive > 0) {
                    val startFrac = firstActive.toDouble() / levels.size
                    (startFrac * incomingDurationMs).roundToLong()
                        .coerceIn(0L, (incomingDurationMs - TransitionEditing.MIN_PLAYED_MS).coerceAtLeast(0L))
                        .toInt()
                } else {
                    0
                }
            } else {
                0
            }
        return outCut to inStart
    }

    /**
     * Cross-correlates low-band kick onsets of Outgoing and Incoming inside the overlap window to
     * find the millisecond nudge to add to `incomingStartMs` that aligns their beats tightly.
     */
    @Suppress("LongParameterList", "ReturnCount")
    fun findBeatSnapDeltaMs(
        outWindow: LaneWindow,
        inWindow: LaneWindow,
        outTransitionStartMs: Long,
        inStartMs: Long,
        durationMs: Int,
        bpm: Int?,
    ): Long {
        val outLevels = (outWindow.load as? BandWaveformLoad.Ready)?.levels ?: return 0L
        val inLevels = (inWindow.load as? BandWaveformLoad.Ready)?.levels ?: return 0L
        if (outLevels.size < 8 || inLevels.size < 8 || outWindow.lengthMs <= 0L || inWindow.lengthMs <= 0L) return 0L

        val outBinMs = outWindow.lengthMs.toDouble() / outLevels.size
        val inBinMs = inWindow.lengthMs.toDouble() / inLevels.size
        val maxShiftMs = bpm?.let { (beatPeriodMs(it) * 0.5).coerceIn(150.0, 500.0) } ?: 350.0
        val stepMs = minOf(outBinMs, inBinMs).coerceIn(10.0, 25.0)
        val steps = (maxShiftMs / stepMs).roundToInt().coerceAtLeast(1)

        val outOnset = lowOnsets(outLevels)
        val inOnset = lowOnsets(inLevels)

        var bestShiftMs = 0.0
        var bestScore = -1.0
        val sampleCount = (durationMs / stepMs).roundToInt().coerceIn(8, 300)

        for (s in -steps..steps) {
            val shiftMs = s * stepMs
            var score = 0.0
            for (k in 0 until sampleCount) {
                val relMs = k * stepMs
                val outTrackMs = outTransitionStartMs + relMs
                val inTrackMs = inStartMs + shiftMs + relMs
                val oIdx = ((outTrackMs - outWindow.startMs) / outBinMs).roundToInt()
                val iIdx = ((inTrackMs - inWindow.startMs) / inBinMs).roundToInt()
                if (oIdx in outOnset.indices && iIdx in inOnset.indices) {
                    score += outOnset[oIdx] * inOnset[iIdx]
                }
            }
            // Slight preference for smaller shifts on ties.
            val weighted = score * (1.0 - 0.02 * abs(s).toDouble() / steps)
            if (weighted > bestScore) {
                bestScore = weighted
                bestShiftMs = shiftMs
            }
        }
        return if (bestScore > 0.0) bestShiftMs.roundToLong() else 0L
    }

    /** Estimates loudness delta (incoming minus outgoing) in dB over their decoded windows. */
    fun loudnessDeltaDb(
        outWindow: LaneWindow,
        inWindow: LaneWindow,
    ): Float? {
        val outLevels = (outWindow.load as? BandWaveformLoad.Ready)?.levels ?: return null
        val inLevels = (inWindow.load as? BandWaveformLoad.Ready)?.levels ?: return null
        val outRms = averageRms(outLevels)
        val inRms = averageRms(inLevels)
        if (outRms < MIN_RMS || inRms < MIN_RMS) return null
        return (20.0 * log10(inRms / outRms)).toFloat()
    }

    private fun lowOnsets(levels: BandLevels): FloatArray {
        val low = levels.low
        return FloatArray(low.size) { i ->
            if (i == 0) 0f else max(0f, low[i] - low[i - 1])
        }
    }

    private fun averageRms(levels: BandLevels): Double {
        if (levels.size == 0) return 0.0
        var sum = 0.0
        for (i in 0 until levels.size) {
            val l = levels.low[i].toDouble()
            val m = levels.mid[i].toDouble()
            val h = levels.high[i].toDouble()
            sum += kotlin.math.sqrt(l * l + m * m + h * h)
        }
        return sum / levels.size
    }
}
