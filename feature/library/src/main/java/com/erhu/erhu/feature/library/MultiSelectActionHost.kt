package com.erhu.erhu.feature.library

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.erhu.erhu.core.model.RemoteProvider
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.feature.library.remote.SmbDownloadViewModel
import kotlinx.coroutines.launch

/**
 * Shared orchestrator that renders the stacked [MultiSelectTopBar] + slim icon-only
 * [MultiSelectActionBar] at the top of the screen and handles all bulk dialogs and ViewModel
 * invocations across every library screen.
 */
@Composable
internal fun MultiSelectActionHost(
    visible: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    selectedSongs: List<Song>,
    libraryViewModel: LibraryViewModel,
    playlistsViewModel: PlaylistsViewModel,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
    deleteSummaryTitle: ((localCount: Int) -> String)? = null,
    onRemoveFromPlaylist: ((List<Song>) -> Unit)? = null,
    resolveSongs: (suspend () -> List<Song>)? = null,
    hasLocalFilesHint: Boolean? = null,
    hasSmbFilesHint: Boolean? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val smbDownloadViewModel: SmbDownloadViewModel = hiltViewModel()

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsForBulkEdit by remember { mutableStateOf<List<Song>?>(null) }
    var songsForBulkDelete by remember { mutableStateOf<List<Song>?>(null) }

    fun withResolvedSongs(action: (List<Song>) -> Unit) {
        if (resolveSongs != null) {
            scope.launch {
                val resolved = resolveSongs()
                if (resolved.isNotEmpty()) action(resolved)
            }
        } else {
            if (selectedSongs.isNotEmpty()) action(selectedSongs)
        }
    }

    val hasEditableFiles = hasLocalFilesHint ?: selectedSongs.any { libraryViewModel.canEditOrDelete(it) }
    val hasSmbFiles = hasSmbFilesHint ?: selectedSongs.any { RemoteRef.parseStream(it.uri)?.provider == RemoteProvider.SMB }
    val allFavorited = selectedSongs.isNotEmpty() && selectedSongs.all { it.isFavorite }

    val callbacks =
        MultiSelectBarCallbacks(
            onPlay = {
                withResolvedSongs { songs ->
                    libraryViewModel.playSelectedSongs(songs)
                    onClearSelection()
                }
            },
            onPlayNext = {
                withResolvedSongs { songs ->
                    libraryViewModel.playNextSongs(songs)
                    onClearSelection()
                }
            },
            onAddToQueue = {
                withResolvedSongs { songs ->
                    libraryViewModel.addSongsToQueue(songs)
                    onClearSelection()
                }
            },
            onAddToPlaylist = {
                withResolvedSongs { songs -> songsForPlaylist = songs }
            },
            onBulkEditTags = {
                withResolvedSongs { songs -> songsForBulkEdit = songs }
            },
            onAddToAutoFixQueue = {
                withResolvedSongs { songs ->
                    libraryViewModel.enqueueSongsForRepair(songs)
                    onClearSelection()
                }
            },
            onDelete = {
                withResolvedSongs { songs -> songsForBulkDelete = songs }
            },
            onDownloadSmb =
                if (hasSmbFiles) {
                    {
                        withResolvedSongs { songs ->
                            smbDownloadViewModel.download(songs) { message ->
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                            onClearSelection()
                        }
                    }
                } else {
                    null
                },
            onToggleFavorite =
                if (selectedSongs.isNotEmpty() || resolveSongs != null) {
                    {
                        withResolvedSongs { songs ->
                            val targetFav = !songs.all { it.isFavorite }
                            libraryViewModel.setSongsFavorite(songs, targetFav)
                            onClearSelection()
                        }
                    }
                } else {
                    null
                },
            allFavorited = allFavorited,
            onToggleHiddenFromMixes = {
                withResolvedSongs { songs ->
                    libraryViewModel.setSongsHiddenFromMixes(songs, hidden = true)
                    onClearSelection()
                }
            },
            onRemoveFromPlaylist =
                onRemoveFromPlaylist?.let { remove ->
                    {
                        withResolvedSongs { songs ->
                            remove(songs)
                            onClearSelection()
                        }
                    }
                },
            hasLocalFiles = hasEditableFiles,
        )

    if (visible) {
        MultiSelectTopBarStack(
            selectedCount = selectedCount,
            allSelected = allSelected,
            onClose = onClearSelection,
            onToggleSelectAll = onToggleSelectAll,
            callbacks = callbacks,
            modifier = modifier,
        )
    }

    songsForPlaylist?.let { songs ->
        AddToPlaylistDialog(
            songs = songs,
            viewModel = playlistsViewModel,
            onDismiss = {
                songsForPlaylist = null
                onClearSelection()
            },
        )
    }

    songsForBulkEdit?.let { songs ->
        BulkEditTagsDialog(
            songs = songs,
            canEditSong = libraryViewModel::canEditOrDelete,
            onConfirm = { edits ->
                libraryViewModel.bulkWriteTags(songs, edits)
                onClearSelection()
            },
            onDismiss = { songsForBulkEdit = null },
        )
    }

    songsForBulkDelete?.let { songs ->
        val editableCount = songs.count { libraryViewModel.canEditOrDelete(it) }
        val skippedCount = songs.size - editableCount
        val title =
            deleteSummaryTitle?.invoke(editableCount)
                ?: if (editableCount == 1) "Delete 1 song?" else "Delete $editableCount songs?"
        BulkDeleteConfirmationDialog(
            summaryTitle = title,
            trackCount = editableCount,
            skippedRemoteCount = skippedCount,
            onConfirm = {
                libraryViewModel.deleteSongs(songs)
                onClearSelection()
            },
            onDismiss = { songsForBulkDelete = null },
        )
    }
}
