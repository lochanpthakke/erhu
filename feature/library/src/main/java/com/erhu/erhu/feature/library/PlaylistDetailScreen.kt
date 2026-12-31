package com.erhu.erhu.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.erhu.erhu.core.designsystem.component.AppScaffold
import com.erhu.erhu.core.designsystem.component.EmptyState
import com.erhu.erhu.core.designsystem.component.GlassAlertDialog
import com.erhu.erhu.core.designsystem.component.GlassMenu
import com.erhu.erhu.core.designsystem.component.GlassMenuAnchor
import com.erhu.erhu.core.designsystem.component.GlassMenuItem
import com.erhu.erhu.core.designsystem.component.OverlayHeader
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.component.forScrollingContent
import com.erhu.erhu.core.designsystem.component.glassMenuTrigger
import com.erhu.erhu.core.designsystem.foundation.ArtworkSize
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.foundation.TextStyles
import com.erhu.erhu.core.model.CollectionRef
import com.erhu.erhu.core.model.Playlist
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.TrackOccurrence
import com.erhu.erhu.core.model.TransitionPairKey
import com.erhu.erhu.feature.library.mix.RadioSeed
import com.erhu.erhu.feature.library.transition.CollectionTransitionConnector
import com.erhu.erhu.feature.library.transition.StudioInput
import com.erhu.erhu.feature.library.transition.StudioTrack
import com.erhu.erhu.feature.library.transition.TransitionStudioHost
import com.erhu.erhu.feature.library.transition.TransitionStudioRow
import com.erhu.erhu.feature.library.transition.TransitionStudioViewModel
import com.erhu.erhu.feature.library.transition.rememberCollectionTransitionPairs
import com.erhu.erhu.core.common.R as CommonR

/** Same proportions as the album page header. */
private const val COVER_WIDTH_FRACTION = 0.62f
private const val ACTION_PAIR_WIDTH_FRACTION = 0.92f
private const val MS_PER_MINUTE = 60_000L

/**
 * A playlist's page, built like the album page: the playlist's cover, name and
 * facts, Play / Shuffle and a menu (Edit playlist, Delete playlist), then its
 * songs in playlist order. Tapping a song plays the playlist from that song.
 */
@Composable
@Suppress("LongMethod")
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: PlaylistsViewModel,
    libraryViewModel: LibraryViewModel,
    transitionsViewModel: TransitionStudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(playlistId) { viewModel.openPlaylist(playlistId) }
    val playlist by viewModel.openPlaylist.collectAsState()
    val liveCoverPath by viewModel.openPlaylistLiveCoverPath.collectAsState()
    val currentSongId by libraryViewModel.currentSongId.collectAsState()
    val candidates by libraryViewModel.metadataCandidates.collectAsState()

    var showEditor by remember { mutableStateOf(false) }
    var showStudio by remember { mutableStateOf(false) }
    var studioPair by remember { mutableStateOf<TransitionPairKey?>(null) }
    val entries by viewModel.openPlaylistEntries.collectAsState()
    val songs = remember(entries) { entries.map { it.song } }
    val studioTracks = remember(entries) { entries.map { StudioTrack(it.song, TrackOccurrence(it.song.id, it.position)) } }
    val transitionPairs = rememberCollectionTransitionPairs(CollectionRef.playlist(playlistId), studioTracks, transitionsViewModel)
    val reorder =
        rememberPlaylistReorderState(playlistId, entries, transitionPairs.isNotEmpty()) { snapshot, from, to ->
            viewModel.reorderOpenPlaylist(playlistId, snapshot, from, to)
        }
    val density = LocalDensity.current
    // Trailing drag handle sits directly before the 48.dp overflow menu button and Spacing.xs end inset.
    val handleStartFromEnd = with(density) { (Spacing.xs + 48.dp).toPx() }
    val handleEndFromEnd = with(density) { (Spacing.xs + 96.dp).toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var confirmDelete by remember { mutableStateOf(false) }
    var isSearching by rememberSaveable(playlistId) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(playlistId) { mutableStateOf("") }
    var pickedCoverUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val coverPicker =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.GetContent(),
        ) { uri: android.net.Uri? ->
            if (uri != null) pickedCoverUri = uri
        }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val liveCoverPicker =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        ) { uri: android.net.Uri? ->
            if (uri != null) {
                val tmp = java.io.File(context.cacheDir, "picked_playlist_live_$playlistId.mp4")
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            viewModel.setOpenPlaylistLiveCover(tmp)
                        }
                    } catch (_: Exception) {
                        tmp.delete()
                    }
                }
            }
        }
    androidx.activity.compose.BackHandler(enabled = isSearching) {
        isSearching = false
        searchQuery = ""
    }
    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songForFixTags by remember { mutableStateOf<Song?>(null) }
    var songForViewMetadata by remember { mutableStateOf<Song?>(null) }
    var songToDelete by remember { mutableStateOf<Song?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    UserMessageEffect(viewModel.userMessage, snackbarHostState, viewModel::consumeUserMessage)
    UserMessageEffect(libraryViewModel.userMessage, snackbarHostState, libraryViewModel::consumeUserMessage)

    val actions =
        SongActions(
            onToggleFavorite = { libraryViewModel.toggleFavorite(it) },
            onPlayNext = { libraryViewModel.playNext(it) },
            onAddToQueue = { libraryViewModel.addToQueue(it) },
            onStartRadio = { libraryViewModel.startRadio(RadioSeed.Song(it.id)) },
            onAddToPlaylist = { songsForPlaylist = listOf(it) },
            onFixTags = { song ->
                songForFixTags = song
                libraryViewModel.searchMetadataForSong(song)
            },
            onViewMetadata = { song ->
                songForViewMetadata = song
            },
            onDeleteMusic = { song ->
                songToDelete = song
            },
        )

    val selection = rememberMultiSelectState<Int>(playlistId)
    LaunchedEffect(entries) { selection.retainExisting(entries.mapTo(HashSet()) { it.position }) }
    val renderEntry: @Composable (Int) -> Unit = { index ->
        val entry = reorder.entries[index]
        val song = entry.song
        val selected = selection.isSelected(entry.position)
        LibrarySongRow(
            song = song,
            isCurrent = song.id == currentSongId,
            onClick = {
                when {
                    selection.isActive -> selection.toggle(entry.position)
                    reorder.motion.index == null -> viewModel.playOpenPlaylist(index)
                }
            },
            onLongClick = { selection.enter(entry.position) },
            actions = actions,
            onRemoveFromPlaylist = { viewModel.removeSongFromOpenPlaylist(song) },
            selectionMode = selection.isActive,
            isSelected = selected,
            showReorderHandle = true,
            leadingContent = {
                PlaylistTrackNumber(
                    state = reorder,
                    index = index,
                    selectionMode = selection.isActive,
                    isSelected = selected,
                )
            },
        )
        transitionPairs.getOrNull(index)?.let { pair ->
            CollectionTransitionConnector(pair) {
                studioPair = pair.key
                showStudio = true
            }
        }
    }

    AppScaffold(
        topBar = {
            if (selection.isActive) {
                val allPositions = entries.map { it.position }
                val selectedSongs = entries.filter { selection.isSelected(it.position) }.map { it.song }
                MultiSelectActionHost(
                    visible = true,
                    selectedCount = selection.count,
                    allSelected = allPositions.isNotEmpty() && allPositions.all { selection.isSelected(it) },
                    onToggleSelectAll = { selection.toggleAll(allPositions) },
                    selectedSongs = selectedSongs,
                    libraryViewModel = libraryViewModel,
                    playlistsViewModel = viewModel,
                    onClearSelection = selection::clear,
                    onRemoveFromPlaylist = { picked -> viewModel.removeSongsFromOpenPlaylist(picked) },
                )
            } else {
            AnimatedContent(
                targetState = isSearching,
                transitionSpec = {
                    val motion = com.erhu.erhu.core.designsystem.foundation.Motion
                    if (targetState) {
                        ContentTransform(
                            targetContentEnter =
                                fadeIn(motion.fade(motion.CONTENT)) +
                                    scaleIn(
                                        tween(motion.CONTENT, easing = motion.Decelerate),
                                        initialScale = 0.94f,
                                        transformOrigin = TransformOrigin(1f, 0.5f),
                                    ) +
                                    slideInHorizontally(tween(motion.CONTENT, easing = motion.Decelerate)) { it / 6 },
                            initialContentExit = fadeOut(motion.fade(motion.MICRO)),
                            sizeTransform = null,
                        )
                    } else {
                        ContentTransform(
                            targetContentEnter = fadeIn(motion.fade(motion.CONTENT, delayMillis = motion.MICRO / 2)),
                            initialContentExit =
                                fadeOut(motion.fade(motion.MICRO)) +
                                    scaleOut(
                                        motion.fade(motion.MICRO),
                                        targetScale = 0.94f,
                                        transformOrigin = TransformOrigin(1f, 0.5f),
                                    ),
                            sizeTransform = null,
                        )
                    }
                },
                label = "playlistSearchBar",
            ) { searching ->
                if (searching) {
                    SearchHeader(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClose = {
                            isSearching = false
                            searchQuery = ""
                        },
                    )
                } else {
                    OverlayHeader(
                        navigation = TopBarNavigation.Detail(onBack),
                        actions = {
                            playlist?.takeIf { it.id == playlistId }?.let {
                                IconButton(onClick = { isSearching = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = stringResource(R.string.songs_browser_search),
                                    )
                                }
                                PlaylistMenu(
                                    songs = songs,
                                    hasLiveCover = liveCoverPath != null,
                                    onChangeCover = { coverPicker.launch("image/*") },
                                    onSetLiveCover = { liveCoverPicker.launch(arrayOf("video/mp4")) },
                                    onRemoveLiveCover = { viewModel.clearOpenPlaylistLiveCover() },
                                    onEdit = { showEditor = true },
                                    onDelete = { confirmDelete = true },
                                )
                            }
                        },
                    )
                }
            }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) { innerPadding ->
        // Shown once the playlist has loaded (it is never null for long: Room answers within a frame).
        val current = playlist?.takeIf { it.id == playlistId } ?: return@AppScaffold
        val scroll = innerPadding.forScrollingContent(topOverlay = true)
        val indexedEntries =
            remember(reorder.entries) {
                reorder.entries.mapIndexed { index, entry ->
                    val s = entry.song
                    Triple(
                        index to entry,
                        com.erhu.erhu.core.common.util.SearchNormalizer.index(s.title),
                        com.erhu.erhu.core.common.util.SearchNormalizer.index(s.artist) to
                            com.erhu.erhu.core.common.util.SearchNormalizer.index(s.album),
                    )
                }
            }
        val filteredEntries =
            remember(indexedEntries, isSearching, searchQuery) {
                val trimmed = searchQuery.trim()
                if (!isSearching || trimmed.isEmpty()) {
                    null
                } else {
                    val prepared = com.erhu.erhu.core.common.util.SearchNormalizer.prepareQuery(trimmed)
                    indexedEntries.mapNotNull { (indexedEntry, titleIdx, artistAlbumIdx) ->
                        val matched =
                            com.erhu.erhu.core.common.util.SearchNormalizer.score(titleIdx, prepared) > 0 ||
                                com.erhu.erhu.core.common.util.SearchNormalizer.score(artistAlbumIdx.first, prepared) > 0 ||
                                com.erhu.erhu.core.common.util.SearchNormalizer.score(artistAlbumIdx.second, prepared) > 0
                        if (matched) indexedEntry else null
                    }
                }
            }
        Box(Modifier.fillMaxSize().padding(scroll.container)) {
            LazyColumn(
                state = reorder.listState,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (filteredEntries == null && !selection.isActive) {
                                Modifier.playlistReorderGestures(reorder, handleStartFromEnd, handleEndFromEnd, rtl)
                            } else {
                                Modifier
                            },
                        ),
                contentPadding = PaddingValues(top = scroll.contentTop, bottom = Spacing.lg + scroll.contentBottom),
            ) {
                if (filteredEntries == null) {
                    item(key = "header") {
                        PlaylistHeader(
                            playlist = current,
                            songs = songs,
                            liveCoverPath = liveCoverPath,
                            onCoverClick = { coverPicker.launch("image/*") },
                            onPlay = { viewModel.playOpenPlaylist() },
                            onShuffle = { viewModel.shuffleOpenPlaylist() },
                        )
                    }
                    item(key = "transitions") {
                        TransitionStudioRow(CollectionRef.playlist(playlistId), transitionsViewModel, onOpen = {
                            studioPair = null
                            showStudio =
                                true
                        })
                    }
                }
                if (songs.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            message = stringResource(CommonR.string.playlist_empty),
                            modifier = Modifier.padding(top = Spacing.xl),
                        )
                    }
                } else if (filteredEntries != null) {
                    if (filteredEntries.isEmpty()) {
                        item(key = "search_empty") {
                            EmptyState(
                                message = stringResource(R.string.songs_browser_no_matches),
                                modifier = Modifier.padding(top = Spacing.xl),
                            )
                        }
                    } else {
                        items(filteredEntries, key = { (_, entry) -> entry.position }) { (originalIndex, entry) ->
                            val selected = selection.isSelected(entry.position)
                            LibrarySongRow(
                                song = entry.song,
                                isCurrent = entry.song.id == currentSongId,
                                onClick = {
                                    if (selection.isActive) {
                                        selection.toggle(entry.position)
                                    } else {
                                        viewModel.playOpenPlaylist(originalIndex)
                                    }
                                },
                                onLongClick = { selection.enter(entry.position) },
                                selectionMode = selection.isActive,
                                isSelected = selected,
                                showReorderHandle = true,
                                actions = actions,
                                onRemoveFromPlaylist = { viewModel.removeSongFromOpenPlaylist(entry.song) },
                                leadingContent = {
                                    PlaylistTrackNumber(
                                        state = reorder,
                                        index = originalIndex,
                                        selectionMode = selection.isActive,
                                        isSelected = selected,
                                    )
                                },
                            )
                        }
                    }
                } else {
                    // Permanent entry identities survive reordering, including duplicate songs.
                    itemsIndexed(reorder.entries, key = { _, entry -> entry.position }) { index, _ ->
                        Column(modifier = playlistReorderRowModifier(reorder, index)) { renderEntry(index) }
                    }
                }
            }
            PlaylistDragOverlay(reorder, renderEntry)
        }

        pickedCoverUri?.let { uri ->
            SquareCropDialog(
                imageUri = uri,
                onDismiss = { pickedCoverUri = null },
                onCropped = { bytes, _ ->
                    viewModel.setOpenPlaylistArtwork(bytes)
                    pickedCoverUri = null
                },
            )
        }

        if (showEditor) {
            EditPlaylistDialog(
                playlist = current,
                onDismiss = { showEditor = false },
                onSave = { name, cover ->
                    if (name.trim() != current.name) viewModel.renameOpenPlaylist(name)
                    when (cover) {
                        is CoverChange.Replace -> viewModel.setOpenPlaylistArtwork(cover.jpegBytes)
                        CoverChange.Remove -> viewModel.clearOpenPlaylistArtwork()
                        CoverChange.None -> Unit
                    }
                    showEditor = false
                },
            )
        }

        if (confirmDelete) {
            GlassAlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(CommonR.string.playlist_delete_title)) },
                text = { Text(stringResource(CommonR.string.playlist_delete_body, current.name)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        viewModel.deletePlaylist(current)
                        onBack()
                    }) { Text(stringResource(CommonR.string.action_delete)) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(CommonR.string.action_cancel)) } },
            )
        }
    }

    songForFixTags?.let { song ->
        FixTagsDialog(
            song = song,
            candidates = candidates,
            onDismiss = { songForFixTags = null },
            onSaveTags = { title, artist, album, year, genre, bpm ->
                libraryViewModel.writeTags(song, title, artist, album, year, genre, bpm)
                songForFixTags = null
            },
        )
    }

    songForViewMetadata?.let { song ->
        ViewMetadataScreen(
            song = song,
            viewModel = hiltViewModel(),
            libraryViewModel = libraryViewModel,
            onDismiss = { songForViewMetadata = null },
        )
    }

    songToDelete?.let { song ->
        DeleteSongConfirmationDialog(
            song = song,
            onConfirm = { libraryViewModel.deleteSong(song) },
            onDismiss = { songToDelete = null },
        )
    }

    val studioPlaylist = playlist?.takeIf { it.id == playlistId }
    if (showStudio && studioPlaylist != null) {
        // Playlist order; each entry's position is its identity, so duplicates are separate tracks here.
        val tracks = studioTracks
        TransitionStudioHost(
            StudioInput(CollectionRef.playlist(playlistId), studioPlaylist.name, tracks),
            transitionsViewModel,
            onClose = { showStudio = false },
            initialPair = studioPair,
        )
    }

    songsForPlaylist?.let { picked ->
        AddToPlaylistDialog(songs = picked, viewModel = viewModel, onDismiss = { songsForPlaylist = null })
    }
}

@Composable
private fun PlaylistHeader(
    playlist: Playlist,
    songs: List<Song>,
    liveCoverPath: String?,
    onCoverClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val covered = LocalPlayerTransition.current?.isOpen == true
        com.erhu.erhu.feature.library.components.AnimatedAlbumCoverPlayer(
            filePath = liveCoverPath.takeUnless { covered },
            isPlaying = true,
            modifier =
                Modifier
                    .widthIn(max = ArtworkSize.heroMax)
                    .fillMaxWidth(COVER_WIDTH_FRACTION)
                    .aspectRatio(1f)
                    .clip(Radius.largeShape)
                    .clickable(onClick = onCoverClick),
        ) {
            PlaylistCover(
                playlist = playlist,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(Spacing.lg))
        Text(
            text = playlist.name,
            style = TextStyles.pageTitle,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = playlistFacts(songs),
            style = TextStyles.metadata,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(Spacing.lg))
        PlaylistActions(
            enabled = songs.isNotEmpty(),
            onPlay = onPlay,
            onShuffle = onShuffle,
        )
    }
}

@Composable
private fun PlaylistActions(
    enabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(ACTION_PAIR_WIDTH_FRACTION),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onPlay,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
            modifier = Modifier.weight(1f),
        ) {
            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(IconSize.small))
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = stringResource(CommonR.string.action_play),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalButton(
            onClick = onShuffle,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
            modifier = Modifier.weight(1f),
        ) {
            Icon(imageVector = Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(IconSize.small))
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = stringResource(CommonR.string.action_shuffle),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaylistMenu(
    songs: List<Song>,
    hasLiveCover: Boolean,
    onChangeCover: () -> Unit,
    onSetLiveCover: () -> Unit,
    onRemoveLiveCover: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    GlassMenuAnchor {
        IconButton(modifier = Modifier.glassMenuTrigger(), onClick = { expanded = true }) {
            Icon(imageVector = Icons.Default.MoreVert, contentDescription = stringResource(CommonR.string.playlist_cd_options))
        }
        GlassMenu(
            label = stringResource(CommonR.string.playlist_cd_options),
            expanded = expanded,
            onDismissRequest = { expanded = false },
            albumMotionPilot = true,
        ) {
            com.erhu.erhu.feature.library.remote.SmbDownloadMenuItem(songs, "Download playlist") { expanded = false }
            GlassMenuItem(
                icon = androidx.compose.material.icons.Icons.Default.Image,
                text = { Text(stringResource(CommonR.string.playlist_choose_image)) },
                onClick = {
                    expanded = false
                    onChangeCover()
                },
            )
            GlassMenuItem(
                icon = Icons.Default.VideoLibrary,
                text = { Text("Set custom live cover") },
                onClick = {
                    expanded = false
                    onSetLiveCover()
                },
            )
            if (hasLiveCover) {
                GlassMenuItem(
                    icon = Icons.Default.DeleteOutline,
                    text = { Text("Remove live cover") },
                    onClick = {
                        expanded = false
                        onRemoveLiveCover()
                    },
                )
            }
            GlassMenuItem(
                icon = Icons.Default.Edit,
                text = { Text(stringResource(CommonR.string.playlist_edit)) },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
            GlassMenuItem(
                icon = Icons.Default.DeleteOutline,
                destructive = true,
                text = { Text(stringResource(CommonR.string.playlist_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

/** "12 songs · 43 min"; the duration is left out when unknown. */
@Composable
private fun playlistFacts(songs: List<Song>): String {
    val minutes = songs.sumOf { it.durationMs } / MS_PER_MINUTE
    return listOfNotNull(songCountText(songs.size), minutes.takeIf { it > 0 }?.let { minutesDurationText(it) }).joinToString(" · ")
}
