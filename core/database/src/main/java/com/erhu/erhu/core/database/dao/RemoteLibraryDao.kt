package com.erhu.erhu.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.erhu.erhu.core.database.entity.RemoteLibraryFolderEntity
import com.erhu.erhu.core.database.entity.RemoteSourceEntity
import com.erhu.erhu.core.database.entity.RemoteTrackEntity
import com.erhu.erhu.core.model.RemoteIds
import com.erhu.erhu.core.model.RemoteProvider
import kotlinx.coroutines.flow.Flow

data class LibraryFolderTrackRef(
    val id: Long,
    @ColumnInfo(name = "parent_folder") val parentFolder: String?,
)

data class RememberResult(
    val tracks: List<RemoteTrackEntity>,
    val changed: Boolean,
)

@Dao
interface RemoteLibraryDao {
    @Query("SELECT * FROM remote_sources ORDER BY added_at")
    fun observeSources(): Flow<List<RemoteSourceEntity>>

    @Query("SELECT * FROM remote_sources WHERE id = :id")
    suspend fun getSource(id: Long): RemoteSourceEntity?

    @Insert
    suspend fun insertSource(source: RemoteSourceEntity): Long

    @Update
    suspend fun updateSource(source: RemoteSourceEntity)

    /** Its tracks go with it (foreign key cascade). */
    @Query("DELETE FROM remote_sources WHERE id = :id")
    suspend fun deleteSource(id: Long)

    @Query("SELECT * FROM remote_tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<Long>): List<RemoteTrackEntity>

    @Query("SELECT * FROM remote_tracks WHERE source_id = :sourceId AND remote_id = :remoteId")
    suspend fun findTrack(
        sourceId: Long,
        remoteId: String,
    ): RemoteTrackEntity?

    @Insert
    suspend fun insertTrack(track: RemoteTrackEntity): Long

    @Update
    suspend fun updateTrack(track: RemoteTrackEntity)

    @Query("SELECT last_location FROM remote_sources WHERE id = :id")
    suspend fun getLastLocation(id: Long): String?

    @Query("UPDATE remote_sources SET last_location = :location WHERE id = :id")
    suspend fun setLastLocation(
        id: Long,
        location: String?,
    )

    /** Tags read from the file itself; they outlive later listings that only know the file name. */
    @Query(
        """
        UPDATE remote_tracks
        SET title = :title,
            artist = :artist,
            album = :album,
            duration_ms = :durationMs,
            genre = COALESCE(:genre, genre),
            year = CASE WHEN :year > 0 THEN :year ELSE year END
        WHERE id = :id
        """,
    )
    suspend fun setTags(
        id: Long,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        genre: String? = null,
        year: Int = 0,
    )

    @Query("UPDATE remote_tracks SET genre = :genre, year = :year, lyrics = :lyrics, details_version = :version WHERE id = :id")
    suspend fun setDetails(
        id: Long,
        genre: String?,
        year: Int,
        lyrics: String?,
        version: Int,
    )

    @Query("SELECT is_favorite FROM remote_tracks WHERE id = :id")
    fun observeFavorite(id: Long): Flow<Boolean?>

    /** The track's Library row (when its folder is in the Library) shows the same favourite. */
    @Query("UPDATE songs SET is_favorite = :favorite WHERE id = :id")
    suspend fun setLibraryFavorite(
        id: Long,
        favorite: Boolean,
    )

    @Query("UPDATE remote_tracks SET is_favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(
        id: Long,
        favorite: Boolean,
    )

    @Query("UPDATE remote_tracks SET is_unavailable = :unavailable WHERE id = :id")
    suspend fun setUnavailable(
        id: Long,
        unavailable: Boolean,
    )

    @Query("SELECT * FROM remote_library_folders ORDER BY name")
    fun observeLibraryFolders(): Flow<List<RemoteLibraryFolderEntity>>

    @Query("SELECT * FROM remote_library_folders ORDER BY name")
    suspend fun getLibraryFolders(): List<RemoteLibraryFolderEntity>

    /** -1 when the folder is already in the Library. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLibraryFolder(folder: RemoteLibraryFolderEntity): Long

    @Query("SELECT * FROM remote_library_folders WHERE source_id = :sourceId AND folder_id = :folderId")
    suspend fun findLibraryFolder(
        sourceId: Long,
        folderId: String,
    ): RemoteLibraryFolderEntity?

    @Query("UPDATE remote_library_folders SET synced_at = :at WHERE id = :id")
    suspend fun setLibraryFolderSynced(
        id: Long,
        at: Long,
    )

    @Query("DELETE FROM remote_library_folders WHERE id = :id")
    suspend fun deleteLibraryFolderRow(id: Long)

    @Query("UPDATE remote_tracks SET library_folder_id = NULL WHERE library_folder_id = :folderId")
    suspend fun clearLibraryFolder(folderId: Long)

    /** The folder leaves the Library; its tracks stay known (queues, playlists) but are no longer listed. */
    @Transaction
    suspend fun deleteLibraryFolder(id: Long) {
        clearLibraryFolder(id)
        deleteLibraryFolderRow(id)
    }

    @Query("UPDATE remote_tracks SET library_folder_id = :folderId, parent_folder = :parent WHERE id = :id")
    suspend fun putInLibraryFolder(
        id: Long,
        folderId: Long,
        parent: String,
    )

    @Query("SELECT id, parent_folder FROM remote_tracks WHERE library_folder_id = :folderId")
    suspend fun getLibraryFolderTracks(folderId: Long): List<LibraryFolderTrackRef>

    @Query("UPDATE remote_tracks SET library_folder_id = NULL WHERE id IN (:ids)")
    suspend fun removeFromLibrary(ids: List<Long>)

    /** Every track a synced folder puts in the Library, for the library scan. */
    @Query("SELECT * FROM remote_tracks WHERE library_folder_id IS NOT NULL AND is_unavailable = 0")
    suspend fun getLibraryTracks(): List<RemoteTrackEntity>

    /**
     * Makes [tracks] (track id to the folder directly holding it) the whole content of [folderId]:
     * tracks no longer found there leave the Library. Returns whether membership or folders changed.
     */
    @Transaction
    suspend fun replaceLibraryFolderTracks(
        folderId: Long,
        tracks: Map<Long, String>,
    ): Boolean {
        val existing = getLibraryFolderTracks(folderId).associate { it.id to it.parentFolder }
        val gone = existing.keys.filterNot { it in tracks }
        gone.chunked(LIBRARY_CHUNK).forEach { removeFromLibrary(it) }
        val toUpdate = tracks.filter { (id, parent) -> existing[id] != parent }
        toUpdate.forEach { (id, parent) -> putInLibraryFolder(id, folderId, parent) }
        return gone.isNotEmpty() || toUpdate.isNotEmpty()
    }

    /**
     * Stores what the provider says about each track and returns the rows in the same order plus
     * whether anything in `remote_tracks` changed. A track seen before keeps its local id and
     * original [RemoteTrackEntity.updatedAt]; a new one gets the next id in the remote range.
     */
    @Transaction
    suspend fun rememberWithChanges(tracks: List<RemoteTrackEntity>): RememberResult {
        var changed = false
        val resolved =
            tracks.map { fresh ->
                val known = findTrack(fresh.sourceId, fresh.remoteId)
                if (known != null) {
                    // A listing without a duration only knows the file name (Drive): keep tags already read from the file.
                    val merged =
                        if (fresh.durationMs == 0L && known.durationMs > 0L) {
                            fresh.copy(
                                id = known.id,
                                title = known.title,
                                artist = known.artist,
                                album = known.album,
                                durationMs = known.durationMs,
                            )
                        } else {
                            fresh.copy(id = known.id)
                        }
                    val updated =
                        merged.copy(
                            updatedAt = known.updatedAt,
                            isFavorite = if (known.provider == RemoteProvider.SUBSONIC.key) fresh.isFavorite else known.isFavorite,
                            libraryFolderId = known.libraryFolderId,
                            parentFolder = known.parentFolder,
                            // The server's current genre/year when it reports one, else what a details pass found.
                            genre = fresh.genre ?: known.genre,
                            year = fresh.year.takeIf { it > 0 } ?: known.year,
                            lyrics = if (known.provider == RemoteProvider.SMB.key) fresh.lyrics else known.lyrics,
                            detailsVersion = known.detailsVersion,
                        )
                    if (updated != known) {
                        changed = true
                        updateTrack(updated)
                    }
                    updated
                } else {
                    val id = insertTrack(fresh.copy(id = 0L))
                    // The id sequence is seeded when the table is created; anything lower could collide with a device file.
                    check(RemoteIds.isRemote(id)) { "remote_tracks id sequence was not seeded" }
                    changed = true
                    fresh.copy(id = id)
                }
            }
        return RememberResult(tracks = resolved, changed = changed)
    }

    suspend fun remember(tracks: List<RemoteTrackEntity>): List<RemoteTrackEntity> = rememberWithChanges(tracks).tracks

    @Query(
        """
        UPDATE remote_tracks
        SET title = COALESCE(:title, title),
            artist = COALESCE(:artist, artist),
            album = COALESCE(:album, album),
            genre = COALESCE(:genre, genre),
            year = CASE WHEN :year IS NOT NULL AND :year > 0 THEN :year ELSE year END,
            lyrics = COALESCE(:lyrics, lyrics)
        WHERE id = :id
        """,
    )
    suspend fun updateRemoteTrackTags(
        id: Long,
        title: String?,
        artist: String?,
        album: String?,
        genre: String?,
        year: Int?,
        lyrics: String?,
    )

    @Query(
        """
        UPDATE songs
        SET title = COALESCE(:title, title),
            artist = COALESCE(:artist, artist),
            album = COALESCE(:album, album),
            genre = COALESCE(:genre, genre),
            bpm = CASE WHEN :bpm IS NOT NULL AND :bpm > 0 THEN :bpm ELSE bpm END
        WHERE id = :id
        """,
    )
    suspend fun updateLibrarySongTags(
        id: Long,
        title: String?,
        artist: String?,
        album: String?,
        genre: String?,
        bpm: Int?,
    )

    @Transaction
    suspend fun updateWrittenTags(
        id: Long,
        title: String?,
        artist: String?,
        album: String?,
        genre: String?,
        year: Int?,
        bpm: Int?,
        lyrics: String?,
    ) {
        updateRemoteTrackTags(id, title, artist, album, genre, year, lyrics)
        updateLibrarySongTags(id, title, artist, album, genre, bpm)
    }

    @Query("UPDATE remote_tracks SET remote_id = :remoteId WHERE id = :id")
    suspend fun updateRemoteTrackId(
        id: Long,
        remoteId: String,
    )

    @Query("UPDATE songs SET uri = :streamUri WHERE id = :id")
    suspend fun updateLibrarySongUri(
        id: Long,
        streamUri: String,
    )

    @Transaction
    suspend fun updateRenamedTrack(
        id: Long,
        newRemoteId: String,
        newStreamUri: String,
    ) {
        updateRemoteTrackId(id, newRemoteId)
        updateLibrarySongUri(id, newStreamUri)
    }

    @Query("UPDATE remote_tracks SET artwork_key = :artworkKey WHERE id = :id")
    suspend fun updateRemoteTrackArtworkKey(
        id: Long,
        artworkKey: String?,
    )

    @Query("UPDATE songs SET artwork_uri = :artworkUri WHERE id = :id")
    suspend fun updateLibrarySongArtworkUri(
        id: Long,
        artworkUri: String?,
    )

    @Transaction
    suspend fun updateTrackArtwork(
        id: Long,
        artworkKey: String?,
        artworkUri: String?,
    ) {
        updateRemoteTrackArtworkKey(id, artworkKey)
        updateLibrarySongArtworkUri(id, artworkUri)
    }

    @Query("DELETE FROM remote_tracks WHERE id IN (:ids)")
    suspend fun deleteRemoteTrackRows(ids: List<Long>)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteLibrarySongRows(ids: List<Long>)

    @Transaction
    suspend fun deleteTracksByIds(ids: List<Long>) {
        ids.chunked(LIBRARY_CHUNK).forEach { chunk ->
            deleteRemoteTrackRows(chunk)
            deleteLibrarySongRows(chunk)
        }
    }
}

/** Stay well below SQLite's 999 bound-variable limit. */
private const val LIBRARY_CHUNK = 500
