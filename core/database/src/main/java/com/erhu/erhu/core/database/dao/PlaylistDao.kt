package com.erhu.erhu.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.erhu.erhu.core.database.entity.PlaylistEntity
import com.erhu.erhu.core.database.entity.PlaylistSongCrossRefEntity
import com.erhu.erhu.core.database.entity.SongEntity
import kotlinx.coroutines.flow.Flow

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val songCount: Int,
    val artworkUri: String? = null,
)

/** A playlist entry row: the song and its playlist position. */
data class PlaylistEntryRow(
    @Embedded val song: SongEntity,
    @ColumnInfo(name = "entry_position") val position: Int,
)

@Dao
@Suppress("TooManyFunctions")
interface PlaylistDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("SELECT * FROM playlists ORDER BY name ASC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    /** Counts only songs that still exist in the library. */
    @Query(
        """
        SELECT p.id AS id, p.name AS name, p.artwork_uri AS artworkUri, COUNT(s.id) AS songCount
        FROM playlists p
        LEFT JOIN playlist_song_cross_ref ref ON ref.playlist_id = p.id
        LEFT JOIN songs s ON s.id = ref.song_id
        GROUP BY p.id
        ORDER BY p.name COLLATE NOCASE ASC
        """,
    )
    fun getPlaylistsWithCounts(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistById(playlistId: Long): Flow<PlaylistEntity?>

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistRow(playlistId: Long): Int

    @Query("DELETE FROM playlist_song_cross_ref WHERE playlist_id = :playlistId")
    suspend fun deleteAllSongsFromPlaylist(playlistId: Long): Int

    @Query("DELETE FROM playlist_song_cross_ref WHERE song_id IN (:songIds)")
    suspend fun deleteSongsFromAllPlaylists(songIds: List<Long>): Int

    /** Cross-refs have no foreign keys, so remove them explicitly with the playlist. */
    @Transaction
    suspend fun deletePlaylist(playlistId: Long) {
        deleteAllSongsFromPlaylist(playlistId)
        deletePlaylistRow(playlistId)
    }

    @Query("UPDATE playlists SET name = :name, updated_at = :timestamp WHERE id = :playlistId")
    suspend fun renamePlaylist(
        playlistId: Long,
        name: String,
        timestamp: Long,
    ): Int

    @Query("UPDATE playlists SET artwork_uri = :artworkUri, updated_at = :timestamp WHERE id = :playlistId")
    suspend fun setArtwork(
        playlistId: Long,
        artworkUri: String?,
        timestamp: Long,
    ): Int

    @Query("UPDATE playlists SET updated_at = :timestamp WHERE id = :playlistId")
    suspend fun touchPlaylist(
        playlistId: Long,
        timestamp: Long,
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylistSongCrossRef(crossRef: PlaylistSongCrossRefEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylistSongCrossRefs(crossRefs: List<PlaylistSongCrossRefEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_song_cross_ref WHERE playlist_id = :playlistId AND song_id = :songId)")
    suspend fun containsSong(
        playlistId: Long,
        songId: Long,
    ): Boolean

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_song_cross_ref WHERE playlist_id = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM playlist_song_cross_ref WHERE playlist_id = :playlistId")
    suspend fun getMaxSortOrder(playlistId: Long): Int

    @Query("UPDATE playlist_song_cross_ref SET sort_order = :sortOrder WHERE playlist_id = :playlistId AND position = :position")
    suspend fun setEntrySortOrder(
        playlistId: Long,
        position: Int,
        sortOrder: Int,
    ): Int

    @Query(
        """
        SELECT ref.position FROM playlist_song_cross_ref ref
        INNER JOIN songs s ON s.id = ref.song_id
        WHERE ref.playlist_id = :playlistId ORDER BY ref.sort_order ASC, ref.position ASC
        """,
    )
    suspend fun getOrderedPositions(playlistId: Long): List<Int>

    /** Reject a stale drag snapshot rather than losing concurrent additions or removals. */
    @Transaction
    suspend fun reorderEntries(
        playlistId: Long,
        expectedPositions: List<Int>,
        from: Int,
        to: Int,
        timestamp: Long,
    ): Boolean {
        if (from !in expectedPositions.indices ||
            to !in expectedPositions.indices ||
            getOrderedPositions(playlistId) != expectedPositions
        ) {
            return false
        }
        return if (from == to) {
            true
        } else {
            val reordered = expectedPositions.toMutableList().apply { add(to, removeAt(from)) }
            val start = minOf(from, to)
            val end = maxOf(from, to)
            for (order in start..end) {
                setEntrySortOrder(playlistId, reordered[order], order)
            }
            touchPlaylist(playlistId, timestamp)
            true
        }
    }

    /** Appends [songId]; a song already in the playlist is left where it is. Returns false if it was already there. */
    @Transaction
    suspend fun appendSongToPlaylist(
        playlistId: Long,
        songId: Long,
        timestamp: Long,
    ): Boolean {
        if (containsSong(playlistId, songId)) return false
        insertPlaylistSongCrossRef(
            PlaylistSongCrossRefEntity(playlistId, songId, getMaxPosition(playlistId) + 1, getMaxSortOrder(playlistId) + 1),
        )
        touchPlaylist(playlistId, timestamp)
        return true
    }

    /**
     * Creates a playlist holding [songIds] in exactly this order, duplicates included (a saved
     * queue), in one transaction: either the whole playlist exists afterwards or nothing does.
     */
    @Transaction
    suspend fun createPlaylistWithSongs(
        playlist: PlaylistEntity,
        songIds: List<Long>,
    ): Long {
        val playlistId = insertPlaylist(playlist)
        insertPlaylistSongCrossRefs(songIds.mapIndexed { position, songId -> PlaylistSongCrossRefEntity(playlistId, songId, position) })
        return playlistId
    }

    @Query("DELETE FROM playlist_song_cross_ref WHERE playlist_id = :playlistId AND song_id = :songId")
    suspend fun removeSongFromPlaylist(
        playlistId: Long,
        songId: Long,
    ): Int

    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_song_cross_ref ref ON s.id = ref.song_id
        WHERE ref.playlist_id = :playlistId
        ORDER BY ref.sort_order ASC, ref.position ASC
        """,
    )
    fun getSongsForPlaylist(playlistId: Long): Flow<List<SongEntity>>

    /** Like [getSongsForPlaylist], with each entry's position (duplicates are separate entries). */
    @Query(
        """
        SELECT s.*, ref.position AS entry_position FROM songs s
        INNER JOIN playlist_song_cross_ref ref ON s.id = ref.song_id
        WHERE ref.playlist_id = :playlistId
        ORDER BY ref.sort_order ASC, ref.position ASC
        """,
    )
    fun getEntriesForPlaylist(playlistId: Long): Flow<List<PlaylistEntryRow>>
}
