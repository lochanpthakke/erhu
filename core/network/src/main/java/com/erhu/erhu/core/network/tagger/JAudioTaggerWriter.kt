@file:Suppress("detekt:All")

package com.erhu.erhu.core.network.tagger

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.erhu.erhu.core.common.logging.Logger
import com.erhu.erhu.core.common.result.AppError
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.common.result.appResultOf
import com.erhu.erhu.core.model.Genres
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.exceptions.CannotReadException
import org.jaudiotagger.audio.exceptions.CannotWriteException
import org.jaudiotagger.audio.exceptions.InvalidAudioFrameException
import org.jaudiotagger.audio.exceptions.ReadOnlyFileException
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagException
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import java.util.logging.Level
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes tags into a local audio file under scoped storage.
 *
 * JAudioTagger needs a real, seekable java.io.File, but on Android 10+ the app
 * may only write other apps' media through its content URI (after the user
 * granted access). So the file is:
 *  1. copied from its content URI into the app cache (kept as a backup),
 *  2. edited there with JAudioTagger, and the result re-read to verify it,
 *  3. streamed back over the original through the content URI,
 *  4. restored from the backup if step 3 fails part-way,
 *  5. rescanned so MediaStore (and then Room) pick up the new tags.
 * The original is never touched until a verified edited copy exists.
 */
@Singleton
class JAudioTaggerWriter
    @Inject
    constructor(
        private val store: AudioContentStore,
        private val workDir: TagEditWorkDir,
        private val rescanner: MediaRescanner,
        private val logger: Logger,
    ) {
        init {
            java.util.logging.Logger
                .getLogger("org.jaudiotagger")
                .level = Level.OFF
        }

        suspend fun writeTags(request: TagWriteRequest): AppResult<Unit> =
            withContext(Dispatchers.IO) {
                appResultOf(mapError = ::toAppError) {
                    require(request.hasChanges) { "Nothing to write" }
                    val extension =
                        audioFileExtension(request.filePath)
                            ?: throw UnsupportedFormatException("Unknown audio format for ${request.filePath}")

                    val dir = workDir.get().apply { mkdirs() }
                    val cutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
                    dir.listFiles()?.forEach { stale ->
                        if (stale.isFile && stale.lastModified() < cutoff) stale.delete()
                    }
                    val id = UUID.randomUUID().toString()
                    val backup = File(dir, "$id-original.$extension")
                    val edited = File(dir, "$id-edited.$extension")
                    try {
                        store.openInput(request.contentUri).use { input -> backup.outputStream().use { input.copyTo(it) } }
                        backup.copyTo(edited, overwrite = true)

                        applyTags(edited, request)
                        verifyTags(edited, request)
                        writeBack(request.contentUri, edited, backup)

                        rescanner.rescan(request.filePath, null)
                        logger.i(TAG, "Wrote tags to ${request.contentUri}")
                    } finally {
                        backup.delete()
                        edited.delete()
                    }
                }
            }

        private fun applyTags(
            file: File,
            request: TagWriteRequest,
        ) {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tagOrCreateAndSetDefault

            if (request.clearTitle || request.title?.isBlank() == true) {
                tag.deleteField(FieldKey.TITLE)
            } else {
                request.title?.let { tag.setField(FieldKey.TITLE, it) }
            }

            if (request.clearArtist || request.artist?.isBlank() == true) {
                tag.deleteField(FieldKey.ARTIST)
            } else {
                request.artist?.let { tag.setField(FieldKey.ARTIST, it) }
            }

            if (request.clearAlbum || request.album?.isBlank() == true) {
                tag.deleteField(FieldKey.ALBUM)
            } else {
                request.album?.let { tag.setField(FieldKey.ALBUM, it) }
            }

            if (request.clearYear) {
                tag.deleteField(FieldKey.YEAR)
            } else {
                yearTagValue(request)?.let { value ->
                    // Without removing the old value first, ID3v2.3 keeps the old TYER: writing
                    // "2010-11-19" over "1970" read back as "1970-11-19" (jaudiotagger 3.0.1).
                    tag.deleteField(FieldKey.YEAR)
                    tag.setField(FieldKey.YEAR, value)
                }
            }

            if (request.clearGenre) {
                tag.deleteField(FieldKey.GENRE)
            } else {
                // Several genres are kept as separate values where the format allows it (see writeGenres).
                requestedGenres(request)?.let { tag.writeGenres(it) }
            }

            request.trackNumber?.let { tag.setField(FieldKey.TRACK, it.toString()) }
            request.bpm?.let { tag.setField(FieldKey.BPM, it.toString()) }
            request.lyrics?.let { tag.setField(FieldKey.LYRICS, it) }

            if (request.clearArtwork) {
                tag.deleteArtworkField()
            } else {
                request.artworkBytes?.let { bytes ->
                    val artworkFile = File(file.parentFile, "${file.nameWithoutExtension}-art.jpg")
                    try {
                        artworkFile.writeBytes(downscaleArtwork(bytes))
                        tag.deleteArtworkField()
                        tag.setField(ArtworkFactory.createArtworkFromFile(artworkFile))
                    } finally {
                        artworkFile.delete()
                    }
                }
            }

            audioFile.tag = tag
            AudioFileIO.write(audioFile)
        }

        /** Re-reads the edited copy so a silently broken write never reaches the original. */
        private fun verifyTags(
            file: File,
            request: TagWriteRequest,
        ) {
            val tag = AudioFileIO.read(file).tag
            if (tag == null) {
                if (!request.clearTitle && !request.clearArtist && !request.clearAlbum) {
                    throw CannotWriteException("No tag after write")
                }
                return
            }

            verifyText(tag, FieldKey.TITLE, request.title, request.clearTitle)
            verifyText(tag, FieldKey.ARTIST, request.artist, request.clearArtist)
            verifyText(tag, FieldKey.ALBUM, request.album, request.clearAlbum)

            // Every genre must come back, in order: a format that drops or merges some isn't trusted.
            if (request.clearGenre) {
                val actualGenre = tag.getFirst(FieldKey.GENRE)
                if (actualGenre.isNotBlank()) {
                    throw CannotWriteException("Verification failed for GENRE deletion: expected empty, found '$actualGenre'")
                }
            } else {
                requestedGenres(request)?.let { genres ->
                    val actual = tag.readGenres()
                    if (actual != genres) throw CannotWriteException("Verification failed for GENRE: wrote $genres, file reads $actual")
                }
            }
            request.bpm?.let { bpm ->
                val stored = tag.getFirst(FieldKey.BPM)
                if (parseBpmTag(stored) != bpm) throw CannotWriteException("Verification failed for BPM: wrote $bpm, file reads '$stored'")
            }
            // The date must read back exactly: a format that changes it (ID3v2.3 turns "2010-11" into
            // "2010-11-01") would store a date nobody gave, so the write is refused instead.
            if (request.clearYear) {
                val actualYear = tag.getFirst(FieldKey.YEAR)
                if (actualYear.isNotBlank()) {
                    throw CannotWriteException("Verification failed for YEAR deletion: expected empty, found '$actualYear'")
                }
            } else {
                yearTagValue(request)?.let { expected ->
                    val actual = tag.getFirst(FieldKey.YEAR)
                    if (actual != expected) {
                        throw CannotWriteException("Verification failed for YEAR: wrote '$expected', file reads '$actual'")
                    }
                }
            }

            if (request.clearArtwork) {
                if (tag.firstArtwork != null) {
                    throw CannotWriteException("Verification failed for ARTWORK deletion: expected empty, found artwork")
                }
            }
        }

        /** A cleared (or blank) field must read back empty; a written one exactly as written. */
        private fun verifyText(
            tag: Tag,
            key: FieldKey,
            value: String?,
            cleared: Boolean,
        ) {
            if (cleared || value?.isBlank() == true) {
                val actual = tag.getFirst(key)
                if (actual.isNotBlank()) {
                    throw CannotWriteException("Verification failed for $key deletion: expected empty, found '$actual'")
                }
            } else if (value != null) {
                val actual = tag.getFirst(key)
                if (actual != value) {
                    throw CannotWriteException("Verification failed for $key: wrote '$value', file reads '$actual'")
                }
            }
        }

        private fun yearTagValue(request: TagWriteRequest): String? = request.releaseDate ?: request.year?.toString()

        /** The request's genres as a list ("Electronic; Synth-pop" -> two), or null when it sets none. */
        private fun requestedGenres(request: TagWriteRequest): List<String>? = Genres.parse(request.genre).takeIf { it.isNotEmpty() }

        private fun writeBack(
            contentUri: String,
            edited: File,
            backup: File,
        ) {
            try {
                store.openOverwrite(contentUri).use { output -> edited.inputStream().use { it.copyTo(output) } }
            } catch (e: SecurityException) {
                // Rejected before any byte was written — the original is intact.
                throw e
            } catch (e: Exception) {
                logger.e(TAG, "Write-back failed for $contentUri, restoring original", e)
                try {
                    store.openOverwrite(contentUri).use { output -> backup.inputStream().use { it.copyTo(output) } }
                } catch (restoreError: Exception) {
                    logger.e(TAG, "Could not restore $contentUri after failed write", restoreError)
                    e.addSuppressed(restoreError)
                }
                throw e
            }
        }

        private fun toAppError(error: Throwable): AppError =
            when (error) {
                is SecurityException ->
                    AppError.WriteAccessRequired(
                        "Android didn't allow erhu to modify this file. Allow access when asked and try again.",
                        error,
                    )
                is FileNotFoundException ->
                    AppError.IoError("The file no longer exists or can't be opened.", error)
                is UnsupportedFormatException, is CannotReadException, is InvalidAudioFrameException ->
                    AppError.TagWriteError("This file's format can't be tagged.", error)
                is ReadOnlyFileException ->
                    AppError.TagWriteError("This file is read-only.", error)
                is CannotWriteException, is TagException ->
                    AppError.TagWriteError("Tags couldn't be written: ${error.message}", error)
                is IllegalArgumentException ->
                    AppError.ValidationError(error.message ?: "Invalid tag values")
                else -> AppError.TagWriteError("Tags couldn't be written: ${error.message ?: error.javaClass.simpleName}", error)
            }

        private fun downscaleArtwork(rawBytes: ByteArray): ByteArray {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, options)

            var sampleSize = 1
            while (options.outWidth / sampleSize > MAX_IMAGE_SIZE || options.outHeight / sampleSize > MAX_IMAGE_SIZE) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap =
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                    ?: return rawBytes

            return try {
                val baos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                baos.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }

        private class UnsupportedFormatException(
            message: String,
        ) : Exception(message)

        companion object {
            private const val TAG = "JAudioTaggerWriter"
            private const val MAX_IMAGE_SIZE = 1440
            private const val STALE_TEMP_AGE_MS = 60L * 60L * 1000L
        }
    }
