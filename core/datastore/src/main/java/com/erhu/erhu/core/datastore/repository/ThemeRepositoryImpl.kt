package com.erhu.erhu.core.datastore.repository

import androidx.datastore.core.DataStore
import com.erhu.erhu.core.common.result.AppError
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.common.result.appResultOf
import com.erhu.erhu.core.datastore.proto.PlaybackStateProto
import com.erhu.erhu.core.datastore.toDomain
import com.erhu.erhu.core.datastore.toProto
import com.erhu.erhu.core.designsystem.importer.ImportedThemeResult
import com.erhu.erhu.core.designsystem.importer.ThemeImporter
import com.erhu.erhu.core.designsystem.skin.SkinManifest
import com.erhu.erhu.core.designsystem.theme.BuiltInThemes
import com.erhu.erhu.core.designsystem.theme.ThemeManifest
import com.erhu.erhu.core.model.CustomColorPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("TooGenericExceptionCaught", "LongParameterList")
class ThemeRepositoryImpl
    @Inject
    constructor(
        private val dataStore: DataStore<PlaybackStateProto>,
        private val themeImporter: ThemeImporter,
    ) : ThemeRepository {
        private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

        override val textDisplayPreferences = dataStore.data.map { proto ->
            com.erhu.erhu.core.model.TextDisplayPreferences(
                songTitles = !proto.hasMarqueeSongTitles() || proto.marqueeSongTitles,
                albumTitles = !proto.hasMarqueeAlbumTitles() || proto.marqueeAlbumTitles,
                artists = !proto.hasMarqueeArtists() || proto.marqueeArtists,
            )
        }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, com.erhu.erhu.core.model.TextDisplayPreferences())

        override val autoDownloadLyrics = dataStore.data.map { it.autoDownloadLyrics }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val portraitImmersiveMode = dataStore.data.map { it.portraitImmersiveMode }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val playlistLiveCoverOverride = dataStore.data.map { it.playlistLiveCoverOverride }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val useStarFavoriteIcon = dataStore.data.map { it.useStarFavoriteIcon }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val customColorsEnabled = dataStore.data.map { it.customColorsEnabled }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val customPillColor = dataStore.data.map { it.customPillColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val customIconColor = dataStore.data.map { it.customIconColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val savedCustomColors = dataStore.data.map { it.savedCustomColorsList }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

        override val savedTargetCustomColors =
            dataStore.data
                .map { proto -> proto.savedTargetCustomColorsMap.mapValues { it.value.colorsList } }
                .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyMap())

        override val customPrimaryFontColor = dataStore.data.map { it.customPrimaryFontColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val customSecondaryFontColor = dataStore.data.map { it.customSecondaryFontColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val nowPlayingPlainCards = dataStore.data.map { it.nowPlayingPlainCards }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val disableNowPlayingBlur = dataStore.data.map { it.disableNowPlayingBlur }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val disableLandscapeGlow = dataStore.data.map { it.disableLandscapeGlow }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val customNowPlayingCardColor = dataStore.data.map { it.customNowPlayingCardColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val customLyricsCardColor = dataStore.data.map { it.customLyricsCardColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val customNowPlayingBgColor = dataStore.data.map { it.customNowPlayingBgColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val glassTintEnabled = dataStore.data.map { it.glassTintEnabled }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val customAppBgColor = dataStore.data.map { it.customAppBgColor.takeIf { c -> c != 0 } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val overrideAppBgEnabled = dataStore.data.map { it.overrideAppBgEnabled }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val overrideNowPlayingBgEnabled = dataStore.data.map { it.overrideNowPlayingBgEnabled }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override val customColorPresets: StateFlow<List<CustomColorPreset>> =
            dataStore.data
                .map { proto -> proto.customColorPresetsList.map { it.toDomain() } }
                .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

        override val customFontsFolderUri = dataStore.data.map { it.customFontsFolderUri }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        override val customFontsFolderPath = dataStore.data.map { it.customFontsFolderPath }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        override val customPrimaryFontName = dataStore.data.map { it.customPrimaryFontName }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        override val customPrimaryFontPath = dataStore.data.map { it.customPrimaryFontPath }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        override val customSecondaryFontName = dataStore.data.map { it.customSecondaryFontName }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        override val customSecondaryFontPath = dataStore.data.map { it.customSecondaryFontPath }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "")

        val nowPlayingBackgroundFollowsTheme: StateFlow<Boolean> =
            dataStore.data
                .map { it.nowPlayingBackgroundFollowsTheme }
                .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

        override suspend fun setMarquee(field: com.erhu.erhu.core.model.MetadataTextField, enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { current ->
                val builder = current.toBuilder()
                when (field) {
                    com.erhu.erhu.core.model.MetadataTextField.SONG_TITLE -> builder.setMarqueeSongTitles(enabled)
                    com.erhu.erhu.core.model.MetadataTextField.ALBUM_TITLE -> builder.setMarqueeAlbumTitles(enabled)
                    com.erhu.erhu.core.model.MetadataTextField.ARTIST -> builder.setMarqueeArtists(enabled)
                }
                builder.build()
            }
            Unit
        }

        override suspend fun setAutoDownloadLyrics(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setAutoDownloadLyrics(enabled).build() }
            Unit
        }

        override suspend fun setPortraitImmersiveMode(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setPortraitImmersiveMode(enabled).build() }
            Unit
        }

        override suspend fun setPlaylistLiveCoverOverride(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setPlaylistLiveCoverOverride(enabled).build() }
            Unit
        }

        override suspend fun setUseStarFavoriteIcon(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setUseStarFavoriteIcon(enabled).build() }
            Unit
        }

        override suspend fun setCustomColorsEnabled(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomColorsEnabled(enabled).build() }
            Unit
        }

        override suspend fun setCustomPillColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomPillColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setCustomIconColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomIconColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun saveCustomColor(argb: Int): AppResult<Unit> = appResultOf {
            dataStore.updateData { proto ->
                val updated = listOf(argb) + proto.savedCustomColorsList.filter { it != argb }
                proto.toBuilder().clearSavedCustomColors().addAllSavedCustomColors(updated).build()
            }
            Unit
        }

        override suspend fun removeSavedCustomColor(argb: Int): AppResult<Unit> = appResultOf {
            dataStore.updateData { proto ->
                val updated = proto.savedCustomColorsList.filter { it != argb }
                proto.toBuilder().clearSavedCustomColors().addAllSavedCustomColors(updated).build()
            }
            Unit
        }

        override suspend fun saveCustomColor(targetKey: String, argb: Int): AppResult<Unit> = appResultOf {
            dataStore.updateData { proto ->
                val existing = proto.savedTargetCustomColorsMap[targetKey]?.colorsList.orEmpty()
                val updated = listOf(argb) + existing.filter { it != argb }
                val listProto =
                    com.erhu.erhu.core.datastore.proto.SavedColorListProto
                        .newBuilder()
                        .addAllColors(updated)
                        .build()
                proto.toBuilder().putSavedTargetCustomColors(targetKey, listProto).build()
            }
            Unit
        }

        override suspend fun removeSavedCustomColor(targetKey: String, argb: Int): AppResult<Unit> = appResultOf {
            dataStore.updateData { proto ->
                val existing = proto.savedTargetCustomColorsMap[targetKey]?.colorsList.orEmpty()
                val updated = existing.filter { it != argb }
                val listProto =
                    com.erhu.erhu.core.datastore.proto.SavedColorListProto
                        .newBuilder()
                        .addAllColors(updated)
                        .build()
                proto.toBuilder().putSavedTargetCustomColors(targetKey, listProto).build()
            }
            Unit
        }

        override suspend fun setCustomPrimaryFontColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomPrimaryFontColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setCustomSecondaryFontColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomSecondaryFontColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setNowPlayingPlainCards(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setNowPlayingPlainCards(enabled).build() }
            Unit
        }

        override suspend fun setDisableNowPlayingBlur(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setDisableNowPlayingBlur(enabled).build() }
            Unit
        }

        override suspend fun setDisableLandscapeGlow(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setDisableLandscapeGlow(enabled).build() }
            Unit
        }

        override suspend fun setCustomAppBgColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomAppBgColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setOverrideAppBgEnabled(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setOverrideAppBgEnabled(enabled).build() }
            Unit
        }

        override suspend fun setOverrideNowPlayingBgEnabled(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setOverrideNowPlayingBgEnabled(enabled).build() }
            Unit
        }

        override suspend fun saveCustomColorPreset(name: String): AppResult<CustomColorPreset> {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                return AppResult.Error(AppError.ValidationError("Preset name cannot be empty"))
            }
            return appResultOf {
                lateinit var saved: CustomColorPreset
                dataStore.updateData { current ->
                    saved =
                        CustomColorPreset(
                            id = UUID.randomUUID().toString(),
                            name = trimmed,
                            appBgColor = current.customAppBgColor.takeIf { it != 0 },
                            pillColor = current.customPillColor.takeIf { it != 0 },
                            iconColor = current.customIconColor.takeIf { it != 0 },
                            primaryFontColor = current.customPrimaryFontColor.takeIf { it != 0 },
                            secondaryFontColor = current.customSecondaryFontColor.takeIf { it != 0 },
                            nowPlayingCardColor = current.customNowPlayingCardColor.takeIf { it != 0 },
                            lyricsCardColor = current.customLyricsCardColor.takeIf { it != 0 },
                            nowPlayingBgColor = current.customNowPlayingBgColor.takeIf { it != 0 },
                            overrideAppBgEnabled = current.overrideAppBgEnabled,
                            overrideNowPlayingBgEnabled = current.overrideNowPlayingBgEnabled,
                        )
                    val updated = listOf(saved.toProto()) + current.customColorPresetsList
                    current
                        .toBuilder()
                        .clearCustomColorPresets()
                        .addAllCustomColorPresets(updated)
                        .build()
                }
                saved
            }
        }

        override suspend fun applyCustomColorPreset(presetId: String): AppResult<Unit> {
            var found = false
            val result =
                appResultOf {
                    dataStore.updateData { current ->
                        val preset = current.customColorPresetsList.firstOrNull { it.id == presetId }
                        if (preset == null) {
                            found = false
                            current
                        } else {
                            found = true
                            current
                                .toBuilder()
                                .setCustomColorsEnabled(true)
                                .setCustomAppBgColor(preset.appBgColor)
                                .setCustomPillColor(preset.pillColor)
                                .setCustomIconColor(preset.iconColor)
                                .setCustomPrimaryFontColor(preset.primaryFontColor)
                                .setCustomSecondaryFontColor(preset.secondaryFontColor)
                                .setCustomNowPlayingCardColor(preset.nowPlayingCardColor)
                                .setCustomLyricsCardColor(preset.lyricsCardColor)
                                .setCustomNowPlayingBgColor(preset.nowPlayingBgColor)
                                .setOverrideAppBgEnabled(preset.overrideAppBgEnabled)
                                .setOverrideNowPlayingBgEnabled(preset.overrideNowPlayingBgEnabled)
                                .build()
                        }
                    }
                    Unit
                }
            return if (result is AppResult.Success && !found) {
                AppResult.Error(AppError.ValidationError("Color preset not found"))
            } else {
                result
            }
        }

        override suspend fun renameCustomColorPreset(
            presetId: String,
            name: String,
        ): AppResult<Unit> {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                return AppResult.Error(AppError.ValidationError("Preset name cannot be empty"))
            }
            var found = false
            val result =
                appResultOf {
                    dataStore.updateData { current ->
                        val updated =
                            current.customColorPresetsList.map { preset ->
                                if (preset.id == presetId) {
                                    found = true
                                    preset.toBuilder().setName(trimmed).build()
                                } else {
                                    preset
                                }
                            }
                        if (!found) {
                            current
                        } else {
                            current
                                .toBuilder()
                                .clearCustomColorPresets()
                                .addAllCustomColorPresets(updated)
                                .build()
                        }
                    }
                    Unit
                }
            return if (result is AppResult.Success && !found) {
                AppResult.Error(AppError.ValidationError("Color preset not found"))
            } else {
                result
            }
        }

        override suspend fun deleteCustomColorPreset(presetId: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { current ->
                    val updated = current.customColorPresetsList.filterNot { it.id == presetId }
                    current
                        .toBuilder()
                        .clearCustomColorPresets()
                        .addAllCustomColorPresets(updated)
                        .build()
                }
                Unit
            }

        override suspend fun setCustomFontsFolder(
            uri: String,
            path: String,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setCustomFontsFolderUri(uri)
                        .setCustomFontsFolderPath(path)
                        .build()
                }
                Unit
            }

        override suspend fun setCustomPrimaryFont(
            name: String,
            path: String,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setCustomPrimaryFontName(name)
                        .setCustomPrimaryFontPath(path)
                        .build()
                }
                Unit
            }

        override suspend fun setCustomSecondaryFont(
            name: String,
            path: String,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setCustomSecondaryFontName(name)
                        .setCustomSecondaryFontPath(path)
                        .build()
                }
                Unit
            }

        override suspend fun setCustomNowPlayingCardColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomNowPlayingCardColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setCustomLyricsCardColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomLyricsCardColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setCustomNowPlayingBgColor(argb: Int?): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setCustomNowPlayingBgColor(argb ?: 0).build() }
            Unit
        }

        override suspend fun setGlassTintEnabled(enabled: Boolean): AppResult<Unit> = appResultOf {
            dataStore.updateData { it.toBuilder().setGlassTintEnabled(enabled).build() }
            Unit
        }

        suspend fun setNowPlayingBackgroundFollowsTheme(enabled: Boolean): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setNowPlayingBackgroundFollowsTheme(enabled).build() }
                Unit
            }

        private val _appThemeState = MutableStateFlow<ThemeManifest>(BuiltInThemes.DEFAULT_DARK)
        override val appThemeState: StateFlow<ThemeManifest> = _appThemeState.asStateFlow()

        private val _appThemeId = MutableStateFlow(BuiltInThemes.DEFAULT_DARK.id)
        override val appThemeId: StateFlow<String> = _appThemeId.asStateFlow()

        private val _glassEffectEnabled = MutableStateFlow(true)
        override val glassEffectEnabled: StateFlow<Boolean> = _glassEffectEnabled.asStateFlow()

        private val _appSkinState = MutableStateFlow<SkinManifest?>(null)
        override val appSkinState: StateFlow<SkinManifest?> = _appSkinState.asStateFlow()

        private val _widgetThemeState = MutableStateFlow<ThemeManifest>(BuiltInThemes.DEFAULT_DARK)
        override val widgetThemeState: StateFlow<ThemeManifest> = _widgetThemeState.asStateFlow()

        private val _widgetSkinState = MutableStateFlow<SkinManifest?>(null)
        override val widgetSkinState: StateFlow<SkinManifest?> = _widgetSkinState.asStateFlow()

        private val _libraryLayoutMode = MutableStateFlow("GRID")
        override val libraryLayoutMode: StateFlow<String> = _libraryLayoutMode.asStateFlow()

        private val _isRollbackFlagActive = MutableStateFlow(false)
        override val isRollbackFlagActive: StateFlow<Boolean> = _isRollbackFlagActive.asStateFlow()

        private val _customScanLocationUri = MutableStateFlow("")
        override val customScanLocationUri: StateFlow<String> = _customScanLocationUri.asStateFlow()

        private val _customScanLocationPath = MutableStateFlow("")
        override val customScanLocationPath: StateFlow<String> = _customScanLocationPath.asStateFlow()

        private val _isCustomScanLocationEnabled = MutableStateFlow(false)
        override val isCustomScanLocationEnabled: StateFlow<Boolean> = _isCustomScanLocationEnabled.asStateFlow()

        private val _scanLocationConfigured = MutableStateFlow(false)
        override val scanLocationConfigured: StateFlow<Boolean> = _scanLocationConfigured.asStateFlow()

        private val _defaultStartSection = MutableStateFlow("TRACKS")
        override val defaultStartSection: StateFlow<String> = _defaultStartSection.asStateFlow()

        override val vybeEnabled: StateFlow<Boolean?> =
            dataStore.data
                .map { it.vybeEnabledOrDefault() }
                .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val onboardingCompleted: StateFlow<Boolean?> =
            dataStore.data
                .map { it.onboardingCompleted }
                .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override val navigationSetup: StateFlow<NavigationSetup?> =
            dataStore.data
                .map {
                    NavigationSetup(
                        introductionCompleted = it.onboardingCompleted,
                        shortcuts = it.navigationQuickAccessList.toList(),
                        vybeEnabled = it.vybeEnabledOrDefault(),
                        defaultStartSection = it.defaultStartSection,
                    )
                }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

        override suspend fun saveNavigationQuickAccess(
            sections: List<String>,
            completeIntroduction: Boolean,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { current ->
                    current
                        .toBuilder()
                        .clearNavigationQuickAccess()
                        .addAllNavigationQuickAccess(sections)
                        .setOnboardingCompleted(current.onboardingCompleted || completeIntroduction)
                        .build()
                }
                Unit
            }

        override suspend fun completeOnboarding(): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setOnboardingCompleted(true).build() }
                Unit
            }

        override suspend fun setVybeEnabled(enabled: Boolean): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setVybeEnabled(enabled).build() }
                Unit
            }

        private val _metadataProvider = MutableStateFlow("")
        override val metadataProvider: StateFlow<String> = _metadataProvider.asStateFlow()

        private val _metadataFixAction = MutableStateFlow("")
        override val metadataFixAction: StateFlow<String> = _metadataFixAction.asStateFlow()

        private val _metadataConfidenceThreshold = MutableStateFlow(0f)
        override val metadataConfidenceThreshold: StateFlow<Float> = _metadataConfidenceThreshold.asStateFlow()

        private val _sidebarGlassyness = MutableStateFlow(0.85f)
        override val sidebarGlassyness: StateFlow<Float> = _sidebarGlassyness.asStateFlow()

        private val _uiGlassyness = MutableStateFlow(0.35f)
        override val uiGlassyness: StateFlow<Float> = _uiGlassyness.asStateFlow()

        private val _popupGlassOpacity = MutableStateFlow(DEFAULT_POPUP_GLASS_OPACITY)
        override val popupGlassOpacity: StateFlow<Float> = _popupGlassOpacity.asStateFlow()

        init {
            scope.launch {
                var proto = dataStore.data.first()
                proto.migratedThemeSelection()?.let { migrated ->
                    dataStore.updateData { it.migratedThemeSelection() ?: it }
                    proto = migrated
                }
                _glassEffectEnabled.value = if (proto.hasGlassEffectEnabled()) proto.glassEffectEnabled else true
                _libraryLayoutMode.value = proto.libraryLayoutMode.ifBlank { "GRID" }
                _isRollbackFlagActive.value = proto.themeRollbackFlag
                _customScanLocationUri.value = proto.customScanLocationUri
                _customScanLocationPath.value = proto.customScanLocationPath
                _isCustomScanLocationEnabled.value = proto.isCustomScanLocationEnabled
                _scanLocationConfigured.value = proto.scanLocationConfigured
                _defaultStartSection.value = proto.defaultStartSection.ifBlank { "TRACKS" }
                _metadataProvider.value = proto.metadataProvider
                _metadataFixAction.value = proto.metadataFixAction
                _metadataConfidenceThreshold.value = proto.metadataConfidenceThreshold
                _sidebarGlassyness.value = if (proto.sidebarGlassyness > 0f) proto.sidebarGlassyness else 0.85f
                _uiGlassyness.value = if (proto.uiGlassyness > 0f) proto.uiGlassyness else 0.35f
                _popupGlassOpacity.value = proto.popupGlassOpacityOrDefault()
                resolveTheme(proto.appThemeId.ifBlank { BuiltInThemes.DEFAULT_DARK.id }, isApp = true)
                resolveTheme(proto.widgetThemeId.ifBlank { BuiltInThemes.DEFAULT_DARK.id }, isApp = false)
            }
        }

        private fun resolveTheme(
            id: String,
            isApp: Boolean,
        ) {
            val resolved = BuiltInThemes.resolve(id)
            if (isApp) {
                _appThemeId.value = id
                _appThemeState.value = resolved.theme
                _appSkinState.value = resolved.skin
            } else {
                _widgetThemeState.value = resolved.theme
                _widgetSkinState.value = resolved.skin
            }
        }

        override suspend fun setAppTheme(themeId: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setAppThemeId(themeId).build() }
                resolveTheme(themeId, isApp = true)
            }

        override suspend fun setWidgetTheme(themeId: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setWidgetThemeId(themeId).build() }
                resolveTheme(themeId, isApp = false)
            }

        override suspend fun setLibraryLayoutMode(mode: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setLibraryLayoutMode(mode).build() }
                _libraryLayoutMode.value = mode
            }

        override suspend fun setGlassEffectEnabled(enabled: Boolean): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setGlassEffectEnabled(enabled).build() }
                _glassEffectEnabled.value = enabled
            }

        override suspend fun setSidebarGlassyness(value: Float): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setSidebarGlassyness(value).build() }
                _sidebarGlassyness.value = value
            }

        override suspend fun setUiGlassyness(value: Float): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setUiGlassyness(value).build() }
                _uiGlassyness.value = value
            }

        override suspend fun setPopupGlassOpacity(value: Float): AppResult<Unit> =
            appResultOf {
                val opacity = value.normalizedPopupGlassOpacity()
                _popupGlassOpacity.value = opacity
                dataStore.updateData { it.toBuilder().setPopupGlassOpacity(opacity).build() }
            }

        override suspend fun setDefaultStartSection(section: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setDefaultStartSection(section).build() }
                _defaultStartSection.value = section
            }

        override suspend fun setMetadataProvider(provider: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setMetadataProvider(provider).build() }
                _metadataProvider.value = provider
            }

        override suspend fun setMetadataFixAction(action: String): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setMetadataFixAction(action).build() }
                _metadataFixAction.value = action
            }

        override suspend fun setMetadataConfidenceThreshold(threshold: Float): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setMetadataConfidenceThreshold(threshold).build() }
                _metadataConfidenceThreshold.value = threshold
            }

        override suspend fun setCustomScanLocation(
            uri: String,
            path: String,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setCustomScanLocationUri(uri)
                        .setCustomScanLocationPath(path)
                        .setIsCustomScanLocationEnabled(true)
                        .setScanLocationConfigured(true)
                        .build()
                }
                _customScanLocationUri.value = uri
                _customScanLocationPath.value = path
                _isCustomScanLocationEnabled.value = true
                _scanLocationConfigured.value = true
            }

        override suspend fun setScanEntireDevice(): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setIsCustomScanLocationEnabled(false)
                        .setScanLocationConfigured(true)
                        .build()
                }
                _isCustomScanLocationEnabled.value = false
                _scanLocationConfigured.value = true
            }

        override suspend fun importPackage(inputStream: InputStream): AppResult<ImportedThemeResult> =
            themeImporter.importPackage(inputStream)

        override suspend fun acknowledgeRollback(): AppResult<Unit> =
            appResultOf {
                dataStore.updateData { it.toBuilder().setThemeRollbackFlag(false).build() }
                _isRollbackFlagActive.value = false
            }

        override suspend fun recordVerifiedStableTheme(
            themeId: String,
            checksum: String,
        ): AppResult<Unit> =
            appResultOf {
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setLastVerifiedStableThemeId(themeId)
                        .setLastVerifiedStableChecksum(checksum)
                        .build()
                }
            }

        override suspend fun triggerRollback(reason: String): AppResult<Unit> =
            appResultOf {
                val lastStable =
                    dataStore.data
                        .first()
                        .lastVerifiedStableThemeId
                        .ifBlank { BuiltInThemes.SYSTEM_DEFAULT_ID }
                dataStore.updateData {
                    it
                        .toBuilder()
                        .setAppThemeId(lastStable)
                        .setThemeRollbackFlag(true)
                        .build()
                }
                resolveTheme(lastStable, isApp = true)
                _isRollbackFlagActive.value = true
            }
    }
