package com.erhu.erhu.feature.library.remote

import android.content.ContentValues
import android.content.Context
import android.media.MediaDataSource
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.erhu.erhu.core.common.storage.SmbDownloadedFiles
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.network.remote.smb.SmbLibrary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Writes a complete, original SMB file to the selected local music destination. */
@Singleton
class SmbLocalDownload @Inject constructor(
    @ApplicationContext private val context: Context,
    private val smb: SmbLibrary,
) {
    private val resolver = context.contentResolver
    private val staging = context.getSharedPreferences("smb-download-staging", Context.MODE_PRIVATE)

    fun validateDestination(tree: String?) {
        if (tree != null) {
            val root = DocumentFile.fromTreeUri(context, Uri.parse(tree))
            if (root == null || !root.isDirectory || !root.canWrite()) {
                throw IOException("The selected music folder is not writable. Select it again in Settings → Library.")
            }
        } else if (Build.VERSION.SDK_INT < 29 &&
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            throw IOException("Select a writable music folder in Settings → Library.")
        }
    }

    suspend fun download(song: Song, ref: RemoteRef, tree: String?, onProgress: (Long, Long) -> Unit): Boolean {
        recoverStaging(song.uri)
        if (SmbDownloadedFiles.available(context, song.uri) != null) return false
        validateDestination(tree)
        val original = ref.remoteId.substringAfterLast('/')
        val filename = safeName(original.substringBeforeLast('.'), "track") + "." + original.substringAfterLast('.', "mp3")
        val extension = filename.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "audio/mpeg"
        val artist = safeName(song.artist, "Unknown artist")
        val album = safeName(song.album, "Unknown album")
        smb.openDownload(ref).use { input ->
            val size = input.size
            if (size <= 0) throw IOException("The server file is empty")
            val writer: suspend (OutputStream) -> Unit = { output -> copy(input, size, output, onProgress) }
            val saved = when {
                tree != null -> writeDocument(song.uri, tree, artist, album, filename, writer)
                Build.VERSION.SDK_INT >= 29 -> writeMediaStore(song.uri, artist, album, filename, mime, writer)
                else -> writeLegacy(song.uri, artist, album, filename, writer)
            }
            SmbDownloadedFiles.record(context, song.uri, saved)
        }
        return true
    }

    private fun stage(remoteUri: String, uri: Uri, name: String) {
        val value = org.json.JSONObject().put("uri", uri.toString()).put("name", name)
        if (!staging.edit().putString(remoteUri, value.toString()).commit()) {
            throw IOException("Could not journal the download")
        }
    }

    private fun unstage(remoteUri: String) {
        staging.edit().remove(remoteUri).commit()
    }

    /** Only delete the exact unfinished file Erhu created. A published download is kept. */
    private fun recoverStaging(remoteUri: String) {
        val json = staging.getString(remoteUri, null)?.let { org.json.JSONObject(it) } ?: return
        val uri = Uri.parse(json.getString("uri"))
        val name = json.getString("name")
        if (uri.scheme == "file") {
            val file = File(requireNotNull(uri.path))
            if (file.name == name && name.endsWith(".part") && file.exists() && !file.delete()) {
                throw IOException("Could not remove unfinished download")
            }
        } else if (uri.authority == MediaStore.AUTHORITY && Build.VERSION.SDK_INT >= 29) {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)?.use {
                if (it.moveToFirst()) {
                    if (it.getInt(0) == 1) {
                        if (resolver.delete(uri, null, null) != 1) throw IOException("Could not remove unfinished download")
                    } else {
                        SmbDownloadedFiles.record(context, remoteUri, SmbDownloadedFiles.Copy(uri.toString(), uri.toString(), null))
                    }
                }
            }
        } else {
            val document = DocumentFile.fromSingleUri(context, uri)
            if (document?.exists() == true && document.name == name && name.startsWith(".erhu-") && !document.delete()) {
                throw IOException("Could not remove unfinished download")
            }
        }
        unstage(remoteUri)
    }

    private suspend fun copy(input: MediaDataSource, length: Long, output: OutputStream, progress: (Long, Long) -> Unit) {
        val buffer = ByteArray(256 * 1024)
        var position = 0L
        while (position < length) {
            currentCoroutineContext().ensureActive()
            while (smb.audioCache.playbackBuffering) delay(100)
            val count = input.readAt(position, buffer, 0, minOf(buffer.size.toLong(), length - position).toInt())
            if (count <= 0) throw IOException("SMB file ended before download completed")
            output.write(buffer, 0, count)
            position += count
            progress(position, length)
        }
        output.flush()
    }

    private suspend fun writeDocument(remoteUri: String, tree: String, artist: String, album: String, filename: String,
        writer: suspend (OutputStream) -> Unit): SmbDownloadedFiles.Copy {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(tree)) ?: throw IOException("Music folder unavailable")
        val folder = directory(directory(root, artist), album)
        val name = freeName(filename) { folder.findFile(it) != null }
        val temp = folder.createFile("application/octet-stream", ".erhu-${UUID.randomUUID()}.part")
            ?: throw IOException("Could not create download")
        var committed = false
        try {
            stage(remoteUri, temp.uri, temp.name ?: throw IOException("Missing temporary filename"))
            val output = resolver.openOutputStream(temp.uri, "w") ?: throw IOException("Could not open download")
            output.use { writer(it) }
            currentCoroutineContext().ensureActive()
            if (folder.findFile(name) != null || !temp.renameTo(name)) throw IOException("Could not publish download")
            committed = true
            val path = documentPath(temp.uri)
            SmbDownloadedFiles.record(context, remoteUri, SmbDownloadedFiles.Copy(temp.uri.toString(), null, path))
            unstage(remoteUri)
            val media = path?.let { scan(it) } ?: if (Build.VERSION.SDK_INT >= 29) {
                runCatching { MediaStore.getMediaUri(context, temp.uri) }.getOrNull()
            } else null
            return SmbDownloadedFiles.Copy(temp.uri.toString(), media?.toString(), path)
        } finally {
            if (!committed && temp.delete()) unstage(remoteUri)
        }
    }

    private suspend fun writeMediaStore(remoteUri: String, artist: String, album: String, filename: String, mime: String,
        writer: suspend (OutputStream) -> Unit): SmbDownloadedFiles.Copy {
        val relative = "${Environment.DIRECTORY_MUSIC}/Erhu/$artist/$album/"
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Could not create local audio file")
        var committed = false
        try {
            stage(remoteUri, uri, filename)
            (resolver.openOutputStream(uri, "w") ?: throw IOException("Could not open local audio file")).use { writer(it) }
            currentCoroutineContext().ensureActive()
            if (resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) != 1) {
                throw IOException("Could not publish download")
            }
            committed = true
            return SmbDownloadedFiles.Copy(uri.toString(), uri.toString(), null).also {
                SmbDownloadedFiles.record(context, remoteUri, it)
                unstage(remoteUri)
            }
        } finally {
            if (!committed && resolver.delete(uri, null, null) == 1) unstage(remoteUri)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun writeLegacy(remoteUri: String, artist: String, album: String, filename: String,
        writer: suspend (OutputStream) -> Unit): SmbDownloadedFiles.Copy {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Erhu/$artist/$album")
        if (!folder.mkdirs() && !folder.isDirectory) throw IOException("Could not create music folder")
        val target = File(folder, freeName(filename) { File(folder, it).exists() })
        val temp = File.createTempFile(".erhu-", ".part", folder)
        try {
            stage(remoteUri, Uri.fromFile(temp), temp.name)
            temp.outputStream().use { writer(it) }
            currentCoroutineContext().ensureActive()
            java.nio.file.Files.move(temp.toPath(), target.toPath())
            SmbDownloadedFiles.record(context, remoteUri, SmbDownloadedFiles.Copy(Uri.fromFile(target).toString(), null, target.path))
            unstage(remoteUri)
            val media = scan(target.path)
            return SmbDownloadedFiles.Copy(Uri.fromFile(target).toString(), media?.toString(), target.path)
        } finally {
            if (temp.delete()) unstage(remoteUri)
        }
    }

    private fun directory(parent: DocumentFile, name: String): DocumentFile {
        val existing = parent.findFile(name)
        return existing?.takeIf { it.isDirectory } ?: if (existing == null) parent.createDirectory(name)
            ?: throw IOException("Could not create music folder") else throw IOException("A file occupies a music folder")
    }

    private fun safeName(value: String, fallback: String): String =
        value.replace(Regex("[\\\\/:*?\\\"<>|\\p{Cntrl}]"), "_").trim().trim('.').take(160).ifBlank { fallback }

    private fun freeName(name: String, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val base = name.substringBeforeLast('.', name)
        val suffix = name.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" }.orEmpty()
        var index = 2
        while (exists("$base ($index)$suffix")) index++
        return "$base ($index)$suffix"
    }

    @Suppress("DEPRECATION")
    private fun documentPath(uri: Uri): String? {
        if (uri.authority != "com.android.externalstorage.documents") return null
        val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val token = id.substringBefore(':')
        val relative = id.substringAfter(':', "")
        val root = if (token.equals("primary", true)) Environment.getExternalStorageDirectory()
        else File("/storage", token)
        return File(root, relative).path
    }

    private suspend fun scan(path: String): Uri? = withTimeoutOrNull(10_000) {
        suspendCancellableCoroutine { continuation ->
            MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, uri ->
                if (continuation.isActive) continuation.resume(uri)
            }
        }
    }
}

