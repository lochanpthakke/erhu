package com.erhu.erhu

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.erhu.erhu.core.common.artwork.ArtworkLoader
import com.erhu.erhu.core.common.perf.Interactions
import com.erhu.erhu.core.designsystem.component.GlassAlertDialog
import com.erhu.erhu.core.designsystem.component.TransitionStudioIcon
import com.erhu.erhu.core.designsystem.component.LocalAppScaffoldContainerColor
import com.erhu.erhu.core.designsystem.component.LocalBottomChromeHeight
import com.erhu.erhu.core.designsystem.component.ReportInteraction
import com.erhu.erhu.core.designsystem.component.ScrollMoreContainer
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.component.reportScrolling
import com.erhu.erhu.core.designsystem.foundation.LocalSharedTransitionScope
import com.erhu.erhu.core.designsystem.foundation.ProvideMotionScope
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.BuiltInThemes
import com.erhu.erhu.core.designsystem.theme.DominantColorExtractor
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.ErhuTheme
import com.erhu.erhu.core.designsystem.theme.GlassLevel
import com.erhu.erhu.core.designsystem.theme.LocalGlassBackdrop
import com.erhu.erhu.core.designsystem.theme.LocalSetFocusedArtworkUri
import com.erhu.erhu.core.designsystem.theme.ThemeManifest
import com.erhu.erhu.core.designsystem.theme.glassBackdropSource
import com.erhu.erhu.core.designsystem.theme.glassPanel
import com.erhu.erhu.core.designsystem.theme.rememberGlassBackdrop
import com.erhu.erhu.core.model.Album
import com.erhu.erhu.core.model.Artist
import com.erhu.erhu.core.model.CollectionKind
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.feature.library.AddToPlaylistDialog
import com.erhu.erhu.feature.library.AlbumDetailScreen
import com.erhu.erhu.feature.library.ArtistDetailScreen
import com.erhu.erhu.feature.library.ArtworkManagerScreen
import com.erhu.erhu.feature.library.AudioDetailsViewModel
import com.erhu.erhu.feature.library.CustomArtworkDialog
import com.erhu.erhu.feature.library.FeaturedAlbumsViewModel
import com.erhu.erhu.feature.library.LibraryBottomChrome
import com.erhu.erhu.feature.library.LibraryLandscapeChrome
import com.erhu.erhu.feature.library.transition.TransitionStudioViewModel
import com.erhu.erhu.feature.library.LibraryScreen
import com.erhu.erhu.feature.library.LibrarySection
import com.erhu.erhu.feature.library.LibraryViewModel
import com.erhu.erhu.feature.library.LocalLibraryScrollToTopRequests
import com.erhu.erhu.feature.library.LocalPlayerTransition
import com.erhu.erhu.feature.library.LocalVybeEnabled
import com.erhu.erhu.feature.library.MetadataEditorScreen
import com.erhu.erhu.feature.library.NowPlayingScreen
import com.erhu.erhu.feature.library.PlayerExtrasViewModel
import com.erhu.erhu.feature.library.PlaylistDetailScreen
import com.erhu.erhu.feature.library.PlaylistsViewModel
import com.erhu.erhu.feature.library.RadioStationDetailScreen
import com.erhu.erhu.feature.library.RepairPhase
import com.erhu.erhu.feature.library.SmartPlaylistDetailScreen
import com.erhu.erhu.feature.library.SongsScreen
import com.erhu.erhu.feature.library.SoundCapsuleScreen
import com.erhu.erhu.feature.library.ViewMetadataScreen
import com.erhu.erhu.feature.library.VisualizerViewModel
import com.erhu.erhu.feature.library.builder.LibraryBuilderScreen
import com.erhu.erhu.feature.library.builder.LibraryBuilderViewModel
import com.erhu.erhu.feature.library.collectStablePlaybackState
import com.erhu.erhu.feature.library.isVybeMix
import com.erhu.erhu.feature.library.rememberLibraryChromeState
import com.erhu.erhu.feature.library.rememberLyricsColors
import com.erhu.erhu.feature.library.rememberPlayerTransitionState
import com.erhu.erhu.feature.library.share.SongShareDialog
import com.erhu.erhu.feature.library.share.StatsShareDialog
import com.erhu.erhu.feature.library.visibleWithVybe
import com.erhu.erhu.feature.settings.SettingsCategoryScreen
import com.erhu.erhu.feature.settings.SettingsScreen
import com.erhu.erhu.feature.settings.diagnostics.DiagnosticsViewModel
import com.erhu.erhu.feature.settings.sound.SoundSettingsScreen
import com.erhu.erhu.feature.settings.sound.SoundViewModel
import com.erhu.erhu.feature.settings.theme.ThemeRollbackDialog
import com.erhu.erhu.feature.settings.theme.ThemeViewModel
import com.erhu.erhu.feature.transfer.WifiTransferScreen
import com.erhu.erhu.navigation.AlbumDetail
import com.erhu.erhu.navigation.ArtistDetail
import com.erhu.erhu.navigation.ArtworkManager
import com.erhu.erhu.navigation.Equalizer
import com.erhu.erhu.navigation.Library
import com.erhu.erhu.navigation.LibraryBuilder
import com.erhu.erhu.navigation.MetadataEditor
import com.erhu.erhu.navigation.PlaylistDetail
import com.erhu.erhu.navigation.RadioStationDetail
import com.erhu.erhu.navigation.Settings
import com.erhu.erhu.navigation.SettingsCategory
import com.erhu.erhu.navigation.SmartPlaylistDetail
import com.erhu.erhu.navigation.Songs
import com.erhu.erhu.navigation.SoundCapsule
import com.erhu.erhu.navigation.TransitionStudio
import com.erhu.erhu.navigation.WifiTransfer
import com.erhu.erhu.navigation.navEnter
import com.erhu.erhu.navigation.navExit
import com.erhu.erhu.navigation.navPopEnter
import com.erhu.erhu.navigation.navPopExit
import com.erhu.erhu.ui.components.ClamshellCoverPlayer
import com.erhu.erhu.ui.components.ExpandingPlayer
import com.erhu.erhu.ui.components.LandscapeNowPlayingCard
import com.erhu.erhu.ui.components.MiniPlayer
import com.erhu.erhu.ui.components.WriteAccessRequestEffect
import com.erhu.erhu.ui.layout.rememberIsClamshellCoverScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.erhu.erhu.core.common.R as CommonR

private class DrawerDestination(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val route: Any,
    val section: LibrarySection? = null,
)

private val DRAWER_DESTINATIONS =
    listOf(
        DrawerDestination(CommonR.string.library_section_home, Icons.Default.Home, Library, LibrarySection.TRACKS),
        DrawerDestination(CommonR.string.nav_library, Icons.AutoMirrored.Filled.LibraryBooks, Library, LibrarySection.LIBRARY),
        DrawerDestination(CommonR.string.nav_sound_capsule, Icons.Default.Insights, SoundCapsule),
        DrawerDestination(CommonR.string.nav_equalizer, Icons.Default.Equalizer, Equalizer),
        DrawerDestination(CommonR.string.menu_transition_studio, TransitionStudioIcon, TransitionStudio),
        DrawerDestination(CommonR.string.nav_auto_fix_tags, Icons.Default.EditNote, MetadataEditor),
        DrawerDestination(CommonR.string.nav_library_builder, Icons.Default.Folder, LibraryBuilder),
        DrawerDestination(CommonR.string.nav_artwork_fetcher, Icons.Default.ImageSearch, ArtworkManager),
        DrawerDestination(CommonR.string.nav_wifi_transfer, Icons.Default.Wifi, WifiTransfer),
        DrawerDestination(CommonR.string.nav_remote_libraries, Icons.Default.Cloud, com.erhu.erhu.navigation.RemoteLibraries),
        DrawerDestination(CommonR.string.nav_settings, Icons.Default.Settings, Settings),
    )

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
fun MainScaffold(
    startAtHome: Boolean = false,
    onOpenAnnouncements: (() -> Unit)? = null,
) {
    val themeViewModel: ThemeViewModel = hiltViewModel()
    val soundViewModel: SoundViewModel = hiltViewModel()
    val diagnosticsViewModel: DiagnosticsViewModel = hiltViewModel()
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    // Smart Radio: the radio in the queue (for "New radio picks") and what each radio was built from.
    val radio by libraryViewModel.radio.collectAsState()
    val radioContext = LocalContext.current
    LaunchedEffect(libraryViewModel) {
        libraryViewModel.radioMessages.collect { Toast.makeText(radioContext, it, Toast.LENGTH_LONG).show() }
    }
    val playlistsViewModel: PlaylistsViewModel = hiltViewModel()
    val transitionsViewModel: TransitionStudioViewModel = hiltViewModel()
    val playerExtrasViewModel: PlayerExtrasViewModel = hiltViewModel()
    val visualizerViewModel: VisualizerViewModel = hiltViewModel()
    val audioDetailsViewModel: AudioDetailsViewModel = hiltViewModel()
    val playbackRepository = libraryViewModel.playbackRepository

    val selectedTheme by themeViewModel.appTheme.collectAsState()
    val textDisplayPreferences by themeViewModel.textDisplayPreferences.collectAsState()
    val useStarFavoriteIcon by themeViewModel.useStarFavoriteIcon.collectAsState()
    val playlistLiveCoverOverride by themeViewModel.playlistLiveCoverOverride.collectAsState()
    val customColorsEnabled by themeViewModel.customColorsEnabled.collectAsState()
    val customPillColorArgb by themeViewModel.customPillColor.collectAsState()
    val customIconColorArgb by themeViewModel.customIconColor.collectAsState()
    val customPrimaryFontArgb by themeViewModel.customPrimaryFontColor.collectAsState()
    val customSecondaryFontArgb by themeViewModel.customSecondaryFontColor.collectAsState()
    val nowPlayingPlainCards by themeViewModel.nowPlayingPlainCards.collectAsState()
    val disableNowPlayingBlur by themeViewModel.disableNowPlayingBlur.collectAsState()
    val disableLandscapeGlow by themeViewModel.disableLandscapeGlow.collectAsState()
    val customNowPlayingCardArgb by themeViewModel.customNowPlayingCardColor.collectAsState()
    val customLyricsCardArgb by themeViewModel.customLyricsCardColor.collectAsState()
    val customNowPlayingBgArgb by themeViewModel.customNowPlayingBgColor.collectAsState()
    val glassTintEnabled by themeViewModel.glassTintEnabled.collectAsState()
    val customAppBgArgb by themeViewModel.customAppBgColor.collectAsState()
    val overrideAppBgEnabled by themeViewModel.overrideAppBgEnabled.collectAsState()
    val overrideNowPlayingBgEnabled by themeViewModel.overrideNowPlayingBgEnabled.collectAsState()
    val customPrimaryFontPath by themeViewModel.customPrimaryFontPath.collectAsState()
    val customSecondaryFontPath by themeViewModel.customSecondaryFontPath.collectAsState()
    val primaryFontFamily by androidx.compose.runtime.produceState<androidx.compose.ui.text.font.FontFamily>(
        initialValue = androidx.compose.ui.text.font.FontFamily.Default,
        key1 = customPrimaryFontPath,
    ) {
        value =
            if (customPrimaryFontPath.isBlank()) {
                androidx.compose.ui.text.font.FontFamily.Default
            } else {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.erhu.erhu.core.designsystem.theme.loadAppliedFontFamily(customPrimaryFontPath)
                }
            }
    }
    val secondaryFontFamily by androidx.compose.runtime.produceState<androidx.compose.ui.text.font.FontFamily>(
        initialValue = androidx.compose.ui.text.font.FontFamily.Default,
        key1 = customSecondaryFontPath,
    ) {
        value =
            if (customSecondaryFontPath.isBlank()) {
                androidx.compose.ui.text.font.FontFamily.Default
            } else {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.erhu.erhu.core.designsystem.theme.loadAppliedFontFamily(customSecondaryFontPath)
                }
            }
    }
    val customColors =
        remember(
            customColorsEnabled,
            customPillColorArgb,
            customIconColorArgb,
            customPrimaryFontArgb,
            customSecondaryFontArgb,
            nowPlayingPlainCards,
            disableNowPlayingBlur,
            disableLandscapeGlow,
            customNowPlayingCardArgb,
            customLyricsCardArgb,
            customNowPlayingBgArgb,
            glassTintEnabled,
            customAppBgArgb,
            overrideAppBgEnabled,
            overrideNowPlayingBgEnabled,
        ) {
            com.erhu.erhu.core.designsystem.theme.CustomColors(
                enabled = customColorsEnabled,
                pillColor = customPillColorArgb?.let { Color(it) },
                iconColor = customIconColorArgb?.let { Color(it) },
                primaryFontColor = customPrimaryFontArgb?.let { Color(it) },
                secondaryFontColor = customSecondaryFontArgb?.let { Color(it) },
                plainCards = nowPlayingPlainCards,
                disableNowPlayingBlur = disableNowPlayingBlur,
                disableLandscapeGlow = disableLandscapeGlow,
                nowPlayingCardColor = customNowPlayingCardArgb?.let { Color(it) },
                lyricsCardColor = customLyricsCardArgb?.let { Color(it) },
                nowPlayingBgColor = customNowPlayingBgArgb?.let { Color(it) },
                glassTintEnabled = glassTintEnabled,
                appBgColor = customAppBgArgb?.let { Color(it) },
                overrideAppBgEnabled = overrideAppBgEnabled,
                overrideNowPlayingBgEnabled = overrideNowPlayingBgEnabled,
            )
        }
    val selectedThemeId by themeViewModel.appThemeId.collectAsState()
    val glassEffectEnabled by themeViewModel.glassEffectEnabled.collectAsState()
    val sidebarGlassyness by themeViewModel.sidebarGlassyness.collectAsState()
    val popupGlassOpacity by themeViewModel.popupGlassOpacity.collectAsState()
    // System Default follows the device's light/dark setting (re-read on configuration changes).
    val isSystemDark = isSystemInDarkTheme()

    // The shell only needs song presence. Keep the current song read inside the
    // artwork observer/player, so a swipe does not recompose the whole drawer,
    // navigation host and bottom chrome before the new track is drawn.
    val playbackState = playbackRepository.collectStablePlaybackState()
    val hasCurrentSong by remember(playbackState) { derivedStateOf { playbackState.value.currentSong != null } }
    val context = LocalContext.current

    // The artwork of the page in focus (album / artist) is not read here during composition:
    // only the artwork-colour themes watch it, so a page reporting its artwork does not
    // recompose the shell (and the screens under it) for any other theme.
    val focusedArtworkUri = remember { mutableStateOf<String?>(null) }

    val dynamicTheme by produceState<ThemeManifest>(
        initialValue = BuiltInThemes.DOMINANT_COLOR,
        key1 = selectedThemeId,
    ) {
        if (selectedThemeId == BuiltInThemes.DOMINANT_COLOR_ID) {
            var hasEmitted = false
            snapshotFlow {
                val song = playbackState.value.currentSong
                focusedArtworkUri.value ?: song?.artworkUri ?: song?.uri
            }.distinctUntilChanged()
                .collectLatest { uri ->
                    // Wait for track-change carousel motion to settle before recomposing the whole app theme.
                    if (hasEmitted) kotlinx.coroutines.delay(600L)
                    val bitmap = uri?.let { ArtworkLoader.load(context, it, it, 64) }
                    value =
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val colors = DominantColorExtractor.extractColors(bitmap)
                            DominantColorExtractor.createThemeFromColors(
                                mainColor = colors.primary,
                                accentColor = colors.accentColor,
                                isGradient = false,
                                secondaryAccentColor = colors.secondaryAccentColor,
                                tertiaryAccentColor = colors.tertiaryAccentColor,
                                isAchromatic = colors.isAchromatic,
                            )
                        }
                    hasEmitted = true
                }
        }
    }

    val currentTheme =
        when (selectedThemeId) {
            BuiltInThemes.SYSTEM_DEFAULT_ID -> BuiltInThemes.forSystemAppearance(isSystemDark)
            BuiltInThemes.DOMINANT_COLOR_ID -> dynamicTheme
            else -> selectedTheme
        }
    val currentSkin by themeViewModel.appSkin.collectAsState()
    val isRollbackActive by themeViewModel.isRollbackActive.collectAsState()

    if (isRollbackActive) {
        ThemeRollbackDialog(onDismiss = { themeViewModel.acknowledgeRollback() })
    }

    // Tag edits from the library or the metadata editor may need write access first.
    val writeAccessRequest by libraryViewModel.writeAccessRequest.collectAsState()
    WriteAccessRequestEffect(
        request = writeAccessRequest,
        onResult = libraryViewModel::onWriteAccessResult,
        onLaunch = libraryViewModel::claimWriteAccessLaunch,
    )

    // One setter for the whole app: a static local whose value changed on every recomposition
    // of this shell (a new lambda each time) recomposed every screen below it, e.g. on each
    // track change or when a detail page reported its artwork mid-transition.
    val activePlaylistId by remember(playbackState) {
        derivedStateOf {
            playbackState.value.currentCollection
                ?.takeIf { it.kind == CollectionKind.PLAYLIST }
                ?.id
        }
    }
    val overridePlaylistLiveCover by produceState<String?>(initialValue = null, playlistLiveCoverOverride, activePlaylistId) {
        val id = activePlaylistId
        if (playlistLiveCoverOverride && id != null) {
            playlistsViewModel.observePlaylistLiveCover(id).collect { value = it }
        } else {
            value = null
        }
    }
    val setFocusedArtwork = remember { { uri: String? -> focusedArtworkUri.value = uri } }
    CompositionLocalProvider(
        LocalSetFocusedArtworkUri provides setFocusedArtwork,
        com.erhu.erhu.core.designsystem.component.LocalTextDisplayPreferences provides textDisplayPreferences,
        com.erhu.erhu.core.designsystem.component.LocalUseStarFavoriteIcon provides useStarFavoriteIcon,
        com.erhu.erhu.feature.library.LocalOverrideLiveCoverPath provides overridePlaylistLiveCover,
    ) {
        ErhuTheme(
            themeManifest = currentTheme,
            skinManifest = currentSkin,
            glassEffectEnabled = glassEffectEnabled,
            popupGlassOpacity = popupGlassOpacity,
            customColors = customColors,
            primaryFontFamily = primaryFontFamily,
            secondaryFontFamily = secondaryFontFamily,
        ) {
            val navController = rememberNavController()
            var repairResumed by remember { mutableStateOf(false) }
            LifecycleResumeEffect(Unit) {
                repairResumed = true
                onPauseOrDispose { repairResumed = false }
            }
            val repairPending by libraryViewModel.metadataRepair.awaitingApproval.collectAsState()
            val repairOpen by libraryViewModel.metadataRepair.openRequested.collectAsState()
            LaunchedEffect(repairResumed, repairPending, repairOpen) {
                if (repairResumed) {
                    libraryViewModel.metadataRepair.ready()
                    val notificationOpen = libraryViewModel.metadataRepair.openRequested.value
                    if (notificationOpen) {
                        navController.navigate(MetadataEditor) { launchSingleTop = true }
                    }
                    if (libraryViewModel.metadataRepair.awaitingApproval.value &&
                        (notificationOpen || libraryViewModel.metadataRepair.progress.value.phase == RepairPhase.COMPLETE)
                    ) {
                        libraryViewModel.metadataRepair.approvePending()
                    }
                    if (notificationOpen) libraryViewModel.metadataRepair.consumeOpen()
                }
            }

            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            // Now Playing is a sheet over the shell (not a destination), so dragging it down
            // reveals the live screen underneath.
            val player = rememberPlayerTransitionState()
            val isOnLibrary = currentDestination?.hasRoute(Library::class) == true
            val isOnSongs = currentDestination?.hasRoute(Songs::class) == true
            val isOnIntroduction = currentDestination?.hasRoute(com.erhu.erhu.navigation.Introduction::class) == true
            val isOnTransitionStudio = currentDestination?.hasRoute(TransitionStudio::class) == true
            // Content is drawn behind transparent system bars, so their icon colour must
            // follow the app theme rather than the system's light/dark setting.
            val view = LocalView.current
            val isDarkTheme = isOnIntroduction || currentTheme.isDark
            LaunchedEffect(isDarkTheme) {
                view.context.findActivity()?.window?.let { window ->
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }
            }

            val persistedVybeEnabled by themeViewModel.vybeEnabled.collectAsState()
            val vybeEnabled = persistedVybeEnabled == true
            val navigationSetup by themeViewModel.navigationSetup.collectAsState()
            val defaultStartSectionName = navigationSetup?.defaultStartSection.orEmpty()
            val defaultStartSection =
                remember(defaultStartSectionName) {
                    try {
                        com.erhu.erhu.feature.library.LibrarySection
                            .valueOf(defaultStartSectionName.uppercase())
                    } catch (_: Exception) {
                        com.erhu.erhu.feature.library.LibrarySection.TRACKS
                    }
                }

            // Library section lives here because its navigation is part of the shell's bottom chrome.
            var librarySection by rememberSaveable { mutableStateOf(if (startAtHome) LibrarySection.TRACKS else defaultStartSection) }
            var hasInitializedSection by rememberSaveable { mutableStateOf(startAtHome) }
            LaunchedEffect(navigationSetup != null, defaultStartSection) {
                if (navigationSetup != null && !hasInitializedSection) {
                    hasInitializedSection = true
                    librarySection = defaultStartSection
                }
            }
            val visibleLibrarySection = librarySection.visibleWithVybe(vybeEnabled)
            LaunchedEffect(persistedVybeEnabled, librarySection) {
                if (persistedVybeEnabled == false && librarySection == LibrarySection.VYBE) {
                    librarySection = LibrarySection.TRACKS
                }
            }
            // Search is opened from the bottom controls, so its on/off state lives here too.
            var isLibrarySearchActive by rememberSaveable { mutableStateOf(false) }
            var isSongsSearchActive by rememberSaveable { mutableStateOf(false) }
            // Library scrolling compacts the bottom chrome; switching section or searching restores it.
            val libraryChrome = rememberLibraryChromeState()
            val libraryScrollRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
            val songsScrollRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
            LaunchedEffect(librarySection, isLibrarySearchActive) { libraryChrome.expand() }
            val context = LocalContext.current
            var isLibraryContentShown by rememberSaveable {
                mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED)
            }

            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val scrollCurrentTabToTop: () -> Unit = {
                if (isOnSongs) songsScrollRequests.tryEmit(Unit) else libraryScrollRequests.tryEmit(Unit)
                scope.launch { libraryChrome.expand() }
            }
            val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
            val openPlayer: () -> Unit = { scope.launch { player.expand() } }
            // The tapped album and its tracks go with the navigation: Album Detail enters complete
            // on its first frame. A newer tap replaces one still preparing.
            var albumOpening by remember { mutableStateOf<Job?>(null) }
            val openAlbum: (Album) -> Unit = { album ->
                albumOpening?.cancel()
                albumOpening =
                    scope.launch {
                        libraryViewModel.prepareAlbum(album)
                        navController.navigate(AlbumDetail(album.id))
                    }
            }
            val minimizePlayer: () -> Unit = { scope.launch { player.collapse() } }

            var songForPlaylist by remember { mutableStateOf<Song?>(null) }
            // Its outcome, shown by Now Playing (the library's own messages would be hidden under the player).
            var playerPlaylistMessage by remember { mutableStateOf<String?>(null) }

            // Now Playing's "Music information": the track's tags, in the app's metadata viewer.
            var songForMusicInfo by remember { mutableStateOf<Song?>(null) }
            var songForShareCard by remember { mutableStateOf<Song?>(null) }
            var songForCustomArtwork by remember { mutableStateOf<Song?>(null) }
            var showStatsShareDialog by remember { mutableStateOf(false) }
            val customArtworkMap by libraryViewModel.allCustomArtwork.collectAsState()

            // Glass backdrops: the screens frost under the bottom chrome; the whole
            // shell frosts under the drawer.
            val screensBackdrop = rememberGlassBackdrop("screens")
            val shellBackdrop = rememberGlassBackdrop("shell")
            // The drawer frosts the shell only while it can be seen. Closed, it stays composed
            // off-screen, and with the backdrop it re-blurred the whole screen every time the shell
            // redrew (every frame of the player opening, of scrolling...) for nothing.
            val drawerVisible by remember(drawerState) {
                derivedStateOf { drawerState.isOpen || drawerState.isAnimationRunning }
            }
            // While the player opens, is open or closes, the shell's glass (mini player, library
            // navigation, search, header buttons) is sliding away or covered: it keeps what it last
            // rendered (taken at rest, so it is right again when the chrome returns) instead of a
            // blur and lens pass on every frame of the motion.
            LaunchedEffect(player, screensBackdrop, shellBackdrop) {
                snapshotFlow { player.fraction > 0f }.distinctUntilChanged().collect { covered ->
                    screensBackdrop.frozen = covered
                    shellBackdrop.frozen = covered
                }
            }

            // Frame diagnostics (debug builds only): what is on screen and whether the player is moving.
            ReportInteraction(Interactions.SCREEN) {
                when {
                    player.isSettledOpen -> "now-playing"
                    isLibrarySearchActive -> "library-search"
                    currentDestination?.hasRoute(Library::class) == true -> "library-${librarySection.name.lowercase()}"
                    else -> currentDestination?.route?.let(::routeName)
                }
            }
            ReportInteraction(Interactions.PLAYER) {
                val progress = player.fraction
                if (progress > 0f && progress < 1f) "moving" else null
            }

            // Opened by the menu button only: horizontal edge swipes are reserved for the
            // player. Once open, it can still be swiped or tapped closed.
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
            val screenW = config.screenWidthDp.toFloat()
            val screenH = config.screenHeightDp.toFloat()
            val isClamshellCover = rememberIsClamshellCoverScreen()
            if (isClamshellCover && !isOnIntroduction) {
                val isFavorite = libraryViewModel.currentSongIsFavorite.collectAsState()
                val lyrics = libraryViewModel.currentSongLyrics.collectAsState()
                val currentSongId = playbackState.value.currentSong?.id
                val activeCustomArtwork = currentSongId?.let { customArtworkMap[it] }
                ClamshellCoverPlayer(
                    playbackRepository = playbackRepository,
                    isFavorite = isFavorite,
                    lyrics = lyrics,
                    lyricsActions = libraryViewModel.lyricsActions,
                    onToggleFavorite = { libraryViewModel.toggleFavorite(it) },
                    onShufflePlayLibrary = { libraryViewModel.shufflePlayLibrary() },
                    hasAudioPermission = isLibraryContentShown,
                    libraryRepository = libraryViewModel.libraryRepository,
                    animatedArtworkRepository = libraryViewModel.animatedArtworkRepository,
                    customArtworkPath = activeCustomArtwork?.filePath,
                    isCustomAnimated = activeCustomArtwork?.isAnimated == true,
                )
            } else {
            val maxAspectRatio =
                if (screenW > 0f && screenH > 0f) {
                    maxOf(screenW, screenH) / minOf(screenW, screenH)
                } else {
                    Float.MAX_VALUE
                }
            val isSquareFoldable =
                config.smallestScreenWidthDp >= 600 &&
                    maxAspectRatio <= SQUARE_FOLDABLE_MAX_ASPECT_RATIO
            val isPassportFold =
                config.smallestScreenWidthDp >= 600 &&
                    maxAspectRatio > SQUARE_FOLDABLE_MAX_ASPECT_RATIO &&
                    maxAspectRatio <= FOLDABLE_PORTRAIT_MAX_ASPECT_RATIO
            val isUnfoldedPortrait = isSquareFoldable && !isLandscape
            val baseLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            val drawerLayoutDirection =
                if (isUnfoldedPortrait) {
                    if (baseLayoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) {
                        androidx.compose.ui.unit.LayoutDirection.Rtl
                    } else {
                        androidx.compose.ui.unit.LayoutDirection.Ltr
                    }
                } else {
                    baseLayoutDirection
                }
            val onAddCustomCover = remember { { song: Song -> songForCustomArtwork = song } }
            CompositionLocalProvider(
                LocalPlayerTransition provides player,
                LocalVybeEnabled provides vybeEnabled,
                com.erhu.erhu.feature.library.LocalOnCustomArtwork provides onAddCustomCover,
                androidx.compose.ui.platform.LocalLayoutDirection provides drawerLayoutDirection,
            ) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = drawerState.isOpen,
                    drawerContent = {
                        CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides baseLayoutDirection,
                        ) {
                        ModalDrawerSheet(
                            drawerContainerColor = ErhuGlass.containerColor(MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier =
                                Modifier.glassPanel(
                                    shape = DrawerDefaults.shape,
                                    level = GlassLevel.Strong,
                                    elevated = false,
                                    backdrop = shellBackdrop.takeIf { drawerVisible },
                                    optics = DRAWER_OPTICS,
                                    // A deeper tint of the theme's own background than other glass, so the
                                    // labels read crisply while the backdrop still shows faintly through.
                                    fill =
                                        ErhuGlass.backdropColor(MaterialTheme.colorScheme.background).copy(
                                            alpha =
                                                (
                                                    DRAWER_FILL_ALPHA *
                                                        sidebarGlassyness
                                                ).coerceIn(0f, 1f),
                                        ),
                                    // No environment lens here: its bend zone scales with the surface, and on
                                    // a panel this large it smeared everything behind the drawer.
                                    environmentLens = false,
                                    frostFactor = sidebarGlassyness,
                                    // Frost the shell once per opening, not on every frame of the slide.
                                    stillBackdrop = true,
                                ),
                        ) {
                            ScrollMoreContainer(
                                modifier = Modifier.fillMaxSize(),
                                scrollState = rememberScrollState(),
                                fadeColor = MaterialTheme.colorScheme.background,
                                contentModifier = Modifier.padding(bottom = Spacing.lg),
                            ) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(Spacing.xl),
                                ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.height(Spacing.xs))
                                Text(
                                    text = stringResource(CommonR.string.app_engine_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = Spacing.xl),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = DRAWER_DIVIDER_ALPHA),
                            )
                            Spacer(modifier = Modifier.height(Spacing.sm))

                            // Selected: the accent on a soft accent pill; others: full-contrast labels.
                            val itemColors =
                                NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = DRAWER_SELECTED_ALPHA),
                                    unselectedContainerColor = Color.Transparent,
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                                )
                            DRAWER_DESTINATIONS.forEach { destination ->
                                NavigationDrawerItem(
                                    icon = { Icon(destination.icon, contentDescription = null) },
                                    label = { Text(stringResource(destination.labelRes), fontWeight = FontWeight.Medium) },
                                    selected =
                                        (
                                            currentDestination?.hasRoute(destination.route::class) == true &&
                                                (destination.section == null || visibleLibrarySection == destination.section)
                                        ) ||
                                            (
                                                destination.route == Settings &&
                                                    currentDestination?.hasRoute(
                                                        SettingsCategory::class,
                                                    ) == true
                                            ),
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        destination.section?.let { section ->
                                            librarySection = section
                                            isLibrarySearchActive = false
                                        }
                                        navController.navigateTopLevel(destination.route)
                                    },
                                    modifier = Modifier.padding(horizontal = Spacing.md),
                                    colors = itemColors,
                                )
                            }
                            }
                        }
                        }
                    },
                ) {
                    CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalLayoutDirection provides baseLayoutDirection,
                    ) {
                    // Inset ownership: this shell owns the bottom edge. Its bottom bar is the
                    // mini player plus a spacer for the gesture/navigation bar, and the
                    // measured height of that chrome is handed to screens. Screens draw edge
                    // to edge (no padding here) and their top bars own the status bar.
                    SharedTransitionLayout {
                        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                            val landscapeSplit =
                                !isClamshellCover &&
                                    maxOf(screenW, screenH) >= 600f &&
                                    (isLandscape || isUnfoldedPortrait) &&
                                    !isOnIntroduction
                            val hasLandscapeSong = landscapeSplit && hasCurrentSong
                            val splitGlowActive = hasLandscapeSong && !com.erhu.erhu.core.designsystem.theme.LocalCustomColors.current.disableLandscapeGlow
                            val splitBackdrop = rememberGlassBackdrop("split")
                            Box(
                                modifier = Modifier.fillMaxSize().reportScrolling(),
                            ) {
                                SplitGlowBackground(
                                    splitBackdrop = splitBackdrop,
                                    backdropEnabled = landscapeSplit && !nowPlayingPlainCards,
                                    splitGlowActive = splitGlowActive,
                                    playbackState = playbackState,
                                )
                                val nowPlayingContent: @Composable (onExpand: (() -> Unit)?) -> Unit = { onExpand ->
                                    val playerState by playbackRepository.collectStablePlaybackState()
                                    val isFavorite = libraryViewModel.currentSongIsFavorite.collectAsState()
                                    val hiddenFromMixesState = libraryViewModel.hiddenFromMixes.collectAsState()
                                    val isHiddenFromMixes =
                                        remember(hiddenFromMixesState, playbackState) {
                                            derivedStateOf { playbackState.value.currentSong?.id in hiddenFromMixesState.value }
                                        }
                                    val currentSongId = playerState.currentSong?.id
                                    val lyrics = libraryViewModel.currentSongLyrics.collectAsState()
                                    val activeCustomArtwork = currentSongId?.let { customArtworkMap[it] }
                                    val currentCollection = playerState.currentCollection
                                    val currentPlaylistId =
                                        if (currentCollection?.kind ==
                                            CollectionKind.PLAYLIST
                                        ) {
                                            currentCollection.id
                                        } else {
                                            null
                                        }
                                    val originatingPlaylistName by produceState<String?>(initialValue = null, currentPlaylistId) {
                                        if (currentPlaylistId != null) {
                                            libraryViewModel.observePlaylistName(currentPlaylistId).collect { value = it }
                                        } else {
                                            value = null
                                        }
                                    }
                                    NowPlayingScreen(
                                        playbackRepository = playbackRepository,
                                        libraryRepository = libraryViewModel.libraryRepository,
                                        animatedArtworkRepository = libraryViewModel.animatedArtworkRepository,
                                        isFavorite = isFavorite,
                                        lyrics = lyrics,
                                        lyricsActions = libraryViewModel.lyricsActions,
                                        onBackClick = minimizePlayer,
                                        onToggleFavorite = { libraryViewModel.toggleFavorite(it) },
                                        onAddToPlaylist = { songForPlaylist = it },
                                        onSaveQueueAsPlaylist = { name, songs, onResult ->
                                            playlistsViewModel.saveQueueAsPlaylist(name, songs, onResult)
                                        },
                                        extras = playerExtrasViewModel,
                                        visualizer = visualizerViewModel,
                                        audioDetails = audioDetailsViewModel,
                                        onOpenEqualizer = {
                                            minimizePlayer()
                                            navController.navigateTopLevel(Equalizer)
                                        },
                                        onShowMusicInfo = { songForMusicInfo = it },
                                        isHiddenFromMixes = isHiddenFromMixes,
                                        onSetHiddenFromMixes = { song, hidden -> libraryViewModel.setHiddenFromMixes(song.id, hidden) },
                                        onStartRadio = if (vybeEnabled) libraryViewModel::startRadioFromCurrent else null,
                                        radioSongIds =
                                            if (vybeEnabled) {
                                                radio
                                                    ?.let {
                                                        it.suggested + it.startSongId
                                                    }.orEmpty()
                                            } else {
                                                emptySet()
                                            },
                                        onRefreshRadio = if (vybeEnabled) libraryViewModel::refreshRadio else null,
                                        playlistMessage = playerPlaylistMessage,
                                        onPlaylistMessageShown = { playerPlaylistMessage = null },
                                        onOpenArtist = { artistId ->
                                            minimizePlayer()
                                            navController.navigate(ArtistDetail(artistId))
                                        },
                                        onOpenAlbum = { albumId ->
                                            minimizePlayer()
                                            navController.navigate(AlbumDetail(albumId))
                                        },
                                        onOpenPlaylist = { playlistId ->
                                            minimizePlayer()
                                            navController.navigate(PlaylistDetail(playlistId))
                                        },
                                        originatingPlaylistName = originatingPlaylistName,
                                        onShareSongCard = { songForShareCard = it },
                                        onCustomArtwork = { songForCustomArtwork = it },
                                        customArtworkPath = activeCustomArtwork?.filePath,
                                        isCustomAnimated = activeCustomArtwork?.isAnimated == true,
                                        onExpand = onExpand,
                                    )
                                }
                                Row(modifier = Modifier.fillMaxSize()) {
                                    if (isUnfoldedPortrait) {
                                        CompositionLocalProvider(
                                            LocalPlayerTransition provides null,
                                            com.erhu.erhu.feature.library.LocalEmbeddedMiniArtworkBounds provides { bounds ->
                                                if (player.miniArtworkBounds != bounds) {
                                                    player.miniArtworkBounds = bounds
                                                }
                                                if (player.miniBounds != bounds) {
                                                    player.miniBounds = bounds
                                                }
                                            },
                                        ) {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .weight(0.50f)
                                                        .fillMaxHeight()
                                                        .graphicsLayer {
                                                            alpha = (1f - player.fraction / 0.15f).coerceIn(0f, 1f)
                                                        },
                                            ) {
                                                nowPlayingContent { openPlayer() }
                                            }
                                        }
                                    } else if (landscapeSplit) {
                                        val currentSongId = playbackState.value.currentSong?.id
                                        val currentCustomArtwork = currentSongId?.let { customArtworkMap[it] }
                                        CompositionLocalProvider(LocalGlassBackdrop provides splitBackdrop) {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .weight(if (isPassportFold) 0.50f else 0.32f)
                                                        .fillMaxHeight()
                                                        .windowInsetsPadding(
                                                            WindowInsets.navigationBars.only(
                                                                WindowInsetsSides.Start,
                                                            ),
                                                        ).padding(
                                                            start = Spacing.md,
                                                            top = Spacing.md,
                                                            end = if (isPassportFold) Spacing.md else 0.dp,
                                                            bottom = Spacing.md,
                                                        ),
                                            ) {
                                                LandscapeNowPlayingCard(
                                                    playbackRepository = playbackRepository,
                                                    onCardClick = { openPlayer() },
                                                    onAddToPlaylist = {
                                                        playbackState.value.currentSong?.let { songForPlaylist = it }
                                                    },
                                                    libraryRepository = libraryViewModel.libraryRepository,
                                                    animatedArtworkRepository = libraryViewModel.animatedArtworkRepository,
                                                    customArtworkPath = currentCustomArtwork?.filePath,
                                                    isCustomAnimated = currentCustomArtwork?.isAnimated == true,
                                                    lyrics = libraryViewModel.currentSongLyrics.collectAsState(),
                                                    lyricsActions = libraryViewModel.lyricsActions,
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(
                                                    if (landscapeSplit) {
                                                        if (isUnfoldedPortrait || isPassportFold) 0.50f else 0.68f
                                                    } else {
                                                        1f
                                                    },
                                                ).fillMaxHeight(),
                                    ) {
                                        Scaffold(
                                    modifier = Modifier.glassBackdropSource(shellBackdrop, enabled = drawerVisible),
                                    containerColor = if (splitGlowActive) Color.Transparent else MaterialTheme.colorScheme.background,
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                    bottomBar = {
                                        if (!landscapeSplit && !isOnIntroduction && !isOnTransitionStudio) {
                                            CompositionLocalProvider(LocalGlassBackdrop provides screensBackdrop) {
                                                // Under glass, content scrolls beneath the chrome; the fade keeps it legible.
                                                // Stack: mini player, then (on Library) the section navigation, then the gesture area.
                                                Column {
                                                    // Mini player + (on the Library) sections and search, as one chrome
                                                    // that compacts while the library scrolls.
                                                    LibraryBottomChrome(
                                                        state = libraryChrome,
                                                        showNavigation = (isOnLibrary && isLibraryContentShown) || isOnSongs,
                                                        selected = if (isOnSongs) LibrarySection.LIBRARY else visibleLibrarySection,
                                                        onSelect = { section ->
                                                            val current = if (isOnSongs) LibrarySection.LIBRARY else visibleLibrarySection
                                                            if (section == current) {
                                                                scrollCurrentTabToTop()
                                                            } else {
                                                                if (isOnSongs) navController.popBackStack<Library>(false)
                                                                librarySection = section.visibleWithVybe(vybeEnabled)
                                                            }
                                                        },
                                                        quickAccess = navigationSetup?.shortcuts.orEmpty(),
                                                        onSearch = {
                                                            if (isOnSongs) {
                                                                isSongsSearchActive = true
                                                            } else {
                                                                isLibrarySearchActive =
                                                                    true
                                                            }
                                                        },
                                                        onExpand = scrollCurrentTabToTop,
                                                        searching = if (isOnSongs) isSongsSearchActive else isLibrarySearchActive,
                                                        hasCurrentSong = hasCurrentSong,
                                                        onShufflePlayLibrary = { libraryViewModel.shufflePlayLibrary() },
                                                        miniPlayer = { compact ->
                                                            // The collapsed form of the player; the expanding player grows out of it.
                                                            val currentSongId = playbackState.value.currentSong?.id
                                                            val currentCustomArtwork = currentSongId?.let { customArtworkMap[it] }
                                                            MiniPlayer(
                                                                playbackRepository = playbackRepository,
                                                                onMiniPlayerClick = {
                                                                    openPlayer()
                                                                },
                                                                compact = compact,
                                                                customArtworkPath = currentCustomArtwork?.filePath,
                                                                isCustomAnimated = currentCustomArtwork?.isAnimated == true,
                                                            )
                                                        },
                                                    )
                                                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                                                }
                                            }
                                        }
                                    },
                                ) { innerPadding ->
                                    val bottomChromeHeight =
                                        if (landscapeSplit) {
                                            if ((isOnLibrary && isLibraryContentShown) || isOnSongs) 76.dp else 16.dp
                                        } else {
                                            innerPadding.calculateBottomPadding()
                                        }
                                    CompositionLocalProvider(
                                        LocalBottomChromeHeight provides bottomChromeHeight,
                                        LocalAppScaffoldContainerColor provides
                                            if (splitGlowActive) Color.Transparent else Color.Unspecified,
                                    ) {
                                        NavHost(
                                            navController = navController,
                                            startDestination = Library,
                                            modifier =
                                                Modifier
                                                    .fillMaxSize()
                                                    .glassBackdropSource(screensBackdrop),
                                            enterTransition = { navEnter(targetState.destination) },
                                            exitTransition = { navExit(targetState.destination) },
                                            popEnterTransition = { navPopEnter(initialState.destination) },
                                            popExitTransition = { navPopExit(initialState.destination) },
                                        ) {
                                            composable<Library> {
                                                CompositionLocalProvider(LocalLibraryScrollToTopRequests provides libraryScrollRequests) {
                                                    ProvideMotionScope(this) {
                                                        LibraryRoute(
                                                            libraryViewModel = libraryViewModel,
                                                            playlistsViewModel = playlistsViewModel,
                                                            section = visibleLibrarySection,
                                                            onOpenDrawer = openDrawer,
                                                            onContentShownChange = { isLibraryContentShown = it },
                                                            onOpenAlbum = { openAlbum(it) },
                                                            onOpenArtist = { navController.navigate(ArtistDetail(it.id)) },
                                                            onOpenPlaylist = { navController.navigate(PlaylistDetail(it)) },
                                                            onOpenSmartPlaylist = {
                                                                if (vybeEnabled ||
                                                                    !isVybeMix(it)
                                                                ) {
                                                                    navController.navigate(SmartPlaylistDetail(it))
                                                                }
                                                            },
                                                            onOpenRadio = { albumId ->
                                                                if (vybeEnabled) navController.navigate(RadioStationDetail(albumId))
                                                            },
                                                            onOpenSongs = { navController.navigate(Songs) },
                                                            onSelectSection = { librarySection = it.visibleWithVybe(vybeEnabled) },
                                                            isSearchActive = isLibrarySearchActive,
                                                            onSearchActiveChange = { isLibrarySearchActive = it },
                                                            chromeScroll = libraryChrome.connection,
                                                        )
                                                    }
                                                }
                                            }
                                            composable<Songs> {
                                                CompositionLocalProvider(LocalLibraryScrollToTopRequests provides songsScrollRequests) {
                                                    ProvideMotionScope(this) {
                                                        SongsScreen(
                                                            viewModel = hiltViewModel(),
                                                            libraryViewModel = libraryViewModel,
                                                            playlistsViewModel = playlistsViewModel,
                                                            onBack = { navController.popBackStack() },
                                                            isSearchActive = isSongsSearchActive,
                                                            onSearchActiveChange = { isSongsSearchActive = it },
                                                            chromeScroll = libraryChrome.connection,
                                                        )
                                                    }
                                                }
                                            }
                                            composable<AlbumDetail> { entry ->
                                                ProvideMotionScope(this) {
                                                    val route = entry.toRoute<AlbumDetail>()
                                                    AlbumDetailScreen(
                                                        albumId = route.albumId,
                                                        viewModel = libraryViewModel,
                                                        playlistsViewModel = playlistsViewModel,
                                                        transitionsViewModel = transitionsViewModel,
                                                        onBack = { navController.popBackStack() },
                                                        onNavigateToArtworkFetcher = {
                                                            navController.navigate(com.erhu.erhu.navigation.ArtworkManager)
                                                        },
                                                    )
                                                }
                                            }
                                            composable<RadioStationDetail> { entry ->
                                                if (!vybeEnabled) {
                                                    LaunchedEffect(persistedVybeEnabled) {
                                                        if (persistedVybeEnabled == false) navController.popBackStack<Library>(false)
                                                    }
                                                } else {
                                                    ProvideMotionScope(this) {
                                                        val route = entry.toRoute<RadioStationDetail>()
                                                        val homeEntry = remember(entry) { navController.getBackStackEntry<Library>() }
                                                        val featuredViewModel = hiltViewModel<FeaturedAlbumsViewModel>(homeEntry)
                                                        val featured by featuredViewModel.albums.collectAsState()
                                                        val radioPool by featuredViewModel.radioPool.collectAsState()
                                                        RadioStationDetailScreen(
                                                            albumId = route.albumId,
                                                            featuredAlbums = featured,
                                                            viewModel = hiltViewModel(),
                                                            radioPool = radioPool,
                                                            onOpenRadio = { navController.navigate(RadioStationDetail(it)) },
                                                            libraryViewModel = libraryViewModel,
                                                            playlistsViewModel = playlistsViewModel,
                                                            onBack = { navController.popBackStack() },
                                                        )
                                                    }
                                                }
                                            }
                                            composable<ArtistDetail> { entry ->
                                                ProvideMotionScope(this) {
                                                    val route = entry.toRoute<ArtistDetail>()
                                                    ArtistDetailScreen(
                                                        artistId = route.artistId,
                                                        viewModel = libraryViewModel,
                                                        playlistsViewModel = playlistsViewModel,
                                                        onBack = { navController.popBackStack() },
                                                        onOpenAlbum = { openAlbum(it) },
                                                        onNavigateToArtworkFetcher = {
                                                            navController.navigate(com.erhu.erhu.navigation.ArtworkManager)
                                                        },
                                                    )
                                                }
                                            }
                                            composable<SmartPlaylistDetail> { entry ->
                                                if (!vybeEnabled && isVybeMix(entry.toRoute<SmartPlaylistDetail>().playlist)) {
                                                    LaunchedEffect(persistedVybeEnabled) {
                                                        if (persistedVybeEnabled == false) navController.popBackStack<Library>(false)
                                                    }
                                                } else {
                                                    ProvideMotionScope(this) {
                                                        val route = entry.toRoute<SmartPlaylistDetail>()
                                                        SmartPlaylistDetailScreen(
                                                            mixKey = route.playlist,
                                                            viewModel = hiltViewModel(),
                                                            libraryViewModel = libraryViewModel,
                                                            playlistsViewModel = playlistsViewModel,
                                                            onBack = { navController.popBackStack() },
                                                        )
                                                    }
                                                }
                                            }
                                            composable<PlaylistDetail> { entry ->
                                                ProvideMotionScope(this) {
                                                    val route = entry.toRoute<PlaylistDetail>()
                                                    PlaylistDetailScreen(
                                                        playlistId = route.playlistId,
                                                        viewModel = playlistsViewModel,
                                                        libraryViewModel = libraryViewModel,
                                                        transitionsViewModel = transitionsViewModel,
                                                        onBack = { navController.popBackStack() },
                                                    )
                                                }
                                            }
                                            composable<SoundCapsule> {
                                                ProvideMotionScope(this) {
                                                    SoundCapsuleScreen(
                                                        viewModel = hiltViewModel(),
                                                        onBack = {
                                                            if (!navController.popBackStack()) {
                                                                openDrawer()
                                                            }
                                                        },
                                                        onOpenDrawer = openDrawer,
                                                        onOpenAlbum = { openAlbum(it) },
                                                        onOpenArtist = { navController.navigate(ArtistDetail(it.id)) },
                                                        onShareStats = { showStatsShareDialog = true },
                                                    )
                                                }
                                            }
                                            composable<Equalizer> {
                                                ProvideMotionScope(this) {
                                                    SoundSettingsScreen(
                                                        viewModel = soundViewModel,
                                                        title = stringResource(CommonR.string.nav_equalizer),
                                                        navigation = TopBarNavigation.TopLevel(openDrawer),
                                                    )
                                                }
                                            }
                                            composable<TransitionStudio> {
                                                ProvideMotionScope(this) {
                                                    val studioVm = hiltViewModel<com.erhu.erhu.feature.library.transition.TransitionStudioViewModel>()
                                                    com.erhu.erhu.feature.library.transition.StandaloneTransitionStudioScreen(
                                                        viewModel = studioVm,
                                                        onOpenDrawer = openDrawer,
                                                    )
                                                }
                                            }
                                            composable<MetadataEditor> {
                                                ProvideMotionScope(this) {
                                                    MetadataEditorScreen(
                                                        viewModel = libraryViewModel,
                                                        onOpenDrawer = openDrawer,
                                                        onNavigateToMetadataSettings = {
                                                            navController.navigate(SettingsCategory("metadata"))
                                                        },
                                                        onNavigateToLibrary = {
                                                            navController.navigateTopLevel(Library)
                                                        },
                                                    )
                                                }
                                            }
                                            composable<LibraryBuilder> {
                                                ProvideMotionScope(this) {
                                                    val builderViewModel = hiltViewModel<LibraryBuilderViewModel>()
                                                    LibraryBuilderScreen(
                                                        viewModel = builderViewModel,
                                                        onOpenDrawer = openDrawer,
                                                        onNavigateBack = { navController.popBackStack() },
                                                    )
                                                }
                                            }
                                            composable<ArtworkManager> {
                                                ProvideMotionScope(this) {
                                                    ArtworkManagerScreen(
                                                        viewModel = libraryViewModel,
                                                        onOpenDrawer = openDrawer,
                                                        onNavigateToMetadataSettings = {
                                                            navController.navigate(SettingsCategory("metadata"))
                                                        },
                                                        onNavigateToLibrary = {
                                                            navController.navigateTopLevel(Library)
                                                        },
                                                    )
                                                }
                                            }
                                            composable<WifiTransfer> {
                                                ProvideMotionScope(this) {
                                                    WifiTransferScreen(onOpenDrawer = openDrawer)
                                                }
                                            }
                                            composable<com.erhu.erhu.navigation.RemoteLibraries> {
                                                ProvideMotionScope(this) {
                                                    com.erhu.erhu.feature.library.remote.RemoteLibrariesScreen(
                                                        onOpenDrawer = openDrawer,
                                                        onOpenSource = {
                                                            if (it.provider == com.erhu.erhu.core.model.RemoteProvider.GOOGLE_DRIVE) {
                                                                navController.navigate(
                                                                    com.erhu.erhu.navigation
                                                                        .DriveBrowse(it.id),
                                                                )
                                                            } else {
                                                                navController.navigate(
                                                                    com.erhu.erhu.navigation.RemoteBrowse(
                                                                        sourceId = it.id,
                                                                        title = it.name,
                                                                    ),
                                                                )
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                            composable<com.erhu.erhu.navigation.DriveBrowse> { entry ->
                                                val route = entry.toRoute<com.erhu.erhu.navigation.DriveBrowse>()
                                                ProvideMotionScope(this) {
                                                    com.erhu.erhu.feature.library.remote.DriveBrowseScreen(
                                                        sourceId = route.sourceId,
                                                        onBack = { navController.popBackStack() },
                                                    )
                                                }
                                            }
                                            composable<com.erhu.erhu.navigation.RemoteBrowse> { entry ->
                                                val route = entry.toRoute<com.erhu.erhu.navigation.RemoteBrowse>()
                                                ProvideMotionScope(this) {
                                                    com.erhu.erhu.feature.library.remote.RemoteBrowseScreen(
                                                        sourceId = route.sourceId,
                                                        kind =
                                                            com.erhu.erhu.feature.library.remote.RemotePageKind
                                                                .of(route.kind),
                                                        itemId = route.itemId,
                                                        title = route.title,
                                                        onBack = { navController.popBackStack() },
                                                        onOpen = { kind, itemId, title ->
                                                            navController.navigate(
                                                                com.erhu.erhu.navigation.RemoteBrowse(
                                                                    route.sourceId,
                                                                    kind.name,
                                                                    itemId,
                                                                    title,
                                                                ),
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                            composable<Settings> {
                                                ProvideMotionScope(this) {
                                                    SettingsScreen(
                                                        onOpenDrawer = openDrawer,
                                                        onOpenCategory = { navController.navigate(SettingsCategory(it)) },
                                                    )
                                                }
                                            }
                                            composable<com.erhu.erhu.navigation.Introduction> {
                                                com.erhu.erhu.onboarding.OnboardingScreen(
                                                    vybeEnabled = vybeEnabled,
                                                    onVybeEnabledChange = themeViewModel::setVybeEnabled,
                                                    glassEffectEnabled = glassEffectEnabled,
                                                    onGlassEffectEnabledChange = themeViewModel::setGlassEffectEnabled,
                                                    glassIntensity = popupGlassOpacity,
                                                    onGlassIntensityChange = themeViewModel::setPopupGlassOpacity,
                                                    onFinish = {
                                                        librarySection = LibrarySection.TRACKS
                                                        if (!navController.popBackStack<Library>(false)) {
                                                            navController.navigateTopLevel(Library)
                                                        }
                                                        true
                                                    },
                                                    onExit = { navController.popBackStack() },
                                                )
                                            }
                                            composable<SettingsCategory> { entry ->
                                                ProvideMotionScope(this) {
                                                    val route = entry.toRoute<SettingsCategory>()
                                                    SettingsCategoryScreen(
                                                        categoryId = route.categoryId,
                                                        onOpenIntroduction = {
                                                            navController.navigate(
                                                                com.erhu.erhu.navigation.Introduction,
                                                            )
                                                        },
                                                        onBack = { navController.popBackStack() },
                                                        onNavigateToMetadataEditor = {
                                                            navController.navigate(MetadataEditor)
                                                        },
                                                        themeViewModel = themeViewModel,
                                                        soundViewModel = soundViewModel,
                                                        diagnosticsViewModel = diagnosticsViewModel,
                                                        onOpenAnnouncements = onOpenAnnouncements,
                                                        libraryViewModel = libraryViewModel,
                                                        visualizerViewModel = visualizerViewModel,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                        if (landscapeSplit) {
                                            CompositionLocalProvider(LocalGlassBackdrop provides screensBackdrop) {
                                                LibraryLandscapeChrome(
                                                    showNavigation = (isOnLibrary && isLibraryContentShown) || isOnSongs,
                                                    selected = if (isOnSongs) LibrarySection.LIBRARY else visibleLibrarySection,
                                                    onSelect = { section ->
                                                        val current = if (isOnSongs) LibrarySection.LIBRARY else visibleLibrarySection
                                                        if (section == current) {
                                                            scrollCurrentTabToTop()
                                                        } else {
                                                            if (isOnSongs) navController.popBackStack<Library>(false)
                                                            librarySection = section.visibleWithVybe(vybeEnabled)
                                                        }
                                                    },
                                                    onSearch = {
                                                        if (isOnSongs) {
                                                            isSongsSearchActive = true
                                                        } else {
                                                            isLibrarySearchActive = true
                                                        }
                                                    },
                                                    searching = if (isOnSongs) isSongsSearchActive else isLibrarySearchActive,
                                                )
                                            }
                                        }
                                    }
                                }
                                // Composed after the NavHost so Back closes an open drawer before popping a screen.
                                BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
                                ExpandingPlayer(
                                    state = player,
                                    hasSong = hasCurrentSong,
                                ) {
                                    nowPlayingContent(null)
                                }
                            }
                        }
                    }
                    }
                }
            }
            }

            songForPlaylist?.let { song ->
                AddToPlaylistDialog(
                    song = song,
                    viewModel = playlistsViewModel,
                    onDismiss = { songForPlaylist = null },
                    onResult = { playerPlaylistMessage = it },
                )
            }
            songForMusicInfo?.let { song ->
                ViewMetadataScreen(
                    song = song,
                    viewModel = hiltViewModel(),
                    libraryViewModel = libraryViewModel,
                    onDismiss = { songForMusicInfo = null },
                )
            }
            songForShareCard?.let { song ->
                val artwork = customArtworkMap[song.id]
                SongShareDialog(
                    song = song,
                    customArtworkPath = artwork?.filePath,
                    onDismiss = { songForShareCard = null },
                )
            }
            songForCustomArtwork?.let { song ->
                val artwork = customArtworkMap[song.id]
                CustomArtworkDialog(
                    song = song,
                    customArtworkRepository = libraryViewModel.customSongArtworkRepository,
                    currentCustomArtworkPath = artwork?.filePath,
                    onDismiss = { songForCustomArtwork = null },
                )
            }
            if (showStatsShareDialog) {
                StatsShareDialog(
                    statsRepository = libraryViewModel.listeningStatsRepository,
                    onDismiss = { showStatsShareDialog = false },
                )
            }
        }
    }
}

/** Environment glass of the navigation drawer: lots of text, so half the mini player's strength. */
private const val DRAWER_OPTICS = 0.3f

/** The drawer's fill: dense enough for crisp labels, still letting the backdrop show through. */
private const val DRAWER_FILL_ALPHA = 0.82f

/** The selected destination's pill: a soft wash of the accent. */
private const val DRAWER_SELECTED_ALPHA = 0.16f

/** The hairline under the drawer's title. */
private const val DRAWER_DIVIDER_ALPHA = 0.2f

/** A navigation route's class name, without package or arguments ("AlbumDetail"): no ids. */
private fun routeName(route: String): String = route.substringBefore('/').substringBefore('?').substringAfterLast('.')

private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.id) {
            saveState = true
            inclusive = false
        }
        launchSingleTop = true
        restoreState = true
    }
}

private enum class PermissionUiState {
    GRANTED,
    NOT_REQUESTED,
    DENIED,
    PERMANENTLY_DENIED,
}

internal fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

internal fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
private fun LibraryRoute(
    libraryViewModel: LibraryViewModel,
    playlistsViewModel: PlaylistsViewModel,
    section: LibrarySection,
    onOpenDrawer: () -> Unit,
    onContentShownChange: (Boolean) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSmartPlaylist: (mixKey: String) -> Unit,
    onOpenRadio: (albumId: Long) -> Unit,
    onOpenSongs: () -> Unit,
    onSelectSection: (LibrarySection) -> Unit,
    isSearchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    chromeScroll: NestedScrollConnection,
) {
    val context = LocalContext.current
    val permission = audioPermission()

    fun isGranted() =
        ContextCompat.checkSelfPermission(
            context,
            permission,
        ) == PackageManager.PERMISSION_GRANTED

    var permissionState by rememberSaveable {
        mutableStateOf(
            if (isGranted()) {
                PermissionUiState.GRANTED
            } else {
                PermissionUiState.NOT_REQUESTED
            },
        )
    }

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            permissionState =
                when {
                    isGranted -> PermissionUiState.GRANTED

                    context.findActivity()?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            permission,
                        )
                    } == true -> PermissionUiState.DENIED

                    // Android no longer shows the dialog: the user must go to system settings.
                    else -> PermissionUiState.PERMANENTLY_DENIED
                }

            if (isGranted) {
                libraryViewModel.triggerScan()
            }
        }

    // Pick up a grant (or revoke) made in system settings while the app was in the background.
    LifecycleResumeEffect(Unit) {
        val granted = isGranted()

        if (granted && permissionState != PermissionUiState.GRANTED) {
            permissionState = PermissionUiState.GRANTED
            libraryViewModel.triggerScan()
        } else if (!granted && permissionState == PermissionUiState.GRANTED) {
            permissionState = PermissionUiState.DENIED
        }

        onPauseOrDispose {}
    }

    val scanLocationConfigured by libraryViewModel.scanLocationConfigured.collectAsState()

    val folderPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri: Uri? ->
            if (uri != null) {
                // Write access is needed by Library Builder to move files inside this folder.
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                    try {
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: Exception) {
                    }
                }
                val displayPath = parseFolderDisplayName(context, uri)
                libraryViewModel.setCustomScanLocation(uri.toString(), displayPath)
            } else {
                libraryViewModel.setScanEntireDevice()
            }
        }

    // The section navigation is only shown over actual library content.
    LaunchedEffect(permissionState) { onContentShownChange(permissionState == PermissionUiState.GRANTED) }

    if (permissionState == PermissionUiState.GRANTED) {
        if (!scanLocationConfigured) {
            ChooseScanLocationDialog(
                onSelectCustomFolder = { folderPickerLauncher.launch(null) },
                onScanEntireDevice = { libraryViewModel.setScanEntireDevice() },
            )
        }

        LibraryScreen(
            viewModel = libraryViewModel,
            playlistsViewModel = playlistsViewModel,
            section = section,
            onOpenDrawer = onOpenDrawer,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onOpenPlaylist = onOpenPlaylist,
            onOpenSmartPlaylist = onOpenSmartPlaylist,
            onOpenRadio = onOpenRadio,
            onOpenSongs = onOpenSongs,
            onSelectSection = onSelectSection,
            isSearchActive = isSearchActive,
            onSearchActiveChange = onSearchActiveChange,
            chromeScroll = chromeScroll,
        )
    } else {
        PermissionRequestView(
            permanentlyDenied = permissionState == PermissionUiState.PERMANENTLY_DENIED,
            onRequestPermission = { launcher.launch(permission) },
            onOpenSettings = {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
        )
    }
}

@Composable
private fun PermissionRequestView(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(Spacing.xl),
        ) {
            Text(
                text = stringResource(CommonR.string.permission_music_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text =
                    stringResource(
                        if (permanentlyDenied) {
                            CommonR.string.permission_music_permanently_denied
                        } else {
                            CommonR.string.permission_music_rationale
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(Spacing.lg))
            if (permanentlyDenied) {
                Button(onClick = onOpenSettings) {
                    Text(stringResource(CommonR.string.action_open_settings))
                }
            } else {
                Button(onClick = onRequestPermission) {
                    Text(stringResource(CommonR.string.action_grant_permission))
                }
            }
        }
    }
}

private fun parseFolderDisplayName(
    context: Context,
    uri: Uri,
): String {
    val treeId = Uri.decode(uri.toString()).substringAfter("/tree/", "").substringBefore("/document/")
    if (treeId.isNotBlank()) {
        val pathPart = treeId.substringAfter(':')
        if (pathPart.isNotBlank()) {
            return pathPart.trim('/')
        }
    }
    val fallback = context.getString(CommonR.string.scan_location_selected_folder)
    return uri.lastPathSegment
        ?.substringAfter(':')
        ?.trim('/')
        ?.ifBlank { fallback } ?: fallback
}

@Composable
private fun ChooseScanLocationDialog(
    onSelectCustomFolder: () -> Unit,
    onScanEntireDevice: () -> Unit,
) {
    GlassAlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                stringResource(CommonR.string.scan_location_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                Text(
                    stringResource(CommonR.string.scan_location_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(Spacing.md))
                Button(
                    onClick = onSelectCustomFolder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Default.Folder, contentDescription = null)
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text(stringResource(CommonR.string.scan_location_set_custom))
                }
                Spacer(modifier = Modifier.height(Spacing.xs))
                androidx.compose.material3.TextButton(
                    onClick = onScanEntireDevice,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(CommonR.string.scan_location_scan_entire_device))
                }
            }
        },
        confirmButton = {},
    )
}

/** Max/min aspect cap for tall/square book-style foldables (e.g. Pixel 9 Pro Fold, Z Fold 8 Ultra). */
private const val SQUARE_FOLDABLE_MAX_ASPECT_RATIO = 1.12f

/** Max/min aspect cap for passport book-style foldables (e.g. Pixel Fold 1, Resizable AVD, Z Fold 6). */
private const val FOLDABLE_PORTRAIT_MAX_ASPECT_RATIO = 1.25f

// =============================================================================
// PREVIEWS & DEVICE SPECS
// =============================================================================

@Preview(
    name = "Compact Fold - Cover (5.5\")",
    device = "spec:width=1248px,height=1972px,dpi=428",
    showSystemUi = true,
)
@Preview(
    name = "Compact Fold - Main (7.6\")",
    device = "spec:width=2448px,height=1848px,dpi=403",
    showSystemUi = true,
)
@Preview(
    name = "Long Fold - Cover (6.5\")",
    device = "spec:width=1080px,height=2520px,dpi=422",
    showSystemUi = true,
)
@Preview(
    name = "Long Fold - Main (8.0\")",
    device = "spec:width=2504px,height=2256px,dpi=420",
    showSystemUi = true,
)
annotation class PreviewFoldableDeviceSpecs

@Preview(
    name = "Long Fold Main 8.0\" (Default / Portrait)",
    device = "spec:width=2504px,height=2256px,dpi=420,orientation=portrait",
    showSystemUi = true,
)
@Preview(
    name = "Long Fold Main 8.0\" (Rotated / Landscape)",
    device = "spec:width=2504px,height=2256px,dpi=420,orientation=landscape",
    showSystemUi = true,
)
@Preview(
    name = "Long Fold Cover 6.5\" (Default / Portrait)",
    device = "spec:width=1080px,height=2520px,dpi=422,orientation=portrait",
    showSystemUi = true,
)
@Preview(
    name = "Long Fold Cover 6.5\" (Rotated / Landscape)",
    device = "spec:width=1080px,height=2520px,dpi=422,orientation=landscape",
    showSystemUi = true,
)
annotation class PreviewLongFoldOrientations

@Preview(name = "Permission Request - Phone", device = Devices.PHONE, showSystemUi = true)
@Preview(name = "Permission Request - Tablet", device = Devices.TABLET, showSystemUi = true)
@PreviewFoldableDeviceSpecs
@PreviewLongFoldOrientations
@Composable
private fun PermissionRequestViewPreview() {
    ErhuTheme {
        PermissionRequestView(
            permanentlyDenied = false,
            onRequestPermission = {},
            onOpenSettings = {},
        )
    }
}

@Composable
private fun SplitGlowBackground(
    splitBackdrop: com.erhu.erhu.core.designsystem.theme.GlassBackdrop,
    backdropEnabled: Boolean,
    splitGlowActive: Boolean,
    playbackState: androidx.compose.runtime.State<com.erhu.erhu.core.model.PlaybackState>,
) {
    val splitBgColor = MaterialTheme.colorScheme.background
    val splitGlowColors = if (splitGlowActive) rememberLyricsColors(playbackState.value.currentSong) else null
    val splitGlowTop = splitGlowColors?.let { it.cardGradient.firstOrNull() ?: it.surface }
    val splitGlowBottom = splitGlowColors?.let { it.cardGradient.lastOrNull() ?: it.accent }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .glassBackdropSource(
                    backdrop = splitBackdrop,
                    enabled = backdropEnabled,
                    ignoreGlobalToggle = true,
                )
                .drawWithCache {
                    val spread = size.height * 0.68f
                    val topCenter = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.25f)
                    val bottomCenter = androidx.compose.ui.geometry.Offset(size.width * 0.20f, size.height * 0.78f)
                    val topBrush =
                        if (splitGlowTop != null && splitGlowBottom != null) {
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                colors =
                                    listOf(
                                        splitGlowTop.copy(alpha = 0.92f),
                                        splitGlowTop.copy(alpha = 0.42f),
                                        Color.Transparent,
                                    ),
                                center = topCenter,
                                radius = spread,
                            )
                        } else {
                            null
                        }
                    val bottomBrush =
                        if (splitGlowTop != null && splitGlowBottom != null) {
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                colors =
                                    listOf(
                                        splitGlowBottom.copy(alpha = 0.86f),
                                        splitGlowBottom.copy(alpha = 0.38f),
                                        Color.Transparent,
                                    ),
                                center = bottomCenter,
                                radius = spread,
                            )
                        } else {
                            null
                        }
                    onDrawBehind {
                        drawRect(splitBgColor)
                        topBrush?.let { drawCircle(brush = it, radius = spread, center = topCenter) }
                        bottomBrush?.let { drawCircle(brush = it, radius = spread, center = bottomCenter) }
                    }
                },
    )
}

@Preview(name = "Choose Scan Location Dialog", showBackground = true)
@Composable
private fun ChooseScanLocationDialogPreview() {
    ErhuTheme {
        ChooseScanLocationDialog(
            onSelectCustomFolder = {},
            onScanEntireDevice = {},
        )
    }
}


