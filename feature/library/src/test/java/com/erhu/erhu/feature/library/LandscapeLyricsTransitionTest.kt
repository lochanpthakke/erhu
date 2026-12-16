package com.erhu.erhu.feature.library

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LandscapeLyricsTransitionTest {
    @Test
    fun dragFollowsInputSynchronouslyAndClampsToUnitRange() {
        val state = LandscapeLyricsTransitionState()
        state.dragBy(0.35f)
        assertEquals(0.35f, state.fraction, 1e-6f)
        assertTrue(state.isOpen)
        assertFalse(state.isExpanded)

        state.dragBy(0.30f)
        assertEquals(0.65f, state.fraction, 1e-6f)
        assertTrue(state.isExpanded)

        state.dragBy(1.0f)
        assertEquals(1f, state.fraction, 1e-6f)

        state.dragBy(-2.0f)
        assertEquals(0f, state.fraction, 1e-6f)
        assertFalse(state.isOpen)
    }

    @Test
    fun flickVelocityOverridesPositionThresholdInBothDirections() =
        runTest {
            val opening = LandscapeLyricsTransitionState()
            opening.dragBy(0.15f)
            withContext(SteppingFrameClock()) { opening.release(2.0f) }
            assertEquals(1f, opening.fraction, 0f)
            assertTrue(opening.isExpanded)

            val closing = LandscapeLyricsTransitionState()
            closing.progress.snapTo(1f)
            closing.dragBy(-0.15f)
            withContext(SteppingFrameClock()) { closing.release(-2.0f) }
            assertEquals(0f, closing.fraction, 0f)
            assertFalse(closing.isOpen)
        }

    @Test
    fun slowReleaseSettlesToNearestSideOfThreshold() =
        runTest {
            val below = LandscapeLyricsTransitionState()
            below.dragBy(0.30f)
            withContext(SteppingFrameClock()) { below.release(0f) }
            assertEquals(0f, below.fraction, 0f)

            val above = LandscapeLyricsTransitionState()
            above.dragBy(0.60f)
            withContext(SteppingFrameClock()) { above.release(0f) }
            assertEquals(1f, above.fraction, 0f)
        }

    @Test
    fun expandToggleAndSnapCollapsedReachExactEndpoints() =
        runTest {
            val state = LandscapeLyricsTransitionState()
            withContext(SteppingFrameClock()) { state.toggle() }
            assertEquals(1f, state.fraction, 0f)

            withContext(SteppingFrameClock()) { state.toggle() }
            assertEquals(0f, state.fraction, 0f)

            state.dragBy(0.5f)
            state.snapCollapsed()
            assertEquals(0f, state.fraction, 0f)
            assertFalse(state.isOpen)
        }

    @Test
    fun smoothstepIsMonotonicAndClamped() {
        assertEquals(0f, smoothstep(-0.5f), 0f)
        assertEquals(0f, smoothstep(0f), 0f)
        assertEquals(0.5f, smoothstep(0.5f), 1e-6f)
        assertEquals(1f, smoothstep(1f), 0f)
        assertEquals(1f, smoothstep(1.5f), 0f)
        assertTrue(smoothstep(0.25f) < smoothstep(0.5f))
        assertTrue(smoothstep(0.5f) < smoothstep(0.75f))
    }

    private class SteppingFrameClock : MonotonicFrameClock {
        private var timeNanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            timeNanos += 16_000_000L
            return onFrame(timeNanos)
        }
    }
}
