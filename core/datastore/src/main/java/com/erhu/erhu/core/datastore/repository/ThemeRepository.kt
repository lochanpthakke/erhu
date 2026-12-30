package com.erhu.erhu.core.datastore.repository

import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.designsystem.importer.ImportedThemeResult
import com.erhu.erhu.core.designsystem.skin.SkinManifest
import com.erhu.erhu.core.designsystem.theme.BuiltInThemes
import com.erhu.erhu.core.designsystem.theme.ThemeManifest
import com.erhu.erhu.core.model.CustomColorPreset
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream

data class NavigationSetup(
    val introductionCompleted: Boolean,
    val shortcuts: List<String>,
    val vybeEnabled: Boolean,
    val defaultStartSection: String,
)

interface ThemeRepository {
    val textDisplayPreferences: StateFlow<com.erhu.erhu.core.model.TextDisplayPreferences>
    val autoDownloadLyrics: StateFlow<Boolean>
    val portraitImmersiveMode: StateFlow<Boolean>
    val playlistLiveCoverOverride: StateFlow<Boolean>
    val useStarFavoriteIcon: StateFlow<Boolean>
    val customColorsEnabled: StateFlow<Boolean>
    val customPillColor: StateFlow<Int?>
    val customIconColor: StateFlow<Int?>
    val savedCustomColors: StateFlow<List<Int>>
    val savedTargetCustomColors: StateFlow<Map<String, List<Int>>>
    val customPrimaryFontColor: StateFlow<Int?>
    val customSecondaryFontColor: StateFlow<Int?>
    val nowPlayingPlainCards: StateFlow<Boolean>
    val disableNowPlayingBlur: StateFlow<Boolean>
    val disableLandscapeGlow: StateFlow<Boolean>
    val customNowPlayingCardColor: StateFlow<Int?>
    val customLyricsCardColor: StateFlow<Int?>
    val customNowPlayingBgColor: StateFlow<Int?>
    val glassTintEnabled: StateFlow<Boolean>
    val customAppBgColor: StateFlow<Int?>
    val overrideAppBgEnabled: StateFlow<Boolean>
    val overrideNowPlayingBgEnabled: StateFlow<Boolean>
    val customColorPresets: StateFlow<List<CustomColorPreset>>
    val customFontsFolderUri: StateFlow<String>
    val customFontsFolderPath: StateFlow<String>
    val customPrimaryFontName: StateFlow<String>
    val customPrimaryFontPath: StateFlow<String>
    val customSecondaryFontName: StateFlow<String>
    val customSecondaryFontPath: StateFlow<String>
    suspend fun setMarquee(field: com.erhu.erhu.core.model.MetadataTextField, enabled: Boolean): AppResult<Unit>
    suspend fun setAutoDownloadLyrics(enabled: Boolean): AppResult<Unit>
    suspend fun setPortraitImmersiveMode(enabled: Boolean): AppResult<Unit>
    suspend fun setPlaylistLiveCoverOverride(enabled: Boolean): AppResult<Unit>
    suspend fun setUseStarFavoriteIcon(enabled: Boolean): AppResult<Unit>
    suspend fun setCustomColorsEnabled(enabled: Boolean): AppResult<Unit>
    suspend fun setCustomPillColor(argb: Int?): AppResult<Unit>
    suspend fun setCustomIconColor(argb: Int?): AppResult<Unit>
    suspend fun saveCustomColor(argb: Int): AppResult<Unit>
    suspend fun removeSavedCustomColor(argb: Int): AppResult<Unit>
    suspend fun saveCustomColor(targetKey: String, argb: Int): AppResult<Unit>
    suspend fun removeSavedCustomColor(targetKey: String, argb: Int): AppResult<Unit>
    suspend fun setCustomPrimaryFontColor(argb: Int?): AppResult<Unit>
    suspend fun setCustomSecondaryFontColor(argb: Int?): AppResult<Unit>
    suspend fun setNowPlayingPlainCards(enabled: Boolean): AppResult<Unit>
    suspend fun setDisableNowPlayingBlur(enabled: Boolean): AppResult<Unit>
    suspend fun setDisableLandscapeGlow(enabled: Boolean): AppResult<Unit>
    suspend fun setCustomNowPlayingCardColor(argb: Int?): AppResult<Unit>
    suspend fun setCustomLyricsCardColor(argb: Int?): AppResult<Unit>
    suspend fun setCustomNowPlayingBgColor(argb: Int?): AppResult<Unit>
    suspend fun setGlassTintEnabled(enabled: Boolean): AppResult<Unit>
    suspend fun setCustomAppBgColor(argb: Int?): AppResult<Unit>
    suspend fun setOverrideAppBgEnabled(enabled: Boolean): AppResult<Unit>
    suspend fun setOverrideNowPlayingBgEnabled(enabled: Boolean): AppResult<Unit>
    suspend fun saveCustomColorPreset(name: String): AppResult<CustomColorPreset>
    suspend fun applyCustomColorPreset(presetId: String): AppResult<Unit>
    suspend fun renameCustomColorPreset(presetId: String, name: String): AppResult<Unit>
    suspend fun deleteCustomColorPreset(presetId: String): AppResult<Unit>
    suspend fun setCustomFontsFolder(uri: String, path: String): AppResult<Unit>
    suspend fun setCustomPrimaryFont(name: String, path: String): AppResult<Unit>
    suspend fun setCustomSecondaryFont(name: String, path: String): AppResult<Unit>
    /**
     * The resolved app theme. For System Default this is Default Dark (no device
     * appearance is known here); the UI resolves it with [appThemeId].
     */
    val appThemeState: StateFlow<ThemeManifest>

    /** The selected app theme id, e.g. [BuiltInThemes.SYSTEM_DEFAULT_ID]. */
    val appThemeId: StateFlow<String>
    val appSkinState: StateFlow<SkinManifest?>
    val widgetThemeState: StateFlow<ThemeManifest>
    val widgetSkinState: StateFlow<SkinManifest?>
    val libraryLayoutMode: StateFlow<String>
    val isRollbackFlagActive: StateFlow<Boolean>

    /** Glass material on floating surfaces, independent of the theme. */
    val glassEffectEnabled: StateFlow<Boolean>

    val customScanLocationUri: StateFlow<String>
    val customScanLocationPath: StateFlow<String>
    val isCustomScanLocationEnabled: StateFlow<Boolean>
    val scanLocationConfigured: StateFlow<Boolean>
    val defaultStartSection: StateFlow<String>

    /** Null until persisted navigation preferences have loaded; absent preference defaults to true. */
    val vybeEnabled: StateFlow<Boolean?>

    /** Null while loading; absent/false means the introduction has not been completed. */
    val onboardingCompleted: StateFlow<Boolean?>

    val navigationSetup: StateFlow<NavigationSetup?>

    suspend fun saveNavigationQuickAccess(
        sections: List<String>,
        completeIntroduction: Boolean,
    ): AppResult<Unit>

    suspend fun completeOnboarding(): AppResult<Unit>

    suspend fun setVybeEnabled(enabled: Boolean): AppResult<Unit>

    /** Metadata & Artwork provider choice as stored ("" until the user picks one). */
    val metadataProvider: StateFlow<String>

    /** Metadata & Artwork fields to fix as stored ("" until the user picks; older versions stored one action name). */
    val metadataFixAction: StateFlow<String>

    /** Auto-accept threshold for metadata matches as stored (0 until the user changes it). */
    val metadataConfidenceThreshold: StateFlow<Float>

    val sidebarGlassyness: StateFlow<Float>
    val uiGlassyness: StateFlow<Float>
    val popupGlassOpacity: StateFlow<Float>

    suspend fun setAppTheme(themeId: String): AppResult<Unit>

    suspend fun setWidgetTheme(themeId: String): AppResult<Unit>

    suspend fun setLibraryLayoutMode(mode: String): AppResult<Unit>

    suspend fun setGlassEffectEnabled(enabled: Boolean): AppResult<Unit>

    suspend fun setSidebarGlassyness(value: Float): AppResult<Unit>

    suspend fun setUiGlassyness(value: Float): AppResult<Unit>

    suspend fun setPopupGlassOpacity(value: Float): AppResult<Unit>

    suspend fun setDefaultStartSection(section: String): AppResult<Unit>

    suspend fun setMetadataProvider(provider: String): AppResult<Unit>

    suspend fun setMetadataFixAction(action: String): AppResult<Unit>

    suspend fun setMetadataConfidenceThreshold(threshold: Float): AppResult<Unit>

    suspend fun setCustomScanLocation(
        uri: String,
        path: String,
    ): AppResult<Unit>

    suspend fun setScanEntireDevice(): AppResult<Unit>

    suspend fun importPackage(inputStream: InputStream): AppResult<ImportedThemeResult>

    suspend fun acknowledgeRollback(): AppResult<Unit>

    suspend fun recordVerifiedStableTheme(
        themeId: String,
        checksum: String,
    ): AppResult<Unit>

    suspend fun triggerRollback(reason: String): AppResult<Unit>
}
