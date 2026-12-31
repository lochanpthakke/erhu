package com.erhu.erhu.core.model

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

/** Which automation lane is being viewed or edited on a track. */
enum class AutomationKind(
    val label: String,
) {
    VOLUME("Volume"),
    EQ("EQ"),
    FILTER("Filter"),
    TEMPO("Tempo"),
}

/** Independent filter type for a single track. */
enum class TrackFilterType(
    val label: String,
) {
    NONE("None"),
    HIGH_PASS("High-pass"),
    LOW_PASS("Low-pass"),
}

/**
 * General piecewise-linear automation curve over transition progress `t` in `0..1`.
 * Reuses [CurvePoint] where `gain` stores the parameter value (e.g., 0..1 for EQ/Filter,
 * or 0.5..2.0 speed ratio for Tempo).
 */
data class AutomationCurve(
    val points: List<CurvePoint>,
) {
    fun valueAt(t: Float): Float {
        if (points.isEmpty()) return 0f
        val x = t.coerceIn(0f, 1f)
        val after = points.indexOfFirst { it.t >= x }
        if (after <= 0) return points.first().gain
        val a = points[after - 1]
        val b = points[after]
        val span = (b.t - a.t).coerceAtLeast(1e-6f)
        return a.gain + (b.gain - a.gain) * (x - a.t) / span
    }

    @Suppress("ReturnCount")
    fun isValid(
        minVal: Float = 0f,
        maxVal: Float = 1f,
    ): Boolean {
        if (points.size !in VolumeCurve.MIN_POINTS..VolumeCurve.MAX_POINTS) return false
        if (points.first().t != 0f || points.last().t != 1f) return false
        if (points.any { !it.t.isFinite() || !it.gain.isFinite() || it.gain !in minVal..maxVal }) return false
        if (points.zipWithNext().any { (a, b) -> b.t - a.t < VolumeCurve.MIN_GAP - GAP_TOLERANCE }) return false
        return true
    }

    companion object {
        private const val GAP_TOLERANCE = 1e-4f

        fun of(vararg points: Pair<Float, Float>): AutomationCurve =
            AutomationCurve(points.map { (t, v) -> CurvePoint(t, v) })
    }
}

/**
 * Independent per-track automation rack for either Track 1 (Outgoing) or Track 2 (Incoming).
 * Editing any property here affects ONLY this track.
 */
data class TrackAutomation(
    val volumeCurve: VolumeCurve? = null,
    /** Low-shelf bass cut depth: 0 = full bass (0 dB), 1 = full cut (-24 dB). Null = no bass cut. */
    val bassCutCurve: AutomationCurve? = null,
    /** Gently dips midrange (~1.2 kHz) to prevent vocal clashing. */
    val midDuck: Boolean = false,
    val filterType: TrackFilterType = TrackFilterType.NONE,
    /** Filter sweep depth: 0 = fully open, 1 = fully closed/thinned. */
    val filterCurve: AutomationCurve? = null,
    /** Playback speed ratio curve (0.5x..2.0x; 1.0x = native BPM). */
    val tempoCurve: AutomationCurve? = null,
    /** True preserves vocal pitch (Master Tempo / Sonic); false links pitch to speed (Vinyl brake). */
    val keyLock: Boolean = true,
    /** Warm stereo feedback delay tail on this track. */
    val echoOut: Boolean = false,
    val echoDelayMs: Int = TransitionSpec.DEFAULT_ECHO_DELAY_MS,
) {
    val hasBassCut: Boolean get() = bassCutCurve != null && bassCutCurve.points.any { it.gain > 0.005f }

    val hasFilter: Boolean get() = filterType != TrackFilterType.NONE && filterCurve != null

    val hasTempoRamp: Boolean
        get() = tempoCurve != null && tempoCurve.points.any { abs(it.gain - 1f) > 0.003f }

    fun bassDbAt(t: Float): Float {
        val curve = bassCutCurve ?: return 0f
        return TransitionSpec.BASS_CUT_DB * curve.valueAt(t).coerceIn(0f, 1f)
    }

    fun filterSettingAt(t: Float): FilterSetting? {
        if (filterType == TrackFilterType.NONE) return null
        val curve = filterCurve ?: return null
        val depth = curve.valueAt(t).coerceIn(0f, 1f)
        return when (filterType) {
            TrackFilterType.NONE -> null
            TrackFilterType.HIGH_PASS ->
                FilterSetting(
                    PassType.HIGH_PASS,
                    TransitionFilter.sweep(TransitionFilter.HIGH_PASS_OPEN_HZ, TransitionFilter.HIGH_PASS_THIN_HZ, depth),
                )
            TrackFilterType.LOW_PASS ->
                FilterSetting(
                    PassType.LOW_PASS,
                    TransitionFilter.sweep(TransitionFilter.LOW_PASS_OPEN_HZ, TransitionFilter.LOW_PASS_DARK_HZ, depth),
                )
        }
    }

    fun tempoRatioAt(t: Float): Float =
        tempoCurve?.valueAt(t)?.coerceIn(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO) ?: 1f

    fun sanitized(role: TransitionRole): TrackAutomation {
        val cleanVol = volumeCurve?.takeIf { it.isValid(role) }
        val cleanBass = bassCutCurve?.takeIf { it.isValid(0f, 1f) }
        val cleanFilter =
            if (filterType == TrackFilterType.NONE) {
                null
            } else {
                filterCurve?.takeIf { it.isValid(0f, 1f) } ?: defaultFilterCurve(role)
            }
        val cleanTempo =
            tempoCurve
                ?.takeIf { it.isValid(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO) }
                ?.let { TempoMath.sanitizedTempoCurve(it, role) }
        return copy(
            volumeCurve = cleanVol,
            bassCutCurve = cleanBass,
            filterType = if (cleanFilter == null) TrackFilterType.NONE else filterType,
            filterCurve = cleanFilter,
            tempoCurve = cleanTempo,
            echoDelayMs = echoDelayMs.coerceIn(TransitionSpec.MIN_ECHO_DELAY_MS, TransitionSpec.MAX_ECHO_DELAY_MS),
        )
    }

    companion object {
        fun defaultFilterCurve(role: TransitionRole): AutomationCurve =
            if (role == TransitionRole.OUTGOING) {
                AutomationCurve.of(0f to 0f, 0.5f to 0f, 1f to 1f)
            } else {
                AutomationCurve.of(0f to 1f, 0.5f to 0f, 1f to 0f)
            }

        fun defaultBassCutCurve(
            role: TransitionRole,
            swapAt: Float = TransitionSpec.DEFAULT_BASS_SWAP_AT,
        ): AutomationCurve {
            val lo = (swapAt - TransitionSpec.BASS_RAMP / 2f).coerceIn(0.02f, 0.96f)
            val hi = (swapAt + TransitionSpec.BASS_RAMP / 2f).coerceIn(lo + VolumeCurve.MIN_GAP, 0.98f)
            return if (role == TransitionRole.OUTGOING) {
                AutomationCurve.of(0f to 0f, lo to 0f, hi to 1f, 1f to 1f)
            } else {
                AutomationCurve.of(0f to 1f, lo to 1f, hi to 0f, 1f to 0f)
            }
        }
    }
}

/** Pure math for BPM-mapped tempo ramp curves and wall-clock time-stretch integration. */
object TempoMath {
    const val MIN_RATIO = 0.5f
    const val MAX_RATIO = 2.0f
    private val LN2 = ln(2.0)

    /** Maps speed ratio `0.5x..2.0x` to `0..1` vertically (`1.0x` sits dead-center at `0.5`). */
    fun ratioToNormalized(ratio: Float): Float {
        val clamped = ratio.coerceIn(MIN_RATIO, MAX_RATIO).toDouble()
        return ((ln(clamped) / LN2) * 0.5 + 0.5).toFloat().coerceIn(0f, 1f)
    }

    /** Inverse of [ratioToNormalized]: maps vertical `0..1` position back to `0.5x..2.0x`. */
    fun normalizedToRatio(norm: Float): Float {
        val exp = (norm.coerceIn(0f, 1f) - 0.5f) * 2.0
        return 2.0.pow(exp).toFloat().coerceIn(MIN_RATIO, MAX_RATIO)
    }

    /**
     * Enforces safe speed bounds and locks Track 2 (Incoming) to finish at native `1.0x` speed
     * at `t = 1.0` so the song plays normally after the transition finishes.
     */
    fun sanitizedTempoCurve(
        curve: AutomationCurve,
        role: TransitionRole,
    ): AutomationCurve {
        val clamped =
            curve.points.mapIndexed { idx, p ->
                val ratio =
                    if (role == TransitionRole.INCOMING && idx == curve.points.lastIndex) {
                        1f
                    } else {
                        p.gain.coerceIn(MIN_RATIO, MAX_RATIO)
                    }
                CurvePoint(p.t, ratio)
            }
        return AutomationCurve(clamped)
    }

    /** Builds a musical 1-tap BPM-matching ramp curve (e.g., Track 1 slowing from 140 -> 120 BPM). */
    fun matchBpmCurve(
        thisBpm: Int,
        otherBpm: Int,
        role: TransitionRole,
    ): AutomationCurve {
        val ratio = (otherBpm.toFloat() / thisBpm.coerceAtLeast(1)).coerceIn(MIN_RATIO, MAX_RATIO)
        return if (role == TransitionRole.OUTGOING) {
            AutomationCurve.of(0f to 1f, 0.2f to 1f, 0.85f to ratio, 1f to ratio)
        } else {
            AutomationCurve.of(0f to ratio, 0.15f to ratio, 0.8f to 1f, 1f to 1f)
        }
    }

    /**
     * Integrates `dt / speed(t)` across [mediaDurationMs] to compute the real wall-clock duration
     * of a tempo-ramped segment (e.g., slowing 140 -> 120 BPM makes a 4s media slice play ~4.3s).
     */
    fun wallClockDurationMs(
        tempoCurve: AutomationCurve?,
        mediaDurationMs: Long,
    ): Long {
        if (tempoCurve == null || mediaDurationMs <= 0L) return mediaDurationMs.coerceAtLeast(0L)
        val steps = 64
        val dt = 1f / steps
        var integral = 0.0
        for (i in 0 until steps) {
            val s0 = tempoCurve.valueAt(i * dt).coerceIn(MIN_RATIO, MAX_RATIO).toDouble()
            val s1 = tempoCurve.valueAt((i + 1) * dt).coerceIn(MIN_RATIO, MAX_RATIO).toDouble()
            integral += 0.5 * (1.0 / s0 + 1.0 / s1) * dt
        }
        return (mediaDurationMs * integral).roundToLong().coerceAtLeast(1L)
    }
}
