package com.erhu.erhu.core.network.remote.smb

import android.media.MediaDataSource
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.id3.ID3v22Tag
import org.jaudiotagger.tag.id3.ID3v23Tag
import org.jaudiotagger.tag.id3.ID3v24Tag
import java.nio.ByteBuffer

internal data class SmbMp3Metadata(val lyrics: String?, val artwork: ByteArray?)

/** Only the bounded ID3 region is read. Audio stays on the share. */
internal fun readSmbMp3Metadata(source: MediaDataSource): SmbMp3Metadata? {
    val header = ByteArray(10)
    fun fill(buffer: ByteArray, start: Int): Boolean {
        var cursor = start
        while (cursor < buffer.size) {
            val count = source.readAt(cursor.toLong(), buffer, cursor, buffer.size - cursor)
            if (count <= 0) return false
            cursor += count
        }
        return true
    }
    if (!fill(header, 0) || header[0] != 73.toByte() || header[1] != 68.toByte() || header[2] != 51.toByte()) return null
    val version = header[3].toInt()
    if (version !in 2..4) return null
    var size = 0
    for (i in 6..9) {
        if (header[i] < 0) return null
        size = (size shl 7) or header[i].toInt()
    }
    if (size > 16 * 1024 * 1024 || size + 10L > source.size) return null
    val bytes = header.copyOf(size + 10)
    if (!fill(bytes, 10)) return null
    return try {
        val data = ByteBuffer.wrap(bytes)
        val tag = when (version) {
            2 -> ID3v22Tag(data, "SMB track")
            3 -> ID3v23Tag(data, "SMB track")
            else -> ID3v24Tag(data, "SMB track")
        }
        SmbMp3Metadata(
            lyrics = tag.getFirst(FieldKey.LYRICS).takeIf { it.isNotBlank() },
            artwork = tag.firstArtwork?.binaryData,
        )
    } catch (_: org.jaudiotagger.tag.TagException) {
        null
    }
}
