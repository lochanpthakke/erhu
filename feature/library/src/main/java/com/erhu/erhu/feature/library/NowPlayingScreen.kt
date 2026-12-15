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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.designsystem.artwork.GlassArtworkBackdrop
import com.erhu.erhu.core.designsystem.component.AppScaffold
import com.erhu.erhu.core.designsystem.component.AppTopBar
import com.erhu.erhu.core.designsystem.component.EmptyState
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.foundation.TextStyles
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
    isFavorite: Boolean,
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
    isHiddenFromMixes: Boolean = false,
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
) {
    // Stable state only; the position is read by PlaybackProgress and the lyrics alone, so the
    // rest of this screen does not recompose four times per second.
    val playbackState by playbackRepository.collectStablePlaybackState()
    val position = playbackRepository.collectPlaybackPosition()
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
    val collapseDrag =
        if (transition != null) {
            Modifier.playerDrag(transition, expandsUpward = false, canStart = { pageScroll.value == 0 })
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
    val gestureRegion = collapseDrag.then(trackSwipe)
    val reduceMotion = rememberReduceMotion()
    // Which tab of the queue sheet is open, or null when it is closed.
    var queueSheetPage by remember { mutableStateOf<Int?>(null) }
    // The tabs it shows: all from the menu, only the queue and history from the Queue button.
    var queueSheetPages by remember { mutableStateOf(QUEUE_SHEET_ALL_PAGES) }
    var showVisualizer by remember { mutableStateOf(false) }
    // The neighbour cards: side by side (the default on every entry) or stacked behind the current
    // one. The animated value is read only while drawing, so the page does not recompose per frame;
    // a tap mid-way simply retargets the running spring.
    var stacked by remember { mutableStateOf(false) }
    val stack = remember { Animatable(0f, visibilityThreshold = 0.001f) }
    // One cover video for the current card: a track change within the album keeps it running.
    val coverVideo = rememberCoverVideoHost()
    LaunchedEffect(stacked) { stack.animateTo(if (stacked) 1f else 0f, Motion.gestureSettle()) }
    var showAudioDetails by remember { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(false) }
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
                            val hide = !isHiddenFromMixes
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
    LaunchedEffect(transition, artworkBackdrop) {
        if (transition != null) {
            snapshotFlow { transition.fraction > 0f && transition.fraction < 1f }
                .distinctUntilChanged()
                .collect { moving -> artworkBackdrop.frozen = moving }
        }
    }
    // The lyrics surfaces take their colours from the playing song's artwork (cached per artwork).
    // Applied once a skip's card motion has settled, so the colour fade never shares its frames.
    val lyricsColors = rememberLyricsColors(song, changeDelayMs = TRACK_CHANGE_SETTLE_MS)
    val opaquePlayerBackground = MaterialTheme.colorScheme.background.copy(alpha = 1f)
    Box(modifier = modifier.fillMaxSize()) {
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
                    .glassBackdropSource(artworkBackdrop),
        ) {
            // The neighbours' backdrops are rendered ahead, so a skip never blurs live mid-animation.
            GlassArtworkBackdrop(song = song, upcoming = listOf(playbackState.nextSong, playbackState.previousSong))
        }
        AppScaffold(
            containerColor = Color.Transparent,
            contentBackdrop = artworkBackdrop,
            // Its top bar is not glass: nothing samples the page itself.
            contentIsBackdrop = false,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AppTopBar(
                    navigation = TopBarNavigation.Detail(onBackClick),
                    title = {
                        val playlistId =
                            playbackState.currentCollection
                                ?.takeIf {
                                    it.kind == com.erhu.erhu.core.model.CollectionKind.PLAYLIST
                                }?.id
                        if (playlistId != null && !originatingPlaylistName.isNullOrBlank() && onOpenPlaylist != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier =
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onOpenPlaylist(playlistId) },
                                    ),
                            ) {
                                Text(
                                    text = stringResource(R.string.playing_from_playlist).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Text(
                                    text = originatingPlaylistName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.player_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                    actions = {
                        NowPlayingMenu(
                            actions = menuActions,
                            isHidden = isHiddenFromMixes,
                            loopOn = playbackState.abLoop?.enabled == true,
                            enabled = song != null,
                            downloadSong = song,
                        )
                    },
                    glass = false,
                    // No band of its own: the page's background runs up behind the title and status bar.
                    containerColor = Color.Transparent,
                    modifier =
                        Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                            .revealWithPlayer(transition, start = 0.45f, end = 0.9f, rise = -REVEAL_RISE),
                )
            },
        ) { innerPadding ->
            val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            ) {
                if (song == null) {
                    EmptyState(message = stringResource(R.string.player_empty_message))
                } else if (isLandscape) {
                    val totalDurationMs =
                        (if (playbackState.durationMs > 0) playbackState.durationMs else song.durationMs).coerceAtLeast(1L)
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
                    NowPlayingLandscapeContent(
                        song = song,
                        playbackState = playbackState,
                        position = position,
                        totalDurationMs = totalDurationMs,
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
                        lyricsExpanded = lyricsExpanded,
                        onToggleExpandLyrics = { lyricsExpanded = !lyricsExpanded },
                    )
                    BackHandler(enabled = lyricsExpanded) { lyricsExpanded = false }
                } else {
                    val totalDurationMs =
                        (if (playbackState.durationMs > 0) playbackState.durationMs else song.durationMs).coerceAtLeast(1L)

                    // One scrolling page: the first screen is the card carousel, progress and controls,
                    // with the lyrics heading just showing at the bottom; the lyrics follow below.
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val viewport = maxHeight
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(pageScroll)) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(viewport - LYRICS_PEEK)
                                        .padding(top = Spacing.sm, bottom = Spacing.md),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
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
                                            .then(gestureRegion),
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
                                        isPlaying = isPlaying && (transition == null || transition.isSettledOpen),
                                        libraryRepository = libraryRepository,
                                        animatedArtworkRepository = animatedArtworkRepository,
                                        coverVideo = coverVideo,
                                        onOpenArtist = onOpenArtist,
                                        onOpenAlbum = onOpenAlbum,
                                        customArtworkPath = if (isCurrent) customArtworkPath else null,
                                        isCustomAnimated = if (isCurrent) isCustomAnimated else false,
                                    )
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.heroGutter),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    // Playback timeline and transport controls maintain natural LTR direction
                                    // in all locales, matching iOS and Android media player guidelines.
                                    CompositionLocalProvider(
                                        LocalLayoutDirection provides LayoutDirection.Ltr,
                                        // The transparent player scaffold can inherit dark ink when glass is off.
                                        LocalContentColor provides Color.White,
                                    ) {
                                        PlaybackProgress(
                                            position = position,
                                            totalDurationMs = totalDurationMs,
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
                                            modifier = Modifier.revealWithPlayer(transition, start = 0.40f, end = 0.84f),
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
                                            modifier = Modifier.revealWithPlayer(transition, start = 0.48f, end = 0.92f),
                                        )
                                    }
                                }
                            }
                            LyricsPanel(
                                songId = song.id,
                                lookupEnabled = pageScroll.value > 0 && (transition == null || transition.isSettledOpen),
                                lyrics = lyrics.value,
                                position = position,
                                isPlaying = isPlaying,
                                actions = lyricsActions,
                                colors = lyricsColors,
                                onSeek = { playbackRepository.seekTo(it) },
                                onExpand = { lyricsExpanded = true },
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
        // The full lyrics rise over the player (same session, same position source); back collapses them.
        AnimatedVisibility(
            visible = lyricsExpanded && LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE && song != null,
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
        if (showVisualizer) {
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

/**
 * The seek bar with elapsed / total time. Playback ticks only reach [ElapsedTime] (recomposed) and
 * the bar (redrawn); a drag previews the position until release.
 */
@Composable
@Suppress("LongParameterList")
private fun PlaybackProgress(
    position: State<Long>,
    totalDurationMs: Long,
    extras: PlayerExtrasViewModel,
    loop: AbLoopState?,
    queueLabel: String?,
    onSeek: (Long) -> Unit,
    isPlaying: Boolean,
    accent: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    // Bookmarks load independently on track changes. Only the progress area needs to
    // recompose when they arrive; the artwork/gesture region stays undisturbed.
    val bookmarks by extras.bookmarks.collectAsState()
    val bookmarkPositions = remember(bookmarks) { bookmarks.map { it.positionMs } }
    var previewMs by remember { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val locale = AppLocaleManager.activeLocale(LocalContext.current)
            ElapsedTime(position = position, previewMs = previewMs, totalDurationMs = totalDurationMs)
            if (queueLabel != null) {
                Text(
                    text = queueLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(text = LocaleFormatters.formatDurationClock(totalDurationMs, locale), style = TextStyles.metadata)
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
        )
    }
}

/**
 * The seek bar's accent: the artwork palette's accent (a tint of the cover's hue, chosen to read on
 * a dark surface) on the player's dark backdrop; the theme's primary when the palette is a light one.
 */
@Composable
private fun seekAccent(colors: LyricsColors): Color =
    if (colors.surface.luminance() < LIGHT_PALETTE_LUMINANCE) colors.accent else MaterialTheme.colorScheme.primary

private const val LIGHT_PALETTE_LUMINANCE = 0.4f
private const val SEEK_TRACK_ALPHA = 0.22f
private const val SEEK_BOOKMARK_ALPHA = 0.8f

/** Elapsed time (the drag preview while scrubbing). The one text that follows playback ticks. */
@Composable
private fun ElapsedTime(
    position: State<Long>,
    previewMs: Long?,
    totalDurationMs: Long,
) {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val clamped = (previewMs ?: position.value).coerceIn(0L, totalDurationMs)
    Text(text = LocaleFormatters.formatDurationClock(clamped, locale), style = TextStyles.metadata)
}

private fun RepeatMode.next(): RepeatMode =
    when (this) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
    }

/** How long a scrolled page takes to return to the top when the player closes. */
private const val CLOSE_SCROLL_MS = 260

@Composable
@Suppress("LongParameterList", "LongMethod")
private fun NowPlayingLandscapeContent(
    song: Song,
    playbackState: PlaybackState,
    position: State<Long>,
    totalDurationMs: Long,
    extras: PlayerExtrasViewModel,
    queueLabel: String?,
    isPlaying: Boolean,
    isFavorite: Boolean,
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
    lyricsExpanded: Boolean,
    onToggleExpandLyrics: () -> Unit,
) {
    val lyricsTopShape = RoundedCornerShape(topStart = Radius.large, topEnd = Radius.large)
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lyricsExpanded) {
            Column(
                modifier =
                    Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .padding(end = Spacing.md, bottom = Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(bottom = Spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    val artSide = minOf(maxWidth * 0.78f, maxHeight).coerceAtLeast(88.dp)
                    Box(modifier = Modifier.size(artSide)) {
                        Box(
                            modifier =
                                Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        alpha =
                                            if (transition != null) {
                                                ((transition.fraction - 0.35f) / 0.45f).coerceIn(0f, 1f)
                                            } else {
                                                1f
                                            }
                                    }.nowPlayingSurface(lyricsColors, Radius.largeShape),
                        )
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
                                    .padding(Spacing.xs)
                                    .clip(Radius.largeShape)
                                    .playerArtworkTravel(transition),
                        )
                    }
                }
                LyricsSurfaceTheme(lyricsColors) {
                    CardMetadata(
                        track = song,
                        showAlbum = false,
                        favorite = { FavoriteButton(isFavorite, song.id, onToggleFavorite) },
                        artists = artists,
                        albumId = albumId,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        modifier = Modifier.revealWithPlayer(transition, start = 0.35f, end = 0.80f),
                    )
                }
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    LocalContentColor provides Color.White,
                ) {
                    PlaybackProgress(
                        position = position,
                        totalDurationMs = totalDurationMs,
                        extras = extras,
                        loop = playbackState.abLoop,
                        queueLabel = null,
                        onSeek = onSeek,
                        isPlaying = isPlaying,
                        accent = seekAccent(lyricsColors),
                        reduceMotion = reduceMotion,
                    )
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
                    )
                }
            }
            LyricsPanel(
                songId = song.id,
                lookupEnabled = transition == null || transition.isSettledOpen,
                lyrics = lyrics,
                position = position,
                isPlaying = isPlaying,
                actions = lyricsActions,
                colors = lyricsColors,
                onSeek = onSeek,
                onExpand = onToggleExpandLyrics,
                expanded = true,
                song = song,
                onPlayPause = onPlayPause,
                shape = lyricsTopShape,
                modifier =
                    Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .padding(start = Spacing.sm),
            )
            return@Row
        }

        BoxWithConstraints(
            modifier =
                Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .padding(top = Spacing.sm, bottom = Spacing.md),
            contentAlignment = Alignment.Center,
        ) {
            val artSide = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
            Box(modifier = Modifier.size(artSide)) {
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                alpha =
                                    if (transition != null) {
                                        ((transition.fraction - 0.35f) / 0.45f).coerceIn(0f, 1f)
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
                                .clip(Radius.largeShape)
                                .playerArtworkTravel(transition),
                    )
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .weight(0.58f)
                    .fillMaxHeight()
                    .padding(start = Spacing.lg, top = Spacing.xs),
        ) {
            LyricsSurfaceTheme(lyricsColors) {
                CardMetadata(
                    track = song,
                    showAlbum = true,
                    favorite = { FavoriteButton(isFavorite, song.id, onToggleFavorite) },
                    artists = artists,
                    albumId = albumId,
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    modifier = Modifier.revealWithPlayer(transition, start = 0.35f, end = 0.80f),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr,
                LocalContentColor provides Color.White,
            ) {
                PlaybackProgress(
                    position = position,
                    totalDurationMs = totalDurationMs,
                    extras = extras,
                    loop = playbackState.abLoop,
                    queueLabel = queueLabel,
                    onSeek = onSeek,
                    isPlaying = isPlaying,
                    accent = seekAccent(lyricsColors),
                    reduceMotion = reduceMotion,
                    modifier = Modifier.revealWithPlayer(transition, start = 0.40f, end = 0.84f),
                )
                Spacer(modifier = Modifier.height(Spacing.xs))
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
                    modifier = Modifier.revealWithPlayer(transition, start = 0.48f, end = 0.92f),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    PressIconButton(onClick = onAddToPlaylist) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.playlist_add_to_title),
                        )
                    }
                    LyricsPanel(
                        songId = song.id,
                        lookupEnabled = transition == null || transition.isSettledOpen,
                        lyrics = lyrics,
                        position = position,
                        isPlaying = isPlaying,
                        actions = lyricsActions,
                        colors = lyricsColors,
                        onSeek = onSeek,
                        onExpand = onToggleExpandLyrics,
                        shape = lyricsTopShape,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .revealWithPlayer(transition, start = 0.54f, end = 0.98f),
                    )
                    PressIconButton(onClick = onQueue) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.player_menu_queue),
                        )
                    }
                }
            }
        }
    }
}
