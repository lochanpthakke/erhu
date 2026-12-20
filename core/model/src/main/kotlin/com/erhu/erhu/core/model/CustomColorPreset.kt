package com.erhu.erhu.core.model

/**
 * Named snapshot of the user's custom color palette and background override toggles.
 *
 * Null color slots represent the active theme's default color.
 */
data class CustomColorPreset(
    val id: String,
    val name: String,
    val appBgColor: Int? = null,
    val pillColor: Int? = null,
    val iconColor: Int? = null,
    val primaryFontColor: Int? = null,
    val secondaryFontColor: Int? = null,
    val nowPlayingCardColor: Int? = null,
    val lyricsCardColor: Int? = null,
    val nowPlayingBgColor: Int? = null,
    val overrideAppBgEnabled: Boolean = false,
    val overrideNowPlayingBgEnabled: Boolean = false,
) {
    /** All 8 color slots in display order (null = theme default). */
    fun colorSlots(): List<Int?> =
        listOf(
            appBgColor,
            pillColor,
            iconColor,
            primaryFontColor,
            secondaryFontColor,
            nowPlayingCardColor,
            lyricsCardColor,
            nowPlayingBgColor,
        )

    /** Explicitly customized colors in display order. */
    fun definedColors(): List<Int> = colorSlots().filterNotNull()

    /** True when this preset matches the supplied current custom color state. */
    fun matches(
        appBgColor: Int?,
        pillColor: Int?,
        iconColor: Int?,
        primaryFontColor: Int?,
        secondaryFontColor: Int?,
        nowPlayingCardColor: Int?,
        lyricsCardColor: Int?,
        nowPlayingBgColor: Int?,
        overrideAppBgEnabled: Boolean,
        overrideNowPlayingBgEnabled: Boolean,
    ): Boolean =
        this.appBgColor == appBgColor &&
            this.pillColor == pillColor &&
            this.iconColor == iconColor &&
            this.primaryFontColor == primaryFontColor &&
            this.secondaryFontColor == secondaryFontColor &&
            this.nowPlayingCardColor == nowPlayingCardColor &&
            this.lyricsCardColor == lyricsCardColor &&
            this.nowPlayingBgColor == nowPlayingBgColor &&
            this.overrideAppBgEnabled == overrideAppBgEnabled &&
            this.overrideNowPlayingBgEnabled == overrideNowPlayingBgEnabled
}
