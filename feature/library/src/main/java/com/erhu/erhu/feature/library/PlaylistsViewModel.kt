package com.erhu.erhu.feature.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.localizedMessage
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.database.repository.PlaylistRepository
import com.erhu.erhu.core.model.CollectionRef
import com.erhu.erhu.core.model.Playlist
import com.erhu.erhu.core.model.PlaylistEntry
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.playback.repository.PlaybackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.erhu.erhu.core.common.R as CommonR

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistsViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val playlistRepository: PlaylistRepository,
        private val playbackRepository: PlaybackRepository,
    ) : ViewModel() {
        val playlists: StateFlow<List<Playlist>> =
            playlistRepository
                .observePlaylists()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        /** Playlists recently played from a playlist, newest first (Tracks home). */
        val recentPlaylists: StateFlow<List<Playlist>> =
            playlistRepository
                .observeRecentPlaylists(RECENT_LIMIT)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        private val openPlaylistId = MutableStateFlow<Long?>(null)

        val openPlaylist: StateFlow<Playlist?> =
            openPlaylistId
                .flatMapLatest { id -> id?.let { playlistRepository.observePlaylist(it) } ?: flowOf(null) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        /** The open playlist's entries with their positions (each entry's identity, duplicates included). */
        val openPlaylistEntries: StateFlow<List<PlaylistEntry>> =
            openPlaylistId
                .flatMapLatest { id -> id?.let { playlistRepository.observePlaylistEntries(it) } ?: flowOf(emptyList()) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        val openPlaylistSongs: StateFlow<List<Song>> =
            openPlaylistEntries
                .map { entries -> entries.map { it.song } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        val openPlaylistLiveCoverPath: StateFlow<String?> =
            openPlaylistId
                .flatMapLatest { id -> id?.let { playlistRepository.observePlaylistLiveCover(it) } ?: flowOf(null) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        fun observePlaylistLiveCover(playlistId: Long): Flow<String?> =
            playlistRepository.observePlaylistLiveCover(playlistId)

        private val _userMessage = MutableStateFlow<String?>(null)
        val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

        fun consumeUserMessage() {
            _userMessage.value = null
        }

        fun openPlaylist(playlistId: Long) {
            openPlaylistId.value = playlistId
        }

        /** Playlist persistence only: the active playback queue is deliberately left alone. */
        suspend fun reorderOpenPlaylist(
            playlistId: Long,
            expectedEntries: List<PlaylistEntry>,
            from: Int,
            to: Int,
        ): Boolean {
            if (openPlaylistId.value != playlistId) return false
            return when (val result = playlistRepository.reorderEntries(playlistId, expectedEntries.map { it.position }, from, to)) {
                is AppResult.Success -> result.data
                is AppResult.Error -> {
                    _userMessage.value = result.error.localizedMessage(localized())
                    false
                }
            }
        }

        /** [onResult], when given, receives the outcome message instead of [userMessage]. */
        fun createPlaylist(
            name: String,
            thenAddSongs: List<Song> = emptyList(),
            onResult: ((String) -> Unit)? = null,
        ) {
            viewModelScope.launch {
                val message =
                    when (val result = playlistRepository.createPlaylist(name)) {
                        is AppResult.Success ->
                            if (thenAddSongs.isNotEmpty()) {
                                addSongsToPlaylist(result.data, name.trim(), thenAddSongs)
                            } else {
                                localized().getString(CommonR.string.playlist_created_message, name.trim())
                            }
                        is AppResult.Error -> result.error.localizedMessage(localized())
                    }
                report(message, onResult)
            }
        }

        /**
         * Saves [songs] (the current and upcoming queue entries, in queue order, duplicates kept) as a
         * new playlist named [name]. [onResult] receives the message to show, on the main thread.
         */
        fun saveQueueAsPlaylist(
            name: String,
            songs: List<Song>,
            onResult: (String) -> Unit,
        ) {
            viewModelScope.launch {
                val message =
                    when (val result = playlistRepository.createPlaylistWithSongs(name, songs.map { it.id })) {
                        is AppResult.Success ->
                            localized().getString(
                                CommonR.string.playlist_saved_songs_message,
                                songCountText(context, songs.size),
                                name.trim(),
                            )
                        is AppResult.Error -> result.error.localizedMessage(localized())
                    }
                onResult(message)
            }
        }

        fun deletePlaylist(playlist: Playlist) {
            viewModelScope.launch {
                when (val result = playlistRepository.deletePlaylist(playlist.id)) {
                    is AppResult.Success ->
                        _userMessage.value = localized().getString(CommonR.string.playlist_deleted_message, playlist.name)
                    is AppResult.Error -> _userMessage.value = result.error.localizedMessage(localized())
                }
            }
        }

        /** [onResult], when given, receives the outcome message instead of [userMessage]. */
        fun addSongsToPlaylist(
            playlist: Playlist,
            songs: List<Song>,
            onResult: ((String) -> Unit)? = null,
        ) {
            viewModelScope.launch { report(addSongsToPlaylist(playlist.id, playlist.name, songs), onResult) }
        }

        private fun localized(): Context = AppLocaleManager.localizedContext(context)

        private fun report(
            message: String,
            onResult: ((String) -> Unit)?,
        ) {
            if (onResult != null) onResult(message) else _userMessage.value = message
        }

        /**
         * Appends [songs] in order; songs already in the playlist are skipped by the repository.
         * Returns the message to show.
         */
        private suspend fun addSongsToPlaylist(
            playlistId: Long,
            playlistName: String,
            songs: List<Song>,
        ): String {
            var added = 0
            for (song in songs) {
                when (val result = playlistRepository.addSong(playlistId, song.id)) {
                    is AppResult.Success -> if (result.data) added++
                    is AppResult.Error -> return result.error.localizedMessage(localized())
                }
            }
            return when {
                added == 0 -> localized().getString(CommonR.string.playlist_already_in_message, playlistName)
                songs.size == 1 -> localized().getString(CommonR.string.playlist_added_single_message, playlistName)
                else ->
                    localized().getString(
                        CommonR.string.playlist_added_multiple_message,
                        songCountText(context, added),
                        playlistName,
                    )
            }
        }

        fun renameOpenPlaylist(name: String) {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                (playlistRepository.renamePlaylist(playlistId, name) as? AppResult.Error)?.let {
                    _userMessage.value = it.error.localizedMessage(localized())
                }
            }
        }

        /** [imageBytes]: the cropped square cover, already encoded. */
        fun setOpenPlaylistArtwork(imageBytes: ByteArray) {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                (playlistRepository.setPlaylistArtwork(playlistId, imageBytes) as? AppResult.Error)?.let {
                    _userMessage.value = it.error.localizedMessage(localized())
                }
            }
        }

        fun clearOpenPlaylistArtwork() {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                (playlistRepository.clearPlaylistArtwork(playlistId) as? AppResult.Error)?.let {
                    _userMessage.value = it.error.localizedMessage(localized())
                }
            }
        }

        fun setOpenPlaylistLiveCover(sourceFile: java.io.File) {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                val result = playlistRepository.setPlaylistLiveCover(playlistId, sourceFile)
                sourceFile.delete()
                when (result) {
                    is AppResult.Success -> _userMessage.value = "Custom live cover applied"
                    is AppResult.Error ->
                        _userMessage.value =
                            result.error.cause?.message
                                ?: result.error.message.ifBlank { "Invalid video file" }
                }
            }
        }

        fun clearOpenPlaylistLiveCover() {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                (playlistRepository.clearPlaylistLiveCover(playlistId) as? AppResult.Error)?.let {
                    _userMessage.value = it.error.localizedMessage(localized())
                }
            }
        }

        fun removeSongFromOpenPlaylist(song: Song) {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch {
                playlistRepository.removeSong(playlistId, song.id)
            }
        }

        fun removeSongsFromOpenPlaylist(songs: List<Song>) {
            val playlistId = openPlaylistId.value ?: return
            val distinctIds = songs.map { it.id }.distinct()
            if (distinctIds.isEmpty()) return
            viewModelScope.launch {
                distinctIds.forEach { songId ->
                    playlistRepository.removeSong(playlistId, songId)
                }
                _userMessage.value =
                    if (distinctIds.size == 1) {
                        "Removed 1 song from playlist"
                    } else {
                        "Removed ${distinctIds.size} songs from playlist"
                    }
            }
        }

        fun playOpenPlaylist(startIndex: Int = 0) {
            val entries = openPlaylistEntries.value
            if (entries.isEmpty()) return
            val origin = openPlaylistId.value?.let(CollectionRef::playlist)
            playbackRepository.playCollection(
                entries.map { it.song },
                startIndex.coerceIn(0, entries.lastIndex),
                origin,
                entries.map { it.position },
            )
            markOpenPlaylistPlayed()
        }

        fun shuffleOpenPlaylist() {
            val entries = openPlaylistEntries.value
            if (entries.isEmpty()) return
            playbackRepository.setShuffleModeEnabled(true)
            playbackRepository.playCollection(
                entries.map { it.song },
                entries.indices.random(),
                openPlaylistId.value?.let(CollectionRef::playlist),
                entries.map { it.position },
            )
            markOpenPlaylistPlayed()
        }

        private fun markOpenPlaylistPlayed() {
            val playlistId = openPlaylistId.value ?: return
            viewModelScope.launch { playlistRepository.markPlaylistPlayed(playlistId) }
        }

        companion object {
            private const val STOP_TIMEOUT_MS = 5_000L
            private const val RECENT_LIMIT = 12
        }
    }
