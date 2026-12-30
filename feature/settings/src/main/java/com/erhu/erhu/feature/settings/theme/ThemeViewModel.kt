package com.erhu.erhu.feature.settings.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.datastore.repository.ThemeRepository
import com.erhu.erhu.core.designsystem.skin.SkinManifest
import com.erhu.erhu.core.designsystem.theme.ThemeManifest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.InputStream
import javax.inject.Inject

sealed interface ThemeImportMessage {
    data class Success(
        val themeName: String,
    ) : ThemeImportMessage

    data class Failure(
        val reason: String,
    ) : ThemeImportMessage
}

@HiltViewModel
class ThemeViewModel
    @Inject
    constructor(
        private val themeRepository: ThemeRepository,
    ) : ViewModel() {
        val appTheme: StateFlow<ThemeManifest> = themeRepository.appThemeState
        val appThemeId: StateFlow<String> = themeRepository.appThemeId
        val glassEffectEnabled: StateFlow<Boolean> = themeRepository.glassEffectEnabled
        val appSkin: StateFlow<SkinManifest?> = themeRepository.appSkinState
        val widgetTheme: StateFlow<ThemeManifest> = themeRepository.widgetThemeState
        val widgetSkin: StateFlow<SkinManifest?> = themeRepository.widgetSkinState
        val libraryLayout: StateFlow<String> = themeRepository.libraryLayoutMode
        val isRollbackActive: StateFlow<Boolean> = themeRepository.isRollbackFlagActive
        val vybeEnabled = themeRepository.vybeEnabled
        val onboardingCompleted = themeRepository.onboardingCompleted

        val navigationSetup = themeRepository.navigationSetup
        val textDisplayPreferences = themeRepository.textDisplayPreferences
        val autoDownloadLyrics = themeRepository.autoDownloadLyrics
        val portraitImmersiveMode = themeRepository.portraitImmersiveMode
        val playlistLiveCoverOverride = themeRepository.playlistLiveCoverOverride
        val useStarFavoriteIcon = themeRepository.useStarFavoriteIcon
        val customColorsEnabled = themeRepository.customColorsEnabled
        val customPillColor = themeRepository.customPillColor
        val customIconColor = themeRepository.customIconColor
        val savedCustomColors = themeRepository.savedCustomColors
        val savedTargetCustomColors = themeRepository.savedTargetCustomColors
        val customPrimaryFontColor = themeRepository.customPrimaryFontColor
        val customSecondaryFontColor = themeRepository.customSecondaryFontColor
        val nowPlayingPlainCards = themeRepository.nowPlayingPlainCards
        val disableNowPlayingBlur = themeRepository.disableNowPlayingBlur
        val disableLandscapeGlow = themeRepository.disableLandscapeGlow
        val customNowPlayingCardColor = themeRepository.customNowPlayingCardColor
        val customLyricsCardColor = themeRepository.customLyricsCardColor
        val customNowPlayingBgColor = themeRepository.customNowPlayingBgColor
        val glassTintEnabled = themeRepository.glassTintEnabled
        val customAppBgColor = themeRepository.customAppBgColor
        val overrideAppBgEnabled = themeRepository.overrideAppBgEnabled
        val overrideNowPlayingBgEnabled = themeRepository.overrideNowPlayingBgEnabled
        val customColorPresets = themeRepository.customColorPresets
        val customFontsFolderUri = themeRepository.customFontsFolderUri
        val customFontsFolderPath = themeRepository.customFontsFolderPath
        val customPrimaryFontName = themeRepository.customPrimaryFontName
        val customPrimaryFontPath = themeRepository.customPrimaryFontPath
        val customSecondaryFontName = themeRepository.customSecondaryFontName
        val customSecondaryFontPath = themeRepository.customSecondaryFontPath
        suspend fun setMarquee(field: com.erhu.erhu.core.model.MetadataTextField, enabled: Boolean) = themeRepository.setMarquee(field, enabled)
        suspend fun setAutoDownloadLyrics(enabled: Boolean) = themeRepository.setAutoDownloadLyrics(enabled)
        suspend fun setPortraitImmersiveMode(enabled: Boolean) = themeRepository.setPortraitImmersiveMode(enabled)

        fun setPlaylistLiveCoverOverride(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setPlaylistLiveCoverOverride(enabled) }
        }

        fun setUseStarFavoriteIcon(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setUseStarFavoriteIcon(enabled) }
        }

        fun setCustomColorsEnabled(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setCustomColorsEnabled(enabled) }
        }

        fun setCustomPillColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomPillColor(argb) }
        }

        fun setCustomIconColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomIconColor(argb) }
        }

        fun saveCustomColor(targetKey: String, argb: Int) {
            viewModelScope.launch { themeRepository.saveCustomColor(targetKey, argb) }
        }

        fun removeSavedCustomColor(targetKey: String, argb: Int) {
            viewModelScope.launch { themeRepository.removeSavedCustomColor(targetKey, argb) }
        }

        fun setCustomPrimaryFontColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomPrimaryFontColor(argb) }
        }

        fun setCustomSecondaryFontColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomSecondaryFontColor(argb) }
        }

        fun setNowPlayingPlainCards(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setNowPlayingPlainCards(enabled) }
        }

        fun setDisableNowPlayingBlur(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setDisableNowPlayingBlur(enabled) }
        }

        fun setDisableLandscapeGlow(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setDisableLandscapeGlow(enabled) }
        }

        fun setCustomNowPlayingCardColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomNowPlayingCardColor(argb) }
        }

        fun setCustomLyricsCardColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomLyricsCardColor(argb) }
        }

        fun setCustomNowPlayingBgColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomNowPlayingBgColor(argb) }
        }

        fun setGlassTintEnabled(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setGlassTintEnabled(enabled) }
        }

        fun setCustomAppBgColor(argb: Int?) {
            viewModelScope.launch { themeRepository.setCustomAppBgColor(argb) }
        }

        fun setOverrideAppBgEnabled(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setOverrideAppBgEnabled(enabled) }
        }

        fun setOverrideNowPlayingBgEnabled(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setOverrideNowPlayingBgEnabled(enabled) }
        }

        suspend fun saveCustomColorPreset(name: String) = themeRepository.saveCustomColorPreset(name)

        suspend fun applyCustomColorPreset(presetId: String) = themeRepository.applyCustomColorPreset(presetId)

        suspend fun renameCustomColorPreset(
            presetId: String,
            name: String,
        ) = themeRepository.renameCustomColorPreset(presetId, name)

        suspend fun deleteCustomColorPreset(presetId: String) = themeRepository.deleteCustomColorPreset(presetId)

        fun setCustomFontsFolder(uri: String, path: String) {
            viewModelScope.launch { themeRepository.setCustomFontsFolder(uri, path) }
        }

        fun setCustomPrimaryFont(name: String, path: String) {
            viewModelScope.launch { themeRepository.setCustomPrimaryFont(name, path) }
        }

        fun setCustomSecondaryFont(name: String, path: String) {
            viewModelScope.launch { themeRepository.setCustomSecondaryFont(name, path) }
        }

        suspend fun saveNavigationQuickAccess(
            sections: List<String>,
            completeIntroduction: Boolean,
        ) = themeRepository.saveNavigationQuickAccess(sections, completeIntroduction)

        suspend fun completeOnboarding(): AppResult<Unit> = themeRepository.completeOnboarding()

        fun setVybeEnabled(enabled: Boolean) {
            viewModelScope.launch { themeRepository.setVybeEnabled(enabled) }
        }

        val defaultStartSection: StateFlow<String> = themeRepository.defaultStartSection
        val sidebarGlassyness: StateFlow<Float> = themeRepository.sidebarGlassyness
        val uiGlassyness: StateFlow<Float> = themeRepository.uiGlassyness
        val popupGlassOpacity: StateFlow<Float> = themeRepository.popupGlassOpacity

        private val _importMessage = MutableStateFlow<ThemeImportMessage?>(null)
        val importMessage: StateFlow<ThemeImportMessage?> = _importMessage.asStateFlow()

        fun selectAppTheme(themeId: String) {
            viewModelScope.launch {
                themeRepository.setAppTheme(themeId)
            }
        }

        fun selectWidgetTheme(themeId: String) {
            viewModelScope.launch {
                themeRepository.setWidgetTheme(themeId)
            }
        }

        fun setGlassEffectEnabled(enabled: Boolean) {
            viewModelScope.launch {
                themeRepository.setGlassEffectEnabled(enabled)
            }
        }

        fun setSidebarGlassyness(value: Float) {
            viewModelScope.launch {
                themeRepository.setSidebarGlassyness(value)
            }
        }

        fun setUiGlassyness(value: Float) {
            viewModelScope.launch {
                themeRepository.setUiGlassyness(value)
            }
        }

        private var popupOpacityUpdate: Job? = null

        fun setPopupGlassOpacity(value: Float) {
            popupOpacityUpdate?.cancel()
            popupOpacityUpdate = viewModelScope.launch { themeRepository.setPopupGlassOpacity(value) }
        }

        fun selectLibraryLayout(mode: String) {
            viewModelScope.launch {
                themeRepository.setLibraryLayoutMode(mode)
            }
        }

        fun setDefaultStartSection(section: String) {
            viewModelScope.launch {
                themeRepository.setDefaultStartSection(section)
            }
        }

        fun importPackage(inputStream: InputStream) {
            viewModelScope.launch {
                val result = themeRepository.importPackage(inputStream)
                when (result) {
                    is AppResult.Success -> {
                        val data = result.data
                        _importMessage.value = ThemeImportMessage.Success(data.name)
                        if (data.isSkin) {
                            themeRepository.setAppTheme(data.themeId)
                        } else {
                            themeRepository.setAppTheme(data.themeId)
                        }
                    }
                    is AppResult.Error -> {
                        _importMessage.value = ThemeImportMessage.Failure(result.error.message)
                    }
                }
            }
        }

        fun clearImportMessage() {
            _importMessage.value = null
        }

        fun acknowledgeRollback() {
            viewModelScope.launch {
                themeRepository.acknowledgeRollback()
            }
        }
    }
