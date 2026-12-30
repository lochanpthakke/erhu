package com.erhu.erhu.feature.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import com.erhu.erhu.core.designsystem.foundation.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val LYRICS_VISIBILITY_THRESHOLD = 0.0001f
private const val LYRICS_SETTLE_THRESHOLD = 0.45f
private const val LYRICS_FLING_FRACTION_PER_SECOND = 0.90f

/**
 * Continuous, interruptible transition state for landscape lyrics expansion:
 * [fraction] 0 = normal landscape Now Playing, 1 = expanded lyrics view.
 *
 * Follows the same single-timeline pattern as [PlayerTransitionState]: finger drags drive
 * [fraction] synchronously 1:1 with vertical travel, and releasing or tapping settles with
 * a velocity-preserving spring.
 */
@Stable
internal class LandscapeLyricsTransitionState(
    initialFraction: Float = 0f,
) {
    val progress = Animatable(initialFraction.coerceIn(0f, 1f), visibilityThreshold = LYRICS_VISIBILITY_THRESHOLD)

    private var dragProgress by mutableStateOf<Float?>(null)

    /** Vertical distance (px) the lyrics card's top edge travels between collapsed and expanded. */
    var travelPx by mutableFloatStateOf(1f)

    /** Drawing and layout follow the finger synchronously; the spring takes over here on release. */
    val fraction: Float get() = (dragProgress ?: progress.value).coerceIn(0f, 1f)

    private val openState = derivedStateOf { fraction > 0f || progress.targetValue > 0f }

    /** True while expanded or animating/dragging open (used for Back handling). */
    val isOpen: Boolean get() = openState.value

    private val expandedState = derivedStateOf { fraction > 0.5f || progress.targetValue > 0.5f }

    /** True when the target/majority state is expanded. */
    val isExpanded: Boolean get() = expandedState.value

    suspend fun expand(velocity: Float = progress.velocity) = moveTo(1f, Motion.hero(LYRICS_VISIBILITY_THRESHOLD), velocity)

    suspend fun collapse(velocity: Float = progress.velocity) = moveTo(0f, Motion.hero(LYRICS_VISIBILITY_THRESHOLD), velocity)

    suspend fun toggle() {
        if (isExpanded) collapse() else expand()
    }

    suspend fun snapCollapsed() {
        dragProgress = null
        if (progress.value != 0f) progress.snapTo(0f)
    }

    internal fun dragBy(deltaFraction: Float) {
        dragProgress = (fraction + deltaFraction).coerceIn(0f, 1f)
    }

    internal suspend fun release(velocity: Float) {
        val expand =
            when {
                velocity > LYRICS_FLING_FRACTION_PER_SECOND -> true
                velocity < -LYRICS_FLING_FRACTION_PER_SECOND -> false
                else -> fraction > LYRICS_SETTLE_THRESHOLD
            }
        val target = if (expand) 1f else 0f
        val distance = abs(target - fraction)
        moveTo(target, Motion.playerRelease(distance, velocity, LYRICS_VISIBILITY_THRESHOLD), velocity)
    }

    private suspend fun moveTo(
        target: Float,
        spec: AnimationSpec<Float>,
        velocity: Float,
    ) {
        val dragged = dragProgress
        if (dragged != null) {
            progress.snapTo(dragged)
            dragProgress = null
        }
        progress.animateTo(target, spec, initialVelocity = velocity)
    }
}

@Composable
internal fun rememberLandscapeLyricsTransitionState(
    initialExpanded: Boolean = false,
): LandscapeLyricsTransitionState = remember { LandscapeLyricsTransitionState(if (initialExpanded) 1f else 0f) }

/** Smooth C1 Hermite interpolation over [0, 1]. */
internal fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Direct vertical drag on the landscape lyrics card or its header.
 *
 * When [headerOnly] is false (applied to the whole card), this intercepts vertical drags on
 * [PointerEventPass.Initial] whenever the card is not yet fully expanded (`fraction < 1f`),
 * allowing seamless 1:1 scrubbing up or down without fighting the preview list's scroll.
 * Taps (movement below touch slop) pass through untouched to buttons and lyrics lines.
 *
 * When [headerOnly] is true (applied to the header bar), downward drags also claim the gesture
 * when fully expanded (`fraction == 1f`) so the user can grab the header to pull lyrics down.
 */
@Composable
internal fun Modifier.landscapeLyricsDrag(
    state: LandscapeLyricsTransitionState,
    headerOnly: Boolean = false,
): Modifier {
    val scope = rememberCoroutineScope()
    return pointerInput(state, headerOnly) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var totalDrag = Offset.Zero
            var dragging = false
            var dragSign = -1f
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)

            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (dragging) {
                            val delta = change.positionChange()
                            if (delta.y != 0f) {
                                state.dragBy(dragSign * delta.y / state.travelPx.coerceAtLeast(1f))
                            }
                            change.historical.forEach { tracker.addPosition(it.uptimeMillis, it.position) }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            change.consume()
                        }
                        break
                    }

                    val delta = change.positionChange()
                    if (!dragging) {
                        totalDrag += delta
                        if (totalDrag.getDistance() >= touchSlop) {
                            val vertical = abs(totalDrag.y) > abs(totalDrag.x)
                            val f = state.fraction
                            val canClaim =
                                if (headerOnly) {
                                    vertical && totalDrag.y != 0f
                                } else {
                                    vertical && (f in 0.001f..0.999f || (f <= 0.001f && totalDrag.y < 0f))
                                }
                            if (!canClaim) return@awaitEachGesture
                            // On the expanded header, both dragging/flicking down AND flicking up collapse.
                            dragSign = if (headerOnly && f >= 0.999f && totalDrag.y < 0f) 1f else -1f
                            dragging = true
                            change.historical.forEach { tracker.addPosition(it.uptimeMillis, it.position) }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            state.dragBy(dragSign * totalDrag.y / state.travelPx.coerceAtLeast(1f))
                            change.consume()
                        }
                    } else {
                        change.historical.forEach { tracker.addPosition(it.uptimeMillis, it.position) }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (delta.y != 0f) {
                            state.dragBy(dragSign * delta.y / state.travelPx.coerceAtLeast(1f))
                        }
                        change.consume()
                    }
                }
            } finally {
                if (dragging) {
                    val travel = state.travelPx.coerceAtLeast(1f)
                    val velocity = dragSign * tracker.calculateVelocity().y / travel
                    scope.launch { state.release(velocity) }
                }
            }
        }
    }
}

/**
 * Nested scroll bridge for the expanded lyrics body: when the lyrics list is scrolled to the
 * top and the user pulls further down, the card smoothly follows the finger toward collapsed
 * and settles with velocity on release.
 */
internal fun landscapeLyricsNestedScroll(
    state: LandscapeLyricsTransitionState,
    scope: CoroutineScope,
): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPreScroll(
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val f = state.fraction
            if (f > 0f && f < 1f && available.y != 0f) {
                state.dragBy(-available.y / state.travelPx.coerceAtLeast(1f))
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            if (available.y > 0f && state.fraction > 0f) {
                state.dragBy(-available.y / state.travelPx.coerceAtLeast(1f))
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val f = state.fraction
            if (f > 0f && f < 1f) {
                val velocity = -available.y / state.travelPx.coerceAtLeast(1f)
                scope.launch { state.release(velocity) }
                return available
            }
            // A fast downward flick anywhere on expanded lyrics collapses immediately,
            // even when scrolled mid-song.
            val travel = state.travelPx.coerceAtLeast(1f)
            if (f >= 0.99f && available.y >= travel * 3.0f && available.y >= 2200f) {
                scope.launch { state.release(-available.y / travel) }
                return available
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity {
            val f = state.fraction
            if (f > 0f && f < 1f) {
                val velocity = -available.y / state.travelPx.coerceAtLeast(1f)
                scope.launch { state.release(velocity) }
                return available
            }
            // At top/bottom edge (or non-scrollable lyrics), a flick in either direction collapses.
            if (f >= 0.99f && abs(available.y) > 1000f) {
                val velocity = -abs(available.y) / state.travelPx.coerceAtLeast(1f)
                scope.launch { state.release(velocity) }
                return available
            }
            return Velocity.Zero
        }
    }
