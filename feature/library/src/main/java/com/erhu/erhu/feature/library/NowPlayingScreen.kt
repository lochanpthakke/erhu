package com.erhu.erhu.feature.library

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.designsystem.artwork.GlassArtworkBackdrop
import com.erhu.erhu.core.designsystem.component.AppScaffold
import com.erhu.erhu.core.designsystem.component.EmptyState
import com.erhu.erhu.core.designsystem.component.LocalCollapsingTitle
import com.erhu.erhu.core.designsystem.component.OverlayHeader
import com.erhu.erhu.core.designsystem.component.ReportTitleScroll
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.component.rememberCollapsingTitleState
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.foundation.TextStyles
import com.erhu.erhu.core.designsystem.theme.GlassBackground
import com.erhu.erhu.core.designsystem.theme.LocalCustomColors
import com.erhu.erhu.core.designsystem.theme.LocalGlassBackdrop
import com.erhu.erhu.core.designsystem.theme.LocalGlassTokens
import com.erhu.erhu.core.designsystem.theme.glassBackdropSource
import com.erhu.erhu.core.designsystem.theme.rememberGlassBackdrop
import com.erhu.erhu.core.model.AbLoopState
import com.erhu.erhu.core.model.PlaybackState
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.model.RepeatMode
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.playback.repository.PlaybackRepository
import com.erhu.erhu.feature.library.components.CoverVideoHost
import com.erhu.erhu.feature.library.components.rememberCoverVideoHost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** The blurred artwork background is fully there over the first part of the expansion. */
private const val BACKDROP_REVEAL_END = 0.4f

/** "Previous" restarts the current song past this position (the player's own rule). */
private const val RESTART_THRESHOLD_MS = 3_000L

/** How far Now Playing's sections travel into place as the player opens. */
private val REVEAL_RISE = 24.dp

/** How much of the lyrics panel (its heading) shows at the bottom of the first screen. */
private val LYRICS_PEEK = 64.dp

/** The lyrics panel's height: a share of the screen, within sensible bounds. */
private const val LYRICS_PANEL_SHARE = 0.62f
private val LYRICS_PANEL_MIN_HEIGHT = 300.dp
private val LYRICS_PANEL_MAX_HEIGHT = 560.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
fun NowPlayingScreen(
    playbackRepository: PlaybackRepository,
    /** With [animatedArtworkRepository]: the current card plays the album's animated cover when it has one. */
    libraryRepository: LibraryRepository? = null,
    animatedArtworkRepository: AnimatedArtworkRepository? = null,
    isFavorite: State<Boolean>,
    lyrics: State<SongLyrics?>,
    /** Online lyrics lookup and choice for the lyrics page; null keeps it to the file's lyrics. */
    lyricsActions: LyricsActions?,
    onBackClick: () -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    /** Saves the given queue entries as a new playlist; the callback receives the message to show. */
    onSaveQueueAsPlaylist: (name: String, songs: List<Song>, onResult: (String) -> Unit) -> Unit,
    /** Waveform and bookmarks of the current track. */
    extras: PlayerExtrasViewModel,
    /** The audio visualizer's preferences and playback reading. */
    visualizer: VisualizerViewModel,
    /** The audio inspector (Audio details). */
    audioDetails: AudioDetailsViewModel,
    /** Opens the equalizer's own controls (from Audio details). */
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the track's tags (Music information). */
    onShowMusicInfo: (Song) -> Unit = {},
    /** Whether the current song is hidden from Smart Playlists. */
    isHiddenFromMixes: State<Boolean> = mutableStateOf(false),
    /** Hides the song from (or returns it to) Smart Playlists; null leaves the action out. */
    onSetHiddenFromMixes: ((Song, Boolean) -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    /** Songs of the Smart Radio in the queue (empty when none): "New radio picks" shows for these. */
    radioSongIds: Set<Long> = emptySet(),
    onRefreshRadio: (() -> Unit)? = null,
    /** The outcome of an Add to playlist started here ("Added to â€¦", "Already in â€¦"), shown once. */
    playlistMessage: String? = null,
    onPlaylistMessageShown: () -> Unit = {},
    onOpenArtist: ((Long) -> Unit)? = null,
    onOpenAlbum: ((Long) -> Unit)? = null,
    onOpenPlaylist: ((Long) -> Unit)? = null,
    originatingPlaylistName: String? = null,
    onShareSongCard: ((Song) -> Unit)? = null,
    onCustomArtwork: ((Song) -> Unit)? = null,
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
    /** When embedded in a split-screen pane, shows an expand action to open full screen. */
    onExpand: (() -> Unit)? = null,
) {
    // Stable state only; the position is read by PlaybackProgress and the lyrics alone, so the
    // rest of this screen does not recompose four times per second.
    val playbackState by playbackRepository.collectStablePlaybackState()
    val position = playbackRepository.collectPlaybackPosition()
    val duration = playbackRepository.collectPlaybackDuration()
    val song = playbackState.currentSong
    val isPlaying =
        playbackState.status == PlaybackStatus.PLAYING ||
            playbackState.status == PlaybackStatus.BUFFERING

    // The player is one object (PlayerTransitionState): dragging the artwork / title
    // down collapses it into the mini player; sideways swipes change the track.
    val transition = LocalPlayerTransition.current
    // Tracks are a strip (previous | current | next) moved by one offset: the swipe drives
    // it directly and every track change (swipe, buttons, end of song) slides it.
    val carousel = rememberTrackCarouselState()
    TrackChangeEffect(carousel, song, playbackState.currentIndex, playbackState.previousSong, playbackState.nextSong)
    val latestState by rememberUpdatedState(playbackState)
    // The page scrolls (artwork and controls, then the lyrics); dragging down collapses the player
    // only while it is at the top, otherwise the drag scrolls back up.
    val pageScroll = rememberScrollState()
    // Closing while scrolled down (Back from the lyrics): the page scrolls back to the top as the player
    // closes, so the artwork travels from the card in view to the mini player instead of from off screen.
    if (transition != null) {
        LaunchedEffect(transition) {
            snapshotFlow { transition.progress.targetValue == 0f && transition.fraction < 1f }
                .distinctUntilChanged()
                .collect { closing ->
                    if (closing && pageScroll.value > 0) pageScroll.animateScrollTo(0, tween(CLOSE_SCROLL_MS, easing = Motion.Standard))
                }
        }
    }
    var showAudioDetails by rememberSaveable { mutableStateOf(false) }
    var showVisualizer by rememberSaveable { mutableStateOf(false) }
    var lyricsExpanded by rememberSaveable { mutableStateOf(false) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Which tab of the queue sheet is open, or null when it is closed.
    var queueSheetPage by rememberSaveable { mutableStateOf<Int?>(null) }
    val collapseDrag =
        if (transition != null) {
            Modifier.playerDrag(
                state = transition,
                expandsUpward = false,
                collapseBothDirections = isLandscape,
                canStart = {
                    (isLandscape || pageScroll.value == 0) &&
                        !lyricsExpanded &&
                        queueSheetPage == null &&
                        !showVisualizer &&
                        !showAudioDetails
                },
            )
        } else {
            Modifier
        }
    val trackSwipe =
        Modifier.trackCarouselSwipe(
            state = carousel,
            canGoNext = { latestState.nextSong != null },
            canGoPrevious = { latestState.previousSong != null },
            // A swipe always changes the song (never a restart), matching the page it showed.
            skip = { direction -> if (direction > 0) playbackRepository.skipNext() else playbackRepository.skipToPreviousItem() },
        )
    val reduceMotion = rememberReduceMotion()
    // The tabs it shows: all from the menu, only the queue and history from the Queue button.
    var queueSheetPages by rememberSaveable { mutableStateOf(QUEUE_SHEET_ALL_PAGES) }
    // The neighbour cards: side by side (the default on every entry) or stacked behind the current
    // one. The animated value is read only while drawing, so the page does not recompose per frame;
    // a tap mid-way simply retargets the running spring.
    var stacked by rememberSaveable { mutableStateOf(false) }
    val stack = remember { Animatable(if (stacked) 1f else 0f, visibilityThreshold = 0.001f) }
    // One cover video for the current card: a track change within the album keeps it running.
    val coverVideo = rememberCoverVideoHost()
    LaunchedEffect(stacked) { stack.animateTo(if (stacked) 1f else 0f, Motion.gestureSettle()) }
    val landscapeLyrics = rememberLandscapeLyricsTransitionState(initialExpanded = lyricsExpanded)
    LaunchedEffect(isLandscape) {
        if (isLandscape && lyricsExpanded && !landscapeLyrics.isExpanded) {
            landscapeLyrics.progress.snapTo(1f)
        }
    }
    LaunchedEffect(isLandscape, landscapeLyrics.isExpanded) {
        if (isLandscape) lyricsExpanded = landscapeLyrics.isExpanded
    }
    if (transition != null) {
        LaunchedEffect(transition, landscapeLyrics) {
            snapshotFlow { transition.fraction == 0f }
                .distinctUntilChanged()
                .collect { closed -> if (closed) landscapeLyrics.snapCollapsed() }
        }
    }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(playlistMessage) {
        val text = playlistMessage ?: return@LaunchedEffect
        onPlaylistMessageShown()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(text)
    }

    fun playPause() = if (isPlaying) playbackRepository.pause() else playbackRepository.play()

    fun previous() {
        if (position.value > RESTART_THRESHOLD_MS || latestState.previousSong == null) {
            playbackRepository.skipPrevious()
        } else {
            carousel.skipFromButton(-1) { playbackRepository.skipToPreviousItem() }
        }
    }

    fun next() {
        lyricsExpanded = false
        if (landscapeLyrics.isOpen) scope.launch { landscapeLyrics.collapse() }
        if (pageScroll.value != 0 || pageScroll.isScrollInProgress) {
            scope.launch { pageScroll.scrollTo(0) }
        }
        if (latestState.nextSong != null) {
            carousel.skipFromButton(1) { playbackRepository.skipNext() }
        } else {
            playbackRepository.skipNext()
        }
    }

    val menuActions =
        NowPlayingMenuActions(
            hasLocalFile =
                !com.erhu.erhu.core.model.RemoteRef
                    .isStreamUri(song?.uri),
            onMusicInfo = { song?.let(onShowMusicInfo) },
            onAudioDetails = { showAudioDetails = true },
            onAddBookmark = {
                extras.addBookmarkAtCurrentPosition { error ->
                    Toast.makeText(context, error ?: context.getString(R.string.player_bookmark_added), Toast.LENGTH_SHORT).show()
                }
            },
            onBookmarks = {
                queueSheetPages = QUEUE_SHEET_ALL_PAGES
                queueSheetPage = QUEUE_SHEET_PAGE_MARKS
            },
            onAddToPlaylist = { song?.let(onAddToPlaylist) },
            onToggleHidden =
                onSetHiddenFromMixes?.let { setHidden ->
                    {
                        val target = song
                        if (target != null) {
                            val hide = !isHiddenFromMixes.value
                            setHidden(target, hide)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result =
                                    snackbarHostState.showSnackbar(
                                        message =
                                            context.getString(
                                                if (hide) R.string.player_hidden_smart_playlists else R.string.player_shown_smart_playlists,
                                            ),
                                        actionLabel = context.getString(R.string.action_undo),
                                        duration = SnackbarDuration.Short,
                                    )
                                if (result == SnackbarResult.ActionPerformed) setHidden(target, !hide)
                            }
                        }
                    }
                },
            onStartRadio = onStartRadio,
            onRefreshRadio = onRefreshRadio?.takeIf { song?.id in radioSongIds },
            onQueue = {
                queueSheetPages = QUEUE_SHEET_ALL_PAGES
                queueSheetPage = QUEUE_SHEET_PAGE_QUEUE
            },
            onVisualizer = { showVisualizer = true },
            onEqualizer = onOpenEqualizer,
            onShareSongCard = onShareSongCard?.let { action -> { song?.let { action(it) } } },
            onCustomArtwork = onCustomArtwork?.let { action -> { song?.let { action(it) } } },
        )

    // The backdrop sits behind the whole scaffold, so it also fills the area
    // behind the status and gesture bars.
    // The artwork backdrop is what the glass controls frost.
    // Already a strong blur of the artwork: the glass over it needs no blur of its own.
    val artworkBackdrop = rememberGlassBackdrop("nowPlayingArtwork", preBlurred = true)
    androidx.compose.runtime.DisposableEffect(carousel, transition, artworkBackdrop) {
        val syncFrozen: (Boolean) -> Unit = { carouselMoving ->
            val transitionMoving = transition != null && transition.fraction > 0f && transition.fraction < 1f
            artworkBackdrop.frozen = transitionMoving || carouselMoving
        }
        carousel.onMovingChanged = syncFrozen
        onDispose {
            if (carousel.onMovingChanged === syncFrozen) carousel.onMovingChanged = null
        }
    }
    LaunchedEffect(transition, carousel, artworkBackdrop) {
        snapshotFlow {
            (transition != null && transition.fraction > 0f && transition.fraction < 1f) || carousel.isMoving
        }.distinctUntilChanged()
            .collect { moving -> artworkBackdrop.frozen = moving }
    }
    // The lyrics surfaces take their colours from the playing song's artwork (cached per artwork).
    // Applied once a skip's card motion has settled, so the colour fade never shares its frames.
    val lyricsColors = rememberLyricsColors(song, changeDelayMs = TRACK_CHANGE_SETTLE_MS)
    val nextAfterSong =
        playbackState.nextIndex
            .takeIf { it >= 0 && playbackState.queue.size > 1 }
            ?.let { nextIdx ->
                val afterIdx =
                    when {
                        nextIdx + 1 < playbackState.queue.size -> nextIdx + 1
                        playbackState.repeatMode == RepeatMode.ALL -> 0
                        else -> -1
                    }
                playbackState.queue.getOrNull(afterIdx)?.takeIf { it.id != song?.id && it.id != playbackState.nextSong?.id }
            }
    LaunchedEffect(song?.id, playbackState.nextSong?.id, nextAfterSong?.id, playbackState.previousSong?.id) {
        kotlinx.coroutines.delay(TRACK_CHANGE_SETTLE_MS)
        listOfNotNull(playbackState.nextSong, nextAfterSong, playbackState.previousSong).forEach { candidate ->
            prewarmLyricsPalette(context, candidate)
        }
    }
    val customColors = LocalCustomColors.current
    val isDominantTheme = com.erhu.erhu.core.designsystem.theme.LocalIsDominantColorTheme.current
    val useOpaquePlayerBackground = customColors.disableNowPlayingBlur
    val customBgOverride =
        customColors.disableNowPlayingBlur &&
            customColors.enabled &&
            customColors.nowPlayingBgColor != null &&
            if (isDominantTheme) customColors.overrideNowPlayingBgEnabled else true
    val glassTokens = LocalGlassTokens.current
    val opaquePlayerBackground =
        when {
            customBgOverride -> customColors.nowPlayingBgColor!!.copy(alpha = 1f)
            useOpaquePlayerBackground && glassTokens != null -> glassTokens.backgroundColors().first().copy(alpha = 1f)
            else -> MaterialTheme.colorScheme.background.copy(alpha = 1f)
        }
    val collapsingTitle = rememberCollapsingTitleState()
    Box(modifier = modifier.fillMaxSize().then(collapseDrag)) {
        // Draw outside both the animated graphics layer and the recorded glass source.
        // If a device drops either decorative layer, the library still cannot show through.
        Box(
            modifier =
                Modifier.fillMaxSize().drawBehind {
                    val reveal = ((transition?.fraction ?: 1f) / BACKDROP_REVEAL_END).coerceIn(0f, 1f)
                    drawRect(opaquePlayerBackground.copy(alpha = reveal))
                },
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .revealWithPlayer(transition, start = 0f, end = BACKDROP_REVEAL_END, rise = 0.dp)
                    .glassBackdropSource(
                        backdrop = artworkBackdrop,
                        enabled = !customColors.plainCards,
                        ignoreGlobalToggle = true,
                    ),
        ) {
            if (useOpaquePlayerBackground) {
                if (!customBgOverride && glassTokens != null) {
                    GlassBackground(glass = glassTokens, modifier = Modifier.fillMaxSize()) {}
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(opaquePlayerBackground))
                }
            } else {
                // The neighbours' backdrops are rendered ahead, so a skip never blurs live mid-animation.
                GlassArtworkBackdrop(
                    song = song,
                    upcoming = listOf(playbackState.nextSong, nextAfterSong, playbackState.previousSong),
                    deferMissWhile = { carousel.isMoving },
                )
            }
        }
        AppScaffold(
            containerColor = Color.Transparent,
            contentBackdrop = artworkBackdrop,
            // Its top bar is not glass: nothing samples the page itself.
            contentIsBackdrop = false,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                val playlistId =
                    playbackState.currentCollection
                        ?.takeIf {
                            it.kind == com.erhu.erhu.core.model.CollectionKind.PLAYLIST
                        }?.id
                val showPlaylistTitle = playlistId != null && !originatingPlaylistName.isNullOrBlank() && onOpenPlaylist != null
                CompositionLocalProvider(LocalGlassBackdrop provides artworkBackdrop) {
                    OverlayHeader(
                        navigation = if (onExpand != null) null else TopBarNavigation.Detail(onBackClick),
                        title = if (showPlaylistTitle) originatingPlaylistName else stringResource(R.string.player_title),
                        subtitle = if (showPlaylistTitle) stringResource(R.string.playing_from_playlist).uppercase() else null,
                        collapsingTitle = collapsingTitle,
                        showScrim = false,
                        onTitleClick = onExpand ?: if (showPlaylistTitle) ({ onOpenPlaylist(playlistId) }) else null,
                        actions = {
                            if (onExpand != null) {
                                PressIconButton(onClick = onExpand) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInFull,
                                        contentDescription = "Expand player",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            NowPlayingMenu(
                                actions = menuActions,
                                isHidden = isHiddenFromMixes.value,
                                loopOn = playbackState.abLoop?.enabled == true,
                                enabled = song != null,
                                downloadSong = song,
                            )
                        },
                        modifier =
                            Modifier
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                                .revealWithPlayer(transition, start = 0.45f, end = 0.9f, rise = -REVEAL_RISE),
                    )
                }
            },
        ) { innerPadding ->
            val topPadding = innerPadding.calculateTopPadding()
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (onExpand != null) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onExpand,
                                )
                            } else {
                                Modifier
                            },
                        ).padding(
                            top = if (isLandscape || song == null) topPadding else 0.dp,
                            bottom = innerPadding.calculateBottomPadding(),
                        ),
            ) {
                if (song == null) {
                    EmptyState(message = stringResource(R.string.player_empty_message))
                } else if (isLandscape) {
                    val artists by if (libraryRepository != null) {
                        remember(libraryRepository, song.id) {
                            libraryRepository.getArtistsForSong(song.id)
                        }.collectAsState(initial = emptyList())
                    } else {
                        remember { mutableStateOf(emptyList()) }
                    }
                    val albumId by if (libraryRepository != null) {
                        remember(libraryRepository, song.id) {
                            libraryRepository.getAlbumIdForSong(song.id)
                        }.collectAsState(initial = null)
                    } else {
                        remember { mutableStateOf<Long?>(null) }
                    }
                    val queueLabel =
                        if (playbackState.queue.size > 1) {
                            val locale = AppLocaleManager.activeLocale(context)
                            stringResource(
                                R.string.player_queue_position,
                                LocaleFormatters.formatInteger(playbackState.currentIndex + 1, locale),
                                LocaleFormatters.formatInteger(playbackState.queue.size, locale),
                            )
                        } else {
                            null
                        }
                    val isFoldableLandscape =
                        LocalConfiguration.current.smallestScreenWidthDp >= 600
                    NowPlayingLandscapeContent(
                        song = song,
                        playbackState = playbackState,
                        playbackRepository = playbackRepository,
                        position = position,
                        duration = duration,
                        extras = extras,
                        queueLabel = queueLabel,
                        isPlaying = isPlaying,
                        isFavorite = isFavorite,
                        lyrics = lyrics.value,
                        lyricsActions = lyricsActions,
                        lyricsColors = lyricsColors,
                        transition = transition,
                        reduceMotion = reduceMotion,
                        libraryRepository = libraryRepository,
                        animatedArtworkRepository = animatedArtworkRepository,
                        coverVideo = coverVideo,
                        customArtworkPath = customArtworkPath,
                        isCustomAnimated = isCustomAnimated,
                        artists = artists,
                        albumId = albumId,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onToggleFavorite = { onToggleFavorite(song) },
                        onSeek = { playbackRepository.seekTo(it) },
                        onShuffle = { playbackRepository.setShuffleModeEnabled(!playbackState.shuffleModeEnabled) },
                        onPrevious = ::previous,
                        onPlayPause = ::playPause,
                        onNext = ::next,
                        onRepeat = { playbackRepository.setRepeatMode(playbackState.repeatMode.next()) },
                        onAddToPlaylist = menuActions.onAddToPlaylist,
                        onQueue = {
                            queueSheetPages = QUEUE_SHEET_QUEUE_PAGES
                            queueSheetPage = QUEUE_SHEET_PAGE_QUEUE
                        },
                        onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                        snackbarHostState = snackbarHostState,
                        isFoldableLandscape = isFoldableLandscape,
                        lyricsTransition = landscapeLyrics,
                    )
                    BackHandler(enabled = landscapeLyrics.isOpen) { scope.launch { landscapeLyrics.collapse() } }
                } else {
                    // One scrolling page: the first screen is the card carousel, progress and controls,
                    // with the lyrics heading just showing at the bottom; the lyrics follow below.
                    CompositionLocalProvider(LocalCollapsingTitle provides collapsingTitle) {
                        ReportTitleScroll(pageScroll)
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val viewport = maxHeight
                            Column(modifier = Modifier.fillMaxSize().verticalScroll(pageScroll)) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(viewport - LYRICS_PEEK)
                                            .padding(top = topPadding + Spacing.sm, bottom = Spacing.md),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                                ) {
                                val isPlayerSettledOpen by remember(transition) {
                                    derivedStateOf { transition == null || transition.isSettledOpen }
                                }
                                TrackCarousel(
                                    state = carousel,
                                    previous = playbackState.previousSong,
                                    current = song,
                                    next = playbackState.nextSong,
                                    reduceMotion = reduceMotion,
                                    stack = { stack.value },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .zIndex(1f)
                                            .then(trackSwipe),
                                ) { track, isCurrent, distance, slot ->
                                    CarouselCard(
                                        track = track,
                                        isCurrent = isCurrent,
                                        distance = distance,
                                        transition = transition,
                                        isFavorite = isFavorite,
                                        onToggleFavorite = { onToggleFavorite(track) },
                                        // A neighbour card is a shortcut to its track: the same motion as a swipe.
                                        onSelect = {
                                            carousel.skipFromButton(slot) { direction ->
                                                if (direction >
                                                    0
                                                ) {
                                                    playbackRepository.skipNext()
                                                } else {
                                                    playbackRepository.skipToPreviousItem()
                                                }
                                            }
                                        },
                                        selectable = !stacked,
                                        // The live cover plays only while Now Playing is settled open (never while expanding or collapsing).
                                        isPlaying = isPlaying && isPlayerSettledOpen,
                                        libraryRepository = libraryRepository,
                                        animatedArtworkRepository = animatedArtworkRepository,
                                        coverVideo = coverVideo,
                                        onOpenArtist = onOpenArtist,
                                        onOpenAlbum = onOpenAlbum,
                                        customArtworkPath = if (isCurrent) customArtworkPath else null,
                                        isCustomAnimated = if (isCurrent) isCustomAnimated else false,
                                        isCarouselMoving = { carousel.isMoving },
                                    )
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.heroGutter),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    // Playback timeline and transport controls maintain natural LTR direction
                                    // in all locales, matching iOS and Android media player guidelines.
                                    val playerIconInk =
                                        LocalCustomColors.current.takeIf { it.enabled }?.iconColor ?: MaterialTheme.colorScheme.onSurface
                                    CompositionLocalProvider(
                                        LocalLayoutDirection provides LayoutDirection.Ltr,
                                        LocalContentColor provides playerIconInk,
                                    ) {
                                        PlaybackProgress(
                                            position = position,
                                            duration = duration,
                                            fallbackDurationMs = song.durationMs,
                                            extras = extras,
                                            loop = playbackState.abLoop,
                                            queueLabel =
                                                if (playbackState.queue.size > 1) {
                                                    val locale = AppLocaleManager.activeLocale(context)
                                                    stringResource(
                                                        R.string.player_queue_position,
                                                        LocaleFormatters.formatInteger(playbackState.currentIndex + 1, locale),
                                                        LocaleFormatters.formatInteger(playbackState.queue.size, locale),
                                                    )
                                                } else {
                                                    null
                                                },
                                            onSeek = { playbackRepository.seekTo(it) },
                                            isPlaying = isPlaying,
                                            accent = seekAccent(lyricsColors),
                                            reduceMotion = reduceMotion,
                                            modifier = Modifier.revealWithPlayer(transition, start = 0.30f, end = 0.72f),
                                        )

                                        TransportControls(
                                            playbackState = playbackState,
                                            isPlaying = isPlaying,
                                            onShuffle = { playbackRepository.setShuffleModeEnabled(!playbackState.shuffleModeEnabled) },
                                            // The playing song, the same as the menu's Add to playlist.
                                            onAddToPlaylist = menuActions.onAddToPlaylist,
                                            onPrevious = ::previous,
                                            onPlayPause = ::playPause,
                                            onNext = ::next,
                                            onQueue = {
                                                queueSheetPages = QUEUE_SHEET_QUEUE_PAGES
                                                queueSheetPage = QUEUE_SHEET_PAGE_QUEUE
                                            },
                                            onRepeat = { playbackRepository.setRepeatMode(playbackState.repeatMode.next()) },
                                            stacked = stacked,
                                            onToggleStack = { stacked = !stacked },
                                            stackProgress = { stack.value },
                                            modifier = Modifier.revealWithPlayer(transition, start = 0.35f, end = 0.76f),
                                        )
                                    }
                                }
                            }
                            PortraitLyricsPanel(
                                songId = song.id,
                                pageScroll = pageScroll,
                                transition = transition,
                                lyrics = lyrics,
                                position = position,
                                isPlaying = isPlaying,
                                actions = lyricsActions,
                                colors = lyricsColors,
                                onSeek = { playbackRepository.seekTo(it) },
                                onExpand = { lyricsExpanded = true },
                                song = song,
                                onPlayPause = ::playPause,
                                modifier =
                                    Modifier
                                        .padding(horizontal = Spacing.heroGutter)
                                        .height((viewport * LYRICS_PANEL_SHARE).coerceIn(LYRICS_PANEL_MIN_HEIGHT, LYRICS_PANEL_MAX_HEIGHT))
                                        .revealWithPlayer(transition, start = 0.54f, end = 0.98f),
                            )
                            // Clear of the gesture bar at the end of the page.
                            Spacer(modifier = Modifier.navigationBarsPadding().height(Spacing.xl))
                        }
                    }
                    }
                }
            }
        }
        // The full lyrics rise over the player (same session, same position source); back collapses them.
        AnimatedVisibility(
            visible = lyricsExpanded && !isLandscape && song != null,
            enter = slideInVertically(tween(Motion.NAVIGATION, easing = Motion.Decelerate)) { it / 3 } + fadeIn(tween(Motion.CONTENT)),
            exit = slideOutVertically(tween(Motion.CONTENT, easing = Motion.Accelerate)) { it / 3 } + fadeOut(tween(Motion.MICRO)),
        ) {
            val shown = song ?: return@AnimatedVisibility
            ExpandedLyrics(
                song = shown,
                lyrics = lyrics.value,
                position = position,
                isPlaying = isPlaying,
                actions = lyricsActions,
                colors = lyricsColors,
                onSeek = { playbackRepository.seekTo(it) },
                onPlayPause = ::playPause,
                onPrevious = ::previous,
                onNext = ::next,
                onCollapse = { lyricsExpanded = false },
                modifier =
                    Modifier
                        .background(Brush.verticalGradient(lyricsColors.gradient))
                        .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = showVisualizer,
            enter =
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                    androidx.compose.animation.scaleIn(
                        initialScale = 0.96f,
                        animationSpec = androidx.compose.animation.core.tween(240),
                    ),
            exit =
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) +
                    androidx.compose.animation.scaleOut(
                        targetScale = 0.97f,
                        animationSpec = androidx.compose.animation.core.tween(180),
                    ),
        ) {
            VisualizerScreen(
                playbackState = playbackState,
                viewModel = visualizer,
                onPlayPause = ::playPause,
                onPrevious = { playbackRepository.skipPrevious() },
                onNext = { playbackRepository.skipNext() },
                onClose = { showVisualizer = false },
            )
        }
        if (showAudioDetails) {
            AudioDetailsScreen(
                viewModel = audioDetails,
                onOpenEqualizer = {
                    showAudioDetails = false
                    onOpenEqualizer()
                },
                onClose = { showAudioDetails = false },
            )
        }
        queueSheetPage?.let { page ->
            QueueSheet(
                playbackState = playbackState,
                playbackRepository = playbackRepository,
                lyrics = lyrics.value,
                position = position,
                isPlaying = isPlaying,
                onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                extras = extras,
                initialPage = page,
                pages = queueSheetPages,
                onDismiss = { queueSheetPage = null },
                lyricsActions = lyricsActions,
            )
        }
    }
}

/** Isolates [lyrics] state reads so async lyrics loads do not recompose NowPlayingScreen or TrackCarousel. */
@Composable
@Suppress("LongParameterList")
private fun PortraitLyricsPanel(
    songId: Long,
    pageScroll: androidx.compose.foundation.ScrollState,
    transition: PlayerTransitionState?,
    lyrics: State<SongLyrics?>,
    position: State<Long>,
    isPlaying: Boolean,
    actions: LyricsActions?,
    colors: LyricsColors,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    song: Song,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lookupEnabled by remember(pageScroll, transition) {
        derivedStateOf { pageScroll.value > 0 && (transition == null || transition.isSettledOpen) }
    }
    LyricsPanel(
        songId = songId,
        lookupEnabled = lookupEnabled,
        lyrics = lyrics.value,
        position = position,
        isPlaying = isPlaying,
        actions = actions,
        colors = colors,
        onSeek = onSeek,
        onExpand = onExpand,
        showControls = true,
        song = song,
        onPlayPause = onPlayPause,
        headerModifier =
            Modifier.pointerInput(onExpand) {
                var totalUp = 0f
                val thresholdPx = 48.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { totalUp = 0f },
                    onDragCancel = { totalUp = 0f },
                    onDragEnd = {
                        if (totalUp <= -thresholdPx) onExpand()
                        totalUp = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount < 0f || totalUp < 0f) {
                            totalUp += dragAmount
                            change.consume()
                        }
                    },
                )
            },
        modifier = modifier,
    )
}

/**
 * The seek bar with elapsed / total time. Playback ticks only reach [ElapsedTime] (recomposed) and
 * the bar (redrawn); a drag previews the position until release.
 */
@Composable
@Suppress("LongParameterList")
private fun PlaybackProgress(
    position: State<Long>,
    duration: State<Long>,
    fallbackDurationMs: Long,
    extras: PlayerExtrasViewModel,
    loop: AbLoopState?,
    queueLabel: String?,
    onSeek: (Long) -> Unit,
    isPlaying: Boolean,
    accent: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    queueLabelAlpha: () -> Float = { 1f },
    disableGlow: Boolean = false,
    fontSizeBoostSp: Float = 0f,
) {
    val totalDurationMs = (if (duration.value > 0L) duration.value else fallbackDurationMs).coerceAtLeast(1L)
    // Bookmarks load independently on track changes. Only the progress area needs to
    // recompose when they arrive; the artwork/gesture region stays undisturbed.
    val bookmarks by extras.bookmarks.collectAsState()
    val bookmarkPositions = remember(bookmarks) { bookmarks.map { it.positionMs } }
    var previewMs by remember { mutableStateOf<Long?>(null) }

    val queueLabelStyle =
        MaterialTheme.typography.labelSmall.let {
            if (fontSizeBoostSp > 0f) {
                it.copy(fontSize = androidx.compose.ui.unit.TextUnit(it.fontSize.value + fontSizeBoostSp, androidx.compose.ui.unit.TextUnitType.Sp))
            } else {
                it
            }
        }
    val metadataStyle =
        TextStyles.metadata.let {
            if (fontSizeBoostSp > 0f) {
                it.copy(fontSize = androidx.compose.ui.unit.TextUnit(it.fontSize.value + fontSizeBoostSp, androidx.compose.ui.unit.TextUnitType.Sp))
            } else {
                it
            }
        }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val locale = AppLocaleManager.activeLocale(LocalContext.current)
            ElapsedTime(
                position = position,
                previewMs = previewMs,
                totalDurationMs = totalDurationMs,
                style = metadataStyle,
            )
            if (queueLabel != null) {
                Text(
                    text = queueLabel,
                    style = queueLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = queueLabelAlpha() },
                )
            }
            Text(text = LocaleFormatters.formatDurationClock(totalDurationMs, locale), style = metadataStyle)
        }
        LinearSeekBar(
            position = position,
            isPlaying = isPlaying,
            previewPositionMs = previewMs,
            durationMs = totalDurationMs,
            bookmarkPositions = bookmarkPositions,
            loop = loop,
            accent = accent,
            track = MaterialTheme.colorScheme.onSurface.copy(alpha = SEEK_TRACK_ALPHA),
            bookmarkColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SEEK_BOOKMARK_ALPHA),
            reduceMotion = reduceMotion,
            onPreview = { previewMs = it },
            onSeek = onSeek,
            disableGlow = disableGlow,
        )
    }
}

/**
 * The seek bar's accent: the artwork palette's accent (a tint of the cover's hue, chosen to read on
 * a dark surface) on the player's dark backdrop; the theme's primary when the palette is a light one.
 */
@Composable
private fun seekAccent(colors: LyricsColors): Color {
    val isLightScreen = MaterialTheme.colorScheme.background.luminance() > 0.5f
    if (isLightScreen) {
        return if (colors.accent.luminance() > LIGHT_PALETTE_LUMINANCE) {
            androidx.compose.ui.graphics.lerp(colors.accent, MaterialTheme.colorScheme.onSurface, 0.5f)
        } else {
            colors.accent
        }
    }
    return if (colors.surface.luminance() < LIGHT_PALETTE_LUMINANCE) colors.accent else MaterialTheme.colorScheme.primary
}

private const val LIGHT_PALETTE_LUMINANCE = 0.4f
private const val SEEK_TRACK_ALPHA = 0.22f
private const val SEEK_BOOKMARK_ALPHA = 0.8f

/** Elapsed time (the drag preview while scrubbing). The one text that follows playback ticks. */
@Composable
private fun ElapsedTime(
    position: State<Long>,
    previewMs: Long?,
    totalDurationMs: Long,
    style: androidx.compose.ui.text.TextStyle = TextStyles.metadata,
) {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val clamped = (previewMs ?: position.value).coerceIn(0L, totalDurationMs)
    Text(text = LocaleFormatters.formatDurationClock(clamped, locale), style = style)
}

private fun RepeatMode.next(): RepeatMode =
    when (this) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
    }

/** How long a scrolled page takes to return to the top when the player closes. */
private const val CLOSE_SCROLL_MS = 180

@Composable
@Suppress("LongParameterList", "LongMethod")
private fun NowPlayingLandscapeContent(
    song: Song,
    playbackState: PlaybackState,
    playbackRepository: PlaybackRepository,
    position: State<Long>,
    duration: State<Long>,
    extras: PlayerExtrasViewModel,
    queueLabel: String?,
    isPlaying: Boolean,
    isFavorite: State<Boolean>,
    lyrics: SongLyrics?,
    lyricsActions: LyricsActions?,
    lyricsColors: LyricsColors,
    transition: PlayerTransitionState?,
    reduceMotion: Boolean,
    libraryRepository: LibraryRepository?,
    animatedArtworkRepository: AnimatedArtworkRepository?,
    coverVideo: CoverVideoHost?,
    customArtworkPath: String?,
    isCustomAnimated: Boolean,
    artists: List<com.erhu.erhu.core.model.Artist>,
    albumId: Long?,
    onOpenArtist: ((Long) -> Unit)?,
    onOpenAlbum: ((Long) -> Unit)?,
    onToggleFavorite: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onQueue: () -> Unit,
    onSaveQueueAsPlaylist: (name: String, songs: List<Song>, onResult: (String) -> Unit) -> Unit,
    snackbarHostState: SnackbarHostState,
    isFoldableLandscape: Boolean,
    lyricsTransition: LandscapeLyricsTransitionState,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val queueRemovalUndo = rememberQueueRemovalUndo(context, playbackRepository, snackbarHostState)
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    val lyricsTopShape = RoundedCornerShape(topStart = Radius.large, topEnd = Radius.large)
    val sideButtonsEnabled by remember(lyricsTransition) {
        derivedStateOf { lyricsTransition.fraction < 0.2f }
    }
    val lyricsNestedScroll = remember(lyricsTransition, scope) { landscapeLyricsNestedScroll(lyricsTransition, scope) }

    if (showSaveQueueDialog) {
        val currentIndex = playbackState.currentIndex.coerceAtLeast(0)
        val queueToSave = playbackState.queue.drop(currentIndex)
        PlaylistNameDialog(
            title = stringResource(R.string.queue_save_as_playlist_title),
            onDismiss = { showSaveQueueDialog = false },
            onConfirm = { name ->
                showSaveQueueDialog = false
                onSaveQueueAsPlaylist(name, queueToSave) { message ->
                    scope.launch { snackbarHostState.showSnackbar(message) }
                }
            },
        )
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Spacing.lg),
    ) {
        val normalArtSide =
            if (isFoldableLandscape) {
                minOf(maxWidth * 0.34f, maxHeight * 0.36f).coerceAtLeast(120.dp)
            } else {
                minOf(maxWidth * 0.42f, maxHeight - Spacing.sm - Spacing.md).coerceAtLeast(120.dp)
            }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // 0: Artwork (always measured at normalArtSide; smoothly scaled & translated on GPU)
                LandscapeArtworkCard(
                    song = song,
                    artSide = normalArtSide,
                    isPlaying = isPlaying,
                    lyricsColors = lyricsColors,
                    transition = transition,
                    libraryRepository = libraryRepository,
                    animatedArtworkRepository = animatedArtworkRepository,
                    coverVideo = coverVideo,
                    customArtworkPath = customArtworkPath,
                    isCustomAnimated = isCustomAnimated,
                )

                // 1: Song details (moves over 3rd / last once progress & transport are placed)
                LyricsSurfaceTheme(lyricsColors) {
                    CardMetadata(
                        track = song,
                        showAlbum = true,
                        favorite = {
                            FavoriteButton(
                                isFavorite = isFavorite.value,
                                songId = song.id,
                                onClick = onToggleFavorite,
                                modifier = Modifier.offset(x = 11.dp),
                            )
                        },
                        artists = artists,
                        albumId = albumId,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        startPadding = 0.dp,
                        fontSizeBoostSp = if (isFoldableLandscape) 2f else 0f,
                        modifier = Modifier.revealWithPlayer(transition, start = 0.25f, end = 0.68f),
                    )
                }

                val landscapeIconInk =
                    LocalCustomColors.current.takeIf { it.enabled }?.iconColor ?: MaterialTheme.colorScheme.onSurface
                // 2: Progress bar (moves over 2nd as space opens above transport)
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    LocalContentColor provides landscapeIconInk,
                ) {
                    PlaybackProgress(
                        position = position,
                        duration = duration,
                        fallbackDurationMs = song.durationMs,
                        extras = extras,
                        loop = playbackState.abLoop,
                        queueLabel = queueLabel,
                        queueLabelAlpha = { (1f - lyricsTransition.fraction / 0.35f).coerceIn(0f, 1f) },
                        onSeek = onSeek,
                        isPlaying = isPlaying,
                        accent = seekAccent(lyricsColors),
                        reduceMotion = reduceMotion,
                        disableGlow = LocalCustomColors.current.disableLandscapeGlow,
                        fontSizeBoostSp = if (isFoldableLandscape) 2f else 0f,
                        modifier = Modifier.revealWithPlayer(transition, start = 0.30f, end = 0.72f),
                    )
                }

                // 3: Transport controls (moves over 1st as soon as space opens under artwork)
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    LocalContentColor provides landscapeIconInk,
                ) {
                    TransportControls(
                        playbackState = playbackState,
                        isPlaying = isPlaying,
                        onShuffle = onShuffle,
                        onAddToPlaylist = onAddToPlaylist,
                        onPrevious = onPrevious,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onQueue = onQueue,
                        onRepeat = onRepeat,
                        stacked = false,
                        onToggleStack = {},
                        showUtilityRow = false,
                        modifier = Modifier.revealWithPlayer(transition, start = 0.35f, end = 0.76f),
                    )
                }

                // 4: Add-to-playlist side button (fades out as lyrics card widens)
                CompositionLocalProvider(LocalContentColor provides landscapeIconInk) {
                    PressIconButton(onClick = onAddToPlaylist, enabled = sideButtonsEnabled) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.playlist_add_to_title),
                        )
                    }
                }

                // 5: Queue side button (fades out as lyrics card widens)
                CompositionLocalProvider(LocalContentColor provides landscapeIconInk) {
                    PressIconButton(onClick = onQueue, enabled = sideButtonsEnabled) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.player_menu_queue),
                        )
                    }
                }

                // 6: Lyrics card (lengthens 1:1 with swipe & widens continuously)
                LyricsPanel(
                    songId = song.id,
                    lookupEnabled = transition == null || transition.isSettledOpen,
                    lyrics = lyrics,
                    position = position,
                    isPlaying = isPlaying,
                    actions = lyricsActions,
                    colors = lyricsColors,
                    onSeek = onSeek,
                    onExpand = { scope.launch { lyricsTransition.toggle() } },
                    expanded = false,
                    song = song,
                    onPlayPause = onPlayPause,
                    shape = lyricsTopShape,
                    headerModifier = Modifier.landscapeLyricsDrag(lyricsTransition, headerOnly = true),
                    expansionProgress = { lyricsTransition.fraction },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .landscapeLyricsDrag(lyricsTransition, headerOnly = false)
                            .nestedScroll(lyricsNestedScroll)
                            .revealWithPlayer(transition, start = 0.40f, end = 0.82f),
                )
                // 7: Embedded full-functionality Queue underneath shrunk artwork (foldable landscape only)
                if (isFoldableLandscape) {
                    LyricsSurfaceTheme(lyricsColors) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .revealWithPlayer(transition, start = 0.40f, end = 0.82f)
                                    .nowPlayingSurface(lyricsColors, lyricsTopShape, isLyricsCard = true)
                                    .clip(lyricsTopShape),
                        ) {
                            QueuePage(
                                playbackState = playbackState,
                                playbackRepository = playbackRepository,
                                onRemove = queueRemovalUndo::remove,
                                onShuffleUpcoming = { playbackRepository.shuffleUpcoming() },
                                onSaveAsPlaylist = { showSaveQueueDialog = true },
                            )
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val spacingXsPx = Spacing.xs.roundToPx()
            val spacingSmPx = Spacing.sm.roundToPx()
            val spacingMdPx = Spacing.md.roundToPx()
            val spacingLgPx = Spacing.lg.roundToPx()
            val minExpandedArtPx = 88.dp.roundToPx()
            val minLyricsPeekPx = 84.dp.roundToPx()

            val t = lyricsTransition.fraction
            // Bottom-up staggered cascade driven directly by swipe progress t (0..1):
            // 1. Side buttons fade out immediately so the lyrics card can widen cleanly.
            val sideButtonsAlpha = (1f - t / 0.22f).coerceIn(0f, 1f)
            // 2. Album art shrinks and rises first, opening space underneath on the left.
            val artT = smoothstep((t / 0.72f).coerceIn(0f, 1f))
            // 3. Elements move over into the opened left space in bottom-up order:
            //    transport controls first -> progress bar second -> song details last.
            val transportT = smoothstep(((t - 0.04f) / 0.38f).coerceIn(0f, 1f))
            val progressT = smoothstep(((t - 0.26f) / 0.40f).coerceIn(0f, 1f))
            val metadataT = smoothstep(((t - 0.48f) / 0.42f).coerceIn(0f, 1f))
            // 4. Lyrics card lengthens 1:1 with t and widens smoothly to both edges.
            val lyricsRightT = smoothstep((t / 0.45f).coerceIn(0f, 1f))
            val lyricsLeftT = smoothstep(((t - 0.08f) / 0.78f).coerceIn(0f, 1f))

            // Measure artwork at its fixed normal size (never re-measures during drag).
            val normalArtColW = (width * 0.42f).roundToInt()
            val normalArtColH = (height - spacingSmPx - spacingMdPx).coerceAtLeast(1)
            val normalArtSidePx = normalArtSide.roundToPx().coerceAtLeast(1)
            val artworkPlaceable = measurables[0].measure(Constraints.fixed(normalArtSidePx, normalArtSidePx))
            val normalArtX = (normalArtColW - normalArtSidePx) / 2
            val normalArtY =
                if (isFoldableLandscape) {
                    spacingSmPx
                } else {
                    spacingSmPx + (normalArtColH - normalArtSidePx) / 2
                }
            val normalArtCenterX = normalArtX + normalArtSidePx / 2f
            val normalArtCenterY = normalArtY + normalArtSidePx / 2f

            // Measure metadata, progress, and transport independently at their interpolated widths.
            val normalControlsX = normalArtColW + spacingLgPx
            val normalControlsW = (width - normalControlsX).coerceAtLeast(1)
            val expandedLeftW = ((width * 0.44f).roundToInt() - spacingMdPx).coerceAtLeast(1)

            val metadataW = lerp(normalControlsW.toFloat(), expandedLeftW.toFloat(), metadataT).roundToInt().coerceAtLeast(1)
            val progressW = lerp(normalControlsW.toFloat(), expandedLeftW.toFloat(), progressT).roundToInt().coerceAtLeast(1)
            val transportW = lerp(normalControlsW.toFloat(), expandedLeftW.toFloat(), transportT).roundToInt().coerceAtLeast(1)

            val metadataPlaceable =
                measurables[1].measure(Constraints(minWidth = metadataW, maxWidth = metadataW, minHeight = 0, maxHeight = height))
            val progressPlaceable =
                measurables[2].measure(Constraints(minWidth = progressW, maxWidth = progressW, minHeight = 0, maxHeight = height))
            val transportPlaceable =
                measurables[3].measure(Constraints(minWidth = transportW, maxWidth = transportW, minHeight = 0, maxHeight = height))

            val metadataH = metadataPlaceable.height
            val progressH = progressPlaceable.height
            val transportH = transportPlaceable.height

            val embeddedQueueTop = normalArtY + normalArtSidePx + spacingSmPx

            // Normal (t = 0) right-column vertical stack: metadata -> progress -> transport.
            // In foldable landscape, distribute extra vertical room so the right Lyrics card
            // lines up at the exact same top edge and height as the left Queue card.
            val baseRightStackH = metadataH + spacingSmPx + progressH + spacingXsPx + transportH
            val extraRightSpace =
                if (isFoldableLandscape) {
                    (embeddedQueueTop - spacingSmPx - spacingXsPx - baseRightStackH).coerceAtLeast(0)
                } else {
                    0
                }
            val normalMetadataY = spacingXsPx + (extraRightSpace * 0.25f).roundToInt()
            val normalProgressY = normalMetadataY + metadataH + spacingSmPx + (extraRightSpace * 0.35f).roundToInt()
            val normalTransportY = normalProgressY + progressH + spacingXsPx + (extraRightSpace * 0.40f).roundToInt()

            // Expanded (t = 1) left-column bottom stack: metadata -> sm -> progress -> xs -> transport -> sm.
            val expandedTransportY = (height - spacingSmPx - transportH).coerceAtLeast(0)
            val expandedProgressY = (expandedTransportY - spacingXsPx - progressH).coerceAtLeast(0)
            val expandedMetadataY = (expandedProgressY - spacingSmPx - metadataH).coerceAtLeast(0)

            val metadataX = lerp(normalControlsX.toFloat(), 0f, metadataT).roundToInt()
            val metadataY = lerp(normalMetadataY.toFloat(), expandedMetadataY.toFloat(), metadataT).roundToInt()
            val progressX = lerp(normalControlsX.toFloat(), 0f, progressT).roundToInt()
            val progressY = lerp(normalProgressY.toFloat(), expandedProgressY.toFloat(), progressT).roundToInt()
            val transportX = lerp(normalControlsX.toFloat(), 0f, transportT).roundToInt()
            val transportY = lerp(normalTransportY.toFloat(), expandedTransportY.toFloat(), transportT).roundToInt()

            // Expanded artwork target sits centered in the space above song details on the left.
            val expandedArtSlotH = (expandedMetadataY - spacingXsPx).coerceAtLeast(minExpandedArtPx)
            val expandedArtSidePx =
                if (isFoldableLandscape) {
                    minOf((expandedLeftW * 0.78f).roundToInt(), expandedArtSlotH)
                        .coerceAtLeast(minExpandedArtPx)
                } else {
                    minOf((expandedLeftW * 0.78f).roundToInt(), expandedArtSlotH)
                        .coerceAtLeast(minExpandedArtPx)
                        .coerceAtMost(normalArtSidePx)
                }
            val expandedArtCenterX = expandedLeftW / 2f
            val expandedArtCenterY = expandedArtSlotH / 2f

            // Measure flanking utility buttons.
            val loose = Constraints(minWidth = 0, maxWidth = width, minHeight = 0, maxHeight = height)
            val addPlaceable = measurables[4].measure(loose)
            val queuePlaceable = measurables[5].measure(loose)

            val embeddedQueueX = if (isFoldableLandscape) queuePlaceable.width + spacingSmPx else 0
            val embeddedQueueW = normalArtColW.coerceAtLeast(1)
            val alignedArtX = if (isFoldableLandscape) embeddedQueueX else normalArtX
            val alignedArtCenterX = alignedArtX + normalArtSidePx / 2f

            // Measure lyrics card at its interpolated bounds.
            val normalLyricsTop =
                if (isFoldableLandscape) {
                    maxOf(normalTransportY + transportH + spacingSmPx, embeddedQueueTop)
                        .coerceIn(0, (height - minLyricsPeekPx).coerceAtLeast(0))
                } else {
                    (normalTransportY + transportH + spacingSmPx)
                        .coerceIn(0, (height - minLyricsPeekPx).coerceAtLeast(0))
                }
            val travel = normalLyricsTop.toFloat().coerceAtLeast(1f)
            if (lyricsTransition.travelPx != travel) lyricsTransition.travelPx = travel

            val normalLyricsLeft =
                if (isFoldableLandscape) {
                    embeddedQueueX + embeddedQueueW + spacingLgPx / 2
                } else {
                    normalControlsX + addPlaceable.width + spacingSmPx
                }
            val normalLyricsRight =
                if (isFoldableLandscape) {
                    (width - spacingSmPx).coerceAtLeast(normalLyricsLeft + 1)
                } else {
                    (width - queuePlaceable.width - spacingSmPx).coerceAtLeast(normalLyricsLeft + 1)
                }
            val expandedLyricsLeft = (width * 0.44f).roundToInt() + spacingSmPx
            val expandedLyricsRight = width

            val lyricsTop = lerp(normalLyricsTop.toFloat(), 0f, t).roundToInt()
            val lyricsLeft = lerp(normalLyricsLeft.toFloat(), expandedLyricsLeft.toFloat(), lyricsLeftT).roundToInt()
            val lyricsRight = lerp(normalLyricsRight.toFloat(), expandedLyricsRight.toFloat(), lyricsRightT).roundToInt()
            val lyricsW = (lyricsRight - lyricsLeft).coerceAtLeast(1)
            val lyricsH = (height - lyricsTop).coerceAtLeast(1)
            val lyricsPlaceable = measurables[6].measure(Constraints.fixed(lyricsW, lyricsH))
            val alignedQueueTop = if (isFoldableLandscape) normalLyricsTop else embeddedQueueTop
            val embeddedQueueH = (height - alignedQueueTop).coerceAtLeast(1)
            val embeddedQueuePlaceable =
                if (isFoldableLandscape && measurables.size > 7) {
                    measurables[7].measure(Constraints.fixed(embeddedQueueW, embeddedQueueH))
                } else {
                    null
                }

            layout(width, height) {
                embeddedQueuePlaceable?.placeWithLayer(embeddedQueueX, alignedQueueTop, zIndex = 0f) {
                    alpha = sideButtonsAlpha
                }
                val addX = if (isFoldableLandscape) 0 else normalControlsX
                val addY = if (isFoldableLandscape) normalArtY + queuePlaceable.height + spacingSmPx else normalLyricsTop
                addPlaceable.placeWithLayer(addX, addY, zIndex = 0f) {
                    alpha = sideButtonsAlpha
                    val s = lerp(0.85f, 1f, sideButtonsAlpha)
                    scaleX = s
                    scaleY = s
                }
                val queueX = if (isFoldableLandscape) 0 else width - queuePlaceable.width
                val queueY = if (isFoldableLandscape) normalArtY else normalLyricsTop
                queuePlaceable.placeWithLayer(queueX, queueY, zIndex = 0f) {
                    alpha = sideButtonsAlpha
                    val s = lerp(0.85f, 1f, sideButtonsAlpha)
                    scaleX = s
                    scaleY = s
                }
                metadataPlaceable.placeRelative(metadataX, metadataY, zIndex = 0.5f)
                progressPlaceable.placeRelative(progressX, progressY, zIndex = 0.5f)
                transportPlaceable.placeRelative(transportX, transportY, zIndex = 0.5f)
                artworkPlaceable.placeWithLayer(alignedArtX, normalArtY, zIndex = 1f) {
                    val effectiveArtT = artT * (transition?.fraction ?: 1f)
                    val s = lerp(1f, expandedArtSidePx.toFloat() / normalArtSidePx.toFloat(), effectiveArtT)
                    scaleX = s
                    scaleY = s
                    translationX = lerp(0f, expandedArtCenterX - alignedArtCenterX, effectiveArtT)
                    translationY = lerp(0f, expandedArtCenterY - normalArtCenterY, effectiveArtT)
                }
                lyricsPlaceable.placeRelative(lyricsLeft, lyricsTop, zIndex = 2f)
            }
        }
    }
}

/**
 * Landscape Now Playing artwork card: fades its surface backing with [transition], measures the
 * unclipped artwork start bounds, and lets [playerArtworkTravel] own clipping during travel.
 */
@Composable
private fun LandscapeArtworkCard(
    song: Song,
    artSide: Dp,
    isPlaying: Boolean,
    lyricsColors: LyricsColors,
    transition: PlayerTransitionState?,
    libraryRepository: LibraryRepository?,
    animatedArtworkRepository: AnimatedArtworkRepository?,
    coverVideo: CoverVideoHost?,
    customArtworkPath: String?,
    isCustomAnimated: Boolean,
) {
    Box(modifier = Modifier.size(artSide)) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha =
                            if (transition != null) {
                                ((transition.fraction - 0.25f) / 0.40f).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                    }.nowPlayingSurface(lyricsColors, Radius.largeShape),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(Spacing.xs)
                    .onGloballyPositioned { coordinates ->
                        if (transition != null) {
                            val bounds = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
                            if (bounds.width > 0f && transition.measuredCardArtworkBounds != bounds) {
                                transition.measuredCardArtworkBounds = bounds
                            }
                        }
                    },
        ) {
            HeroAnimatedArtwork(
                song = song,
                isCurrent = true,
                isPlaying = isPlaying && (transition == null || transition.isSettledOpen),
                libraryRepository = libraryRepository,
                animatedArtworkRepository = animatedArtworkRepository,
                coverVideo = coverVideo,
                customArtworkPath = customArtworkPath,
                isCustomAnimated = isCustomAnimated,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .playerArtworkTravel(transition),
            )
        }
    }
}
