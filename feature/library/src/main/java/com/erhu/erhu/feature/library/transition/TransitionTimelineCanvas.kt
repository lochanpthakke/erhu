package com.erhu.erhu.feature.library.transition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.CurvePoint
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Which specific track + automation curve is currently highlighted and editable. */
internal data class SelectedCurve(
    val role: TransitionRole,
    val kind: AutomationKind,
)

/** Automation colours, also used by the section rows and the option sheet. */
@Suppress("MagicNumber") // colour literals
internal object AutomationColors {
    val volume = Color(0xFF4FB6EA)
    val eq = Color(0xFFF2C744)
    val filter = Color(0xFFE98BE6)
    val tempo = Color(0xFF3DDC97)
    val inactiveCurve = Color(0xFF9A9AA0)
    val unavailable = Color(0xFF9E9E9E)

    fun forKind(kind: AutomationKind): Color =
        when (kind) {
            AutomationKind.VOLUME -> volume
            AutomationKind.EQ -> eq
            AutomationKind.FILTER -> filter
            AutomationKind.TEMPO -> tempo
        }

    // Waveform bands: lows, mids, highs (as on DJ software); fixed so they read the same in every theme.
    val low = Color(0xFF2F4BD0)
    val mid = Color(0xFFD38A3E)
    val high = Color(0xFFE9E0CF)
}

/**
 * Maps between the canvas and transition time: x covers [-contextMs, durationMs + contextMs];
 * the outgoing lane is on top, the incoming lane below, with [laneGap] between them.
 */
internal class TimelineGeometry(
    val width: Float,
    val height: Float,
    val durationMs: Int,
    val contextMs: Int,
    laneGap: Float,
) {
    val laneHeight = (height - laneGap) / 2f
    private val laneTops = floatArrayOf(0f, laneHeight + laneGap)
    val spanMs = (durationMs + 2f * contextMs).coerceAtLeast(1f)

    fun laneTop(role: TransitionRole) = laneTops[role.ordinal]

    fun laneMid(role: TransitionRole) = laneTop(role) + laneHeight / 2

    fun xOfMs(ms: Float) = (ms + contextMs) / spanMs * width

    fun msOfX(x: Float) = (x / width.coerceAtLeast(1f)) * spanMs - contextMs

    fun xOfT(t: Float) = xOfMs(t * durationMs)

    fun tOfX(x: Float) = ((x / width.coerceAtLeast(1f) * spanMs) - contextMs) / durationMs.coerceAtLeast(1)

    /** Track time per pixel of horizontal movement. */
    val msPerPixel: Float get() = if (width > 0f) spanMs / width else 0f

    fun yOfGain(
        role: TransitionRole,
        gain: Float,
    ) = laneTop(role) + (1f - gain) * laneHeight

    fun gainOfY(
        role: TransitionRole,
        y: Float,
    ) = 1f - (y - laneTop(role)) / laneHeight

    fun roleAt(y: Float) = if (y < height / 2) TransitionRole.OUTGOING else TransitionRole.INCOMING
}

/** A track's band waveform window, placed on the transition time axis. */
internal data class LaneWave(
    val load: BandWaveformLoad,
    /** Transition time (ms) of the first bin. */
    val startMs: Float,
    val binMs: Float,
)

/** What a gesture on the timeline can do. */
internal class TimelineHandlers(
    val onDragStart: () -> Unit,
    val onSelectCurve: (SelectedCurve) -> Unit,
    val onMovePoint: (TransitionRole, AutomationKind, Int, Float, Float) -> Unit,
    val onAddPoint: (TransitionRole, AutomationKind, Float) -> Unit,
    val onRemovePoint: (TransitionRole, AutomationKind, Int) -> Unit,
    /** A lane slid sideways by this many ms of track time (positive = to the right). */
    val onLaneDrag: (TransitionRole, Float) -> Unit,
    /** Moves the persistent DAW playhead anchor (default start position for Play). */
    val onMovePlayheadAnchor: (Long) -> Unit = {},
    val onDragEnd: () -> Unit,
)

/**
 * Context shown on each side of the transition window, scaled by [zoom].
 * At 1x zoom, each side shows `durationMs / 2` so the full visible screen spans `2 * durationMs`
 * (e.g., for a 4s transition: -2s left edge -> 0s start -> 4s end -> +6s right edge = 8s total).
 */
internal fun contextFor(
    durationMs: Int,
    zoom: Float = 1f,
): Int {
    val base = maxOf(durationMs / CONTEXT_DIVISOR, MIN_CONTEXT_MS)
    return (base / zoom.coerceIn(0.4f, 4f)).roundToInt().coerceAtLeast(MIN_ZOOM_CONTEXT_MS)
}

/**
 * The transition timeline with independent per-track automation curves:
 * - All unselected curves render in muted grey (uncluttered, no handles).
 * - Only [selectedCurve] highlights in its signature color with draggable breakpoints.
 * - Tapping any grey curve immediately selects & highlights it (and syncs the controls below).
 * - Dragging a highlighted handle edits that curve; horizontal dragging anywhere else slides the track cue.
 * - Dragging the top playhead handle cap moves the persistent DAW playhead anchor.
 */
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun TransitionTimelineCanvas(
    spec: TransitionSpec?,
    durationMs: Int,
    outgoingWave: LaneWave?,
    incomingWave: LaneWave?,
    playheadMsFlow: StateFlow<Long?>,
    playheadAnchorMs: Long,
    selectedCurve: SelectedCurve?,
    zoom: Float,
    showBeatGrid: Boolean,
    outgoingGrid: LaneBeatGrid?,
    incomingGrid: LaneBeatGrid?,
    lanesDraggable: Boolean,
    handlers: TimelineHandlers,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val laneGap = with(density) { LANE_GAP.toPx() }
    val pointRadius = with(density) { POINT_RADIUS.toPx() }
    val hitRadius = with(density) { HIT_RADIUS.toPx() }
    val curveHitPx = with(density) { CURVE_HIT_RADIUS.toPx() }
    val playheadHandleZonePx = with(density) { PLAYHEAD_HANDLE_ZONE.toPx() }
    val playheadHitHalfWidthPx = with(density) { PLAYHEAD_HIT_HALF_WIDTH.toPx() }
    val contextMs = contextFor(durationMs, zoom)
    val currentSpec by rememberUpdatedState(spec)
    val currentSelected by rememberUpdatedState(selectedCurve)
    val currentDraggable by rememberUpdatedState(lanesDraggable)
    val currentAnchorMs by rememberUpdatedState(playheadAnchorMs)
    val currentHandlers by rememberUpdatedState(handlers)
    val description =
        if (spec == null) {
            stringResource(R.string.transition_timeline_cd_none)
        } else {
            stringResource(R.string.transition_timeline_cd_active, localizedDurationLabel(durationMs))
        }
    Box(modifier = modifier) {
        // Static layer: waveforms, beat grids, and automation curves (0 Hz redraw during preview playback).
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = description }
                    .pointerInput(durationMs, contextMs) {
                        awaitEachGesture {
                            val geometry = TimelineGeometry(size.width.toFloat(), size.height.toFloat(), durationMs, contextMs, laneGap)
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val shown = currentSpec ?: return@awaitEachGesture
                            val options =
                                GestureOptions(
                                    selected = currentSelected,
                                    dragLanes = currentDraggable,
                                    hitRadius = hitRadius,
                                    curveHitPx = curveHitPx,
                                    playheadHandleZonePx = playheadHandleZonePx,
                                    playheadHitHalfWidthPx = playheadHitHalfWidthPx,
                                    playheadAnchorMs = currentAnchorMs,
                                )
                            timelineGesture(
                                down = down,
                                geometry = geometry,
                                spec = shown,
                                options = options,
                                handlers = currentHandlers,
                                onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                            )
                        }
                    },
        ) {
            val geometry = TimelineGeometry(size.width, size.height, durationMs, contextMs, laneGap)
            drawWindow(geometry, colors.surfaceContainerHighest, spec != null)
            if (showBeatGrid) {
                if (outgoingGrid != null) {
                    drawBeatGrid(TransitionRole.OUTGOING, outgoingGrid, geometry, colors.onSurface)
                }
                if (incomingGrid != null) {
                    drawBeatGrid(TransitionRole.INCOMING, incomingGrid, geometry, colors.onSurface)
                }
                if (outgoingGrid == null && incomingGrid == null && spec != null) {
                    drawFallbackPillGrid(geometry, colors.onSurface)
                }
            }
            drawWave(TransitionRole.OUTGOING, outgoingWave, spec, durationMs, geometry)
            drawWave(TransitionRole.INCOMING, incomingWave, spec, durationMs, geometry)
            drawTimeRuler(geometry, colors.onSurfaceVariant)
            if (spec != null) {
                // Pass 1: all unselected active curves across both tracks in muted grey.
                TransitionRole.entries.forEach { role ->
                    TransitionEditing.activeKinds(spec, role).forEach { kind ->
                        val curveId = SelectedCurve(role, kind)
                        if (curveId != selectedCurve) {
                            val pts = TransitionEditing.normalizedPoints(spec, role, kind)
                            if (pts != null) {
                                drawAutomationCurve(role, kind, pts, geometry, highlighted = false, pointRadius = 0f)
                            }
                        }
                    }
                }
                // Pass 2: the single selected curve on top in its signature color with draggable handles.
                selectedCurve?.let { active ->
                    val pts = TransitionEditing.normalizedPoints(spec, active.role, active.kind)
                    if (pts != null) {
                        drawAutomationCurve(active.role, active.kind, pts, geometry, highlighted = true, pointRadius = pointRadius)
                    }
                }
            }
        }
        // Lightweight 60 fps overlay: only redraws the single vertical playhead line + cap.
        PlayheadOverlayCanvas(
            playheadMsFlow = playheadMsFlow,
            playheadAnchorMs = playheadAnchorMs,
            durationMs = durationMs,
            contextMs = contextMs,
            laneGap = laneGap,
            color = colors.primary,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PlayheadOverlayCanvas(
    playheadMsFlow: StateFlow<Long?>,
    playheadAnchorMs: Long,
    durationMs: Int,
    contextMs: Int,
    laneGap: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val playheadMs by playheadMsFlow.collectAsState()
    val capPath = remember { Path() }
    Canvas(modifier = modifier) {
        val geometry = TimelineGeometry(size.width, size.height, durationMs, contextMs, laneGap)
        val rawCursorMs = playheadMs ?: playheadAnchorMs
        val clampedCursorMs = rawCursorMs.coerceIn(-contextMs.toLong(), (durationMs + contextMs).toLong())
        drawPlayheadCursor(
            x = geometry.xOfMs(clampedCursorMs.toFloat()),
            height = size.height,
            color = color,
            isPlaying = playheadMs != null,
            capPath = capPath,
        )
    }
}

private class GestureOptions(
    val selected: SelectedCurve?,
    val dragLanes: Boolean,
    val hitRadius: Float,
    val curveHitPx: Float,
    val playheadHandleZonePx: Float,
    val playheadHitHalfWidthPx: Float,
    val playheadAnchorMs: Long,
)

@Suppress("LongParameterList", "ReturnCount", "CyclomaticComplexMethod")
private suspend fun AwaitPointerEventScope.timelineGesture(
    down: PointerInputChange,
    geometry: TimelineGeometry,
    spec: TransitionSpec,
    options: GestureOptions,
    handlers: TimelineHandlers,
    onHaptic: () -> Unit,
) {
    // 1. Grabbing the top playhead handle cap drags the movable DAW playhead anchor.
    val anchorX = geometry.xOfMs(options.playheadAnchorMs.toFloat())
    val hitPlayheadHandle =
        down.position.y <= options.playheadHandleZonePx &&
            abs(down.position.x - anchorX) <= options.playheadHitHalfWidthPx
    if (hitPlayheadHandle) {
        down.consume()
        var wasZero = abs(options.playheadAnchorMs) < 40L
        horizontalDrag(down.id) { change ->
            change.consume()
            val rawMs = geometry.msOfX(change.position.x).toLong().coerceIn(-geometry.contextMs.toLong(), geometry.durationMs.toLong() + geometry.contextMs)
            val snapped = if (abs(rawMs) < 60L) 0L else rawMs
            val isZero = snapped == 0L
            if (isZero && !wasZero) onHaptic()
            wasZero = isZero
            handlers.onMovePlayheadAnchor(snapped)
        }
        return
    }

    // 2. Grabbing a handle on the currently highlighted curve drags/removes that point.
    val active = options.selected
    if (active != null) {
        val hitIndex = hitSelectedHandle(spec, active, geometry, down.position, options.hitRadius)
        if (hitIndex != null) return dragCurvePoint(down, active, hitIndex, geometry, handlers, onHaptic)
    }

    // 3. Horizontal drag on a lane slides that track's cue point; otherwise inspect tap.
    val role = geometry.roleAt(down.position.y)
    val msPerPx = geometry.msPerPixel
    if (options.dragLanes) {
        var first = 0f
        val slop =
            awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                first = over
            }
        if (slop != null) {
            handlers.onDragStart()
            handlers.onLaneDrag(role, first * msPerPx)
            horizontalDrag(slop.id) { change ->
                handlers.onLaneDrag(role, change.positionChange().x * msPerPx)
                change.consume()
            }
            handlers.onDragEnd()
            return
        }
    } else {
        waitForUpOrCancellation()
    }

    val up = currentEvent.changes.firstOrNull { it.id == down.id }
    val released = up != null && !up.pressed && !up.isConsumed
    val tapped = released && (up!!.position - down.position).getDistance() < viewConfiguration.touchSlop
    if (!tapped) return

    // 4a. Tapping near any grey (unselected) curve immediately selects & highlights it!
    val tappedGreyCurve = hitClosestCurve(spec, geometry, down.position, options.curveHitPx, exclude = active)
    if (tappedGreyCurve != null) {
        onHaptic()
        handlers.onSelectCurve(tappedGreyCurve)
        return
    }

    // 4b. Tapping on the already-selected curve's lane inside the window adds a breakpoint.
    val t = geometry.tOfX(down.position.x)
    if (active != null && active.role == role && t > 0f && t < 1f) {
        val distToSelected = distanceToCurve(spec, active, geometry, down.position)
        if (distToSelected <= options.curveHitPx * 1.4f) {
            onHaptic()
            handlers.onAddPoint(active.role, active.kind, t)
            return
        }
    }

    // 4c. Tapping elsewhere parks the movable DAW playhead anchor right there.
    if (options.dragLanes) {
        val ms = geometry.msOfX(down.position.x).toLong().coerceIn(-geometry.contextMs.toLong(), geometry.durationMs.toLong() + geometry.contextMs)
        onHaptic()
        handlers.onMovePlayheadAnchor(if (abs(ms) < 60L) 0L else ms)
    }
}

private suspend fun AwaitPointerEventScope.dragCurvePoint(
    down: PointerInputChange,
    curve: SelectedCurve,
    index: Int,
    geometry: TimelineGeometry,
    handlers: TimelineHandlers,
    onHaptic: () -> Unit,
) {
    down.consume()
    val slop =
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
        }
    if (slop == null) {
        // Quick tap (or long-press) on an interior breakpoint removes it; endpoints are ignored by removeAutomationPoint.
        onHaptic()
        handlers.onRemovePoint(curve.role, curve.kind, index)
        return
    }
    handlers.onDragStart()
    handlers.onMovePoint(curve.role, curve.kind, index, geometry.tOfX(slop.position.x), geometry.gainOfY(curve.role, slop.position.y))
    drag(slop.id) { change ->
        change.consume()
        handlers.onMovePoint(curve.role, curve.kind, index, geometry.tOfX(change.position.x), geometry.gainOfY(curve.role, change.position.y))
    }
    handlers.onDragEnd()
}

private fun hitSelectedHandle(
    spec: TransitionSpec,
    curve: SelectedCurve,
    geometry: TimelineGeometry,
    position: Offset,
    radius: Float,
): Int? {
    val pts = TransitionEditing.normalizedPoints(spec, curve.role, curve.kind) ?: return null
    return pts
        .mapIndexed { index, p ->
            index to hypot(geometry.xOfT(p.t) - position.x, geometry.yOfGain(curve.role, p.gain) - position.y)
        }.filter { it.second <= radius }
        .minByOrNull { it.second }
        ?.first
}

/** Finds the closest active curve polyline within [maxDistPx] of [position] (optionally excluding [exclude]). */
internal fun hitClosestCurve(
    spec: TransitionSpec,
    geometry: TimelineGeometry,
    position: Offset,
    maxDistPx: Float,
    exclude: SelectedCurve? = null,
): SelectedCurve? {
    var best: SelectedCurve? = null
    var bestDist = maxDistPx
    TransitionRole.entries.forEach { role ->
        TransitionEditing.activeKinds(spec, role).forEach { kind ->
            val candidate = SelectedCurve(role, kind)
            if (candidate == exclude) return@forEach
            val d = distanceToCurve(spec, candidate, geometry, position)
            if (d <= bestDist) {
                bestDist = d
                best = candidate
            }
        }
    }
    return best
}

private fun distanceToCurve(
    spec: TransitionSpec,
    curve: SelectedCurve,
    geometry: TimelineGeometry,
    p: Offset,
): Float {
    val pts = TransitionEditing.normalizedPoints(spec, curve.role, curve.kind) ?: return Float.MAX_VALUE
    if (pts.size < 2) return Float.MAX_VALUE
    var minDist = Float.MAX_VALUE
    for (i in 0 until pts.lastIndex) {
        val a = Offset(geometry.xOfT(pts[i].t), geometry.yOfGain(curve.role, pts[i].gain))
        val b = Offset(geometry.xOfT(pts[i + 1].t), geometry.yOfGain(curve.role, pts[i + 1].gain))
        val d = pointToSegmentDistance(p, a, b)
        if (d < minDist) minDist = d
    }
    return minDist
}

private fun pointToSegmentDistance(
    p: Offset,
    a: Offset,
    b: Offset,
): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-4f) return hypot(p.x - a.x, p.y - a.y)
    val proj = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val cx = a.x + proj * dx
    val cy = a.y + proj * dy
    return hypot(p.x - cx, p.y - cy)
}

/** Rounded percentage for labels. */
internal fun percent(fraction: Float): Int = (fraction * PERCENT).roundToInt()

private val LANE_GAP = 64.dp
private val POINT_RADIUS = 7.dp
private val HIT_RADIUS = 16.dp
private val CURVE_HIT_RADIUS = 20.dp
private val PLAYHEAD_HANDLE_ZONE = 24.dp
private val PLAYHEAD_HIT_HALF_WIDTH = 20.dp
private const val CONTEXT_DIVISOR = 2
private const val MIN_CONTEXT_MS = 500
private const val MIN_ZOOM_CONTEXT_MS = 250
internal const val PLAYHEAD_WIDTH = 3f
private const val PERCENT = 100
