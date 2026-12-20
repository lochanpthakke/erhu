package com.erhu.erhu.core.datastore

import com.erhu.erhu.core.datastore.proto.PlaybackStateProto
import com.erhu.erhu.core.model.CustomColorPreset
import com.erhu.erhu.core.model.PersistedEqPreset
import com.erhu.erhu.core.model.PersistedPlaybackState
import com.erhu.erhu.core.model.PersistedSoundSettings
import com.erhu.erhu.core.model.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomColorPresetPersistenceTest {
    private fun PlaybackStateProto.afterRestart(): PlaybackStateProto = PlaybackStateProto.parseFrom(toByteArray())

    @Test
    fun presetRoundTrip_preservesAllSlotsNullsAndOverrides() {
        val preset =
            CustomColorPreset(
                id = "preset-1",
                name = "Midnight Cyan",
                appBgColor = 0xFF0A1014.toInt(),
                pillColor = 0xFF00BCD4.toInt(),
                iconColor = 0xFF4DD0E1.toInt(),
                primaryFontColor = null,
                secondaryFontColor = 0xFFB2EBF2.toInt(),
                nowPlayingCardColor = null,
                lyricsCardColor = 0xFF102027.toInt(),
                nowPlayingBgColor = null,
                overrideAppBgEnabled = true,
                overrideNowPlayingBgEnabled = false,
            )

        val restored =
            PlaybackStateProto
                .newBuilder()
                .addCustomColorPresets(preset.toProto())
                .build()
                .afterRestart()
                .customColorPresetsList
                .single()
                .toDomain()

        assertEquals(preset, restored)
    }

    @Test
    fun definedColors_returnsOnlySetColorsInSlotOrder() {
        val preset =
            CustomColorPreset(
                id = "preset-2",
                name = "Minimal",
                appBgColor = 0xFF111111.toInt(),
                iconColor = 0xFFFF9800.toInt(),
                lyricsCardColor = 0xFF222222.toInt(),
            )

        assertEquals(
            listOf(0xFF111111.toInt(), 0xFFFF9800.toInt(), 0xFF222222.toInt()),
            preset.definedColors(),
        )
    }

    @Test
    fun matches_checksAllColorsAndOverrideFlags() {
        val preset =
            CustomColorPreset(
                id = "preset-3",
                name = "Amber",
                pillColor = 0xFFFFB300.toInt(),
                overrideAppBgEnabled = true,
                overrideNowPlayingBgEnabled = false,
            )

        assertTrue(
            preset.matches(
                appBgColor = null,
                pillColor = 0xFFFFB300.toInt(),
                iconColor = null,
                primaryFontColor = null,
                secondaryFontColor = null,
                nowPlayingCardColor = null,
                lyricsCardColor = null,
                nowPlayingBgColor = null,
                overrideAppBgEnabled = true,
                overrideNowPlayingBgEnabled = false,
            ),
        )

        assertFalse(
            preset.matches(
                appBgColor = null,
                pillColor = 0xFFFFB300.toInt(),
                iconColor = null,
                primaryFontColor = null,
                secondaryFontColor = null,
                nowPlayingCardColor = null,
                lyricsCardColor = null,
                nowPlayingBgColor = null,
                overrideAppBgEnabled = false,
                overrideNowPlayingBgEnabled = false,
            ),
        )

        assertFalse(
            preset.matches(
                appBgColor = null,
                pillColor = 0xFFFF0000.toInt(),
                iconColor = null,
                primaryFontColor = null,
                secondaryFontColor = null,
                nowPlayingCardColor = null,
                lyricsCardColor = null,
                nowPlayingBgColor = null,
                overrideAppBgEnabled = true,
                overrideNowPlayingBgEnabled = false,
            ),
        )
    }

    @Test
    fun playbackAndSoundSaves_preserveCustomColorPresets() {
        val preset =
            CustomColorPreset(
                id = "preset-keep",
                name = "Ocean",
                pillColor = 0xFF0288D1.toInt(),
                iconColor = 0xFF81D4FA.toInt(),
            )
        val start =
            PlaybackStateProto
                .newBuilder()
                .addCustomColorPresets(preset.toProto())
                .build()

        val withPlayback = PersistedPlaybackState(listOf(1L), 0, 10L, false, RepeatMode.OFF).applyTo(start)
        val withSound =
            PersistedSoundSettings(
                eqEnabled = true,
                bandGains = List(8) { 0f },
                activePresetId = "preset_flat",
                customPresets = emptyList<PersistedEqPreset>(),
            ).applyTo(withPlayback)

        val restored = withSound.afterRestart().customColorPresetsList.map { it.toDomain() }
        assertEquals(listOf(preset), restored)
    }
}
