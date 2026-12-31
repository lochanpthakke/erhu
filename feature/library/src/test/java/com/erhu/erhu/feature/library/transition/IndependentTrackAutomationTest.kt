package com.erhu.erhu.feature.library.transition

import androidx.compose.ui.geometry.Offset
import com.erhu.erhu.core.model.AutomationCurve
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.TempoMath
import com.erhu.erhu.core.model.TrackFilterType
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IndependentTrackAutomationTest {
    @Test
    fun `editing track 2 filter and volume leaves track 1 untouched`() {
        val base = TransitionSpec(durationMs = 4_000)
        val edited =
            TransitionEditing.updateTrack(base, TransitionRole.INCOMING) { track ->
                track.copy(
                    filterType = TrackFilterType.HIGH_PASS,
                    filterCurve = AutomationCurve.of(0f to 1f, 0.5f to 0f, 1f to 0f),
                    midDuck = true,
                )
            }
        assertEquals(TrackFilterType.NONE, edited.effectiveTrack(TransitionRole.OUTGOING).filterType)
        assertFalse(edited.effectiveTrack(TransitionRole.OUTGOING).midDuck)
        assertEquals(TrackFilterType.HIGH_PASS, edited.effectiveTrack(TransitionRole.INCOMING).filterType)
        assertTrue(edited.effectiveTrack(TransitionRole.INCOMING).midDuck)
    }

    @Test
    fun `tempo ramp matches 140 to 120 BPM on outgoing and locks incoming end to 1_0x`() {
        val outCurve = TempoMath.matchBpmCurve(thisBpm = 140, otherBpm = 120, role = TransitionRole.OUTGOING)
        assertEquals(1f, outCurve.valueAt(0f), 0.001f)
        assertEquals(120f / 140f, outCurve.valueAt(1f), 0.005f)

        val wallClock = TempoMath.wallClockDurationMs(outCurve, 4_000L)
        assertTrue("Slowing down should extend wall-clock duration above 4000ms, got $wallClock", wallClock > 4_100L)

        // Incoming track tempo curve must always lock t = 1.0 to native 1.0x speed.
        val rawIncoming = AutomationCurve.of(0f to 1.15f, 1f to 1.15f)
        val sanitized = TempoMath.sanitizedTempoCurve(rawIncoming, TransitionRole.INCOMING)
        assertEquals(1.15f, sanitized.valueAt(0f), 0.001f)
        assertEquals(1f, sanitized.valueAt(1f), 0.001f)
    }

    @Test
    fun `tapping a grey unselected curve selects the exact track and automation kind`() {
        val spec =
            TransitionEditing.updateTrack(TransitionSpec(durationMs = 4_000), TransitionRole.INCOMING) { track ->
                track.copy(
                    tempoCurve = AutomationCurve.of(0f to 1f, 1f to 1f), // dead center y = 0.5 on incoming lane
                )
            }
        val geometry = TimelineGeometry(width = 400f, height = 360f, durationMs = 4_000, contextMs = 1_000, laneGap = 60f)
        val tapOnIncomingTempo = Offset(geometry.xOfT(0.5f), geometry.yOfGain(TransitionRole.INCOMING, 0.5f))
        val selected =
            hitClosestCurve(
                spec = spec,
                geometry = geometry,
                position = tapOnIncomingTempo,
                maxDistPx = 24f,
                exclude = SelectedCurve(TransitionRole.OUTGOING, AutomationKind.VOLUME),
            )
        assertNotNull(selected)
        assertEquals(TransitionRole.INCOMING, selected?.role)
        assertEquals(AutomationKind.TEMPO, selected?.kind)

        // Tapping far outside any curve returns null.
        val miss = hitClosestCurve(spec, geometry, Offset(5f, 5f), maxDistPx = 10f)
        assertNull(miss)
    }

    @Test
    fun `tempo log2 normalization maps 0_5x to 0, 1_0x to 0_5, and 2_0x to 1`() {
        assertEquals(0f, TempoMath.ratioToNormalized(0.5f), 0.001f)
        assertEquals(0.5f, TempoMath.ratioToNormalized(1.0f), 0.001f)
        assertEquals(1f, TempoMath.ratioToNormalized(2.0f), 0.001f)
        assertTrue(abs(TempoMath.normalizedToRatio(TempoMath.ratioToNormalized(120f / 140f)) - 120f / 140f) < 0.002f)
    }
}
