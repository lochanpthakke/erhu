package com.erhu.erhu.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DominantColorExtractorTest {
    @Test
    fun `multi-hue dominant theme produces distinct primary, secondary text, and icon colors`() {
        val manifest =
            DominantColorExtractor.createThemeFromColors(
                mainColor = Color(0xFF1A2210),
                accentColor = Color(0xFFF7E334), // yellow
                secondaryAccentColor = Color(0xFF34D399), // mint
                tertiaryAccentColor = Color(0xFF22D3EE), // cyan
                isAchromatic = false,
            )

        val colors = manifest.colors
        assertNotEquals(0xFFF8F9FAL, colors.onSurface)
        assertNotEquals(0xFFA0AEC0L, colors.onSurfaceVariant)
        assertNotEquals(colors.onSurface, colors.onSurfaceVariant)
        assertNotEquals(colors.primary, colors.onSurface)
        assertTrue(colors.getOnSurfaceColor().red > 0.7f)
        assertTrue(colors.getOnSurfaceVariantColor().green > 0.5f)
    }

    @Test
    fun `single-hue chromatic cover derives distinct harmonious secondary text`() {
        val manifest =
            DominantColorExtractor.createThemeFromColors(
                mainColor = Color(0xFF3B0D11),
                accentColor = Color(0xFFE53935),
                secondaryAccentColor = null,
                tertiaryAccentColor = null,
                isAchromatic = false,
            )

        assertNotEquals(manifest.colors.onSurface, manifest.colors.onSurfaceVariant)
        assertNotEquals(0xFFA0AEC0L, manifest.colors.onSurfaceVariant)
    }

    @Test
    fun `achromatic cover preserves neutral off-white and silver ink`() {
        val manifest =
            DominantColorExtractor.createThemeFromColors(
                mainColor = Color(0xFF202124),
                accentColor = Color(0xFF80868B),
                isAchromatic = true,
            )

        assertEquals(0xFFF8F9FAL, manifest.colors.onSurface)
        assertEquals(0xFFA0AEC0L, manifest.colors.onSurfaceVariant)
        assertEquals(0xFFF3F4F6L, manifest.colors.primary)
    }

    @Test
    fun `glass tokens respect tinted flag`() {
        val manifest =
            DominantColorExtractor.createThemeFromColors(
                mainColor = Color(0xFF2A1845),
                accentColor = Color(0xFFE040FB),
            )
        val clearGlass = GlassTokens.derivedFrom(manifest.colors, isDark = true, tinted = false)
        val tintedGlass = GlassTokens.derivedFrom(manifest.colors, isDark = true, tinted = true)

        assertEquals(0L, clearGlass.tint)
        assertNotEquals(0L, tintedGlass.tint)
    }

    @Test
    fun `dark red cover with tiny gray-cyan noise pixels ignores noise and keeps red accent`() {
        val pixels = IntArray(64 * 64) { 0xFF101010.toInt() } // Dark B&W background
        // Real bright red title/subject (~10% = 400px)
        for (i in 0 until 400) pixels[i] = 0xFFE51919.toInt()
        // Tiny low-saturation cyan compression artifacts (~0.25% = 10px)
        for (i in 400 until 410) pixels[i] = 0xFF5D767A.toInt()

        val extracted = DominantColorExtractor.extractColorsFromPixels(pixels)
        assertEquals(null, extracted.secondaryAccentColor)
        assertEquals(null, extracted.tertiaryAccentColor)
        assertTrue("Expected red primary accent, got ${extracted.accentColor}", extracted.accentColor.red > extracted.accentColor.blue)
    }

    @Test
    fun `dark cover with warm region and substantial cyan highlights extracts cyan contrast color`() {
        val pixels = IntArray(64 * 64) { 0xFF050505.toInt() }
        // Warm skin/brown region (~8%)
        for (i in 0 until 320) pixels[i] = 0xFF8C463C.toInt()
        // Substantial cyan/ice highlights (~3%, 120px)
        for (i in 320 until 440) pixels[i] = 0xFF7BAFB8.toInt()

        val extracted = DominantColorExtractor.extractColorsFromPixels(pixels)
        val secondary = extracted.secondaryAccentColor
        assertTrue("Expected cyan secondary accent, got $secondary", secondary != null && secondary.blue > secondary.red)
    }

    @Test
    fun `bright cover with blue sky and muted green road extracts green secondary color`() {
        val pixels = IntArray(64 * 64) { 0xFFEAECE8.toInt() } // Polaroid white border
        // Blue sky (~35%)
        for (i in 0 until 1400) pixels[i] = 0xFF3E83B8.toInt()
        // Muted sage-green road (~30%, S ~ 0.19)
        for (i in 1400 until 2600) pixels[i] = 0xFF5D7B68.toInt()

        val extracted = DominantColorExtractor.extractColorsFromPixels(pixels)
        val secondary = extracted.secondaryAccentColor
        assertTrue("Expected green secondary accent, got $secondary", secondary != null && secondary.green > secondary.blue && secondary.green > secondary.red)
    }

    @Test
    fun `colorful cover with blue sky, purple, and neon green prioritizes high-contrast neon green`() {
        val pixels = IntArray(64 * 64) { 0xFF1A56DB.toInt() } // Dominant blue sky (~65%)
        // Purple/lavender area (~20%)
        for (i in 0 until 800) pixels[i] = 0xFF9B6BFF.toInt()
        // Neon lime-green foreground (~15%)
        for (i in 800 until 1400) pixels[i] = 0xFF65E619.toInt()

        val extracted = DominantColorExtractor.extractColorsFromPixels(pixels)
        val secondary = extracted.secondaryAccentColor
        assertTrue("Expected neon green secondary accent, got $secondary", secondary != null && secondary.green > 0.7f && secondary.green > secondary.blue)
    }
}
