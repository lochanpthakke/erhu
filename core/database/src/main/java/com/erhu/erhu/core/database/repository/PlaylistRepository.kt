package com.erhu.erhu.core.database.repository

import com.erhu.erhu.core.common.result.AppError
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.common.result.appResultOf
import com.erhu.erhu.core.database.dao.PlaylistDao
import com.erhu.erhu.core.database.dao.PlaylistWithCount
import com.erhu.erhu.core.database.dao.RecentlyPlayedDao
import com.erhu.erhu.core.database.entity.PlaylistEntity
import com.erhu.erhu.core.database.entity.RecentlyPlayedEntity
import com.erhu.erhu.core.database.mapper.toDomainModel
import com.erhu.erhu.core.model.Playlist
import com.erhu.erhu.core.model.PlaylistEntry
import com.erhu.erhu.core.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Suppress("TooManyFunctions")
interface PlaylistRepository {
    fun observePlaylists(): Flow<List<Playlist>>

    fun observePlaylist(playlistId: Long): Flow<Playlist?>

    fun observePlaylistSongs(playlistId: Long): Flow<List<Song>>

    /** The playlist's entries in order, each with its position (its stable identity within the playlist). */
    fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntry>>

    /** Moves one occurrence in a checked snapshot; false means the playlist changed during the drag. */
    suspend fun reorderEntries(
        playlistId: Long,
        expectedPositions: List<Int>,
        from: Int,
        to: Int,
    ): AppResult<Boolean>

    /** Playlists played most recently first (only ones actually played from a playlist). */
    fun observeRecentPlaylists(limit: Int): Flow<List<Playlist>>

    suspend fun createPlaylist(name: String): AppResult<Long>

    /** Creates a playlist with [songIds] in this order, duplicates kept (e.g. the play queue). */
    suspend fun createPlaylistWithSongs(
        name: String,
        songIds: List<Long>,
    ): AppResult<Long>

    suspend fun renamePlaylist(
        playlistId: Long,
        name: String,
    ): AppResult<Unit>

    suspend fun deletePlaylist(playlistId: Long): AppResult<Unit>

    /** Sets the playlist's own cover from an encoded square image, replacing any previous one. */
    suspend fun setPlaylistArtwork(
        playlistId: Long,
        imageBytes: ByteArray,
    ): AppResult<Unit>

    /** Back to the default playlist cover. */
    suspend fun clearPlaylistArtwork(playlistId: Long): AppResult<Unit>

    /** Local file path of the playlist's custom live cover MP4, or null if none. */
    fun observePlaylistLiveCover(playlistId: Long): Flow<String?>

    /** Validates and saves a user-picked local MP4 video as the playlist's live cover. */
    suspend fun setPlaylistLiveCover(
        playlistId: Long,
        sourceFile: java.io.File,
    ): AppResult<Unit>

    /** Removes the playlist's custom live cover MP4 if set. */
    suspend fun clearPlaylistLiveCover(playlistId: Long): AppResult<Unit>

    /** Records that playback was started from this playlist. */
    suspend fun markPlaylistPlayed(playlistId: Long)

    /** Success(false) when the song was already in the playlist. */
    suspend fun addSong(
        playlistId: Long,
        songId: Long,
    ): AppResult<Boolean>

    suspend fun removeSong(
        playlistId: Long,
        songId: Long,
    ): AppResult<Unit>
}

@Singleton
@Suppress("TooManyFunctions")
class PlaylistRepositoryImpl
    @Inject
    constructor(
        private val playlistDao: PlaylistDao,
        private val recentlyPlayedDao: RecentlyPlayedDao,
        private val artworkStore: PlaylistArtworkStore,
        private val timeSource: TimeSource,
    ) : PlaylistRepository {
        override fun observePlaylists(): Flow<List<Playlist>> =
            playlistDao.getPlaylistsWithCounts().map { rows -> rows.map { it.toPlaylist() } }

        override fun observePlaylist(playlistId: Long): Flow<Playlist?> =
            observePlaylists().map { playlists -> playlists.find { it.id == playlistId } }

        override fun observePlaylistSongs(playlistId: Long): Flow<List<Song>> =
            playlistDao.getSongsForPlaylist(playlistId).map { songs -> songs.map { it.toDomainModel() } }

        override fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntry>> =
            playlistDao.getEntriesForPlaylist(playlistId).map { rows -> rows.map { PlaylistEntry(it.song.toDomainModel(), it.position) } }

        override fun observeRecentPlaylists(limit: Int): Flow<List<Playlist>> =
            recentlyPlayedDao.observeRecentPlaylists(limit).map { rows -> rows.map { it.toPlaylist() } }

        override suspend fun reorderEntries(
            playlistId: Long,
            expectedPositions: List<Int>,
            from: Int,
            to: Int,
        ): AppResult<Boolean> =
            appResultOf(mapError = { AppError.DatabaseError("Could not reorder playlist", it) }) {
                playlistDao.reorderEntries(playlistId, expectedPositions, from, to, timeSource.now())
            }

        override suspend fun createPlaylist(name: String): AppResult<Long> {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return emptyNameError()
            return appResultOf(mapError = { AppError.DatabaseError("Could not create playlist", it) }) {
                playlistDao.insertPlaylist(PlaylistEntity(name = trimmed))
            }
        }

        override suspend fun createPlaylistWithSongs(
            name: String,
            songIds: List<Long>,
        ): AppResult<Long> {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return emptyNameError()
            return appResultOf(mapError = { AppError.DatabaseError("Could not save the playlist", it) }) {
                playlistDao.createPlaylistWithSongs(PlaylistEntity(name = trimmed), songIds)
            }
        }

        override suspend fun renamePlaylist(
            playlistId: Long,
            name: String,
        ): AppResult<Unit> {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return emptyNameError()
            return appResultOf(mapError = { AppError.DatabaseError("Could not rename playlist", it) }) {
                playlistDao.renamePlaylist(playlistId, trimmed, timeSource.now())
            }
        }

        override suspend fun deletePlaylist(playlistId: Long): AppResult<Unit> =
            appResultOf(mapError = { AppError.DatabaseError("Could not delete playlist", it) }) {
                val artwork = playlistDao.getPlaylistById(playlistId)?.artworkUri
                playlistDao.deletePlaylist(playlistId)
                recentlyPlayedDao.delete(RecentlyPlayedEntity.KIND_PLAYLIST, playlistId)
                artworkStore.delete(artwork)
                artworkStore.deleteLiveCover(playlistId)
            }

        override suspend fun setPlaylistArtwork(
            playlistId: Long,
            imageBytes: ByteArray,
        ): AppResult<Unit> =
            appResultOf(mapError = { AppError.DatabaseError("Could not save playlist artwork", it) }) {
                val previous = playlistDao.getPlaylistById(playlistId)?.artworkUri
                val now = timeSource.now()
                val uri = artworkStore.save(playlistId, imageBytes, now)
                playlistDao.setArtwork(playlistId, uri, now)
                artworkStore.delete(previous)
            }

        override suspend fun clearPlaylistArtwork(playlistId: Long): AppResult<Unit> =
            appResultOf(mapError = { AppError.DatabaseError("Could not remove playlist artwork", it) }) {
                val previous = playlistDao.getPlaylistById(playlistId)?.artworkUri
                playlistDao.setArtwork(playlistId, null, timeSource.now())
                artworkStore.delete(previous)
            }

        override fun observePlaylistLiveCover(playlistId: Long): Flow<String?> =
            artworkStore.observeLiveCoverPath(playlistId)

        override suspend fun setPlaylistLiveCover(
            playlistId: Long,
            sourceFile: java.io.File,
        ): AppResult<Unit> =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appResultOf(mapError = { AppError.IoError(it.message ?: "Could not save live cover", it) }) {
                    artworkStore.saveLiveCover(playlistId, sourceFile)
                    Unit
                }
            }

        override suspend fun clearPlaylistLiveCover(playlistId: Long): AppResult<Unit> =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appResultOf(mapError = { AppError.IoError("Could not remove live cover", it) }) {
                    artworkStore.deleteLiveCover(playlistId)
                }
            }

        override suspend fun markPlaylistPlayed(playlistId: Long) =
            recentlyPlayedDao.upsert(RecentlyPlayedEntity(RecentlyPlayedEntity.KIND_PLAYLIST, playlistId, timeSource.now()))

        override suspend fun addSong(
            playlistId: Long,
            songId: Long,
        ): AppResult<Boolean> =
            appResultOf(mapError = { AppError.DatabaseError("Could not add song to playlist", it) }) {
                playlistDao.appendSongToPlaylist(playlistId, songId, timeSource.now())
            }

        override suspend fun removeSong(
            playlistId: Long,
            songId: Long,
        ): AppResult<Unit> =
            appResultOf(mapError = { AppError.DatabaseError("Could not remove song from playlist", it) }) {
                playlistDao.removeSongFromPlaylist(playlistId, songId)
                playlistDao.touchPlaylist(playlistId, timeSource.now())
            }

        private fun emptyNameError(): AppResult<Nothing> = AppResult.Error(AppError.ValidationError("Playlist name cannot be empty"))

        private fun PlaylistWithCount.toPlaylist() = Playlist(id = id, name = name, songCount = songCount, artworkUri = artworkUri)
    }
