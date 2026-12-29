@file:Suppress("detekt:All")

package com.erhu.erhu.feature.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.erhu.erhu.core.common.perf.Interactions
import com.erhu.erhu.core.designsystem.component.AppScaffold
import com.erhu.erhu.core.designsystem.component.EmptyState
import com.erhu.erhu.core.designsystem.component.GlassMenu
import com.erhu.erhu.core.designsystem.component.GlassMenuAnchor
import com.erhu.erhu.core.designsystem.component.GlassMenuDivider
import com.erhu.erhu.core.designsystem.component.GlassMenuItem
import com.erhu.erhu.core.designsystem.component.GlassMenuSection
import com.erhu.erhu.core.designsystem.component.LocalCollapsingTitle
import com.erhu.erhu.core.designsystem.component.OverlayHeader
import com.erhu.erhu.core.designsystem.component.LocalUseStarFavoriteIcon
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.component.favoriteIcon
import com.erhu.erhu.core.designsystem.component.ReportInteraction
import com.erhu.erhu.core.designsystem.component.ReportTitleScroll
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.component.forScrollingContent
import com.erhu.erhu.core.designsystem.component.glassMenuTrigger
import com.erhu.erhu.core.designsystem.component.rememberCollapsingTitleState
import com.erhu.erhu.core.designsystem.component.selectionJiggle
import com.erhu.erhu.core.designsystem.foundation.ArtworkSize
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.Album
import com.erhu.erhu.core.model.Artist
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.feature.library.mix.RadioSeed
import com.erhu.erhu.core.common.R as CommonR

/** Opens the custom artwork picker dialog for an individual song from any song context menu. */
val LocalOnCustomArtwork = androidx.compose.runtime.compositionLocalOf<((Song) -> Unit)?> { null }

/** Actions offered for a single song wherever it is listed. */
@androidx.compose.runtime.Immutable
internal class SongActions(
    val onToggleFavorite: (Song) -> Unit,
    val onPlayNext: (Song) -> Unit,
    val onAddToQueue: (Song) -> Unit,
    /** Smart Radio from this song: a new queue of songs like it from the library. */
    val onStartRadio: (Song) -> Unit,
    val onAddToPlaylist: (Song) -> Unit,
    val onFixTags: (Song) -> Unit,
    val onViewMetadata: (Song) -> Unit,
    val onDeleteMusic: (Song) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
fun LibraryScreen(
    viewModel: LibraryViewModel,
    playlistsViewModel: PlaylistsViewModel,
    section: LibrarySection,
    onOpenDrawer: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSmartPlaylist: (mixKey: String) -> Unit,
    onOpenRadio: (albumId: Long) -> Unit,
    onOpenSongs: () -> Unit,
    onSelectSection: (LibrarySection) -> Unit,
    isSearchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    chromeScroll: NestedScrollConnection? = null,
) {
    val vybeEnabled = LocalVybeEnabled.current
    val visibleSection = section.visibleWithVybe(vybeEnabled)
    val songs = viewModel.songsPaged.collectAsLazyPagingItems()
    // The library is usable once its first tracks are on screen (reported to the system as "fully drawn").
    ReportDrawnWhen { songs.itemCount > 0 }
    val favoriteSongs = viewModel.favoriteSongsPaged.collectAsLazyPagingItems()
    val albums = viewModel.albumsPaged.collectAsLazyPagingItems()
    val artists = viewModel.artistsPaged.collectAsLazyPagingItems()
    val artistArtwork by viewModel.artistArtwork.collectAsState()
    val candidates by viewModel.metadataCandidates.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    ReportInteraction(Interactions.LIBRARY) { if (isScanning) "scanning" else null }
    val searchQuery by viewModel.librarySearchQuery.collectAsState()
    val recentSearchItems by viewModel.recentSearchItems.collectAsState()
    val recentAlbums by viewModel.recentAlbums.collectAsState()
    val recentPlaylists by playlistsViewModel.recentPlaylists.collectAsState()
    val playlists by playlistsViewModel.playlists.collectAsState()
    // The Library tab is an overview; "More" opens one full shelf (null = the overview).
    var openShelf by rememberSaveable { mutableStateOf<LibraryShelf?>(null) }
    val sectionStates = rememberSaveableStateHolder()
    val albumsGridState = rememberLazyGridState()
    val shownShelf = openShelf.takeIf { visibleSection == LibrarySection.LIBRARY && !isSearchActive }
    var showNewPlaylist by remember { mutableStateOf(false) }
    // Only the playing song's id: position ticks must not recompose the library.
    val currentSongId by viewModel.currentSongId.collectAsState()

    var songForFixTags by remember { mutableStateOf<Song?>(null) }
    var songForViewMetadata by remember { mutableStateOf<Song?>(null) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }
    var songToDelete by remember { mutableStateOf<Song?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    UserMessageEffect(viewModel.userMessage, snackbarHostState, viewModel::consumeUserMessage)
    UserMessageEffect(playlistsViewModel.userMessage, snackbarHostState, playlistsViewModel::consumeUserMessage)

    val actions =
        remember(viewModel) {
            SongActions(
                onToggleFavorite = { viewModel.toggleFavorite(it) },
                onPlayNext = { viewModel.playNext(it) },
                onAddToQueue = { viewModel.addToQueue(it) },
                onStartRadio = { viewModel.startRadio(RadioSeed.Song(it.id)) },
                onAddToPlaylist = { songForPlaylist = it },
                onFixTags = { song ->
                    songForFixTags = song
                    viewModel.searchMetadataForSong(song)
                },
                onViewMetadata = { song ->
                    songForViewMetadata = song
                },
                onDeleteMusic = { song ->
                    songToDelete = song
                },
            )
        }

    val closeSearch = {
        onSearchActiveChange(false)
        viewModel.setLibrarySearchQuery("")
    }
    // Search is a mode of this screen: system Back leaves it (and clears the query).
    BackHandler(enabled = isSearchActive, onBack = closeSearch)
    // Back from a full shelf returns to the Library overview.
    BackHandler(enabled = shownShelf != null) { openShelf = null }

    val isCustomScanEnabled by viewModel.isCustomScanLocationEnabled.collectAsState()
    val customScanPath by viewModel.customScanLocationPath.collectAsState()
    val emptyMessage =
        when {
            isCustomScanEnabled && customScanPath.isNotBlank() ->
                stringResource(CommonR.string.library_empty_songs_folder, customScanPath)
            else -> stringResource(CommonR.string.library_empty_songs_device)
        }

    // Picking a section in the bottom navigation while searching leaves search.
    val songSelection = rememberMultiSelectState<Long>("library-songs")
    val albumSelection = rememberMultiSelectState<Long>("library-albums")
    val artistSelection = rememberMultiSelectState<Long>("library-artists")
    val clearAllSelections: () -> Unit = {
        songSelection.clear()
        albumSelection.clear()
        artistSelection.clear()
    }
    val anySelectionActive = songSelection.isActive || albumSelection.isActive || artistSelection.isActive

    var lastSection by rememberSaveable { mutableStateOf(visibleSection) }
    LaunchedEffect(visibleSection, shownShelf, isSearchActive) {
        clearAllSelections()
        if (visibleSection != lastSection) {
            lastSection = visibleSection
            openShelf = null
            if (isSearchActive) closeSearch()
        }
    }

    val artistCatalogList by viewModel.artistCatalog.collectAsState(initial = emptyList())

    // The page title (section or shelf) merges into the header button as the visible list scrolls.
    val collapsingTitle = rememberCollapsingTitleState()
    AppScaffold(
        topBar = {
            if (anySelectionActive) {
                val activePaging = if (shownShelf == LibraryShelf.FAVORITES) favoriteSongs else songs
                val (selectedCount, allSelected, toggleAll) =
                    when {
                        albumSelection.isActive -> {
                            val keys = albums.itemSnapshotList.items.map { it.id }
                            Triple(
                                albumSelection.count,
                                keys.isNotEmpty() && keys.all { albumSelection.isSelected(it) },
                                { albumSelection.toggleAll(keys) },
                            )
                        }
                        artistSelection.isActive -> {
                            val keys = artistCatalogList.map { it.id }
                            Triple(
                                artistSelection.count,
                                keys.isNotEmpty() && keys.all { artistSelection.isSelected(it) },
                                { artistSelection.toggleAll(keys) },
                            )
                        }
                        else -> {
                            val keys = activePaging.itemSnapshotList.items.map { it.id }
                            Triple(
                                songSelection.count,
                                keys.isNotEmpty() && keys.all { songSelection.isSelected(it) },
                                { songSelection.toggleAll(keys) },
                            )
                        }
                    }
                val selectedDirectSongs =
                    if (songSelection.isActive) {
                        activePaging.itemSnapshotList.items.filter { songSelection.isSelected(it.id) }
                    } else {
                        emptyList()
                    }
                MultiSelectActionHost(
                    visible = true,
                    selectedCount = selectedCount,
                    allSelected = allSelected,
                    onToggleSelectAll = toggleAll,
                    selectedSongs = selectedDirectSongs,
                    libraryViewModel = viewModel,
                    playlistsViewModel = playlistsViewModel,
                    onClearSelection = clearAllSelections,
                    resolveSongs =
                        when {
                            albumSelection.isActive -> ({ viewModel.resolveSongsForAlbums(albumSelection.selectedKeys) })
                            artistSelection.isActive -> ({ viewModel.resolveSongsForArtists(artistSelection.selectedKeys) })
                            else -> null
                        },
                    hasLocalFilesHint = if (albumSelection.isActive || artistSelection.isActive) true else null,
                    deleteSummaryTitle =
                        when {
                            albumSelection.isActive -> (
                                { trackCount ->
                                    val n = albumSelection.count
                                    if (n == 1) "Delete 1 album ($trackCount tracks)?" else "Delete $n albums ($trackCount tracks)?"
                                }
                            )
                            artistSelection.isActive -> (
                                { trackCount ->
                                    val n = artistSelection.count
                                    if (n == 1) "Delete 1 artist ($trackCount tracks)?" else "Delete $n artists ($trackCount tracks)?"
                                }
                            )
                            else -> null
                        },
                )
            } else if (isSearchActive) {
                SearchHeader(
                    query = searchQuery,
                    onQueryChange = viewModel::setLibrarySearchQuery,
                    onClose = closeSearch,
                )
            } else if (shownShelf != null) {
                OverlayHeader(
                    navigation = TopBarNavigation.Detail(onBack = { openShelf = null }),
                    title = stringResource(shownShelf.labelRes),
                    collapsingTitle = collapsingTitle,
                )
            } else {
                OverlayHeader(
                    navigation = TopBarNavigation.TopLevel(onOpenDrawer),
                    title = stringResource(visibleSection.pageTitleRes),
                    collapsingTitle = collapsingTitle,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) { innerPadding ->
        // Both headers float over the content (no opaque bar), so content scrolls under them.
        val scroll = innerPadding.forScrollingContent(topOverlay = true)
        if (isSearchActive) {
            val searchResults by viewModel.librarySearchResults.collectAsState()
            val searchArtists by viewModel.librarySearchArtists.collectAsState()
            val searchAlbums by viewModel.librarySearchAlbums.collectAsState()
            SearchContent(
                query = searchQuery,
                songs = searchResults,
                artists = searchArtists,
                albums = searchAlbums,
                artistArtwork = artistArtwork,
                currentSongId = currentSongId,
                recentSearchItems = recentSearchItems,
                onRemoveRecentItem = viewModel::removeRecentSearchItem,
                onClearRecentItems = viewModel::clearRecentSearchItems,
                onSongClick = { index ->
                    searchResults.getOrNull(index)?.let { viewModel.addRecentSong(it) }
                    viewModel.playSongsFromQueue(searchResults, index)
                },
                onArtistClick = { artist ->
                    viewModel.addRecentArtist(artist)
                    onOpenArtist(artist)
                },
                onAlbumClick = { album ->
                    viewModel.addRecentAlbum(album)
                    onOpenAlbum(album)
                },
                onPlaylistClick = onOpenPlaylist,
                actions = actions,
                topInset = scroll.contentTop,
                bottomInset = scroll.contentBottom,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(scroll.container),
            )
        } else {
            val refreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = { viewModel.triggerScan() },
                state = refreshState,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(scroll.container)
                        .then(if (chromeScroll != null) Modifier.nestedScroll(chromeScroll) else Modifier),
                // The list starts below the overlay header, so the indicator does too.
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = refreshState,
                        isRefreshing = isScanning,
                        modifier =
                            Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = scroll.contentTop),
                    )
                },
            ) {
                // Sections are switched by LibraryNavigationBar in the shell's bottom chrome.
                CompositionLocalProvider(LocalCollapsingTitle provides collapsingTitle) {
                    LibraryContentMotion(visibleSection, shownShelf, sectionStates) { activeSection, activeShelf ->
                        when (activeSection) {
                            LibrarySection.TRACKS -> {
                                // Collected only on the Tracks section, which shows the smart mix cards.
                                val smartMixes by viewModel.smartMixes.collectAsState()
                                val featuredViewModel = hiltViewModel<FeaturedAlbumsViewModel>()
                                val featuredAlbums by featuredViewModel.albums.collectAsState()
                                val radioAlbums by featuredViewModel.homeRadios.collectAsState()
                                val songTitles by viewModel.songTitles.collectAsState(initial = emptyList())
                                HomeFeed(
                                    songs = songs,
                                    songTitles = songTitles,
                                    smartMixes = smartMixes,
                                    featuredAlbums = featuredAlbums,
                                    radioAlbums = radioAlbums,
                                    artistArtwork = artistArtwork,
                                    recentAlbums = recentAlbums,
                                    recentPlaylists = recentPlaylists,
                                    currentSongId = currentSongId,
                                    isScanning = isScanning,
                                    onSongClick = { viewModel.playFromLibrary(it, SongSource.ALL_SONGS) },
                                    onAlbumClick = onOpenAlbum,
                                    onOpenRadio = onOpenRadio,
                                    onPlaylistClick = { onOpenPlaylist(it.id) },
                                    onSmartPlaylistClick = onOpenSmartPlaylist,
                                    onSmartPlaylistPlay = viewModel::playSmartMix,
                                    actions = actions,
                                    topInset = scroll.contentTop,
                                    bottomInset = scroll.contentBottom,
                                    emptyMessage = emptyMessage,
                                    songSelection = songSelection,
                                )
                            }
                            LibrarySection.ALBUMS ->
                                AlbumsTab(
                                    albums = albums,
                                    titles = viewModel.albumTitles,
                                    topInset = scroll.contentTop,
                                    bottomInset = scroll.contentBottom,
                                    onAlbumClick = onOpenAlbum,
                                    gridState = albumsGridState,
                                    selection = albumSelection,
                                )
                            LibrarySection.LIBRARY, LibrarySection.ARTISTS ->
                                if (activeSection == LibrarySection.LIBRARY && activeShelf == null) {
                                    LibraryOverview(
                                        playlists = playlists,
                                        favoriteSongs = favoriteSongs,
                                        songs = songs,
                                        artists = artists,
                                        artistArtwork = artistArtwork,
                                        isScanning = isScanning,
                                        actions =
                                            LibraryOverviewActions(
                                                onMore = { openShelf = it },
                                                onMoreSongs = onOpenSongs,
                                                onPlaylistClick = { onOpenPlaylist(it.id) },
                                                onNewPlaylist = { showNewPlaylist = true },
                                                onFavoriteClick = { viewModel.playFromLibrary(it, SongSource.FAVORITES) },
                                                onSongClick = { viewModel.playFromLibrary(it, SongSource.ALL_SONGS) },
                                                onArtistClick = onOpenArtist,
                                            ),
                                        topInset = scroll.contentTop,
                                        bottomInset = scroll.contentBottom,
                                    )
                                } else {
                                    LibraryHub(
                                        shelf = activeShelf ?: LibraryShelf.ARTISTS,
                                        playlists = playlists,
                                        favoriteSongs = favoriteSongs,
                                        artistArtwork = artistArtwork,
                                        artistCatalog = viewModel.artistCatalog,
                                        currentSongId = currentSongId,
                                        onFavoriteClick = { viewModel.playFromLibrary(it, SongSource.FAVORITES) },
                                        onPlaylistClick = { onOpenPlaylist(it.id) },
                                        onNewPlaylist = { showNewPlaylist = true },
                                        onArtistClick = onOpenArtist,
                                        actions = actions,
                                        topInset = scroll.contentTop,
                                        bottomInset = scroll.contentBottom,
                                        favoriteSelection = songSelection,
                                        artistSelection = artistSelection,
                                    )
                                }
                            LibrarySection.VYBE -> {
                                if (vybeEnabled) {
                                    com.erhu.erhu.feature.library.vybe.VybeScreen(
                                        topInset = scroll.contentTop,
                                        bottomInset = scroll.contentBottom,
                                        currentSongId = currentSongId,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    songForFixTags?.let { song ->
        FixTagsDialog(
            song = song,
            candidates = candidates,
            onDismiss = { songForFixTags = null },
            onSaveTags = { title, artist, album, year, genre, bpm ->
                viewModel.writeTags(song, title, artist, album, year, genre, bpm)
                songForFixTags = null
            },
        )
    }

    songForViewMetadata?.let { song ->
        ViewMetadataScreen(
            song = song,
            viewModel = hiltViewModel(),
            libraryViewModel = viewModel,
            onDismiss = { songForViewMetadata = null },
        )
    }

    if (showNewPlaylist) {
        PlaylistNameDialog(
            title = stringResource(CommonR.string.playlist_new),
            onDismiss = { showNewPlaylist = false },
            onConfirm = { name ->
                playlistsViewModel.createPlaylist(name)
                showNewPlaylist = false
            },
        )
    }

    songForPlaylist?.let { song ->
        AddToPlaylistDialog(
            song = song,
            viewModel = playlistsViewModel,
            onDismiss = { songForPlaylist = null },
        )
    }

    songToDelete?.let { song ->
        DeleteSongConfirmationDialog(
            song = song,
            onConfirm = { viewModel.deleteSong(song) },
            onDismiss = { songToDelete = null },
        )
    }
}

@Composable
internal fun SongsTab(
    songs: LazyPagingItems<Song>,
    currentSongId: Long?,
    isScanning: Boolean,
    onSongClick: (Song) -> Unit,
    actions: SongActions,
    topInset: Dp,
    bottomInset: Dp,
    emptyIcon: ImageVector,
    modifier: Modifier = Modifier,
    emptyMessage: String = stringResource(CommonR.string.library_empty_songs_rescan),
    selection: MultiSelectState<Long>? = null,
) {
    if (songs.itemCount == 0) {
        EmptyState(
            message = if (isScanning) stringResource(CommonR.string.library_scanning) else emptyMessage,
            icon = emptyIcon,
            modifier = Modifier.padding(top = topInset, bottom = bottomInset),
        )
    } else {
        val listState = rememberLazyListState()
        // The page title merges into the header button as this scrolls.
        ReportTitleScroll(listState)
        ScrollToTopOnReselect(listState)
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = listContentPadding(topInset, bottomInset),
        ) {
            items(
                count = songs.itemCount,
                key = songs.itemKey { it.id },
            ) { index ->
                val song = songs[index]
                if (song != null) {
                    val selecting = selection?.isActive == true
                    val selected = selection?.isSelected(song.id) == true
                    LibrarySongRow(
                        song = song,
                        isCurrent = song.id == currentSongId,
                        onClick = { if (selecting) selection?.toggle(song.id) else onSongClick(song) },
                        onLongClick = selection?.let { { it.enter(song.id) } },
                        selectionMode = selecting,
                        isSelected = selected,
                        actions = actions,
                    )
                }
            }
        }
    }
}

/** A library track row with the favorite toggle and the song menu. Shared with the album and playlist pages. */
@Composable
internal fun LibrarySongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    actions: SongActions,
    modifier: Modifier = Modifier,
    showTrackNumber: Boolean = false,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    showReorderHandle: Boolean = false,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var menuOpened by remember { mutableStateOf(false) }
    TrackRow(
        song = song,
        isCurrent = isCurrent,
        onClick = onClick,
        onLongClick = onLongClick,
        isSelected = isSelected,
        modifier = modifier,
        showTrackNumber = showTrackNumber,
        leadingContent = leadingContent,
    ) {
        if (selectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = Spacing.md).size(22.dp),
            )
            return@TrackRow
        }
        if (showReorderHandle) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = stringResource(CommonR.string.queue_cd_reorder),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize.small * 1.15f),
                )
            }
        } else {
            // Smaller glyphs inside full-size touch targets: the title stays the strongest element.
            PressIconButton(onClick = { actions.onToggleFavorite(song) }) {
                val starSize = if (LocalUseStarFavoriteIcon.current) IconSize.small * 1.15f else IconSize.small
                Icon(
                    imageVector = favoriteIcon(song.isFavorite),
                    contentDescription =
                        stringResource(
                            if (song.isFavorite) CommonR.string.song_cd_favorite_remove else CommonR.string.song_cd_favorite_add,
                        ),
                    tint = if (song.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(starSize).selectionJiggle(song.isFavorite, identity = song.id, expressive = true),
                )
            }
        }
        GlassMenuAnchor {
            PressIconButton(
                modifier = Modifier.glassMenuTrigger(),
                onClick = {
                    menuOpened = true
                    menuExpanded = true
                },
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(CommonR.string.song_cd_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize.small),
                )
            }
            if (menuOpened) {
                GlassMenu(
                    label = stringResource(CommonR.string.song_cd_options),
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    GlassMenuSection(stringResource(CommonR.string.menu_section_playback))
                    GlassMenuItem(
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        text = { Text(stringResource(CommonR.string.song_menu_play_next)) },
                        onClick = {
                            menuExpanded = false
                            actions.onPlayNext(song)
                        },
                    )
                    GlassMenuItem(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        text = { Text(stringResource(CommonR.string.song_menu_add_to_queue)) },
                        onClick = {
                            menuExpanded = false
                            actions.onAddToQueue(song)
                        },
                    )
                    if (LocalVybeEnabled.current) {
                        GlassMenuItem(
                            icon = Icons.Default.Radio,
                            text = { Text(stringResource(CommonR.string.song_menu_start_radio)) },
                            onClick = {
                                menuExpanded = false
                                actions.onStartRadio(song)
                            },
                        )
                    }
                    GlassMenuDivider()
                    GlassMenuSection(stringResource(CommonR.string.menu_section_library))
                    com.erhu.erhu.feature.library.remote.SmbDownloadMenuItem(listOf(song), "Download song") { menuExpanded = false }
                    GlassMenuItem(
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        text = { Text(stringResource(CommonR.string.song_menu_add_to_playlist)) },
                        onClick = {
                            menuExpanded = false
                            actions.onAddToPlaylist(song)
                        },
                    )
                    val onCustomArtwork = LocalOnCustomArtwork.current
                    if (onCustomArtwork != null) {
                        GlassMenuItem(
                            icon = Icons.Default.Image,
                            text = { Text("Add cover") },
                            onClick = {
                                menuExpanded = false
                                onCustomArtwork(song)
                            },
                        )
                    }
                    GlassMenuItem(
                        icon = Icons.Default.AutoFixHigh,
                        text = { Text(stringResource(CommonR.string.song_menu_fix_tags)) },
                        onClick = {
                            menuExpanded = false
                            actions.onFixTags(song)
                        },
                    )
                    GlassMenuItem(
                        icon = Icons.Default.Info,
                        text = { Text(stringResource(CommonR.string.song_menu_view_metadata)) },
                        onClick = {
                            menuExpanded = false
                            actions.onViewMetadata(song)
                        },
                    )
                    GlassMenuItem(
                        icon = Icons.Default.DeleteOutline,
                        destructive = true,
                        text = { Text(stringResource(CommonR.string.menu_delete_music)) },
                        onClick = {
                            menuExpanded = false
                            actions.onDeleteMusic(song)
                        },
                    )
                    if (onRemoveFromPlaylist != null) {
                        GlassMenuItem(
                            icon = Icons.Default.RemoveCircleOutline,
                            destructive = true,
                            text = { Text(stringResource(CommonR.string.song_menu_remove_from_playlist)) },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsTab(
    albums: LazyPagingItems<Album>,
    titles: kotlinx.coroutines.flow.Flow<List<String>>,
    topInset: Dp,
    bottomInset: Dp,
    onAlbumClick: (Album) -> Unit,
    modifier: Modifier = Modifier,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState = rememberLazyGridState(),
    selection: MultiSelectState<Long>? = null,
) {
    if (albums.itemCount == 0) {
        EmptyState(
            message = stringResource(CommonR.string.library_empty_albums_rescan),
            icon = LibrarySection.ALBUMS.icon,
            modifier = Modifier.padding(top = topInset, bottom = bottomInset),
        )
    } else {
        // The page title merges into the header button as this scrolls.
        ReportTitleScroll(gridState)
        ScrollToTopOnReselect(gridState)
        val labels by titles.collectAsState(initial = emptyList())
        val indexedLabels = labels.takeIf { it.size == albums.itemCount }.orEmpty()
        LibraryFastScroll(
            labels = indexedLabels,
            topInset = topInset,
            bottomInset = bottomInset,
            onJump = { gridState.requestScrollToItem(it) },
            modifier = modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = ArtworkSize.gridMin),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                contentPadding =
                    PaddingValues(
                        start = Spacing.screenGutter,
                        end = Spacing.screenGutter,
                        top = Spacing.sm + topInset,
                        bottom = Spacing.lg + bottomInset,
                    ),
            ) {
                items(
                    count = albums.itemCount,
                    key = albums.itemKey { it.id },
                ) { index ->
                    val album = albums[index]
                    if (album != null) {
                        val selecting = selection?.isActive == true
                        AlbumTile(
                            album = album,
                            onClick = { if (selecting) selection?.toggle(album.id) else onAlbumClick(album) },
                            onLongClick = selection?.let { { it.enter(album.id) } },
                            selectionMode = selecting,
                            isSelected = selection?.isSelected(album.id) == true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtistsTab(
    catalog: kotlinx.coroutines.flow.Flow<List<Artist>>,
    artwork: Map<Long, String>,
    topInset: Dp,
    bottomInset: Dp,
    onArtistClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
    selection: MultiSelectState<Long>? = null,
) {
    val artists by catalog.collectAsState(initial = emptyList())
    if (artists.isEmpty()) {
        EmptyState(
            message = stringResource(CommonR.string.library_empty_artists_rescan),
            icon = LibraryShelf.ARTISTS.icon,
            modifier = Modifier.padding(top = topInset, bottom = bottomInset),
        )
    } else {
        // Same artwork-first grid as Albums.
        val gridState = rememberLazyGridState()
        // The page title merges into the header button as this scrolls.
        ReportTitleScroll(gridState)
        ScrollToTopOnReselect(gridState)
        val labels = remember(artists) { artists.map { it.name } }
        LibraryFastScroll(
            labels = labels,
            topInset = topInset,
            bottomInset = bottomInset,
            onJump = { gridState.requestScrollToItem(it) },
            modifier = modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = ArtworkSize.gridMin),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                contentPadding =
                    PaddingValues(
                        start = Spacing.screenGutter,
                        end = Spacing.screenGutter,
                        top = Spacing.sm + topInset,
                        bottom = Spacing.lg + bottomInset,
                    ),
            ) {
                items(artists, key = { it.id }) { artist ->
                    val selecting = selection?.isActive == true
                    ArtistTile(
                        artist = artist,
                        artworkUri = artwork[artist.id],
                        onClick = { if (selecting) selection?.toggle(artist.id) else onArtistClick(artist) },
                        onLongClick = selection?.let { { it.enter(artist.id) } },
                        selectionMode = selecting,
                        isSelected = selection?.isSelected(artist.id) == true,
                    )
                }
            }
        }
    }
}

private fun listContentPadding(
    topInset: Dp,
    bottomInset: Dp,
) = PaddingValues(top = Spacing.sm + topInset, bottom = Spacing.sm + bottomInset)
