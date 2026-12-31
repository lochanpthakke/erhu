package com.erhu.erhu.feature.library.transition

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.model.AutomationCurve
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.CollectionRef
import com.erhu.erhu.core.model.CurvePoint
import com.erhu.erhu.core.model.EqMove
import com.erhu.erhu.core.model.QueueOrigin
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.TempoMath
import com.erhu.erhu.core.model.TrackAutomation
import com.erhu.erhu.core.model.TrackFilterType
import com.erhu.erhu.core.model.TrackOccurrence
import com.erhu.erhu.core.model.TransitionChoice
import com.erhu.erhu.core.model.TransitionConfig
import com.erhu.erhu.core.model.TransitionCurve
import com.erhu.erhu.core.model.TransitionFilter
import com.erhu.erhu.core.model.TransitionPairKey
import com.erhu.erhu.core.model.TransitionPreset
import com.erhu.erhu.core.model.TransitionResolver
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.model.VolumeCurve
import com.erhu.erhu.core.model.VolumeShape

/** One track on the timeline: the song and which occurrence of it this is. */
data class StudioTrack(
    val song: Song,
    val occurrence: TrackOccurrence,
)

/** The transition between two adjacent timeline tracks, with its own setting and what will play. */
data class StudioPair(
    val key: TransitionPairKey,
    val from: StudioTrack,
    val to: StudioTrack,
    val choice: TransitionChoice,
    /** What plays at this boundary when the collection is played in this order (null: no transition). */
    val resolved: TransitionSpec?,
)

/**
 * Pairs between adjacent tracks, in timeline order. A pair is keyed by its two occurrences (not by
 * song ids or list positions), so reordering, adding or removing tracks only changes which pairs
 * are adjacent; a setting never moves to a different pair, and the two copies of a duplicated song
 * keep separate settings.
 */
fun studioPairs(
    collection: CollectionRef,
    tracks: List<StudioTrack>,
    config: TransitionConfig,
): List<StudioPair> =
    tracks.zipWithNext { from, to ->
        val key = TransitionPairKey(collection, from.occurrence, to.occurrence)
        val resolved =
            TransitionResolver.resolve(config, QueueOrigin(collection, from.occurrence), QueueOrigin(collection, to.occurrence)).spec
        StudioPair(key, from, to, config.pair(key), resolved)
    }

/** Short label for a pair chip: Auto (inherits), Off, or the preset name. */
fun pairLabel(choice: TransitionChoice): String =
    when (choice) {
        TransitionChoice.Inherit -> "Auto"
        TransitionChoice.Off -> "Off"
        is TransitionChoice.Custom -> choice.spec.preset.label
    }

fun specSummary(spec: TransitionSpec?): String =
    if (spec == null) "No crossfade" else "${spec.preset.label} · ${TransitionSpec.durationLabel(spec.durationMs)}"

private const val MS_PER_SECOND_INT = 1_000

@Composable
internal fun presetDisplayLabel(preset: TransitionPreset): String =
    when (preset) {
        TransitionPreset.FADE -> stringResource(R.string.transition_preset_fade)
        TransitionPreset.RISE -> stringResource(R.string.transition_preset_rise)
        TransitionPreset.BASS_SWAP -> stringResource(R.string.transition_preset_bass_swap)
        TransitionPreset.BLEND -> stringResource(R.string.transition_preset_blend)
        TransitionPreset.MELT -> stringResource(R.string.transition_preset_melt)
        TransitionPreset.SLAM -> stringResource(R.string.transition_preset_slam)
        TransitionPreset.ECHO_OUT -> "Echo Out"
        TransitionPreset.CUSTOM -> stringResource(R.string.transition_preset_custom)
    }

@StringRes
internal fun TransitionPreset.labelRes(): Int =
    when (this) {
        TransitionPreset.FADE -> R.string.transition_preset_fade
        TransitionPreset.RISE -> R.string.transition_preset_rise
        TransitionPreset.BASS_SWAP -> R.string.transition_preset_bass_swap
        TransitionPreset.BLEND -> R.string.transition_preset_blend
        TransitionPreset.MELT -> R.string.transition_preset_melt
        TransitionPreset.SLAM -> R.string.transition_preset_slam
        TransitionPreset.ECHO_OUT -> R.string.transition_preset_custom
        TransitionPreset.CUSTOM -> R.string.transition_preset_custom
    }

@StringRes
internal fun VolumeShape.labelRes(): Int =
    when (this) {
        VolumeShape.CROSSFADE -> R.string.transition_volume_crossfade
        VolumeShape.LINEAR -> R.string.transition_volume_linear
        VolumeShape.OVERLAP -> R.string.transition_volume_overlap
        VolumeShape.FADE_OUT_THEN_IN -> R.string.transition_volume_fade_out_then_in
        VolumeShape.CUT_IN_FADE_OUT -> R.string.transition_volume_cut_in_fade_out
        VolumeShape.FADE_IN_CUT_OUT -> R.string.transition_volume_fade_in_cut_out
        VolumeShape.CENTER_CUT -> R.string.transition_volume_center_cut
    }

@StringRes
internal fun EqMove.labelRes(): Int =
    when (this) {
        EqMove.NONE -> R.string.transition_eq_none
        EqMove.START_BASS_SWAP -> R.string.transition_eq_start_bass_swap
        EqMove.CENTER_BASS_SWAP -> R.string.transition_eq_center_bass_swap
        EqMove.END_BASS_SWAP -> R.string.transition_eq_end_bass_swap
    }

@StringRes
internal fun TransitionFilter.labelRes(): Int =
    when (this) {
        TransitionFilter.NONE -> R.string.transition_filter_none
        TransitionFilter.HIGH_PASS_IN -> R.string.transition_filter_high_pass_in
        TransitionFilter.HIGH_PASS_OUT -> R.string.transition_filter_high_pass_out
        TransitionFilter.HIGH_PASS_IN_OUT -> R.string.transition_filter_high_pass_in_out
        TransitionFilter.HIGH_PASS_IN_LOW_PASS_OUT -> R.string.transition_filter_high_pass_in_low_pass_out
        TransitionFilter.LOW_PASS_OUT -> R.string.transition_filter_low_pass_out
    }

@Composable
internal fun localizedDurationLabel(ms: Int): String {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val numberText =
        if (ms % MS_PER_SECOND_INT == 0) {
            LocaleFormatters.formatInteger(ms / MS_PER_SECOND_INT, locale)
        } else {
            LocaleFormatters.formatDecimal(ms.toDouble() / MS_PER_SECOND_INT, 1, locale)
        }
    return stringResource(R.string.transition_duration_seconds, numberText)
}

@Composable
internal fun localizedPairLabel(choice: TransitionChoice): String =
    when (choice) {
        TransitionChoice.Inherit -> stringResource(R.string.transition_auto)
        TransitionChoice.Off -> stringResource(R.string.transition_off)
        is TransitionChoice.Custom -> presetDisplayLabel(choice.spec.preset)
    }

@Composable
internal fun localizedSpecSummary(spec: TransitionSpec?): String =
    if (spec == null) {
        stringResource(R.string.transition_summary_no_crossfade)
    } else {
        stringResource(
            R.string.transition_summary_preset_duration,
            presetDisplayLabel(spec.preset),
            localizedDurationLabel(spec.durationMs),
        )
    }

/**
 * Edits of a [TransitionSpec] made in the editor. Every function returns a valid spec: times stay
 * inside the transition and in order, gains stay within 0..1, fixed end levels stay fixed, and
 * editing one track's curve never changes the other's.
 */
object TransitionEditing {
    /** Part of a track that always plays, whatever the cue points. */
    const val MIN_PLAYED_MS = 1_000L

    fun applyPreset(
        spec: TransitionSpec,
        preset: TransitionPreset,
    ): TransitionSpec = TransitionSpec.preset(preset, spec).sanitized()

    fun setDuration(
        spec: TransitionSpec,
        durationMs: Int,
    ): TransitionSpec = spec.copy(durationMs = TransitionSpec.clampDuration(durationMs))

    fun setCurve(
        spec: TransitionSpec,
        curve: TransitionCurve,
    ): TransitionSpec =
        when (curve) {
            TransitionCurve.CUSTOM -> TransitionSpec.preset(TransitionPreset.CUSTOM, spec)
            else ->
                spec.copy(
                    curve = curve,
                    outgoingCurve = null,
                    incomingCurve = null,
                    preset = if (spec.preset == TransitionPreset.BASS_SWAP) TransitionPreset.BASS_SWAP else TransitionPreset.FADE,
                )
        }.sanitized()

    /** A named volume shape; marks the transition Custom unless it is still exactly its preset. */
    fun setVolumeShape(
        spec: TransitionSpec,
        shape: VolumeShape,
    ): TransitionSpec = relabel(shape.applyTo(spec))

    fun setEqMove(
        spec: TransitionSpec,
        move: EqMove,
    ): TransitionSpec = relabel(move.applyTo(spec))

    fun setFilter(
        spec: TransitionSpec,
        filter: TransitionFilter,
    ): TransitionSpec = relabel(spec.copy(filter = filter))

    fun setMidDuck(
        spec: TransitionSpec,
        enabled: Boolean,
    ): TransitionSpec = relabel(spec.copy(midDuck = enabled))

    fun setEchoOut(
        spec: TransitionSpec,
        enabled: Boolean,
        delayMs: Int = spec.echoDelayMs,
    ): TransitionSpec =
        relabel(spec.copy(echoOut = enabled, echoDelayMs = delayMs.coerceIn(TransitionSpec.MIN_ECHO_DELAY_MS, TransitionSpec.MAX_ECHO_DELAY_MS)))

    /** The preset whose settings [spec] still matches exactly (duration aside), or Custom. */
    fun relabel(spec: TransitionSpec): TransitionSpec {
        val matching =
            TransitionPreset.entries.firstOrNull {
                it != TransitionPreset.CUSTOM &&
                    TransitionSpec.preset(it, spec).copy(preset = spec.preset) == spec
            }
        return spec.copy(preset = matching ?: TransitionPreset.CUSTOM)
    }

    fun setBassSwap(
        spec: TransitionSpec,
        enabled: Boolean,
    ): TransitionSpec {
        val preset =
            when {
                enabled && spec.curve != TransitionCurve.CUSTOM -> TransitionPreset.BASS_SWAP
                !enabled && spec.preset == TransitionPreset.BASS_SWAP -> TransitionPreset.FADE
                else -> spec.preset
            }
        return spec.copy(bassSwap = enabled, preset = preset)
    }

    fun setBassSwapAt(
        spec: TransitionSpec,
        at: Float,
    ): TransitionSpec =
        relabel(spec.copy(bassSwap = true, bassSwapAt = at.coerceIn(TransitionSpec.MIN_BASS_SWAP_AT, TransitionSpec.MAX_BASS_SWAP_AT)))

    /**
     * Moves a cue point by a horizontal drag of [deltaMs] (positive = the waveform moved right):
     * the outgoing track hands over earlier (more of its end is skipped), the incoming one starts
     * earlier. At least a second of each track always plays.
     */
    fun shiftCue(
        spec: TransitionSpec,
        role: TransitionRole,
        deltaMs: Float,
        outgoingDurationMs: Long,
        incomingDurationMs: Long,
    ): TransitionSpec =
        when (role) {
            TransitionRole.OUTGOING ->
                spec.copy(outgoingCutMs = (spec.outgoingCutMs + deltaMs).toLong().coerceIn(0L, maxCue(outgoingDurationMs)).toInt())
            TransitionRole.INCOMING -> {
                // Allow scrolling Track 2's start past the pill's left edge (negative incomingStartMs = delayed entry into the pill).
                val minIncomingMs = -(spec.durationMs - 100).coerceAtLeast(0).toLong()
                spec.copy(incomingStartMs = (spec.incomingStartMs - deltaMs).toLong().coerceIn(minIncomingMs, maxCue(incomingDurationMs)).toInt())
            }
        }

    private fun maxCue(trackMs: Long): Long = (trackMs - MIN_PLAYED_MS).coerceIn(0L, TransitionSpec.MAX_CUE_MS.toLong())

    /** The editable curve of [role]: the explicit per-track curve, legacy custom one, or built-in sampled into points. */
    fun curveOf(
        spec: TransitionSpec,
        role: TransitionRole,
    ): VolumeCurve {
        val explicit = spec.effectiveTrack(role).volumeCurve
        if (explicit != null) return explicit
        val custom = if (role == TransitionRole.OUTGOING) spec.outgoingCurve else spec.incomingCurve
        return if (spec.curve == TransitionCurve.CUSTOM && custom != null) custom else VolumeCurve.sampled(spec.curve, role)
    }

    /** Updates ONLY [role]'s independent [TrackAutomation], leaving the other track untouched. */
    fun updateTrack(
        spec: TransitionSpec,
        role: TransitionRole,
        transform: (TrackAutomation) -> TrackAutomation,
    ): TransitionSpec {
        val outBase = spec.effectiveTrack(TransitionRole.OUTGOING)
        val inBase = spec.effectiveTrack(TransitionRole.INCOMING)
        val nextOut = if (role == TransitionRole.OUTGOING) transform(outBase).sanitized(TransitionRole.OUTGOING) else outBase
        val nextIn = if (role == TransitionRole.INCOMING) transform(inBase).sanitized(TransitionRole.INCOMING) else inBase
        return spec.copy(
            preset = TransitionPreset.CUSTOM,
            outgoingTrack = nextOut,
            incomingTrack = nextIn,
        )
    }

    /** All active automation kinds currently present on [role]'s track (Volume is always present). */
    fun activeKinds(
        spec: TransitionSpec,
        role: TransitionRole,
    ): List<AutomationKind> {
        val track = spec.effectiveTrack(role)
        return buildList {
            add(AutomationKind.VOLUME)
            if (track.hasBassCut) add(AutomationKind.EQ)
            if (track.hasFilter) add(AutomationKind.FILTER)
            if (track.tempoCurve != null) add(AutomationKind.TEMPO)
        }
    }

    /**
     * Points of [role]'s [kind] curve normalized vertically to `0..1` (0 = lane bottom, 1 = lane top)
     * for uniform drawing and direct canvas interaction.
     */
    fun normalizedPoints(
        spec: TransitionSpec,
        role: TransitionRole,
        kind: AutomationKind,
    ): List<CurvePoint>? {
        val track = spec.effectiveTrack(role)
        return when (kind) {
            AutomationKind.VOLUME -> curveOf(spec, role).points
            AutomationKind.EQ ->
                track.bassCutCurve?.points?.map { CurvePoint(it.t, (1f - it.gain).coerceIn(0f, 1f)) }
            AutomationKind.FILTER ->
                if (track.filterType == TrackFilterType.NONE) {
                    null
                } else {
                    track.filterCurve?.points?.map { p ->
                        // High-pass sweeps upward from 0.5 -> 1.0; Low-pass sweeps downward from 0.5 -> 0.0.
                        val y =
                            if (track.filterType == TrackFilterType.HIGH_PASS) {
                                0.5f + p.gain * 0.5f
                            } else {
                                0.5f - p.gain * 0.5f
                            }
                        CurvePoint(p.t, y.coerceIn(0f, 1f))
                    }
                }
            AutomationKind.TEMPO ->
                track.tempoCurve?.points?.map { CurvePoint(it.t, TempoMath.ratioToNormalized(it.gain)) }
        }
    }

    /** Moves breakpoint [index] on [role]'s [kind] curve using normalized lane coordinates ([t], [yNorm] in 0..1). */
    fun moveAutomationPoint(
        spec: TransitionSpec,
        role: TransitionRole,
        kind: AutomationKind,
        index: Int,
        t: Float,
        yNorm: Float,
    ): TransitionSpec {
        if (kind == AutomationKind.VOLUME) return movePoint(spec, role, index, t, yNorm)
        val track = spec.effectiveTrack(role)
        return when (kind) {
            AutomationKind.EQ -> {
                val pts = track.bassCutCurve?.points ?: return spec
                val updated = moveGenericPoint(pts, index, t, (1f - yNorm).coerceIn(0f, 1f))
                updateTrack(spec, role) { it.copy(bassCutCurve = AutomationCurve(updated)) }
            }
            AutomationKind.FILTER -> {
                if (track.filterType == TrackFilterType.NONE) return spec
                val pts = track.filterCurve?.points ?: return spec
                val depth =
                    if (track.filterType == TrackFilterType.HIGH_PASS) {
                        ((yNorm - 0.5f) * 2f).coerceIn(0f, 1f)
                    } else {
                        ((0.5f - yNorm) * 2f).coerceIn(0f, 1f)
                    }
                val updated = moveGenericPoint(pts, index, t, depth)
                updateTrack(spec, role) { it.copy(filterCurve = AutomationCurve(updated)) }
            }
            AutomationKind.TEMPO -> {
                val pts = track.tempoCurve?.points ?: return spec
                val ratio =
                    if (role == TransitionRole.INCOMING && index == pts.lastIndex) {
                        1f
                    } else {
                        val raw = TempoMath.normalizedToRatio(yNorm)
                        // Subtle magnetic snap near 1.0x native speed
                        if (kotlin.math.abs(raw - 1f) < 0.015f) 1f else raw
                    }
                val updated = moveGenericPoint(pts, index, t, ratio)
                updateTrack(spec, role) { it.copy(tempoCurve = TempoMath.sanitizedTempoCurve(AutomationCurve(updated), role)) }
            }
            AutomationKind.VOLUME -> spec
        }
    }

    /** Adds a breakpoint at [t] on [role]'s [kind] curve. */
    fun addAutomationPoint(
        spec: TransitionSpec,
        role: TransitionRole,
        kind: AutomationKind,
        t: Float,
    ): TransitionSpec {
        if (kind == AutomationKind.VOLUME) return addPoint(spec, role, t)
        val track = spec.effectiveTrack(role)
        return when (kind) {
            AutomationKind.EQ -> {
                val curve = track.bassCutCurve ?: return spec
                val updated = addGenericPoint(curve, t) ?: return spec
                updateTrack(spec, role) { it.copy(bassCutCurve = updated) }
            }
            AutomationKind.FILTER -> {
                val curve = track.filterCurve ?: return spec
                val updated = addGenericPoint(curve, t) ?: return spec
                updateTrack(spec, role) { it.copy(filterCurve = updated) }
            }
            AutomationKind.TEMPO -> {
                val curve = track.tempoCurve ?: return spec
                val updated = addGenericPoint(curve, t) ?: return spec
                updateTrack(spec, role) { it.copy(tempoCurve = TempoMath.sanitizedTempoCurve(updated, role)) }
            }
            AutomationKind.VOLUME -> spec
        }
    }

    /** Removes interior breakpoint [index] from [role]'s [kind] curve. */
    fun removeAutomationPoint(
        spec: TransitionSpec,
        role: TransitionRole,
        kind: AutomationKind,
        index: Int,
    ): TransitionSpec {
        if (kind == AutomationKind.VOLUME) return removePoint(spec, role, index)
        val track = spec.effectiveTrack(role)
        return when (kind) {
            AutomationKind.EQ -> {
                val pts = track.bassCutCurve?.points ?: return spec
                if (index <= 0 || index >= pts.lastIndex) return spec
                updateTrack(spec, role) { it.copy(bassCutCurve = AutomationCurve(pts.filterIndexed { i, _ -> i != index })) }
            }
            AutomationKind.FILTER -> {
                val pts = track.filterCurve?.points ?: return spec
                if (index <= 0 || index >= pts.lastIndex) return spec
                updateTrack(spec, role) { it.copy(filterCurve = AutomationCurve(pts.filterIndexed { i, _ -> i != index })) }
            }
            AutomationKind.TEMPO -> {
                val pts = track.tempoCurve?.points ?: return spec
                if (index <= 0 || index >= pts.lastIndex) return spec
                updateTrack(spec, role) {
                    it.copy(tempoCurve = TempoMath.sanitizedTempoCurve(AutomationCurve(pts.filterIndexed { i, _ -> i != index }), role))
                }
            }
            AutomationKind.VOLUME -> spec
        }
    }

    private fun moveGenericPoint(
        points: List<CurvePoint>,
        index: Int,
        t: Float,
        value: Float,
    ): List<CurvePoint> {
        if (index !in points.indices) return points
        val last = points.lastIndex
        val newT =
            when (index) {
                0 -> 0f
                last -> 1f
                else -> t.coerceIn(points[index - 1].t + VolumeCurve.MIN_GAP, points[index + 1].t - VolumeCurve.MIN_GAP)
            }
        return points.toMutableList().also { it[index] = CurvePoint(newT, value) }
    }

    private fun addGenericPoint(
        curve: AutomationCurve,
        t: Float,
    ): AutomationCurve? {
        val pts = curve.points
        if (pts.size >= VolumeCurve.MAX_POINTS || t <= 0f || t >= 1f) return null
        if (pts.any { kotlin.math.abs(it.t - t) < VolumeCurve.MIN_GAP }) return null
        return AutomationCurve((pts + CurvePoint(t, curve.valueAt(t))).sortedBy { it.t })
    }

    /**
     * Moves point [index] of [role]'s curve towards ([t], [gain]); the result is clamped to what is
     * allowed. A built-in curve becomes a custom one (the other track keeps its shape as points).
     */
    fun movePoint(
        spec: TransitionSpec,
        role: TransitionRole,
        index: Int,
        t: Float,
        gain: Float,
    ): TransitionSpec {
        val points = curveOf(spec, role).points
        if (index !in points.indices) return spec
        val last = points.lastIndex
        val newT =
            when (index) {
                0 -> 0f
                last -> 1f
                else -> t.coerceIn(points[index - 1].t + VolumeCurve.MIN_GAP, points[index + 1].t - VolumeCurve.MIN_GAP)
            }
        val newGain = fixedGain(role, index, last) ?: gain.coerceIn(0f, 1f)
        val updated = points.toMutableList().also { it[index] = CurvePoint(newT, newGain) }
        return withCurve(spec, role, VolumeCurve(updated))
    }

    /** Adds a point on [role]'s curve at [t] (on the curve's current level); no-op at the limit or too close to another point. */
    fun addPoint(
        spec: TransitionSpec,
        role: TransitionRole,
        t: Float,
    ): TransitionSpec {
        val curve = curveOf(spec, role)
        val points = curve.points
        val fits = points.size < VolumeCurve.MAX_POINTS && t > 0f && t < 1f
        if (!fits || points.any { kotlin.math.abs(it.t - t) < VolumeCurve.MIN_GAP }) return spec
        val updated = (points + CurvePoint(t, curve.gainAt(t))).sortedBy { it.t }
        return withCurve(spec, role, VolumeCurve(updated))
    }

    /** Removes an interior point; the end points always stay. */
    fun removePoint(
        spec: TransitionSpec,
        role: TransitionRole,
        index: Int,
    ): TransitionSpec {
        val points = curveOf(spec, role).points
        if (index <= 0 || index >= points.lastIndex) return spec
        return withCurve(spec, role, VolumeCurve(points.filterIndexed { i, _ -> i != index }))
    }

    /** Gain a point must keep, or null when it can move: the outgoing track starts full and ends silent, the incoming one ends full. */
    fun fixedGain(
        role: TransitionRole,
        index: Int,
        last: Int,
    ): Float? =
        when {
            role == TransitionRole.OUTGOING && index == 0 -> 1f
            role == TransitionRole.OUTGOING && index == last -> 0f
            role == TransitionRole.INCOMING && index == last -> 1f
            else -> null
        }

    private fun withCurve(
        spec: TransitionSpec,
        role: TransitionRole,
        curve: VolumeCurve,
    ): TransitionSpec {
        val other = if (role == TransitionRole.OUTGOING) TransitionRole.INCOMING else TransitionRole.OUTGOING
        val otherCurve = curveOf(spec, other)
        val out = if (role == TransitionRole.OUTGOING) curve else otherCurve
        val inc = if (role == TransitionRole.INCOMING) curve else otherCurve
        if (!out.isValid(TransitionRole.OUTGOING) || !inc.isValid(TransitionRole.INCOMING)) return spec
        return updateTrack(spec, role) { it.copy(volumeCurve = curve) }.copy(
            preset = TransitionPreset.CUSTOM,
            curve = TransitionCurve.CUSTOM,
            outgoingCurve = out,
            incomingCurve = inc,
        )
    }
}
