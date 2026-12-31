package com.erhu.erhu.feature.library.transition

import com.erhu.erhu.core.model.BandLevels
import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.Waveform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BeatGridHelperTest {
    @Test
    fun `beat markers generate 1st and 3rd beats accurately at 120 BPM`() {
        val markers = BeatGridHelper.beatMarkersInRange(0f, 3_900f, bpm = 120, anchorTrackMs = 0.0)
        val beat1s = markers.filter { it.beatInBar == 1 }.map { it.trackMs.toInt() }
        val beat3s = markers.filter { it.beatInBar == 3 }.map { it.trackMs.toInt() }
        assertEquals(listOf(0, 2_000), beat1s)
        assertEquals(listOf(1_000, 3_000), beat3s)
    }

    @Test
    fun `silence trim skips leading incoming silence and trailing outgoing silence`() {
        val outLevels = FloatArray(100) { i -> if (i < 80) 0.5f else 0.01f }
        val inLevels = FloatArray(100) { i -> if (i >= 15) 0.5f else 0.01f }
        val (outCut, inStart) =
            BeatGridHelper.findSilenceTrimCues(
                outgoing = Waveform(outLevels),
                incoming = Waveform(inLevels),
                outgoingDurationMs = 100_000L,
                incomingDurationMs = 100_000L,
            )
        assertEquals(20_000, outCut)
        assertEquals(15_000, inStart)
    }

    @Test
    fun `snap beats recovers a 100ms offset between two 120 BPM kick trains`() {
        val bins = 400 // 10_000 ms at 25 ms/bin
        val outLow = FloatArray(bins)
        val inLow = FloatArray(bins)
        // Outgoing kicks every 20 bins (500 ms = 120 BPM), Incoming shifted +4 bins (+100 ms).
        for (i in 0 until bins step 20) {
            outLow[i] = 0.9f
            if (i + 4 < bins) inLow[i + 4] = 0.9f
        }
        val zeros = FloatArray(bins)
        val outWin = LaneWindow(BandWaveformLoad.Ready(BandLevels(outLow, zeros, zeros)), 0L, 10_000L)
        val inWin = LaneWindow(BandWaveformLoad.Ready(BandLevels(inLow, zeros, zeros)), 0L, 10_000L)

        val delta = BeatGridHelper.findBeatSnapDeltaMs(outWin, inWin, outTransitionStartMs = 2_000L, inStartMs = 2_000L, durationMs = 4_000, bpm = 120)
        assertTrue("Expected +100ms snap delta, got $delta", abs(delta - 100L) <= 25L)
    }
}
