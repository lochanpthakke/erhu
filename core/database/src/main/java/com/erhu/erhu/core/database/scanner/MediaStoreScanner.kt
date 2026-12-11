package com.erhu.erhu.core.database.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import com.erhu.erhu.core.common.logging.Logger
import com.erhu.erhu.core.common.text.MojibakeText
import com.erhu.erhu.core.database.dao.LibraryModelDao
import com.erhu.erhu.core.database.dao.RemoteLibraryDao
import com.erhu.erhu.core.database.entity.SongEntity
import com.erhu.erhu.core.database.library.LibraryModelBuilder
import com.erhu.erhu.core.database.library.RawTrack
import com.erhu.erhu.core.datastore.proto.PlaybackStateProto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.jaudiotagger.tag.FieldKey
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class MediaStoreScanner
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val libraryModelDao: LibraryModelDao,
        private val libraryWriter: LibraryWriter,
        private val dataStore: DataStore<PlaybackStateProto>,
        private val jaudioTaggerEnricher: JAudioTaggerEnricher,
        private val logger: Logger,
        private val remoteLibraryDao: RemoteLibraryDao,
        private val songDao: com.erhu.erhu.core.database.dao.SongDao,
    ) {
        private val scanPrefs by lazy { context.getSharedPreferences(SCAN_PREFS, Context.MODE_PRIVATE) }

        @Suppress(
            "DEPRECATION",
            "LongMethod",
            "CyclomaticComplexMethod",
            "NestedBlockDepth",
            "MagicNumber",
            "MaxLineLength",
            "TooGenericExceptionCaught",
            "LoopWithTooManyJumpStatements",
        )
        fun scanLibrary(): Flow<ScanProgress> =
            flow {
                // Without read access MediaStore returns an empty result, which would
                // look like "every song was deleted" and wipe the library (and favorites).
                if (!hasAudioPermission()) {
                    logger.w(TAG, "Audio permission not granted — skipping scan, library left untouched")
                    emit(ScanProgress(isComplete = true))
                    return@flow
                }

                val proto =
                    try {
                        dataStore.data.first()
                    } catch (e: Exception) {
                        logger.d(TAG, "Failed to read scan location settings: ${e.message}")
                        null
                    }
                val isCustomEnabled = proto?.isCustomScanLocationEnabled == true
                val customPath = proto?.customScanLocationPath.orEmpty().trim()
                val customUri = proto?.customScanLocationUri.orEmpty().trim()

                val scanStartedAt = System.currentTimeMillis()
                // Only files new or changed since the last finished scan; MediaStore indexes the rest itself.
                val handedToIndexer = triggerMediaScannerForStorage(scanPrefs.getLong(LAST_SCAN_KEY, 0L))
                if (handedToIndexer > 0) delay(SCAN_INDEXING_DELAY_MS)
                // Stored path, modification time and year: an unchanged file's year is never parsed again.
                val stamps = songDao.getScanStamps().associateBy { it.id }

                val projection = scanProjection(Build.VERSION.SDK_INT)
                val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 1000"
                val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

                val targetUris =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try {
                            MediaStore
                                .getExternalVolumeNames(context)
                                .map { volumeName -> MediaStore.Audio.Media.getContentUri(volumeName) }
                                .toSet()
                                .ifEmpty { setOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI) }
                        } catch (e: Exception) {
                            logger.d(TAG, "Failed to resolve external volume names: ${e.message}")
                            setOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
                        }
                    } else {
                        setOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
                    }

                val songs = mutableListOf<SongEntity>()
                val rawTracks = mutableListOf<RawTrack>()
                val seenSongIds = mutableSetOf<Long>()

                var totalCount = 0
                for (targetUri in targetUris) {
                    val countCursor =
                        context.contentResolver.query(
                            targetUri,
                            arrayOf(MediaStore.Audio.Media._ID),
                            selection,
                            null,
                            null,
                        )
                    countCursor?.use { totalCount += it.count }
                }

                emit(ScanProgress(scannedCount = 0, totalCount = totalCount, isComplete = false))

                var scannedCount = 0

                for (targetUri in targetUris) {
                    val cursor =
                        context.contentResolver.query(
                            targetUri,
                            projection,
                            selection,
                            null,
                            sortOrder,
                        ) ?: continue

                    cursor.use { c ->
                        val idColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        val titleColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                        val artistColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                        val albumColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                        val rawAlbumIdColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                        val durationColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                        val dataColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                        val trackColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                        val yearColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                        val dateModifiedColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                        val dateAddedColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                        val albumArtistColumn = c.getColumnIndex("album_artist")
                        val compilationColumn = c.getColumnIndex(MediaStore.Audio.Media.COMPILATION)

                        while (c.moveToNext()) {
                            val id = c.getLong(idColumn)
                            if (!seenSongIds.add(id)) {
                                continue
                            }

                            val indexedTitle = c.getString(titleColumn)?.takeIf { it.isNotBlank() } ?: "Unknown Title"
                            val rawArtist =
                                c
                                    .getString(artistColumn)
                                    ?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING } ?: "Unknown Artist"
                            val album = c.getString(albumColumn)?.takeIf { it.isNotBlank() } ?: "Unknown Album"
                            val rawAlbumArtist =
                                if (albumArtistColumn >= 0) {
                                    c.getString(albumArtistColumn)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                                } else {
                                    null
                                }
                            val rawAlbumId = c.getLong(rawAlbumIdColumn)
                            val durationMs = c.getLong(durationColumn)
                            val filePath = c.getString(dataColumn) ?: ""
                            if (isExcludedFromLibrary(filePath) ||
                                !matchesCustomLocation(filePath, isCustomEnabled, customPath, customUri)
                            ) {
                                scannedCount++
                                continue
                            }
                            // Android's scanner misreads some UTF-8 titles as Windows-1252 ("IGORâ€™S THEME"):
                            // when the file's own tag proves it, keep the tag's text.
                            val title =
                                MojibakeText.correctedFromTag(indexedTitle) {
                                    jaudioTaggerEnricher.readTextTag(filePath, FieldKey.TITLE)
                                }
                            val rawTrackValue = c.getInt(trackColumn)
                            val trackNumber = rawTrackValue % 1000

                            var year = c.getInt(yearColumn)
                            if (year !in 1900..2099) {
                                // The tag parse is the scan's costliest step; an unchanged file keeps last scan's answer.
                                val stamp = stamps[id]
                                val modifiedSec = c.getLong(dateModifiedColumn)
                                val unchanged =
                                    stamp != null &&
                                        stamp.filePath == filePath &&
                                        (stamp.dateModified == modifiedSec || stamp.dateModified == modifiedSec * 1000L)
                                year = if (unchanged) stamp!!.year else jaudioTaggerEnricher.extractYearFromId3Header(filePath)
                            }
                            year = year.takeIf { it in 1900..2099 } ?: 0

                            val dateModifiedSec = c.getLong(dateModifiedColumn)
                            val dateModified =
                                if (dateModifiedSec in
                                    100_000_000L..100_000_000_000L
                                ) {
                                    dateModifiedSec * 1000L
                                } else {
                                    dateModifiedSec
                                }

                            val contentUri =
                                ContentUris
                                    .withAppendedId(
                                        targetUri,
                                        id,
                                    ).toString()

                            val artworkUri = ContentUris.withAppendedId(ALBUM_ART_BASE_URI, rawAlbumId).toString()

                            // Raw values only: credits, identity and album grouping are decided after the
                            // whole library has been read (LibraryModelBuilder).
                            rawTracks +=
                                RawTrack(
                                    songId = id,
                                    title = title,
                                    rawArtist = c.getString(artistColumn)?.takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty(),
                                    rawAlbumArtist = rawAlbumArtist,
                                    album = c.getString(albumColumn).orEmpty(),
                                    trackNumber = trackNumber,
                                    discNumber = rawTrackValue / 1000,
                                    folder = filePath.substringBeforeLast('/', missingDelimiterValue = ""),
                                    isCompilation = compilationColumn >= 0 && c.getString(compilationColumn) == "1",
                                )
                            songs +=
                                SongEntity(
                                    id = id,
                                    title = title,
                                    artist = rawArtist,
                                    album = album,
                                    artistId = 0L,
                                    albumId = 0L,
                                    durationMs = durationMs,
                                    uri = contentUri,
                                    filePath = filePath,
                                    trackNumber = trackNumber,
                                    year = year,
                                    dateModified = dateModified,
                                    dateAddedMs =
                                        c.getLong(dateAddedColumn).takeIf { it > 0 && it <= Long.MAX_VALUE / 1000 }?.times(1000) ?: -1L,
                                    artworkUri = artworkUri,
                                )

                            scannedCount++
                            if (scannedCount % EMISSION_BATCH_SIZE == 0 || scannedCount == totalCount) {
                                emit(
                                    ScanProgress(
                                        scannedCount = scannedCount,
                                        totalCount = totalCount,
                                        currentSongTitle = title,
                                        isComplete = false,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Remote folders added to the Library join the scan as tracks of their own, so albums,
                // artists and the write below (which removes whatever a scan does not list) include them.
                remoteLibraryDao.getLibraryTracks().forEach { track ->
                    val song = track.toLibrarySong() ?: return@forEach
                    if (!seenSongIds.add(song.id)) return@forEach
                    rawTracks +=
                        RawTrack(
                            songId = song.id,
                            title = song.title,
                            rawArtist = track.artist,
                            rawAlbumArtist = null,
                            album = track.album,
                            trackNumber = track.trackNumber,
                            discNumber = track.discNumber,
                            folder = "${track.provider}:${track.sourceId}:${track.parentFolder.orEmpty()}",
                            isCompilation = false,
                        )
                    songs += song
                }

                // A downloaded SMB copy retains its remote track's library identity (playlists, history, favorites).
                val smbUris = songs.asSequence().map { it.uri }.filter { it.startsWith("erhu-remote://smb/") }.toSet()
                val copies = com.erhu.erhu.core.common.storage.SmbDownloadedFiles.entries(context)
                    .filterKeys { it in smbUris }.values
                val copyUris = copies.flatMap { listOfNotNull(it.uri, it.mediaUri) }.toSet()
                val copyPaths = copies.mapNotNull { it.path }.toSet()
                val copiedLocalIds = songs.filter {
                    !com.erhu.erhu.core.model.RemoteIds.isRemote(it.id) &&
                        (it.uri in copyUris || it.filePath in copyPaths)
                }.mapTo(HashSet()) { it.id }
                if (copiedLocalIds.isNotEmpty()) {
                    songs.removeAll { it.id in copiedLocalIds }
                    rawTracks.removeAll { it.songId in copiedLocalIds }
                }

                // The same track twice (a copy in Downloads and Music, a re-download, a Drive copy of a phone
                // file) is listed once: the copy already in the library, else the first found (device files
                // come before remote ones). The files themselves are never touched.
                val kept = duplicateFreeIds(songs, stamps.keys)
                if (kept.size < songs.size) {
                    logger.i(TAG, "Skipped ${songs.size - kept.size} duplicate songs")
                    songs.retainAll { it.id in kept }
                    rawTracks.retainAll { it.songId in kept }
                }

                val aliases = libraryModelDao.getAliases().associate { it.aliasKey to it.canonicalKey }
                val artwork = libraryModelDao.getArtworkByKey().associate { it.artistKey to it.artworkUri }
                val model = LibraryModelBuilder.build(rawTracks, aliases)
                val summary = libraryWriter.write(model.toEntities(songs, artwork))
                logger.i(TAG, "Scan applied: ${summary.upserted} songs, ${summary.removed} removed, ${model.albums.size} albums")

                scanPrefs.edit().putLong(LAST_SCAN_KEY, scanStartedAt).apply()
                emit(ScanProgress(scannedCount = totalCount, totalCount = totalCount, isComplete = true))
            }.flowOn(Dispatchers.IO)

        private fun matchesCustomLocation(
            filePath: String,
            isCustomEnabled: Boolean,
            customPath: String,
            customUri: String,
        ): Boolean {
            if (!isCustomEnabled || (customPath.isBlank() && customUri.isBlank())) return true
            val lowerFilePath = filePath.lowercase().replace('\\', '/')
            val lowerCustomPath = customPath.lowercase().replace('\\', '/').trimEnd('/')

            if (lowerCustomPath.isNotBlank()) {
                if (lowerCustomPath.startsWith("/")) {
                    if (lowerFilePath.startsWith(lowerCustomPath)) return true
                } else {
                    if (lowerFilePath.contains(lowerCustomPath)) return true
                }
            }

            if (customUri.isNotBlank()) {
                val treeId = Uri.decode(customUri).substringAfter("/tree/", "").substringBefore("/document/")
                val relativePath = treeId.substringAfter(':').lowercase().trimEnd('/')
                if (relativePath.isNotBlank() && lowerFilePath.contains(relativePath)) {
                    return true
                }
            }

            return false
        }

        private fun hasAudioPermission(): Boolean {
            val permission =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }
            return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        /**
         * Hands audio files modified after [sinceMs] (all of them when 0, the first scan) to the system
         * indexer, and returns how many. Re-indexing every file on each launch made the system do a
         * full library pass every time the app opened.
         */
        @Suppress("DEPRECATION", "TooGenericExceptionCaught", "NestedBlockDepth")
        fun triggerMediaScannerForStorage(sinceMs: Long = 0L): Int {
            try {
                val pathsToScan = mutableListOf<String>()
                val storageRoots = mutableSetOf<File>()

                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let { storageRoots.add(it) }
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)?.let { storageRoots.add(it) }

                val externalFilesDirs = ContextCompat.getExternalFilesDirs(context, null)
                for (dir in externalFilesDirs) {
                    if (dir != null) {
                        var root: File? = dir
                        while (root != null &&
                            root.parentFile != null &&
                            root.parentFile?.name != "storage" &&
                            root.parentFile?.name != "mnt"
                        ) {
                            root = root.parentFile
                        }
                        root?.takeIf { it.exists() && it.isDirectory }?.let { storageRoots.add(it) }
                    }
                }

                val storageDir = File("/storage")
                if (storageDir.exists() && storageDir.isDirectory) {
                    storageDir.listFiles()?.forEach { volume ->
                        if (volume.isDirectory && volume.name != "self" && volume.name != "emulated") {
                            storageRoots.add(volume)
                        }
                    }
                }

                fun collectAudioFiles(
                    dir: File,
                    depth: Int = 0,
                ) {
                    if (depth > 10 || !dir.exists() || !dir.isDirectory) return
                    dir.listFiles()?.forEach { file ->
                        if (file.isDirectory) {
                            val name = file.name.lowercase()
                            if (name != "android" && !name.startsWith(".")) {
                                collectAudioFiles(file, depth + 1)
                            }
                        } else if (file.isFile && isAudioFile(file.name) && file.lastModified() > sinceMs - CLOCK_MARGIN_MS) {
                            pathsToScan.add(file.absolutePath)
                        }
                    }
                }

                for (root in storageRoots) {
                    collectAudioFiles(root)
                }

                if (pathsToScan.isNotEmpty()) {
                    MediaScannerConnection.scanFile(
                        context,
                        pathsToScan.toTypedArray(),
                        null,
                        null,
                    )
                }
                return pathsToScan.size
            } catch (e: Exception) {
                logger.d(TAG, "Fallback media scan skipped: ${e.message}", e)
            }
            return 0
        }

        private fun isAudioFile(name: String): Boolean {
            val lower = name.lowercase()
            return lower.endsWith(".mp3") ||
                lower.endsWith(".flac") ||
                lower.endsWith(".m4a") ||
                lower.endsWith(".wav") ||
                lower.endsWith(".aac") ||
                lower.endsWith(".ogg")
        }

        companion object {
            private const val TAG = "MediaStoreScanner"
            private const val EMISSION_BATCH_SIZE = 50
            private const val SCAN_INDEXING_DELAY_MS = 800L
            private const val SCAN_PREFS = "library_scan"
            private const val LAST_SCAN_KEY = "last_finished_scan_ms"

            /** Files copied with an older timestamp, or a clock change, still count as new within this window. */
            private const val CLOCK_MARGIN_MS = 24L * 60 * 60 * 1000

            private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
        }
    }

/**
 * A remote Library track as a `songs` row. It has no file: the stream and artwork URIs name the
 * remote file, and it counts as enriched, so on-device tag reading never tries to open it.
 */
internal fun com.erhu.erhu.core.database.entity.RemoteTrackEntity.toLibrarySong(): SongEntity? {
    val provider =
        com.erhu.erhu.core.model.RemoteProvider
            .fromKey(provider) ?: return null
    return SongEntity(
        id = id,
        title = title.ifBlank { "Unknown Title" },
        artist = artist.ifBlank { "Unknown Artist" },
        album = album.ifBlank { "Unknown Album" },
        artistId = 0L,
        albumId = 0L,
        durationMs = durationMs,
        uri =
            com.erhu.erhu.core.model
                .RemoteRef(provider, sourceId, remoteId)
                .streamUri(),
        filePath = "",
        trackNumber = trackNumber,
        year = year,
        dateModified = 0L,
        artworkUri =
            artworkKey?.let {
                com.erhu.erhu.core.model.RemoteRef
                    .artworkUri(provider, sourceId, it)
            },
        isEnriched = true,
        discNumber = discNumber.coerceAtLeast(1),
        isFavorite = isFavorite,
        dateAddedMs = updatedAt,
        genre = genre,
        lyrics = lyrics,
    )
}

/**
 * Ids of [songs] to keep when the same track appears more than once. Two songs are the same track
 * when title, artist and album match (ignoring case, spacing and punctuation) and their lengths are
 * within [DUPLICATE_LENGTH_MS]: a single and its album version, live or remastered takes, and
 * different songs with one name all stay. Of each set, an id already in the library ([known]) is
 * kept, so its favourite, plays and playlist entries stay with it; otherwise the first in [songs].
 */
internal fun duplicateFreeIds(
    songs: List<SongEntity>,
    known: Set<Long>,
): Set<Long> {
    val kept = LinkedHashSet<Long>()
    songs
        .groupBy { song ->
            // Untagged songs say nothing about what they are: never matched to each other.
            if (duplicateKey(song.title) in UNTAGGED || duplicateKey(song.artist) in UNTAGGED) {
                "#${song.id}"
            } else {
                listOf(song.title, song.artist, song.album).joinToString("|") { text -> duplicateKey(text) }
            }
        }.values
        .forEach { group ->
            val chosen = mutableListOf<SongEntity>()
            group.sortedBy { if (it.id in known) 0 else 1 }.forEach { song ->
                if (chosen.none { abs(it.durationMs - song.durationMs) <= DUPLICATE_LENGTH_MS }) chosen += song
            }
            chosen.forEach { kept += it.id }
        }
    return kept
}

private fun duplicateKey(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

private const val DUPLICATE_LENGTH_MS = 2_000L
private val UNTAGGED = setOf("", "unknowntitle", "unknownartist", "unknown")

/** MediaStore columns read by a scan; Album Artist and the compilation flag exist from API 30. */
@SuppressLint("InlinedApi")
internal fun scanProjection(sdkInt: Int): Array<String> {
    val columns =
        mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DATE_ADDED,
        )
    if (sdkInt >= Build.VERSION_CODES.R) {
        columns += MediaStore.Audio.Media.ALBUM_ARTIST
        columns += MediaStore.Audio.Media.COMPILATION
    }
    return columns.toTypedArray()
}
