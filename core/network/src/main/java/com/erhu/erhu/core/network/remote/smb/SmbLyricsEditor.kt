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
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.id3.AbstractID3v2Tag
import org.jaudiotagger.tag.id3.ID3v23Tag
import org.jaudiotagger.tag.id3.ID3v24Tag
import org.jaudiotagger.tag.images.StandardArtwork
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.EnumSet
import java.util.UUID

data class SmbLyricsEdit(val revision: String, val lyrics: String)

data class SmbTrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val genre: String,
    val trackNumber: String,
    val bpm: String,
    val lyrics: String,
    val artworkBytes: ByteArray?,
)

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
    if (text == null) {
        return disk.openFile(
            path,
            read,
            EnumSet.noneOf(FileAttributes::class.java),
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            options,
        ).use { original ->
            val stamp = revision(original)
            val (_, tag) = header(original)
            SmbLyricsEdit(stamp, tag.getFirst(FieldKey.LYRICS).orEmpty())
        }
    }
    require(text.length <= 256 * 1024) { "Lyrics exceed the editing limit" }
    val newStamp =
        rewriteSmbId3Tag(
            disk = disk,
            path = path,
            journal = journal,
            expected = expected,
            mutate = { tag ->
                if (text.isEmpty()) tag.deleteField(FieldKey.LYRICS) else tag.setField(FieldKey.LYRICS, text)
            },
            verify = { tag -> tag.getFirst(FieldKey.LYRICS).orEmpty() == text },
        )
    return SmbLyricsEdit(newStamp, text)
}

internal fun updateSmbArtwork(
    disk: DiskShare,
    path: String,
    journal: java.io.File,
    imageBytes: ByteArray,
    mimeType: String,
): String {
    require(imageBytes.isNotEmpty()) { "Artwork image is empty" }
    require(imageBytes.size <= MAX_SMB_ARTWORK_BYTES) { "Artwork exceeds the 10 MB editing limit" }
    val artwork =
        StandardArtwork().apply {
            binaryData = imageBytes
            this.mimeType = mimeType
            pictureType = 3 // Front cover
            description = ""
        }
    return rewriteSmbId3Tag(
        disk = disk,
        path = path,
        journal = journal,
        expected = null,
        mutate = { tag ->
            tag.deleteArtworkField()
            tag.setField(artwork)
        },
        verify = { tag ->
            val saved = tag.firstArtwork
            saved != null && saved.binaryData.contentEquals(imageBytes)
        },
    )
}

internal fun updateSmbTags(
    disk: DiskShare,
    path: String,
    journal: java.io.File,
    updates: Map<FieldKey, String>,
): String {
    require(updates.isNotEmpty()) { "No tag updates provided" }
    return rewriteSmbId3Tag(
        disk = disk,
        path = path,
        journal = journal,
        expected = null,
        mutate = { tag ->
            updates.forEach { (key, value) ->
                if (value.isEmpty()) tag.deleteField(key) else tag.setField(key, value)
            }
        },
        verify = { tag ->
            updates.all { (key, value) -> tag.getFirst(key).orEmpty() == value }
        },
    )
}

internal fun renameSmbFile(
    disk: DiskShare,
    path: String,
    newFileName: String,
): String {
    require(newFileName.isNotBlank() && newFileName != "." && newFileName != ".." &&
        newFileName.none { it == '/' || it == '\\' || it == '\u0000' }) {
        "Invalid filename"
    }
    val folder = path.substringBeforeLast('\\', "")
    val targetPath = listOf(folder, newFileName).filter(String::isNotEmpty).joinToString("\\")
    if (targetPath == path) return targetPath
    require(!disk.fileExists(targetPath)) { "A file named \"$newFileName\" already exists" }
    val options = setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
    val access = setOf(AccessMask.DELETE, AccessMask.FILE_READ_ATTRIBUTES)
    disk.openFile(
        path,
        access,
        EnumSet.noneOf(FileAttributes::class.java),
        emptySet(),
        SMB2CreateDisposition.FILE_OPEN,
        options,
    ).use { file ->
        file.rename(targetPath, false)
    }
    return targetPath
}

internal fun deleteSmbFile(
    disk: DiskShare,
    path: String,
) {
    if (!disk.fileExists(path)) return
    val options = setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
    val access = setOf(AccessMask.DELETE, AccessMask.FILE_READ_ATTRIBUTES)
    disk.openFile(
        path,
        access,
        EnumSet.noneOf(FileAttributes::class.java),
        emptySet(),
        SMB2CreateDisposition.FILE_OPEN,
        options,
    ).use { file ->
        file.deleteOnClose()
    }
}

internal fun readSmbMetadata(
    disk: DiskShare,
    path: String,
    workDir: java.io.File,
): SmbTrackMetadata {
    val options = setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
    val read = setOf(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES)
    if (path.endsWith(".mp3", ignoreCase = true)) {
        return disk.openFile(
            path,
            read,
            EnumSet.noneOf(FileAttributes::class.java),
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            options,
        ).use { file ->
            val (_, tag) = header(file)
            extractMetadataFromTag(tag)
        }
    }
    val ext = path.substringAfterLast('.', "bin")
    workDir.mkdirs()
    val temp = java.io.File(workDir, "read-${UUID.randomUUID()}.$ext")
    try {
        disk.openFile(
            path,
            read,
            EnumSet.noneOf(FileAttributes::class.java),
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            options,
        ).use { remote ->
            copyRemoteToLocal(remote, temp)
        }
        val tag = AudioFileIO.read(temp).tag
        return if (tag != null) extractMetadataFromTag(tag) else SmbTrackMetadata("", "", "", "", "", "", "", "", null)
    } finally {
        temp.delete()
    }
}

private fun extractMetadataFromTag(tag: Tag): SmbTrackMetadata =
    SmbTrackMetadata(
        title = tag.getFirst(FieldKey.TITLE).orEmpty(),
        artist = tag.getFirst(FieldKey.ARTIST).orEmpty(),
        album = tag.getFirst(FieldKey.ALBUM).orEmpty(),
        year = tag.getFirst(FieldKey.YEAR).orEmpty(),
        genre = tag.getFirst(FieldKey.GENRE).orEmpty(),
        trackNumber = tag.getFirst(FieldKey.TRACK).orEmpty(),
        bpm = tag.getFirst(FieldKey.BPM).orEmpty(),
        lyrics = tag.getFirst(FieldKey.LYRICS).orEmpty(),
        artworkBytes = tag.firstArtwork?.binaryData?.takeIf { it.isNotEmpty() },
    )

internal fun updateSmbTagsAndArtwork(
    disk: DiskShare,
    path: String,
    journal: java.io.File,
    workDir: java.io.File,
    updates: Map<FieldKey, String>,
    artworkBytes: ByteArray? = null,
    artworkMimeType: String = "image/jpeg",
): String {
    require(updates.isNotEmpty() || artworkBytes != null) { "No tag or artwork updates provided" }
    if (artworkBytes != null && artworkBytes.isNotEmpty()) {
        require(artworkBytes.size <= MAX_SMB_ARTWORK_BYTES) { "Artwork exceeds the 10 MB editing limit" }
    }
    val artwork =
        artworkBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            StandardArtwork().apply {
                binaryData = bytes
                mimeType = artworkMimeType
                pictureType = 3
                description = ""
            }
        }
    if (path.endsWith(".mp3", ignoreCase = true)) {
        return rewriteSmbId3Tag(
            disk = disk,
            path = path,
            journal = journal,
            expected = null,
            mutate = { tag ->
                applyUpdatesToTag(tag, updates, artworkBytes, artwork)
            },
            verify = { tag ->
                verifyUpdatesOnTag(tag, updates, artworkBytes)
            },
        )
    }
    return rewriteSmbAudioViaTempFile(
        disk = disk,
        path = path,
        journal = journal,
        workDir = workDir,
        updates = updates,
        artworkBytes = artworkBytes,
        artwork = artwork,
    )
}

private fun applyUpdatesToTag(
    tag: Tag,
    updates: Map<FieldKey, String>,
    artworkBytes: ByteArray?,
    artwork: StandardArtwork?,
) {
    updates.forEach { (key, value) ->
        if (value.isEmpty()) {
            tag.deleteField(key)
        } else {
            if (key == FieldKey.YEAR) tag.deleteField(FieldKey.YEAR)
            tag.setField(key, value)
        }
    }
    if (artworkBytes != null) {
        tag.deleteArtworkField()
        if (artwork != null) tag.setField(artwork)
    }
}

private fun verifyUpdatesOnTag(
    tag: Tag,
    updates: Map<FieldKey, String>,
    artworkBytes: ByteArray?,
): Boolean {
    val tagsOk = updates.all { (key, value) -> tag.getFirst(key).orEmpty() == value }
    val artOk =
        when {
            artworkBytes == null -> true
            artworkBytes.isEmpty() -> tag.firstArtwork == null
            else -> tag.firstArtwork?.binaryData?.contentEquals(artworkBytes) == true
        }
    return tagsOk && artOk
}

private fun copyRemoteToLocal(
    remote: File,
    dest: java.io.File,
) {
    val length = remote.fileInformation.standardInformation.endOfFile
    val buffer = ByteArray(64 * 1024)
    var pos = 0L
    dest.outputStream().use { out ->
        while (pos < length) {
            val count = minOf(buffer.size.toLong(), length - pos).toInt()
            readExact(remote, pos, buffer, count)
            out.write(buffer, 0, count)
            pos += count
        }
    }
}

private fun rewriteSmbAudioViaTempFile(
    disk: DiskShare,
    path: String,
    journal: java.io.File,
    workDir: java.io.File,
    updates: Map<FieldKey, String>,
    artworkBytes: ByteArray?,
    artwork: StandardArtwork?,
): String {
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
            disk.openFile(backup, edit, EnumSet.noneOf(FileAttributes::class.java), emptySet(), SMB2CreateDisposition.FILE_OPEN, options)
                .use { it.rename(path, false) }
        }
        if (disk.fileExists(backup)) {
            throw IOException("Interrupted save. Your original is preserved in $backup. Review both files before editing again.")
        }
        record.delete()
    }

    val ext = path.substringAfterLast('.', "bin")
    workDir.mkdirs()
    val localEdited = java.io.File(workDir, "edit-${UUID.randomUUID()}.$ext")
    try {
        return disk.openFile(
            path,
            edit,
            EnumSet.noneOf(FileAttributes::class.java),
            emptySet(),
            SMB2CreateDisposition.FILE_OPEN,
            options,
        ).use { original ->
            copyRemoteToLocal(original, localEdited)
            val audioFile = AudioFileIO.read(localEdited)
            val tag = audioFile.tagOrCreateAndSetDefault
            applyUpdatesToTag(tag, updates, artworkBytes, artwork)
            audioFile.commit()
            val verifiedTag = AudioFileIO.read(localEdited).tag
            check(verifiedTag != null && verifyUpdatesOnTag(verifiedTag, updates, artworkBytes)) {
                "Could not verify the edited track"
            }

            val id = UUID.randomUUID()
            val temp = sibling(id, "pending")
            val backup = sibling(id, "original")
            disk.openFile(
                temp,
                edit + AccessMask.FILE_WRITE_DATA,
                EnumSet.noneOf(FileAttributes::class.java),
                emptySet(),
                SMB2CreateDisposition.FILE_CREATE,
                options,
            ).use { staged ->
                var commitStarted = false
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    var dest = 0L
                    localEdited.inputStream().use { input ->
                        while (true) {
                            val count = input.read(buffer)
                            if (count <= 0) break
                            digest.update(buffer, 0, count)
                            writeAll(staged, dest, buffer, count)
                            dest += count
                        }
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
                    check(digest.digest().contentEquals(expectedHash)) { "Could not verify uploaded track" }

                    journal.parentFile?.mkdirs()
                    val out = record.startWrite()
                    try {
                        out.write(id.toString().toByteArray())
                        record.finishWrite(out)
                    } catch (e: Exception) {
                        record.failWrite(out)
                        throw e
                    }
                    commitStarted = true
                    original.rename(backup, false)
                    try {
                        staged.rename(path, false)
                    } catch (failure: Exception) {
                        try {
                            original.rename(path, false)
                            record.delete()
                            commitStarted = false
                        } catch (recovery: Exception) {
                            failure.addSuppressed(recovery)
                        }
                        throw failure
                    }
                    original.deleteOnClose()
                    record.delete()
                    revision(staged)
                } finally {
                    if (!commitStarted) staged.deleteOnClose()
                }
            }
        }
    } finally {
        localEdited.delete()
    }
}

private fun rewriteSmbId3Tag(
    disk: DiskShare,
    path: String,
    journal: java.io.File,
    expected: String?,
    mutate: (AbstractID3v2Tag) -> Unit,
    verify: (AbstractID3v2Tag) -> Boolean,
): String {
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
    return disk.openFile(path, edit, EnumSet.noneOf(FileAttributes::class.java),
        emptySet(), SMB2CreateDisposition.FILE_OPEN, options).use { original ->
        val stamp = revision(original)
        val (oldSize, tag) = header(original)
        if (expected != null) {
            require(expected == stamp) { "The track changed. Reopen it before saving." }
        }
        val info = original.fileInformation
        require(info.standardInformation.numberOfLinks == 1L && info.eaInformation.eaSize == 0L &&
            info.basicInformation.fileAttributes and 0xA0L.inv() == 0L &&
            original.getFileInformation(FileStreamInformation::class.java).streamNames.all { it == "::$" + "DATA" }) {
            "This file has attributes that cannot be safely replaced"
        }
        mutate(tag)
        val newHeader = ByteArrayOutputStream().also { tag.write(it) }.toByteArray()
        val id = UUID.randomUUID()
        val temp = sibling(id, "pending")
        val backup = sibling(id, "original")
        disk.openFile(temp, edit + AccessMask.FILE_WRITE_DATA, EnumSet.noneOf(FileAttributes::class.java), emptySet(), SMB2CreateDisposition.FILE_CREATE, options).use { staged ->
            var commitStarted = false
            try {
                // On Samba/NAS/Windows shares, a newly created sibling temp file can receive
                // slightly different default ACL/group metadata than the original even with full
                // read/write access. Preserve the original security descriptor best-effort instead
                // of blocking the save.
                runCatching {
                    val originalSec = security(original)
                    if (!originalSec.contentEquals(security(staged))) {
                        val fields =
                            setOf(
                                SecurityInformation.DACL_SECURITY_INFORMATION,
                            )
                        val sd = original.getSecurityInformation(fields)
                        staged.setSecurityInformation(sd, fields)
                    }
                }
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
                check(digest.digest().contentEquals(expectedHash) && verify(header(staged).second)) {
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
                    try {
                        original.rename(path, false)
                        record.delete()
                        commitStarted = false
                    } catch (recovery: Exception) {
                        failure.addSuppressed(recovery)
                    }
                    throw failure
                }
                check(verify(header(staged).second))
                original.deleteOnClose()
                record.delete()
                revision(staged)
            } finally {
                if (!commitStarted) staged.deleteOnClose()
            }
        }
    }
}

private const val MAX_SMB_ARTWORK_BYTES = 10 * 1024 * 1024
