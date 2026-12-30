package com.erhu.erhu.ui.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverScreenDetectionTest {
    @Test
    fun detectsZFlip5And6CoverScreen() {
        assertTrue(isClamshellCoverScreen(windowWidthDp = 360f, windowHeightDp = 374f))
        assertTrue(isClamshellCoverScreen(windowWidthDp = 374f, windowHeightDp = 360f))
    }

    @Test
    fun detectsZFlip7CoverScreenInBothOrientations() {
        assertTrue(isClamshellCoverScreen(windowWidthDp = 440f, windowHeightDp = 486f))
        assertTrue(isClamshellCoverScreen(windowWidthDp = 486f, windowHeightDp = 440f))
    }

    @Test
    fun detectsMotoRazrAndOtherFlipCovers() {
        assertTrue(isClamshellCoverScreen(windowWidthDp = 411f, windowHeightDp = 485f))
        assertTrue(isClamshellCoverScreen(windowWidthDp = 420f, windowHeightDp = 484f))
        // 1080x1272 at lower densities (360 dpi = 480x565 dp, 320 dpi = 540x636 dp)
        assertTrue(isClamshellCoverScreen(windowWidthDp = 480f, windowHeightDp = 565f))
        assertTrue(isClamshellCoverScreen(windowWidthDp = 540f, windowHeightDp = 636f))
        assertTrue(isClamshellCoverScreen(windowWidthDp = 636f, windowHeightDp = 540f))
    }

    @Test
    fun rejectsStandardPhonesBookFoldsAndTablets() {
        assertFalse(isClamshellCoverScreen(windowWidthDp = 360f, windowHeightDp = 640f))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 411f, windowHeightDp = 915f))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 915f, windowHeightDp = 411f))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 673f, windowHeightDp = 841f))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 1280f, windowHeightDp = 800f))
    }

    @Test
    fun rejectsSplitScreenMultiWindowAndInvalidSizes() {
        assertFalse(isClamshellCoverScreen(windowWidthDp = 411f, windowHeightDp = 440f, isInMultiWindowMode = true))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 0f, windowHeightDp = 400f))
        assertFalse(isClamshellCoverScreen(windowWidthDp = 400f, windowHeightDp = -1f))
    }

    @Test
    fun computesValidScaledMetricsAcrossCoverSizes() {
        val flip5 = computeCoverScreenMetrics(usableWidthDp = 360f, usableHeightDp = 374f)
        val flip7 = computeCoverScreenMetrics(usableWidthDp = 440f, usableHeightDp = 486f)
        val razr = computeCoverScreenMetrics(usableWidthDp = 411f, usableHeightDp = 485f)

        assertTrue(flip5.compactTypography)
        assertFalse(flip7.compactTypography)
        assertFalse(razr.compactTypography)

        assertTrue(flip5.playButtonSize.value in 44f..58f)
        assertTrue(flip7.playButtonSize >= flip5.playButtonSize)
        assertTrue(flip5.lyricsPillHeight.value in 34f..44f)
        assertTrue(flip7.lyricsPillWidth >= flip5.lyricsPillWidth)
        assertTrue(flip5.titleFontSizeSp in 24f..32f)
        assertTrue(flip7.titleFontSizeSp >= flip5.titleFontSizeSp)
        assertEquals(false, flip7.compactTypography)
    }
}
