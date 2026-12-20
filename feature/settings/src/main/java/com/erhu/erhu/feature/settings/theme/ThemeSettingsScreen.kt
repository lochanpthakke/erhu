package com.erhu.erhu.feature.settings.theme

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Color as AndroidColor
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.designsystem.component.RoundedStarOutline
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.BuiltInThemes
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.LocalCustomColors
import com.erhu.erhu.core.designsystem.theme.PopupGlassSurface
import com.erhu.erhu.core.designsystem.theme.ThemeManifest
import com.erhu.erhu.core.model.CustomColorPreset
import com.erhu.erhu.feature.settings.component.SettingsChoiceRow
import com.erhu.erhu.feature.settings.component.SettingsGroup
import com.erhu.erhu.feature.settings.component.SettingsIcon
import com.erhu.erhu.feature.settings.component.SettingsNavigationRow
import com.erhu.erhu.feature.settings.component.SettingsPage
import com.erhu.erhu.feature.settings.component.SettingsSection
import com.erhu.erhu.feature.settings.component.SettingsSwitchRow
import com.erhu.erhu.core.common.R as CommonR

/** Theme preview swatch: the theme's background with its accent in the middle. */
private val SWATCH_SIZE = 36.dp

/** Displays localized feedback when a theme JSON import succeeds or fails. */
@Composable
private fun ImportMessageEffect(
    importMessage: ThemeImportMessage?,
    snackbarHostState: SnackbarHostState,
    onConsumed: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(importMessage) {
        importMessage?.let { message ->
            val localizedContext = AppLocaleManager.localizedContext(context)
            val text =
                when (message) {
                    is ThemeImportMessage.Success ->
                        localizedContext.getString(CommonR.string.theme_import_success, message.themeName)
                    is ThemeImportMessage.Failure ->
                        localizedContext.getString(CommonR.string.theme_import_failed, message.reason)
                }
            snackbarHostState.showSnackbar(text)
            onConsumed()
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
fun ThemeSettingsScreen(
    viewModel: ThemeViewModel,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = AppLocaleManager.activeLocale(context)
    val currentAppThemeId by viewModel.appThemeId.collectAsState()
    val glassEffectEnabled by viewModel.glassEffectEnabled.collectAsState()
    val useStarFavoriteIcon by viewModel.useStarFavoriteIcon.collectAsState()
    val popupGlassOpacity by viewModel.popupGlassOpacity.collectAsState()
    val currentAppSkin by viewModel.appSkin.collectAsState()
    val currentWidgetTheme by viewModel.widgetTheme.collectAsState()
    val libraryLayout by viewModel.libraryLayout.collectAsState()
    val isRollbackActive by viewModel.isRollbackActive.collectAsState()
    val importMessage by viewModel.importMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    val fileLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            uri?.let {
                val inputStream = context.contentResolver.openInputStream(it)
                if (inputStream != null) {
                    viewModel.importPackage(inputStream)
                }
            }
        }

    ImportMessageEffect(
        importMessage = importMessage,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearImportMessage,
    )

    if (isRollbackActive) {
        ThemeRollbackDialog(onDismiss = { viewModel.acknowledgeRollback() })
    }

    SettingsPage(
        title = title,
        navigation = TopBarNavigation.Detail(onBack),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) {
        SettingsSection(title = stringResource(CommonR.string.theme_section_app_theme)) {
            SettingsGroup(selectable = true) {
                row {
                    SettingsChoiceRow(
                        title = stringResource(CommonR.string.theme_system_default_title),
                        summary = stringResource(CommonR.string.theme_system_default_summary),
                        selected = currentAppSkin == null && currentAppThemeId == BuiltInThemes.SYSTEM_DEFAULT_ID,
                        onClick = { viewModel.selectAppTheme(BuiltInThemes.SYSTEM_DEFAULT_ID) },
                        leading = { SystemThemeSwatch(light = BuiltInThemes.DEFAULT_LIGHT, dark = BuiltInThemes.DEFAULT_DARK) },
                    )
                }
                BuiltInThemes.ALL_BUILT_IN_THEMES.forEach { theme ->
                    row {
                        SettingsChoiceRow(
                            title = localizedThemeName(theme),
                            summary = themeSummary(theme),
                            selected = currentAppSkin == null && currentAppThemeId == theme.id,
                            onClick = { viewModel.selectAppTheme(theme.id) },
                            leading = { ThemeSwatch(theme) },
                        )
                    }
                }
                BuiltInThemes.ALL_BUILT_IN_SKINS.forEach { skin ->
                    row {
                        SettingsChoiceRow(
                            title = skin.name,
                            summary = stringResource(CommonR.string.theme_skin_vst_summary),
                            selected = currentAppSkin?.id == skin.id,
                            onClick = { viewModel.selectAppTheme(skin.id) },
                        )
                    }
                }
            }
        }

        val customFontsFolderUri by viewModel.customFontsFolderUri.collectAsState()
        val customFontsFolderPath by viewModel.customFontsFolderPath.collectAsState()
        val customPrimaryFontName by viewModel.customPrimaryFontName.collectAsState()
        val customSecondaryFontName by viewModel.customSecondaryFontName.collectAsState()
        val coroutineScope = rememberCoroutineScope()
        var activeFontSlot by remember { mutableStateOf<FontSlot?>(null) }
        var discoveredFonts by remember { mutableStateOf<List<FontEntry>>(emptyList()) }
        var isScanningFonts by remember { mutableStateOf(false) }

        val fontsFolderLauncher =
            rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree(),
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val displayPath = formatFontsFolderDisplayName(context, uri)
                    viewModel.setCustomFontsFolder(uri.toString(), displayPath)
                }
            }

        LaunchedEffect(activeFontSlot, customFontsFolderUri) {
            if (activeFontSlot != null && customFontsFolderUri.isNotBlank()) {
                isScanningFonts = true
                discoveredFonts = scanFontsFolder(context, Uri.parse(customFontsFolderUri))
                isScanningFonts = false
            } else if (activeFontSlot == null) {
                discoveredFonts = emptyList()
                isScanningFonts = false
            }
        }

        SettingsSection(title = "Fonts") {
            SettingsGroup {
                row {
                    SettingsNavigationRow(
                        title = "Fonts folder",
                        summary =
                            customFontsFolderPath.ifBlank {
                                "Select a folder containing .ttf or .otf fonts"
                            },
                        icon = Icons.Default.FolderOpen,
                        onClick = { fontsFolderLauncher.launch(null) },
                    )
                }
                row {
                    SettingsNavigationRow(
                        title = "Primary font",
                        summary = customPrimaryFontName.ifBlank { "System default" },
                        icon = Icons.Default.FontDownload,
                        onClick = { activeFontSlot = FontSlot.PRIMARY },
                    )
                }
                row {
                    SettingsNavigationRow(
                        title = "Secondary font",
                        summary = customSecondaryFontName.ifBlank { "System default" },
                        icon = Icons.Default.FontDownload,
                        onClick = { activeFontSlot = FontSlot.SECONDARY },
                    )
                }
            }
        }

        activeFontSlot?.let { slot ->
            val currentName =
                when (slot) {
                    FontSlot.PRIMARY -> customPrimaryFontName
                    FontSlot.SECONDARY -> customSecondaryFontName
                }
            FontPickerDialog(
                title = if (slot == FontSlot.PRIMARY) "Primary font" else "Secondary font",
                hasFolder = customFontsFolderUri.isNotBlank(),
                isLoading = isScanningFonts,
                fonts = discoveredFonts,
                selectedFontName = currentName,
                onSelectDefault = {
                    coroutineScope.launch {
                        clearAppliedFont(context, slot)
                        when (slot) {
                            FontSlot.PRIMARY -> viewModel.setCustomPrimaryFont("", "")
                            FontSlot.SECONDARY -> viewModel.setCustomSecondaryFont("", "")
                        }
                        activeFontSlot = null
                    }
                },
                onSelectFont = { entry ->
                    coroutineScope.launch {
                        val copiedPath = copyFontToAppStorage(context, entry.uri, slot, entry.extension)
                        if (copiedPath != null) {
                            when (slot) {
                                FontSlot.PRIMARY -> viewModel.setCustomPrimaryFont(entry.displayName, copiedPath)
                                FontSlot.SECONDARY -> viewModel.setCustomSecondaryFont(entry.displayName, copiedPath)
                            }
                        } else {
                            snackbarHostState.showSnackbar("Could not apply font: ${entry.displayName}")
                        }
                        activeFontSlot = null
                    }
                },
                onDismiss = { activeFontSlot = null },
            )
        }

        val sidebarGlassyness by viewModel.sidebarGlassyness.collectAsState()
        val glassTintEnabled by viewModel.glassTintEnabled.collectAsState()
        val nowPlayingPlainCards by viewModel.nowPlayingPlainCards.collectAsState()
        val disableNowPlayingBlur by viewModel.disableNowPlayingBlur.collectAsState()
        val disableLandscapeGlow by viewModel.disableLandscapeGlow.collectAsState()
        val customColorsEnabled by viewModel.customColorsEnabled.collectAsState()
        val customPillColor by viewModel.customPillColor.collectAsState()
        val customIconColor by viewModel.customIconColor.collectAsState()
        val customPrimaryFontColor by viewModel.customPrimaryFontColor.collectAsState()
        val customSecondaryFontColor by viewModel.customSecondaryFontColor.collectAsState()
        val customNowPlayingCardColor by viewModel.customNowPlayingCardColor.collectAsState()
        val customLyricsCardColor by viewModel.customLyricsCardColor.collectAsState()
        val customNowPlayingBgColor by viewModel.customNowPlayingBgColor.collectAsState()
        val customAppBgColor by viewModel.customAppBgColor.collectAsState()
        val overrideAppBgEnabled by viewModel.overrideAppBgEnabled.collectAsState()
        val overrideNowPlayingBgEnabled by viewModel.overrideNowPlayingBgEnabled.collectAsState()
        val customColorPresets by viewModel.customColorPresets.collectAsState()
        val savedTargetCustomColors by viewModel.savedTargetCustomColors.collectAsState()
        var activeColorTarget by remember { mutableStateOf<CustomColorTarget?>(null) }
        var showSavePresetDialog by remember { mutableStateOf(false) }
        var renamingPreset by remember { mutableStateOf<CustomColorPreset?>(null) }
        var deletingPreset by remember { mutableStateOf<CustomColorPreset?>(null) }

        val glassSupported = ErhuGlass.isSupported
        val effectiveGlassEnabled = glassEffectEnabled && glassSupported

        SettingsSection(title = stringResource(CommonR.string.theme_section_material)) {
            SettingsGroup {
                row {
                    SettingsSwitchRow(
                        title = stringResource(CommonR.string.theme_glass_effect_title),
                        summary =
                            if (glassSupported) {
                                stringResource(CommonR.string.theme_glass_effect_summary)
                            } else {
                                "Glass effect is only for Android 12+"
                            },
                        icon = Icons.Default.AutoAwesome,
                        checked = effectiveGlassEnabled,
                        onCheckedChange = viewModel::setGlassEffectEnabled,
                        enabled = glassSupported,
                    )
                }
                row {
                    val glassTintAvailable = effectiveGlassEnabled || !nowPlayingPlainCards
                    val isDominantTheme = currentAppSkin == null && currentAppThemeId == BuiltInThemes.DOMINANT_COLOR_ID
                    SettingsSwitchRow(
                        title = "Glass tint",
                        summary =
                            when {
                                !glassTintAvailable -> "Option not available when Plain cards is on and Glass Effect is off"
                                isDominantTheme && !customColorsEnabled -> "Tint glass surfaces with the Dominant Color artwork"
                                else -> "Tint glass surfaces with your custom pill color"
                            },
                        icon = Icons.Default.ColorLens,
                        checked = glassTintEnabled && glassTintAvailable,
                        onCheckedChange = viewModel::setGlassTintEnabled,
                        enabled = glassTintAvailable,
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Plain cards",
                        summary = "Solid color cards in Now Playing",
                        icon = Icons.Default.Palette,
                        checked = nowPlayingPlainCards,
                        onCheckedChange = viewModel::setNowPlayingPlainCards,
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Disable blur background",
                        summary = "Replace blurred Now Playing background with a solid color",
                        icon = Icons.Default.ColorLens,
                        checked = disableNowPlayingBlur,
                        onCheckedChange = viewModel::setDisableNowPlayingBlur,
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Disable glow",
                        summary = "Remove glow effects in landscape mode",
                        icon = Icons.Default.AutoAwesome,
                        checked = disableLandscapeGlow,
                        onCheckedChange = viewModel::setDisableLandscapeGlow,
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Star icon for favorites",
                        summary = "Replace heart icons with rounded stars across the app",
                        icon = RoundedStarOutline,
                        checked = useStarFavoriteIcon,
                        onCheckedChange = viewModel::setUseStarFavoriteIcon,
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Set custom colors",
                        summary =
                            if (effectiveGlassEnabled && glassTintEnabled) {
                                "Tint glass pills as a colored film and customize cards, fonts & icons"
                            } else {
                                "Use custom colors for pills, cards, fonts, and icons"
                            },
                        icon = Icons.Default.Palette,
                        checked = customColorsEnabled,
                        onCheckedChange = viewModel::setCustomColorsEnabled,
                    )
                }
                row {
                    CustomColorPresetsGallery(
                        presets = customColorPresets,
                        customColorsEnabled = customColorsEnabled,
                        appBgColor = customAppBgColor,
                        pillColor = customPillColor,
                        iconColor = customIconColor,
                        primaryFontColor = customPrimaryFontColor,
                        secondaryFontColor = customSecondaryFontColor,
                        nowPlayingCardColor = customNowPlayingCardColor,
                        lyricsCardColor = customLyricsCardColor,
                        nowPlayingBgColor = customNowPlayingBgColor,
                        overrideAppBgEnabled = overrideAppBgEnabled,
                        overrideNowPlayingBgEnabled = overrideNowPlayingBgEnabled,
                        onSaveClick = { showSavePresetDialog = true },
                        onApplyPreset = { preset ->
                            coroutineScope.launch {
                                when (val result = viewModel.applyCustomColorPreset(preset.id)) {
                                    is AppResult.Success ->
                                        snackbarHostState.showSnackbar("Applied \"${preset.name}\"")
                                    is AppResult.Error ->
                                        snackbarHostState.showSnackbar(result.error.message)
                                }
                            }
                        },
                        onRenamePreset = { preset -> renamingPreset = preset },
                        onDeletePreset = { preset -> deletingPreset = preset },
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Override app background",
                        summary =
                            if (customColorsEnabled) {
                                "Use a custom background instead of the active theme's background"
                            } else {
                                "Option not available when Set custom colors is off"
                            },
                        icon = Icons.Default.Palette,
                        checked = overrideAppBgEnabled && customColorsEnabled,
                        onCheckedChange = viewModel::setOverrideAppBgEnabled,
                        enabled = customColorsEnabled,
                    )
                }
                row {
                    CustomColorRow(
                        title = "App Background",
                        summary =
                            when {
                                overrideAppBgEnabled && customColorsEnabled -> "Base background color across the entire app"
                                customColorsEnabled -> "Option not available when Override app background is off"
                                else -> "Enable \"Override app background\" to customize"
                            },
                        colorArgb = customAppBgColor,
                        enabled = customColorsEnabled && overrideAppBgEnabled,
                        onClick = { activeColorTarget = CustomColorTarget.APP_BG },
                    )
                }
                val isDominantTheme = currentAppSkin == null && currentAppThemeId == BuiltInThemes.DOMINANT_COLOR_ID
                val automaticColorNotice = "Option not available when Dominant Color is selected"
                row {
                    val glassTintOffBlocksPillColor = effectiveGlassEnabled && !glassTintEnabled
                    CustomColorRow(
                        title = "Pills & Glass Tint",
                        summary =
                            when {
                                glassTintOffBlocksPillColor -> "Option not available when Glass tint is off"
                                else -> "Fill or glass tint for navigation and player pills"
                            },
                        colorArgb = customPillColor,
                        enabled = customColorsEnabled && !glassTintOffBlocksPillColor,
                        onClick = { activeColorTarget = CustomColorTarget.PILL },
                    )
                }
                row {
                    CustomColorRow(
                        title = "Icons & Accents",
                        summary =
                            if (isDominantTheme) {
                                automaticColorNotice
                            } else {
                                "Playback controls, switches, and accent icons"
                            },
                        colorArgb = customIconColor,
                        enabled = customColorsEnabled && !isDominantTheme,
                        onClick = { activeColorTarget = CustomColorTarget.ICON },
                    )
                }
                row {
                    CustomColorRow(
                        title = "Primary Text",
                        summary =
                            if (isDominantTheme) {
                                automaticColorNotice
                            } else {
                                "Song titles, headings, and main labels"
                            },
                        colorArgb = customPrimaryFontColor,
                        enabled = customColorsEnabled && !isDominantTheme,
                        onClick = { activeColorTarget = CustomColorTarget.PRIMARY_FONT },
                    )
                }
                row {
                    CustomColorRow(
                        title = "Secondary Text",
                        summary =
                            if (isDominantTheme) {
                                automaticColorNotice
                            } else {
                                "Artist names, subtitles, and descriptions"
                            },
                        colorArgb = customSecondaryFontColor,
                        enabled = customColorsEnabled && !isDominantTheme,
                        onClick = { activeColorTarget = CustomColorTarget.SECONDARY_FONT },
                    )
                }
                row {
                    CustomColorRow(
                        title = "Now Playing Card",
                        summary =
                            if (nowPlayingPlainCards) {
                                "Solid fill for the Now Playing album card"
                            } else {
                                "Colored glass tint for the Now Playing album card"
                            },
                        colorArgb = customNowPlayingCardColor,
                        enabled = customColorsEnabled,
                        onClick = { activeColorTarget = CustomColorTarget.NOW_PLAYING_CARD },
                    )
                }
                row {
                    CustomColorRow(
                        title = "Lyrics Card",
                        summary =
                            when {
                                isDominantTheme -> automaticColorNotice
                                nowPlayingPlainCards -> "Solid fill for the Now Playing lyrics card"
                                else -> "Colored glass tint for the Now Playing lyrics card"
                            },
                        colorArgb = customLyricsCardColor,
                        enabled = customColorsEnabled && !isDominantTheme,
                        onClick = { activeColorTarget = CustomColorTarget.LYRICS_CARD },
                    )
                }
                row {
                    SettingsSwitchRow(
                        title = "Override Now Playing background",
                        summary =
                            when {
                                !customColorsEnabled -> "Option not available when Set custom colors is off"
                                !isDominantTheme -> "Option not available when Dominant Color is off"
                                else -> "Use a custom Now Playing background instead of dominant color"
                            },
                        icon = Icons.Default.Palette,
                        checked = overrideNowPlayingBgEnabled && customColorsEnabled && isDominantTheme,
                        onCheckedChange = viewModel::setOverrideNowPlayingBgEnabled,
                        enabled = customColorsEnabled && isDominantTheme,
                    )
                }
                row {
                    val nowPlayingBgEnabled =
                        customColorsEnabled &&
                            if (isDominantTheme) overrideNowPlayingBgEnabled else disableNowPlayingBlur
                    CustomColorRow(
                        title = "Now Playing Background",
                        summary =
                            when {
                                nowPlayingBgEnabled -> "Solid background color for Now Playing"
                                isDominantTheme && customColorsEnabled ->
                                    "Option not available when Override Now Playing background is off"
                                isDominantTheme -> "Enable \"Override Now Playing background\" to customize"
                                customColorsEnabled -> "Option not available when Disable blur background is off"
                                else -> "Enable \"Disable blur background\" to customize"
                            },
                        colorArgb = customNowPlayingBgColor,
                        enabled = nowPlayingBgEnabled,
                        onClick = { activeColorTarget = CustomColorTarget.NOW_PLAYING_BG },
                    )
                }
            }
        }

        if (showSavePresetDialog) {
            val previewColors =
                listOfNotNull(
                    customAppBgColor,
                    customPillColor,
                    customIconColor,
                    customPrimaryFontColor,
                    customSecondaryFontColor,
                    customNowPlayingCardColor,
                    customLyricsCardColor,
                    customNowPlayingBgColor,
                )
            SaveColorPresetDialog(
                title = "Save color preset",
                previewColors = previewColors,
                onDismiss = { showSavePresetDialog = false },
                onSave = { name ->
                    showSavePresetDialog = false
                    coroutineScope.launch {
                        when (val result = viewModel.saveCustomColorPreset(name)) {
                            is AppResult.Success ->
                                snackbarHostState.showSnackbar("Saved preset \"${result.data.name}\"")
                            is AppResult.Error ->
                                snackbarHostState.showSnackbar(result.error.message)
                        }
                    }
                },
            )
        }

        renamingPreset?.let { preset ->
            SaveColorPresetDialog(
                title = "Rename preset",
                initialName = preset.name,
                previewColors = preset.definedColors(),
                confirmLabel = "Rename",
                onDismiss = { renamingPreset = null },
                onSave = { newName ->
                    renamingPreset = null
                    coroutineScope.launch {
                        when (val result = viewModel.renameCustomColorPreset(preset.id, newName)) {
                            is AppResult.Success ->
                                snackbarHostState.showSnackbar("Renamed to \"${newName.trim()}\"")
                            is AppResult.Error ->
                                snackbarHostState.showSnackbar(result.error.message)
                        }
                    }
                },
            )
        }

        deletingPreset?.let { preset ->
            DeleteColorPresetDialog(
                presetName = preset.name,
                onDismiss = { deletingPreset = null },
                onConfirm = {
                    deletingPreset = null
                    coroutineScope.launch {
                        when (val result = viewModel.deleteCustomColorPreset(preset.id)) {
                            is AppResult.Success ->
                                snackbarHostState.showSnackbar("Deleted \"${preset.name}\"")
                            is AppResult.Error ->
                                snackbarHostState.showSnackbar(result.error.message)
                        }
                    }
                },
            )
        }

        activeColorTarget?.let { target ->
            val currentArgb =
                when (target) {
                    CustomColorTarget.APP_BG -> customAppBgColor
                    CustomColorTarget.PILL -> customPillColor
                    CustomColorTarget.ICON -> customIconColor
                    CustomColorTarget.PRIMARY_FONT -> customPrimaryFontColor
                    CustomColorTarget.SECONDARY_FONT -> customSecondaryFontColor
                    CustomColorTarget.NOW_PLAYING_CARD -> customNowPlayingCardColor
                    CustomColorTarget.LYRICS_CARD -> customLyricsCardColor
                    CustomColorTarget.NOW_PLAYING_BG -> customNowPlayingBgColor
                }
            val dialogTitle =
                when (target) {
                    CustomColorTarget.APP_BG -> "App Background"
                    CustomColorTarget.PILL -> "Pills & Glass Tint"
                    CustomColorTarget.ICON -> "Icons & Accents"
                    CustomColorTarget.PRIMARY_FONT -> "Primary Text"
                    CustomColorTarget.SECONDARY_FONT -> "Secondary Text"
                    CustomColorTarget.NOW_PLAYING_CARD -> "Now Playing Card"
                    CustomColorTarget.LYRICS_CARD -> "Lyrics Card"
                    CustomColorTarget.NOW_PLAYING_BG -> "Now Playing Background"
                }
            val pinnedColors =
                if (target == CustomColorTarget.APP_BG) {
                    listOf(
                        BuiltInThemes.DEFAULT_DARK.colors.getBackgroundColor().toArgb(),
                        BuiltInThemes.DEFAULT_LIGHT.colors.getBackgroundColor().toArgb(),
                    )
                } else {
                    emptyList()
                }
            CustomColorPickerDialog(
                title = dialogTitle,
                initialArgb = currentArgb ?: MaterialTheme.colorScheme.primary.toArgb(),
                pinnedColors = pinnedColors,
                savedColors = savedTargetCustomColors[target.name].orEmpty(),
                onSaveColor = { argb ->
                    if (argb !in pinnedColors) {
                        viewModel.saveCustomColor(target.name, argb)
                    }
                },
                onRemoveSavedColor = { argb -> viewModel.removeSavedCustomColor(target.name, argb) },
                onReset = {
                    when (target) {
                        CustomColorTarget.APP_BG -> viewModel.setCustomAppBgColor(null)
                        CustomColorTarget.PILL -> viewModel.setCustomPillColor(null)
                        CustomColorTarget.ICON -> viewModel.setCustomIconColor(null)
                        CustomColorTarget.PRIMARY_FONT -> viewModel.setCustomPrimaryFontColor(null)
                        CustomColorTarget.SECONDARY_FONT -> viewModel.setCustomSecondaryFontColor(null)
                        CustomColorTarget.NOW_PLAYING_CARD -> viewModel.setCustomNowPlayingCardColor(null)
                        CustomColorTarget.LYRICS_CARD -> viewModel.setCustomLyricsCardColor(null)
                        CustomColorTarget.NOW_PLAYING_BG -> viewModel.setCustomNowPlayingBgColor(null)
                    }
                    activeColorTarget = null
                },
                onDismiss = { activeColorTarget = null },
                onConfirm = { chosenArgb ->
                    when (target) {
                        CustomColorTarget.APP_BG -> viewModel.setCustomAppBgColor(chosenArgb)
                        CustomColorTarget.PILL -> viewModel.setCustomPillColor(chosenArgb)
                        CustomColorTarget.ICON -> viewModel.setCustomIconColor(chosenArgb)
                        CustomColorTarget.PRIMARY_FONT -> viewModel.setCustomPrimaryFontColor(chosenArgb)
                        CustomColorTarget.SECONDARY_FONT -> viewModel.setCustomSecondaryFontColor(chosenArgb)
                        CustomColorTarget.NOW_PLAYING_CARD -> viewModel.setCustomNowPlayingCardColor(chosenArgb)
                        CustomColorTarget.LYRICS_CARD -> viewModel.setCustomLyricsCardColor(chosenArgb)
                        CustomColorTarget.NOW_PLAYING_BG -> viewModel.setCustomNowPlayingBgColor(chosenArgb)
                    }
                    activeColorTarget = null
                },
            )
        }

        if (effectiveGlassEnabled || !glassSupported) {
            PopupGlassControls(
                opacity = popupGlassOpacity,
                onOpacityChange = viewModel::setPopupGlassOpacity,
                enabled = effectiveGlassEnabled,
            )
        }

        if (effectiveGlassEnabled) {
            SettingsSection(
                title = stringResource(CommonR.string.theme_glass_frostiness_title),
                footer = stringResource(CommonR.string.theme_glass_frostiness_footer),
            ) {
                SettingsGroup {
                    row {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Spacing.md),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        CommonR.string.theme_sidebar_frostiness_label,
                                        LocaleFormatters.formatPercent(sidebarGlassyness.toDouble(), locale),
                                    ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text =
                                    stringResource(
                                        CommonR.string.theme_sidebar_frostiness_scale,
                                        LocaleFormatters.formatPercentInt(0, locale),
                                        LocaleFormatters.formatPercentInt(100, locale),
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val activeColor = MaterialTheme.colorScheme.primary
                            val inactiveColor = MaterialTheme.colorScheme.outlineVariant
                            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                            Slider(
                                value = sidebarGlassyness,
                                onValueChange = viewModel::setSidebarGlassyness,
                                valueRange = 0f..1f,
                                thumb = { Box(Modifier.size(12.dp).background(activeColor, CircleShape)) },
                                track = { state ->
                                    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                                        val y = size.height / 2
                                        drawLine(inactiveColor, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                                        val start = if (rtl) size.width else 0f
                                        val end = if (rtl) size.width * (1f - state.value) else size.width * state.value
                                        drawLine(activeColor, Offset(start, y), Offset(end, y), size.height, StrokeCap.Round)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        SettingsSection(title = stringResource(CommonR.string.theme_library_view_mode_title)) {
            SettingsGroup(selectable = true) {
                listOf(
                    Triple("GRID", CommonR.string.theme_view_mode_grid, Icons.Default.GridView),
                    Triple("LIST", CommonR.string.theme_view_mode_list, Icons.AutoMirrored.Filled.ViewList),
                    Triple("DRAWER", CommonR.string.theme_view_mode_drawer, Icons.Default.Menu),
                ).forEach { (mode, labelRes, icon) ->
                    row {
                        SettingsChoiceRow(
                            title = stringResource(labelRes),
                            selected = libraryLayout == mode,
                            onClick = { viewModel.selectLibraryLayout(mode) },
                            leading = { SettingsIcon(icon) },
                        )
                    }
                }
            }
        }

        SettingsSection(title = stringResource(CommonR.string.theme_widget_section_title)) {
            SettingsGroup(selectable = true) {
                BuiltInThemes.ALL_BUILT_IN_THEMES.forEach { theme ->
                    row {
                        SettingsChoiceRow(
                            title = localizedThemeName(theme),
                            selected = currentWidgetTheme.id == theme.id,
                            onClick = { viewModel.selectWidgetTheme(theme.id) },
                            leading = { ThemeSwatch(theme) },
                        )
                    }
                }
            }
        }

        SettingsSection(title = stringResource(CommonR.string.theme_custom_packages_title)) {
            SettingsGroup {
                row {
                    SettingsNavigationRow(
                        title = stringResource(CommonR.string.theme_import_package_title),
                        summary = stringResource(CommonR.string.theme_import_package_summary),
                        icon = Icons.Default.FileUpload,
                        onClick = { fileLauncher.launch("*/*") },
                    )
                }
            }
        }
    }
}

@Composable
private fun FontPickerDialog(
    title: String,
    hasFolder: Boolean,
    isLoading: Boolean,
    fonts: List<FontEntry>,
    selectedFontName: String,
    onSelectDefault: () -> Unit,
    onSelectFont: (FontEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val previewCache = remember(fonts) { mutableStateMapOf<String, FontFamily?>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        PopupGlassSurface(
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(0.92f),
            shape = RoundedCornerShape(28.dp),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)

                when {
                    isLoading -> {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(200.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 440.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            item(key = "system_default") {
                                FontPreviewRow(
                                    name = "System default",
                                    fontFamily = FontFamily.Default,
                                    selected = selectedFontName.isBlank(),
                                    onClick = onSelectDefault,
                                )
                            }

                            if (!hasFolder) {
                                item(key = "no_folder_hint") {
                                    Text(
                                        text = "Select a fonts folder first to see your custom fonts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                                    )
                                }
                            } else if (fonts.isEmpty()) {
                                item(key = "empty_folder_hint") {
                                    Text(
                                        text = "No .ttf or .otf fonts found in the selected folder.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                                    )
                                }
                            } else {
                                items(fonts, key = { it.uri.toString() }) { entry ->
                                    val key = entry.uri.toString()
                                    LaunchedEffect(key) {
                                        if (!previewCache.containsKey(key)) {
                                            previewCache[key] = loadPreviewFontFamily(context, entry.uri)
                                        }
                                    }
                                    val previewFamily = previewCache[key] ?: FontFamily.Default
                                    FontPreviewRow(
                                        name = entry.displayName,
                                        fontFamily = previewFamily,
                                        selected = selectedFontName == entry.displayName,
                                        onClick = { onSelectFont(entry) },
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun FontPreviewRow(
    name: String,
    fontFamily: FontFamily,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val bgColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
        }
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = shape)
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = name,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "erhu",
            fontFamily = fontFamily,
            fontSize = 32.sp,
            lineHeight = 38.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun localizedThemeName(theme: ThemeManifest): String =
    when (theme.id) {
        BuiltInThemes.DEFAULT_LIGHT.id -> stringResource(CommonR.string.theme_name_light)
        BuiltInThemes.DEFAULT_DARK.id -> stringResource(CommonR.string.theme_name_dark)
        BuiltInThemes.DOMINANT_COLOR_ID -> stringResource(CommonR.string.theme_name_dominant_color)
        else -> theme.name
    }

@Composable
private fun themeSummary(theme: ThemeManifest): String =
    stringResource(
        when (theme.id) {
            BuiltInThemes.DOMINANT_COLOR_ID -> CommonR.string.theme_summary_dominant
            else -> if (theme.isDark) CommonR.string.theme_summary_builtin_dark else CommonR.string.theme_summary_builtin_light
        },
    )

/** The theme's own background with its accent. */
@Composable
private fun ThemeSwatch(theme: ThemeManifest) {
    val custom = LocalCustomColors.current.takeIf { it.enabled }
    val customAccent = custom?.iconColor
    val customTint = custom?.pillColor
    if (theme.id == BuiltInThemes.DOMINANT_COLOR_ID) {
        val centerColor = customAccent ?: Color.White
        Canvas(modifier = Modifier.size(SWATCH_SIZE)) {
            val quadrantColors =
                listOf(
                    Color(0xFFE57373),
                    Color(0xFFFFB74D),
                    Color(0xFF4DB6AC),
                    Color(0xFF7986CB),
                )
            quadrantColors.forEachIndexed { index, qColor ->
                drawArc(
                    color = qColor,
                    startAngle = index * 90f,
                    sweepAngle = 90f,
                    useCenter = true,
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height),
                )
            }
            drawCircle(centerColor, radius = size.minDimension * ACCENT_RADIUS)
        }
        return
    }
    val background =
        if (customTint != null) {
            androidx.compose.ui.graphics.lerp(theme.colors.getBackgroundColor(), customTint, 0.35f)
        } else {
            theme.colors.getBackgroundColor()
        }
    val accent = customAccent ?: theme.colors.getPrimaryColor()
    Canvas(modifier = Modifier.size(SWATCH_SIZE)) {
        drawCircle(background)
        drawCircle(accent, radius = size.minDimension * ACCENT_RADIUS)
    }
}

/** System Default: half the light theme, half the dark theme. */
@Composable
private fun SystemThemeSwatch(
    light: ThemeManifest,
    dark: ThemeManifest,
) {
    val custom = LocalCustomColors.current.takeIf { it.enabled }
    val customAccent = custom?.iconColor
    val customTint = custom?.pillColor
    val lightHalf =
        if (customTint != null) {
            androidx.compose.ui.graphics.lerp(light.colors.getBackgroundColor(), customTint, 0.35f)
        } else {
            light.colors.getBackgroundColor()
        }
    val darkHalf =
        if (customTint != null) {
            androidx.compose.ui.graphics.lerp(dark.colors.getBackgroundColor(), customTint, 0.35f)
        } else {
            dark.colors.getBackgroundColor()
        }
    Canvas(modifier = Modifier.size(SWATCH_SIZE)) {
        drawHalf(lightHalf, startAngle = HALF_START_LEFT)
        drawHalf(darkHalf, startAngle = HALF_START_RIGHT)
        if (customAccent != null) {
            drawCircle(customAccent, radius = size.minDimension * ACCENT_RADIUS)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHalf(
    color: Color,
    startAngle: Float,
) = drawArc(
    color = color,
    startAngle = startAngle,
    sweepAngle = HALF_SWEEP,
    useCenter = true,
    topLeft = Offset.Zero,
    size = Size(size.width, size.height),
)

private enum class CustomColorTarget {
    APP_BG,
    PILL,
    ICON,
    PRIMARY_FONT,
    SECONDARY_FONT,
    NOW_PLAYING_CARD,
    LYRICS_CARD,
    NOW_PLAYING_BG,
}

@Composable
private fun CustomColorRow(
    title: String,
    summary: String,
    colorArgb: Int?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.38f)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(Icons.Default.ColorLens)
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

@Composable
@Suppress("LongMethod")
private fun CustomColorPickerDialog(
    title: String,
    initialArgb: Int,
    pinnedColors: List<Int> = emptyList(),
    savedColors: List<Int>,
    onSaveColor: (Int) -> Unit,
    onRemoveSavedColor: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val initialHsv = remember(initialArgb) { FloatArray(3).also { AndroidColor.colorToHSV(initialArgb, it) } }
    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    val currentArgb =
        remember(hue, saturation, value) {
            AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)) or 0xFF000000.toInt()
        }
    val hexText = remember(currentArgb) { String.format("#%06X", currentArgb and 0xFFFFFF) }
    var hexInput by remember(initialArgb) { mutableStateOf(hexText) }
    var hexError by remember(initialArgb) { mutableStateOf(false) }

    LaunchedEffect(hexText) {
        if (!hexError) {
            hexInput = hexText
        }
    }

    val applyArgb: (Int) -> Unit = { argb ->
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        hexError = false
        hexInput = String.format("#%06X", argb and 0xFFFFFF)
    }

    val onHexInputChange: (String) -> Unit = { raw ->
        hexInput = raw
        val parsed = parseHexColorOrNull(raw)
        if (parsed != null) {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(parsed, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
            hexError = false
        } else {
            hexError = raw.trim().isNotEmpty()
        }
    }

    val hueColors =
        remember {
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red,
            )
        }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        PopupGlassSurface(
            modifier =
                Modifier
                    .widthIn(max = if (isLandscape) 580.dp else 360.dp)
                    .fillMaxWidth(0.92f),
            shape = RoundedCornerShape(28.dp),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ColorSvBox(
                            hue = hue,
                            saturation = saturation,
                            value = value,
                            height = 164.dp,
                            modifier = Modifier.weight(1.1f),
                            onChange = { s, v ->
                                saturation = s
                                value = v
                                hexError = false
                            },
                        )
                        Column(
                            modifier = Modifier.weight(0.9f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            ColorPreviewSaveRow(
                                currentArgb = currentArgb,
                                hexInput = hexInput,
                                hexError = hexError,
                                onHexInputChange = onHexInputChange,
                                savedCount = savedColors.size,
                                onSaveColor = onSaveColor,
                                hexAbove = true,
                            )
                            SavedColorsSection(
                                pinnedColors = pinnedColors,
                                savedColors = savedColors,
                                currentArgb = currentArgb,
                                onSelectSavedColor = applyArgb,
                                onRemoveSavedColor = onRemoveSavedColor,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ColorHueBar(
                            hue = hue,
                            hueColors = hueColors,
                            height = 22.dp,
                            modifier = Modifier.weight(1.1f),
                            onHueChange = {
                                hue = it
                                hexError = false
                            },
                        )
                        Row(
                            modifier = Modifier.weight(0.9f),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onReset) { Text("Default") }
                            TextButton(onClick = onDismiss) { Text("Cancel") }
                            TextButton(onClick = { onConfirm(currentArgb) }) { Text("Apply") }
                        }
                    }
                } else {
                    ColorPreviewSaveRow(
                        currentArgb = currentArgb,
                        hexInput = hexInput,
                        hexError = hexError,
                        onHexInputChange = onHexInputChange,
                        savedCount = savedColors.size,
                        onSaveColor = onSaveColor,
                    )
                    ColorSvBox(
                        hue = hue,
                        saturation = saturation,
                        value = value,
                        height = 170.dp,
                        modifier = Modifier.fillMaxWidth(),
                        onChange = { s, v ->
                            saturation = s
                            value = v
                            hexError = false
                        },
                    )
                    ColorHueBar(
                        hue = hue,
                        hueColors = hueColors,
                        height = 24.dp,
                        modifier = Modifier.fillMaxWidth(),
                        onHueChange = {
                            hue = it
                            hexError = false
                        },
                    )
                    SavedColorsSection(
                        pinnedColors = pinnedColors,
                        savedColors = savedColors,
                        currentArgb = currentArgb,
                        onSelectSavedColor = applyArgb,
                        onRemoveSavedColor = onRemoveSavedColor,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onReset) { Text("Default") }
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        TextButton(onClick = { onConfirm(currentArgb) }) { Text("Apply") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorPreviewSaveRow(
    currentArgb: Int,
    hexInput: String,
    hexError: Boolean,
    onHexInputChange: (String) -> Unit,
    savedCount: Int,
    onSaveColor: (Int) -> Unit,
    hexAbove: Boolean = false,
) {
    val clipboard = LocalClipboardManager.current
    val hexField: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = hexInput,
            onValueChange = onHexInputChange,
            label = { Text("Hex") },
            placeholder = { Text("#RRGGBB") },
            singleLine = true,
            isError = hexError,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            shape = RoundedCornerShape(12.dp),
            trailingIcon = {
                IconButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            onHexInputChange(pasted)
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = "Paste hex color",
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            modifier = fieldModifier,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (hexAbove) {
            hexField(Modifier.fillMaxWidth())
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(currentArgb)),
            )
            if (!hexAbove) {
                hexField(Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            OutlinedButton(onClick = { onSaveColor(currentArgb) }) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (savedCount > 0) "Save ($savedCount)" else "Save")
            }
        }
    }
}

/**
 * Parses a hex color string (`#RGB`, `RGB`, `#RRGGBB`, `RRGGBB`, `#AARRGGBB`, `AARRGGBB`)
 * into an opaque ARGB int, or returns null when the input is invalid.
 */
internal fun parseHexColorOrNull(raw: String): Int? {
    val cleaned = raw.trim().removePrefix("#").uppercase()
    val rgbHex =
        when (cleaned.length) {
            3 -> buildString { cleaned.forEach { append(it).append(it) } }
            6 -> cleaned
            8 -> cleaned.substring(2)
            else -> return null
        }
    if (!rgbHex.all { it in '0'..'9' || it in 'A'..'F' }) return null
    val rgb = rgbHex.toLongOrNull(16) ?: return null
    return (0xFF000000L or rgb).toInt()
}

@Composable
private fun ColorSvBox(
    hue: Float,
    saturation: Float,
    value: Float,
    height: Dp,
    modifier: Modifier = Modifier,
    onChange: (Float, Float) -> Unit,
) {
    val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    Canvas(
        modifier =
            modifier
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onChange(
                            (offset.x / size.width).coerceIn(0f, 1f),
                            (1f - offset.y / size.height).coerceIn(0f, 1f),
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onChange(
                            (change.position.x / size.width).coerceIn(0f, 1f),
                            (1f - change.position.y / size.height).coerceIn(0f, 1f),
                        )
                    }
                },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val dotCenter = Offset(saturation * size.width, (1f - value) * size.height)
        drawCircle(Color.Black.copy(alpha = 0.45f), radius = 10.dp.toPx(), center = dotCenter, style = Stroke(3.dp.toPx()))
        drawCircle(Color.White, radius = 9.dp.toPx(), center = dotCenter, style = Stroke(2.5.dp.toPx()))
    }
}

@Composable
private fun ColorHueBar(
    hue: Float,
    hueColors: List<Color>,
    height: Dp,
    modifier: Modifier = Modifier,
    onHueChange: (Float) -> Unit,
) {
    Canvas(
        modifier =
            modifier
                .height(height)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onHueChange((offset.x / size.width).coerceIn(0f, 1f) * 360f)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onHueChange((change.position.x / size.width).coerceIn(0f, 1f) * 360f)
                    }
                },
    ) {
        drawRect(Brush.horizontalGradient(hueColors))
        val thumbX = (hue / 360f).coerceIn(0f, 1f) * size.width
        val thumbCenter = Offset(thumbX, size.height / 2f)
        drawCircle(Color.Black.copy(alpha = 0.45f), radius = 10.dp.toPx(), center = thumbCenter, style = Stroke(3.dp.toPx()))
        drawCircle(Color.White, radius = 9.dp.toPx(), center = thumbCenter, style = Stroke(2.5.dp.toPx()))
    }
}

@Composable
private fun SavedColorsSection(
    pinnedColors: List<Int> = emptyList(),
    savedColors: List<Int>,
    currentArgb: Int,
    onSelectSavedColor: (Int) -> Unit,
    onRemoveSavedColor: (Int) -> Unit,
) {
    val allColors = remember(pinnedColors, savedColors) { pinnedColors + savedColors.filter { it !in pinnedColors } }
    if (allColors.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text("Saved colors", style = MaterialTheme.typography.labelMedium)
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 88.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            allColors.chunked(5).forEach { rowColors ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    rowColors.forEach { saved ->
                        val removable = saved !in pinnedColors
                        Box(contentAlignment = Alignment.TopEnd) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(saved))
                                        .then(
                                            if (saved == currentArgb) {
                                                Modifier.border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable { onSelectSavedColor(saved) },
                            )
                            if (removable) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .clickable { onRemoveSavedColor(saved) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    androidx.compose.material3.Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove",
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val ACCENT_RADIUS = 0.22f
private const val HALF_START_LEFT = 90f
private const val HALF_START_RIGHT = 270f
private const val HALF_SWEEP = 180f
