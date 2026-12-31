package com.erhu.erhu.feature.library.transition

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.BandLevels
import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.CurvePoint
import com.erhu.erhu.core.model.PassType
import com.erhu.erhu.core.model.TransitionCurve
import com.erhu.erhu.core.model.TransitionFilter
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln

// Drawing of the transition timeline (see TransitionTimelineCanvas).

/** BPM-synced beat grid metadata for one lane, anchored in track time. */
internal data class LaneBeatGrid(
    val bpm: Int,
    /** Track time (ms) of a Beat 1 downbeat. */
    val anchorTrackMs: Double,
    /** Track time (ms) corresponding to transition time 0 ms. */
    val transitionStartTrackMs: Long,
)

/** Without a transition, a hairline where the tracks meet. */
internal fun DrawScope.drawWindow(
    geometry: TimelineGeometry,
    color: Color,
    hasTransition: Boolean,
) {
    // With a transition the window is a glass panel behind the canvas (TransitionWindowGlass).
    if (hasTransition) return
    val left = geometry.xOfT(0f)
    drawLine(color, Offset(left, 0f), Offset(left, size.height), PLAYHEAD_WIDTH)
}

/**
 * Draws a BPM-synced 4/4 beat grid on one track lane:
 * - Beat 1 (downbeat): crisp bright solid line + top/bottom tick cap
 * - Beat 3 (half-bar): medium dashed line
 * - Beats 2 & 4: subtle hairline when zoomed in enough
 */
internal fun DrawScope.drawBeatGrid(
    role: TransitionRole,
    grid: LaneBeatGrid?,
    geometry: TimelineGeometry,
    accentColor: Color,
) {
    if (grid == null || grid.bpm !in 40..240) return
    val top = geometry.laneTop(role)
    val bottom = top + geometry.laneHeight
    val minRelMs = -geometry.contextMs.toFloat()
    val maxRelMs = (geometry.durationMs + geometry.contextMs).toFloat()
    val minTrackMs = grid.transitionStartTrackMs + minRelMs
    val maxTrackMs = grid.transitionStartTrackMs + maxRelMs
    val beatMs = BeatGridHelper.beatPeriodMs(grid.bpm).toFloat()
    val beatPx = if (geometry.msPerPixel > 0f) beatMs / geometry.msPerPixel else 0f
    val showOffBeats = beatPx >= MIN_OFFBEAT_PX
    val markers = BeatGridHelper.beatMarkersInRange(minTrackMs, maxTrackMs, grid.bpm, grid.anchorTrackMs)
    val beat1Color = accentColor.copy(alpha = 0.68f)
    val beat3Color = accentColor.copy(alpha = 0.44f)
    val offBeatColor = accentColor.copy(alpha = 0.14f)

    for (marker in markers) {
        val relMs = marker.trackMs - grid.transitionStartTrackMs
        val x = geometry.xOfMs(relMs)
        if (x < 0f || x > geometry.width) continue
        when (marker.beatInBar) {
            1 -> {
                drawLine(beat1Color, Offset(x, top), Offset(x, bottom), strokeWidth = BEAT1_WIDTH)
                // Small bright bar-start cap so 1st beat is unmistakable at a glance.
                drawLine(accentColor, Offset(x, top), Offset(x, top + BEAT_CAP_PX), strokeWidth = BEAT1_CAP_WIDTH)
            }
            3 -> {
                drawLine(
                    beat3Color,
                    Offset(x, top),
                    Offset(x, bottom),
                    strokeWidth = BEAT3_WIDTH,
                    pathEffect = BEAT3_DASH,
                )
            }
            else -> {
                if (showOffBeats) {
                    drawLine(offBeatColor, Offset(x, top), Offset(x, bottom), strokeWidth = 1f)
                }
            }
        }
    }
}

/** Subtle second-interval ticks along the center divider so transition timing is easy to read. */
internal fun DrawScope.drawTimeRuler(
    geometry: TimelineGeometry,
    tickColor: Color,
) {
    val stepMs =
        when {
            geometry.spanMs <= 4_500f -> 500f
            geometry.spanMs <= 12_000f -> 1_000f
            geometry.spanMs <= 26_000f -> 2_000f
            else -> 4_000f
        }
    val startTick = ceil((-geometry.contextMs) / stepMs).toInt()
    val endTick = floor((geometry.durationMs + geometry.contextMs) / stepMs).toInt()
    val centerY = geometry.height / 2f
    for (k in startTick..endTick) {
        val ms = k * stepMs
        val x = geometry.xOfMs(ms)
        if (x < 0f || x > geometry.width) continue
        val isBoundary = ms == 0f || ms == geometry.durationMs.toFloat()
        val halfTick = if (isBoundary) 10f else 5f
        drawLine(
            color = if (isBoundary) tickColor.copy(alpha = 0.6f) else tickColor.copy(alpha = 0.25f),
            start = Offset(x, centerY - halfTick),
            end = Offset(x, centerY + halfTick),
            strokeWidth = if (isBoundary) 2.5f else 1.5f,
        )
    }
}

/** Subtle vertical alignment grid inside the transition pill when BPM is not yet known. */
internal fun DrawScope.drawFallbackPillGrid(
    geometry: TimelineGeometry,
    gridColor: Color,
) {
    val divisions = 8
    for (i in 1 until divisions) {
        val t = i / divisions.toFloat()
        val x = geometry.xOfT(t)
        val isCenter = i == divisions / 2
        drawLine(
            color = gridColor.copy(alpha = if (isCenter) 0.34f else 0.16f),
            start = Offset(x, 0f),
            end = Offset(x, geometry.height),
            strokeWidth = if (isCenter) 2f else 1.2f,
        )
    }
}

/** DAW-style vertical playhead cursor (Ableton/FL Studio style) with a draggable top handle cap. */
internal fun DrawScope.drawPlayheadCursor(
    x: Float,
    height: Float,
    color: Color,
    isPlaying: Boolean,
) {
    if (x !in 0f..size.width) return
    // Full-height crisp cursor line
    drawLine(
        color = color.copy(alpha = if (isPlaying) 1f else 0.85f),
        start = Offset(x, 0f),
        end = Offset(x, height),
        strokeWidth = if (isPlaying) PLAYHEAD_ACTIVE_WIDTH else PLAYHEAD_IDLE_WIDTH,
    )
    // Draggable top cap (small inverted trapezoid / pentagon handle)
    val capHalf = 10f
    val capH = 14f
    val cap =
        Path().apply {
            moveTo(x - capHalf, 0f)
            lineTo(x + capHalf, 0f)
            lineTo(x + capHalf, capH * 0.55f)
            lineTo(x, capH)
            lineTo(x - capHalf, capH * 0.55f)
            close()
        }
    drawPath(cap, color = color)
}

/** The level the track plays at, at transition time [ms] (outside the window: before = start level, after = end level). */
private fun levelAt(
    role: TransitionRole,
    spec: TransitionSpec?,
    ms: Float,
    durationMs: Int,
): Float {
    val t = ms / durationMs.coerceAtLeast(1)
    val outgoing = role == TransitionRole.OUTGOING
    return when {
        // Without a transition the tracks simply meet at the boundary.
        spec == null -> if ((t < 0f) == outgoing) 1f else 0f
        t < 0f -> if (outgoing) 1f else 0f
        t > 1f -> if (outgoing) 0f else 1f
        else -> spec.gain(role, t)
    }
}

@Suppress("LongParameterList")
internal fun DrawScope.drawWave(
    role: TransitionRole,
    wave: LaneWave?,
    spec: TransitionSpec?,
    durationMs: Int,
    geometry: TimelineGeometry,
) {
    val load = wave?.load
    if (load !is BandWaveformLoad.Ready) {
        drawPlaceholderLine(role, geometry, isLoading = load is BandWaveformLoad.Loading)
        return
    }
    val levels = load.levels
    val mid = geometry.laneMid(role)
    val half = geometry.laneHeight / 2
    val barWidth = (geometry.width / levels.size.coerceAtLeast(1) * BAR_OVERLAP).coerceAtLeast(1.5f)
    for (i in 0 until levels.size) {
        val ms = wave.startMs + i * wave.binMs
        val x = geometry.xOfMs(ms)
        if (x < 0f || x > geometry.width) continue
        val gain = levelAt(role, spec, ms, durationMs)
        drawBands(levels, i, x, mid, half, barWidth, gain)
    }
}

@Suppress("LongParameterList")
private fun DrawScope.drawBands(
    levels: BandLevels,
    i: Int,
    x: Float,
    mid: Float,
    half: Float,
    width: Float,
    gain: Float,
) {
    // Absolute RMS is small for typical music (about 0.05–0.3); scaled for visibility, never invented.
    drawSingleBand(levels.low[i], AutomationColors.low, x, mid, half, width, gain)
    drawSingleBand(levels.mid[i], AutomationColors.mid, x, mid, half, width, gain)
    drawSingleBand(levels.high[i], AutomationColors.high, x, mid, half, width, gain)
}

@Suppress("LongParameterList")
private fun DrawScope.drawSingleBand(
    level: Float,
    color: Color,
    x: Float,
    mid: Float,
    half: Float,
    width: Float,
    gain: Float,
) {
    val h = (level * WAVE_SCALE).coerceAtMost(1f) * half
    drawLine(color.copy(alpha = DIM_ALPHA), Offset(x, mid - h), Offset(x, mid + h), width)
    if (gain > 0f) drawLine(color, Offset(x, mid - h * gain), Offset(x, mid + h * gain), width)
}

private fun DrawScope.drawPlaceholderLine(
    role: TransitionRole,
    geometry: TimelineGeometry,
    isLoading: Boolean,
) {
    val y = geometry.laneMid(role)
    drawLine(
        color = AutomationColors.high.copy(alpha = if (isLoading) 0.42f else DIM_ALPHA),
        start = Offset(0f, y),
        end = Offset(geometry.width, y),
        strokeWidth = if (isLoading) 3f else 1.5f,
        pathEffect = if (isLoading) LOADING_DASH else null,
    )
}

/**
 * Draws any automation curve (Volume, EQ, Filter, Tempo) on [role]'s lane.
 * Unselected curves render in muted grey with a thin stroke and no handles; the active selected
 * curve renders in its vivid signature color with draggable circular handles.
 */
@Suppress("LongParameterList")
internal fun DrawScope.drawAutomationCurve(
    role: TransitionRole,
    kind: AutomationKind,
    points: List<CurvePoint>,
    geometry: TimelineGeometry,
    highlighted: Boolean,
    pointRadius: Float,
) {
    if (points.size < 2) return
    val color = if (highlighted) AutomationColors.forKind(kind) else AutomationColors.inactiveCurve.copy(alpha = INACTIVE_CURVE_ALPHA)
    val stroke = if (highlighted) CURVE_STROKE else INACTIVE_CURVE_STROKE
    val path = Path()
    points.forEachIndexed { idx, p ->
        val x = geometry.xOfT(p.t)
        val y = geometry.yOfGain(role, p.gain)
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    // For Tempo curves, draw a subtle 1.0x reference line across the center when highlighted.
    if (highlighted && kind == AutomationKind.TEMPO) {
        val midY = geometry.yOfGain(role, 0.5f)
        drawLine(
            color = color.copy(alpha = 0.28f),
            start = Offset(geometry.xOfT(0f), midY),
            end = Offset(geometry.xOfT(1f), midY),
            strokeWidth = 1.5f,
            pathEffect = BEAT3_DASH,
        )
    }
    drawPath(path, color, style = stroke)
    if (highlighted && pointRadius > 0f) {
        points.forEach { p ->
            val center = Offset(geometry.xOfT(p.t), geometry.yOfGain(role, p.gain))
            drawCircle(Color.White, pointRadius + 2.5f, center)
            drawCircle(color, pointRadius, center)
        }
    }
}

internal fun DrawScope.drawVolume(
    role: TransitionRole,
    spec: TransitionSpec,
    geometry: TimelineGeometry,
    pointRadius: Float,
) {
    val path = Path()
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat()
        val point = Offset(geometry.xOfT(t), geometry.yOfGain(role, spec.gain(role, t)))
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    drawPath(path, AutomationColors.volume, style = CURVE_STROKE)
    if (pointRadius <= 0f) return
    TransitionEditing.curveOf(spec, role).points.forEach { p ->
        val center = Offset(geometry.xOfT(p.t), geometry.yOfGain(role, p.gain))
        drawCircle(Color.White, pointRadius + 2f, center)
        drawCircle(AutomationColors.volume, pointRadius, center)
    }
}

/** Bass: full bass on the lane's centre line, cut at the lane's bottom edge. */
internal fun DrawScope.drawBass(
    role: TransitionRole,
    spec: TransitionSpec,
    geometry: TimelineGeometry,
    showHandle: Boolean = false,
    handleRadius: Float = 0f,
) {
    val path = Path()
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat()
        val depth = spec.bassDb(role, t) / TransitionSpec.BASS_CUT_DB
        val point = Offset(geometry.xOfT(t), geometry.laneMid(role) + depth * geometry.laneHeight / 2)
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    drawPath(path, AutomationColors.eq, style = CURVE_STROKE)
    if (showHandle && role == TransitionRole.OUTGOING && handleRadius > 0f) {
        val x = geometry.xOfT(spec.bassSwapAt)
        // Vertical swap guide across both lanes + draggable handle in the center
        drawLine(AutomationColors.eq.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, geometry.height), strokeWidth = 3f)
        val cy = geometry.height / 2f
        drawCircle(Color.White, handleRadius + 3f, Offset(x, cy))
        drawCircle(AutomationColors.eq, handleRadius, Offset(x, cy))
    }
}

/** Filter: open on the centre line; a high-pass rises towards the top as it thins, a low-pass falls as it darkens. */
internal fun DrawScope.drawFilter(
    role: TransitionRole,
    filter: TransitionFilter,
    geometry: TimelineGeometry,
) {
    val path = Path()
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat()
        val setting = filter.settingAt(role, t) ?: return
        val depth =
            when (setting.type) {
                PassType.HIGH_PASS -> -logPosition(setting.hz, TransitionFilter.HIGH_PASS_OPEN_HZ, TransitionFilter.HIGH_PASS_THIN_HZ)
                PassType.LOW_PASS -> logPosition(setting.hz, TransitionFilter.LOW_PASS_OPEN_HZ, TransitionFilter.LOW_PASS_DARK_HZ)
            }
        val point = Offset(geometry.xOfT(t), geometry.laneMid(role) + depth * geometry.laneHeight / 2)
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    drawPath(path, AutomationColors.filter, style = CURVE_STROKE)
}

/** 0 at [open], 1 at [closed], even in pitch. */
private fun logPosition(
    hz: Float,
    open: Float,
    closed: Float,
): Float = (ln(hz / open) / ln(closed / open)).coerceIn(0f, 1f)

private val CURVE_STROKE = Stroke(width = LINE_WIDTH)
private val INACTIVE_CURVE_STROKE = Stroke(width = 2.6f)
private const val INACTIVE_CURVE_ALPHA = 0.48f
private val BEAT3_DASH = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
private val LOADING_DASH = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
private const val DIM_ALPHA = 0.28f
private const val BAR_OVERLAP = 1.9f
private const val WAVE_SCALE = 5.2f
private const val LINE_WIDTH = 5.5f
private const val CURVE_STEPS = 96
private const val BEAT1_WIDTH = 2.6f
private const val BEAT1_CAP_WIDTH = 5f
private const val BEAT_CAP_PX = 14f
private const val BEAT3_WIDTH = 1.8f
private const val MIN_OFFBEAT_PX = 28f
private const val PLAYHEAD_ACTIVE_WIDTH = 6f
private const val PLAYHEAD_IDLE_WIDTH = 4.5f
