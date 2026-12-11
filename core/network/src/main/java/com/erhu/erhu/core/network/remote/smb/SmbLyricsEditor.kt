package com.erhu.erhu.core.network.remote.smb

import android.util.AtomicFile
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msdtyp.SecurityInformation
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileStreamInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smb.SMBBuffer
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.id3.AbstractID3v2Tag
import org.jaudiotagger.tag.id3.ID3v23Tag
import org.jaudiotagger.tag.id3.ID3v24Tag
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import java.util.EnumSet

data class SmbLyricsEdit(val revision: String, val lyrics: String)

private fun revision(file: File): String = file.fileInformation.let {
    "${it.internalInformation.indexNumber}:${it.basicInformation.lastWriteTime.toEpochMillis()}:${it.standardInformation.endOfFile}"
}

private fun readExact(file: File, at: Long, buffer: ByteArray, length: Int) {
    var done = 0
    while (done < length) {
        val count = file.read(buffer, at + done, done, length - done)
        if (count <= 0) throw IOException("Track changed during read")
        done += count
    }
}

private fun header(file: File): Pair<Int, AbstractID3v2Tag> {
    val h = ByteArray(10)
    readExact(file, 0, h, h.size)
    if (String(h, 0, 3, Charsets.US_ASCII) != "ID3") return 0 to ID3v24Tag()
    require(h[3].toInt() in 3..4 && h[5].toInt() == 0) { "This ID3 tag layout is read-only" }
    var size = 0
    for (i in 6..9) { require(h[i] >= 0); size = (size shl 7) or h[i].toInt() }
    require(size <= 4 * 1024 * 1024) { "Tag exceeds the editing limit" }
    val bytes = ByteArray(size + 10)
    readExact(file, 0, bytes, bytes.size)
    val data = ByteBuffer.wrap(bytes)
    return bytes.size to if (h[3].toInt() == 3) ID3v23Tag(data, "SMB track") else ID3v24Tag(data, "SMB track")
}

private fun writeAll(file: File, offset: Long, bytes: ByteArray, length: Int) {
    var done = 0
    while (done < length) {
        val count = file.write(bytes, offset + done, done, length - done).toInt()
        if (count <= 0) throw IOException("Share stopped accepting data")
        done += count
    }
}

private fun security(file: File): ByteArray {
    val fields = setOf(SecurityInformation.OWNER_SECURITY_INFORMATION, SecurityInformation.GROUP_SECURITY_INFORMATION,
        SecurityInformation.DACL_SECURITY_INFORMATION)
    val buffer = SMBBuffer()
    file.getSecurityInformation(fields).write(buffer)
    return buffer.compactData
}

internal fun updateSmbLyrics(disk: DiskShare, path: String, journal: java.io.File, expected: String?, text: String?): SmbLyricsEdit {
    val options = setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
    val read = setOf(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES)
    val edit = read + setOf(AccessMask.DELETE, AccessMask.READ_CONTROL)
    val folder = path.substringBeforeLast('\\', "")
    fun sibling(id: UUID, suffix: String) = listOf(folder, ".erhu-$id.$suffix").filter(String::isNotEmpty).joinToString("\\")
    val record = AtomicFile(journal)
    if (record.baseFile.exists()) {
        val id = UUID.fromString(record.readFully().toString(Charsets.UTF_8))
        val backup = sibling(id, "original")
        if (!disk.fileExists(path) && disk.fileExists(backup)) {
            disk.openFile(backup, edit, EnumSet.noneOf(FileAttributes::class.java), emptySet(), SMB2CreateDisposition.FILE_OPEN, options).use { it.rename(path, false) }
        }
        if (disk.fileExists(backup)) throw IOException("Interrupted save. Your original is preserved in $backup. Review both files before editing again.")
        record.delete()
    }
    return disk.openFile(path, if (text == null) read else edit, EnumSet.noneOf(FileAttributes::class.java),
        if (text == null) SMB2ShareAccess.ALL else emptySet(), SMB2CreateDisposition.FILE_OPEN, options).use { original ->
        val stamp = revision(original)
        val (oldSize, tag) = header(original)
        if (text == null) return@use SmbLyricsEdit(stamp, tag.getFirst(FieldKey.LYRICS).orEmpty())
        require(expected == stamp) { "The track changed. Reopen it before saving." }
        require(text.length <= 256 * 1024) { "Lyrics exceed the editing limit" }
        val info = original.fileInformation
        require(info.standardInformation.numberOfLinks == 1L && info.eaInformation.eaSize == 0L &&
            info.basicInformation.fileAttributes and 0xA0L.inv() == 0L &&
            original.getFileInformation(FileStreamInformation::class.java).streamNames.all { it == "::$" + "DATA" }) {
            "This file has attributes that cannot be safely replaced"
        }
        if (text.isEmpty()) tag.deleteField(FieldKey.LYRICS) else tag.setField(FieldKey.LYRICS, text)
        val newHeader = ByteArrayOutputStream().also { tag.write(it) }.toByteArray()
        val id = UUID.randomUUID()
        val temp = sibling(id, "pending")
        val backup = sibling(id, "original")
        disk.openFile(temp, edit + AccessMask.FILE_WRITE_DATA, EnumSet.noneOf(FileAttributes::class.java), emptySet(), SMB2CreateDisposition.FILE_CREATE, options).use { staged ->
            var commitStarted = false
            try {
                require(security(original).contentEquals(security(staged))) { "The replacement would change file permissions" }
                val digest = MessageDigest.getInstance("SHA-256")
                writeAll(staged, 0, newHeader, newHeader.size)
                digest.update(newHeader)
                val buffer = ByteArray(64 * 1024)
                var pos = oldSize.toLong()
                var dest = newHeader.size.toLong()
                val length = info.standardInformation.endOfFile
                while (pos < length) {
                    val count = minOf(buffer.size.toLong(), length - pos).toInt()
                    readExact(original, pos, buffer, count)
                    digest.update(buffer, 0, count)
                    writeAll(staged, dest, buffer, count)
                    pos += count
                    dest += count
                }
                staged.flush()
                val expectedHash = digest.digest()
                var offset = 0L
                while (offset < dest) {
                    val count = minOf(buffer.size.toLong(), dest - offset).toInt()
                    readExact(staged, offset, buffer, count)
                    digest.update(buffer, 0, count)
                    offset += count
                }
                check(digest.digest().contentEquals(expectedHash) && header(staged).second.getFirst(FieldKey.LYRICS).orEmpty() == text) {
                    "Could not verify the edited track"
                }
                journal.parentFile?.mkdirs()
                val out = record.startWrite()
                try { out.write(id.toString().toByteArray()); record.finishWrite(out) } catch (e: Exception) { record.failWrite(out); throw e }
                commitStarted = true
                original.rename(backup, false)
                try {
                    staged.rename(path, false)
                } catch (failure: Exception) {
                    // Rename never overwrites an existing path, including a concurrent desktop edit.
                    // Keep the journal if the connection drops and the outcome cannot be established.
                    try {
                        original.rename(path, false)
                        record.delete()
                        commitStarted = false
                    } catch (recovery: Exception) {
                        failure.addSuppressed(recovery)
                    }
                    throw failure
                }
                check(header(staged).second.getFirst(FieldKey.LYRICS).orEmpty() == text)
                original.deleteOnClose()
                record.delete()
                SmbLyricsEdit(revision(staged), text)
            } finally {
                if (!commitStarted) staged.deleteOnClose()
            }
        }
    }
}
