package com.erhu.erhu.core.database.repository

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Files for user-chosen playlist covers (images and live MP4 covers), in app-private storage
 * (not MediaStore, so library scans never see or touch them).
 */
class PlaylistArtworkStore(
    private val directory: File,
) {
    private val liveRevision = MutableStateFlow(0L)

    /** Writes [imageBytes] (an encoded image) for [playlistId] and returns its `file://` uri. */
    fun save(
        playlistId: Long,
        imageBytes: ByteArray,
        timestamp: Long,
    ): String {
        directory.mkdirs()
        val file = File(directory, "playlist_${playlistId}_$timestamp.jpg")
        file.writeBytes(imageBytes)
        return Uri.fromFile(file).toString()
    }

    /** Deletes the file behind [uri] if it is one of ours; anything else is left alone. */
    fun delete(uri: String?) {
        val path = uri?.let { Uri.parse(it).path } ?: return
        val file = File(path)
        if (file.parentFile?.canonicalPath == directory.canonicalPath) file.delete()
    }

    fun observeLiveCoverPath(playlistId: Long): Flow<String?> =
        liveRevision.map { liveCoverFile(playlistId).takeIf { it.isFile }?.absolutePath }

    fun saveLiveCover(
        playlistId: Long,
        sourceFile: File,
    ): String {
        directory.mkdirs()
        val dest = liveCoverFile(playlistId)
        val tmp = File(directory, "playlist_live_${playlistId}.mp4.tmp")
        try {
            sourceFile.copyTo(tmp, overwrite = true)
            com.erhu.erhu.core.network.apple.ArtworkVideoValidator.validate(tmp) {}
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
        liveRevision.value++
        return dest.absolutePath
    }

    fun deleteLiveCover(playlistId: Long) {
        val file = liveCoverFile(playlistId)
        if (file.exists()) {
            file.delete()
            liveRevision.value++
        }
    }

    private fun liveCoverFile(playlistId: Long): File = File(directory, "playlist_live_$playlistId.mp4")
}
