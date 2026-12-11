package com.erhu.erhu.core.playback

import android.media.MediaDataSource
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.erhu.erhu.core.model.RemoteProvider
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.network.remote.smb.SmbLibrary
import java.io.EOFException
import java.io.IOException

@androidx.annotation.OptIn(UnstableApi::class)
internal class SmbPlaybackSource(private val smb: SmbLibrary, private val http: DataSource) : DataSource {
    private var input: MediaDataSource? = null
    private var uri: Uri? = null
    private var position = 0L
    private var remaining = 0L

    override fun addTransferListener(listener: TransferListener) = http.addTransferListener(listener)
    override fun getUri(): Uri? = uri ?: http.uri
    override fun getResponseHeaders() = if (input == null) http.responseHeaders else emptyMap()

    override fun open(dataSpec: DataSpec): Long {
        val ref = RemoteRef.parseStream(dataSpec.uri.toString())
        if (ref?.provider != RemoteProvider.SMB) return http.open(dataSpec)
        val file = smbIo { smb.open(ref) }
        try {
            position = dataSpec.position
            val available = file.size - position
            if (available < 0) throw EOFException("Seek past end of SMB file")
            remaining = if (dataSpec.length < 0) available else minOf(available, dataSpec.length)
            uri = dataSpec.uri
            input = file
            return remaining
        } catch (e: Exception) {
            file.close()
            throw e
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val file = input ?: return http.read(buffer, offset, length)
        if (length == 0) return 0
        if (remaining == 0L) return -1
        val count = smbIo { file.readAt(position, buffer, offset, minOf(length.toLong(), remaining).toInt()) }
        if (count <= 0) throw IOException("SMB file ended before the requested range")
        position += count
        remaining -= count
        return count
    }

    override fun close() {
        val file = input
        input = null
        uri = null
        if (file == null) http.close() else file.close()
    }

    private inline fun <T> smbIo(read: () -> T): T = try {
        read()
    } catch (e: IOException) {
        val causes = generateSequence<Throwable>(e) { it.cause }.take(12).toList()
        val code = when {
            causes.any { it is java.net.SocketTimeoutException || it is java.util.concurrent.TimeoutException } ->
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            causes.any { it is java.net.SocketException || it is java.net.UnknownHostException || it is EOFException } ->
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            else -> PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        }
        throw DataSourceException(e, code)
    }
}
