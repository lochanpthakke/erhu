package com.erhu.erhu.core.network.remote.smb

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.util.AtomicFile
import com.erhu.erhu.core.model.*
import com.erhu.erhu.core.network.remote.RemoteCredentialStore
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.*
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class SmbConnectionFailure(message: String, cause: Throwable? = null) : IOException(message, cause)

private class Handles : AutoCloseable {
    private val handles = ArrayDeque<AutoCloseable>()
    fun <T : AutoCloseable> keep(handle: T): T = handle.also { handles.addFirst(it) }
    override fun close() {
        var first: Exception? = null
        while (handles.isNotEmpty()) {
            try { handles.removeFirst().close() } catch (e: Exception) { if (first == null) first = e else first.addSuppressed(e) }
        }
        first?.let { throw IOException("Could not close SMB session", it) }
    }
}

@Singleton
class SmbLibrary @Inject constructor(
    @ApplicationContext context: Context,
    private val sources: RemoteSourceLookup,
    private val credentials: RemoteCredentialStore,
    val audioCache: SmbAudioCache,
) : RemoteArtworkSource {
    override val provider = RemoteProvider.SMB
    private val cache = File(context.filesDir, "smb-catalogue")
    private val legacyCache = File(context.cacheDir, "smb-catalogue")
    private val editSettings = context.getSharedPreferences("smb-edit-access", Context.MODE_PRIVATE)
    private val config = SmbConfig.builder().withSigningRequired(true).withDfsEnabled(false)
        .withReadBufferSize(SmbAudioCache.BLOCK_BYTES)
        .withTimeout(12, TimeUnit.SECONDS).withSoTimeout(15, TimeUnit.SECONDS).build()

    fun endpoint(address: String, port: Int? = null): URI {
        val uri = URI(address.trim().replace(" ", "%20"))
        require(uri.scheme.equals("smb", true) && uri.host != null && uri.userInfo == null &&
            uri.query == null && uri.fragment == null && (uri.port == -1 || uri.port in 1..65535)) {
            "Enter smb://host/share or smb://host:port/share"
        }
        require(port == null || port in 1..65535) { "Enter a port between 1 and 65535" }
        require(port == null || uri.port == -1 || uri.port == port) { "The address and port field disagree" }
        val parts = uri.path.trim('/').split('/')
        require(parts.all { validName(it) }) { "Enter a share and a valid folder path" }
        val selectedPort = port ?: uri.port
        return URI("smb", null, uri.host, if (selectedPort == 445) -1 else selectedPort,
            "/" + parts.joinToString("/"), null, null)
    }

    private fun validName(name: String) = name.isNotBlank() && name != "." && name != ".." &&
        name.none { it == '\\' || it == '/' || it == ':' || it.code < 32 }

    private fun share(handles: Handles, source: RemoteSource, password: String,
                      progress: (String) -> Unit = {}): DiskShare {
        val uri = endpoint(requireNotNull(source.baseUrl))
        val account = requireNotNull(source.account)
        val client = handles.keep(SMBClient(config))
        progress("Connecting to ${uri.host}:${uri.port.takeIf { it != -1 } ?: 445}…")
        val connection = handles.keep(client.connect(uri.host, uri.port.takeIf { it != -1 } ?: 445))
        val secret = password.toCharArray()
        val auth = try {
            AuthenticationContext(account.substringAfter('\\'), secret, account.substringBefore('\\', ""))
        } finally { secret.fill('\u0000') }
        progress("Authenticating…")
        val session = handles.keep(connection.authenticate(auth))
        if (session.isGuest || !(session.isSigningRequired || session.shouldEncryptData())) {
            throw SmbConnectionFailure("The server did not accept a protected, authenticated SMB session.")
        }
        progress("Opening shared folder…")
        return handles.keep(session.connectShare(uri.path.trim('/').substringBefore('/')) as DiskShare)
    }

    private fun root(source: RemoteSource) = endpoint(requireNotNull(source.baseUrl)).path.trim('/').substringAfter('/', "").replace('/', '\\')
    fun check(source: RemoteSource, password: String, progress: (String) -> Unit = {}) {
        var stage = "Connecting"
        try {
            Handles().use {
                val disk = share(it, source, password) { message ->
                    stage = message
                    progress(message)
                }
                stage = "Checking folder"
                progress("Checking folder access…")
                disk.list(root(source))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SmbConnectionFailure) throw e
            val causes = generateSequence<Throwable>(e) { it.cause }.take(12).toList()
            val status = causes.filterIsInstance<SMBApiException>().firstOrNull()?.status?.name
            val detail = when {
                status in setOf("STATUS_LOGON_FAILURE", "STATUS_WRONG_PASSWORD", "STATUS_NO_SUCH_USER") ->
                    "The username, password or domain was rejected."
                status == "STATUS_PASSWORD_EXPIRED" -> "The account password has expired."
                status in setOf("STATUS_ACCOUNT_DISABLED", "STATUS_ACCOUNT_LOCKED_OUT") -> "The account is disabled or locked."
                status == "STATUS_ACCESS_DENIED" -> "The account does not have permission for this operation."
                status in setOf("STATUS_BAD_NETWORK_NAME", "STATUS_OBJECT_NAME_NOT_FOUND", "STATUS_OBJECT_PATH_NOT_FOUND") ->
                    "The share or selected folder could not be found."
                status == "STATUS_NOT_SUPPORTED" -> "The server does not support the requested SMB operation."
                causes.any { it is java.net.SocketTimeoutException || it is java.util.concurrent.TimeoutException } ->
                    "The server did not respond in time."
                causes.any { it is java.net.UnknownHostException } -> "The server address could not be resolved."
                causes.any { it is java.net.ConnectException || it is java.net.NoRouteToHostException || it is java.net.SocketException } ->
                    "Could not reach the server. Check the address, port, Wi-Fi and firewall."
                else -> "SMB connection failed during $stage. Check the server's SMB settings."
            }
            throw SmbConnectionFailure(if (status != null) "$detail ($status)" else detail, e)
        }
    }

    private fun password(id: Long) = credentials.load(id) ?: throw RemoteAccessException(
        RemoteAccessException.Reason.AUTH_REQUIRED, "Sign in to the SMB share again",
    )

    private class PlaybackShare(val handles: Handles, val disk: DiskShare) {
        var users = 0
        var retired = false
        var lastUsed = android.os.SystemClock.elapsedRealtime()
    }

    private val playbackShares = mutableMapOf<Long, PlaybackShare>()
    private val playbackLock = Any()
    private val sessionScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val sessionGeneration = mutableMapOf<Long, Long>()

    private fun acquirePlaybackShare(source: RemoteSource, handles: Handles): PlaybackShare {
        val (generation, existing) = synchronized(playbackLock) {
            (sessionGeneration[source.id] ?: 0L) to playbackShares[source.id]?.also { it.users++ }
        }
        val active = existing ?: run {
            val owner = Handles()
            val opened = try { PlaybackShare(owner, share(owner, source, password(source.id))) }
                catch (e: Exception) { runCatching { owner.close() }; throw e }
            val chosen = synchronized(playbackLock) {
                if ((sessionGeneration[source.id] ?: 0L) != generation) null
                else playbackShares.getOrPut(source.id) { opened }.also { it.users++ }
            }
            if (chosen !== opened) runCatching { owner.close() }
            chosen ?: throw IOException("SMB session was replaced")
        }
        handles.keep(AutoCloseable {
            val close = synchronized(playbackLock) {
                active.users--
                active.lastUsed = android.os.SystemClock.elapsedRealtime()
                active.retired && active.users == 0
            }
            if (close) {
                runCatching { active.handles.close() }
            } else {
                val releasedAt = active.lastUsed
                sessionScope.launch {
                    kotlinx.coroutines.delay(60_000)
                    val idle = synchronized(playbackLock) {
                        if (playbackShares[source.id] === active && active.users == 0 && active.lastUsed == releasedAt) {
                            playbackShares.remove(source.id)
                            active.retired = true
                            true
                        } else false
                    }
                    if (idle) runCatching { active.handles.close() }
                }
            }
        })
        return active
    }

    fun forgetPlaybackSession(id: Long) {
        val close = synchronized(playbackLock) {
            sessionGeneration[id] = (sessionGeneration[id] ?: 0L) + 1
            playbackShares.remove(id)?.also { it.retired = true }?.takeIf { it.users == 0 }
        }
        close?.let { runCatching { it.handles.close() } }
    }

    private fun openUncached(ref: RemoteRef): MediaDataSource {
        val hadSession = synchronized(playbackLock) { playbackShares.containsKey(ref.sourceId) }
        return try {
            openPlaybackFile(ref)
        } catch (e: IOException) {
            val causes = generateSequence<Throwable>(e) { it.cause }.take(12).toList()
            val status = causes.filterIsInstance<SMBApiException>().firstOrNull()?.status?.name
            val sessionReplaced = causes.any { it.message == "SMB session was replaced" }
            val stale = status in setOf(
                "STATUS_USER_SESSION_DELETED",
                "STATUS_NETWORK_SESSION_EXPIRED",
                "STATUS_CONNECTION_DISCONNECTED",
                "STATUS_NETWORK_NAME_DELETED",
                "STATUS_FILE_CLOSED",
                "STATUS_INVALID_HANDLE",
                "STATUS_CANCELLED",
            ) || causes.any {
                it is java.net.SocketException ||
                    it is java.net.SocketTimeoutException ||
                    it is java.util.concurrent.TimeoutException ||
                    it is com.hierynomus.protocol.transport.TransportException
            }
            if (!sessionReplaced && (!hadSession || !stale)) throw e
            openPlaybackFile(ref)
        }
    }

    private fun openPlaybackFile(ref: RemoteRef): MediaDataSource {
        val source = sources.source(ref.sourceId)?.takeIf { it.provider == provider }
            ?: throw IOException("SMB source was removed")
        val parts = ref.remoteId.split('/')
        require(parts.all(::validName))
        val handles = Handles()
        try {
            val disk = acquirePlaybackShare(source, handles).disk
            val path = (listOf(root(source)) + parts).filter(String::isNotEmpty).joinToString("\\")
            return reader(disk, path, handles, onReadFailure = { forgetPlaybackSession(source.id) })
        } catch (e: Exception) {
            forgetPlaybackSession(source.id)
            runCatching { handles.close() }
            throw IOException("Could not open SMB track", e)
        }
    }

    /** Returns the cached byte length for [ref] if already known locally, avoiding a network open. */
    fun cachedLength(ref: RemoteRef): Long? = audioCache.length(audioCache.key(ref))

    fun open(ref: RemoteRef): MediaDataSource {
        if (sources.source(ref.sourceId)?.provider != provider || credentials.load(ref.sourceId) == null) {
            throw IOException("SMB source is unavailable or needs sign-in")
        }
        val key = audioCache.key(ref)
        return object : MediaDataSource() {
            private var raw: MediaDataSource? = null
            private var length = audioCache.length(key)
            private var lastBlockPosition = -1L
            private var lastBlock: ByteArray? = null

            private fun upstream(): MediaDataSource = raw ?: openUncached(ref).also { input ->
                val actualLength = input.size
                if (length != null && length != actualLength) {
                    input.close()
                    audioCache.invalidateSource(ref.sourceId)
                    throw IOException("The SMB file changed. Reopen the track.")
                }
                length = actualLength
                audioCache.rememberLength(key, actualLength)
                raw = input
            }

            override fun getSize(): Long = length ?: upstream().size

            private fun readBlockFromUpstream(start: Long, expected: Int): ByteArray {
                var lastError: IOException? = null
                repeat(2) { attempt ->
                    try {
                        val input = upstream()
                        return ByteArray(expected).also { block ->
                            var count = 0
                            while (count < block.size) {
                                val read = input.readAt(start + count, block, count, block.size - count)
                                if (read <= 0) throw IOException("SMB file ended before the expected byte range")
                                count += read
                            }
                        }
                    } catch (e: IOException) {
                        lastError = e
                        // Drop the broken SMB handle so the retry opens a fresh session/file handle.
                        runCatching { raw?.close() }
                        raw = null
                        if (attempt > 0) throw e
                    }
                }
                throw lastError ?: IOException("SMB read failed")
            }

            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (size == 0) return 0
                val total = getSize()
                if (position >= total) return -1
                val start = position / SmbAudioCache.BLOCK_BYTES * SmbAudioCache.BLOCK_BYTES
                val expected = minOf(SmbAudioCache.BLOCK_BYTES.toLong(), total - start).toInt()
                val cached = if (lastBlockPosition == start) lastBlock else audioCache.block(key, start)
                val data = cached?.takeIf { it.size == expected } ?: readBlockFromUpstream(start, expected).also { block ->
                    audioCache.rememberBlock(key, start, block)
                }
                lastBlockPosition = start
                lastBlock = data
                val within = (position - start).toInt()
                val count = minOf(size, data.size - within)
                data.copyInto(buffer, offset, within, within + count)
                return count
            }

            override fun close() {
                raw?.close()
                raw = null
                lastBlock = null
            }
        }
    }

    /** Explicit downloads read the original server file, using an independent SMB session. */
    fun openDownload(ref: RemoteRef): MediaDataSource {
        require(ref.provider == provider)
        val source = sources.source(ref.sourceId)?.takeIf { it.provider == provider }
            ?: throw IOException("SMB source was removed")
        val parts = ref.remoteId.split('/')
        require(parts.all(::validName))
        val handles = Handles()
        try {
            val disk = share(handles, source, password(source.id))
            val path = (listOf(root(source)) + parts).filter(String::isNotEmpty).joinToString("\\")
            return reader(disk, path, handles, shareAccess = setOf(SMB2ShareAccess.FILE_SHARE_READ))
        } catch (e: Exception) {
            runCatching { handles.close() }
            throw e
        }
    }

    suspend fun prefetch(ref: RemoteRef, byteLimit: Long) {
        if (!audioCache.mayPrefetch()) return
        open(ref).use { input ->
            val limit = minOf(byteLimit, input.size)
            val scratch = ByteArray(SmbAudioCache.BLOCK_BYTES)
            var position = 0L
            while (position < limit && audioCache.mayPrefetch()) {
                currentCoroutineContext().ensureActive()
                val count = input.readAt(position, scratch, 0, minOf(scratch.size.toLong(), limit - position).toInt())
                if (count <= 0) return
                position += count
            }
        }
    }

    private fun reader(
        disk: DiskShare,
        path: String,
        handles: Handles,
        knownLength: Long? = null,
        onReadFailure: (IOException) -> Unit = {},
        shareAccess: Set<SMB2ShareAccess> = SMB2ShareAccess.ALL,
    ): MediaDataSource {
        val file = handles.keep(disk.openFile(path, setOf(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES),
            java.util.EnumSet.noneOf(FileAttributes::class.java), shareAccess,
            SMB2CreateDisposition.FILE_OPEN, setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)))
        val length = knownLength ?: file.fileInformation.standardInformation.endOfFile
        return object : MediaDataSource() {
            override fun getSize() = length
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
                if (size == 0) 0 else if (position >= length) -1 else try {
                    file.read(buffer, position, offset, minOf(size, SmbAudioCache.BLOCK_BYTES, (length - position).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()))
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    val failure = IOException("SMB read interrupted", e)
                    onReadFailure(failure)
                    throw failure
                }
            override fun close() = handles.close()
        }
    }

    suspend fun index(
        source: RemoteSource,
        progress: (found: Int, processed: Int, discoveryComplete: Boolean, metadataFailures: Int) -> Unit = { _, _, _, _ -> },
    ): List<Pair<RemoteTrack, String>> = Handles().use { session ->
        val disk = share(session, source, password(source.id))
        val root = root(source)
        val pending = ArrayDeque(listOf(""))
        val result = mutableListOf<Pair<RemoteTrack, String>>()
        var metadataFailures = 0
        val discovered = mutableListOf<Triple<String, com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation,
            com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation?>>()
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            while (audioCache.playbackBuffering) kotlinx.coroutines.delay(100)
            val folder = pending.removeFirst()
            val path = listOf(root, folder.replace('/', '\\')).filter(String::isNotEmpty).joinToString("\\")
            val entries = disk.list(path)
            val cover = entries.firstOrNull {
                it.fileName.lowercase() in folderCovers && it.endOfFile in 1L..MAX_COVER_INPUT_BYTES &&
                    it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_REPARSE_POINT.value == 0L &&
                    it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value == 0L
            }
            for (entry in entries) {
                currentCoroutineContext().ensureActive()
                val name = entry.fileName
                if (!validName(name) || entry.fileAttributes and FileAttributes.FILE_ATTRIBUTE_REPARSE_POINT.value != 0L) continue
                val id = listOf(folder, name).filter(String::isNotEmpty).joinToString("/")
                if (entry.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L) {
                    pending.addLast(id)
                    continue
                }
                if (name.substringAfterLast('.').lowercase() !in formats) continue
                discovered += Triple(folder, entry, cover)
                progress(discovered.size, 0, false, 0)
            }
        }
        progress(discovered.size, 0, true, 0)
        for ((folder, entry, cover) in discovered) {
            currentCoroutineContext().ensureActive()
            while (audioCache.playbackBuffering) kotlinx.coroutines.delay(100)
            val name = entry.fileName
            val id = listOf(folder, name).filter(String::isNotEmpty).joinToString("/")
            val path = listOf(root, folder.replace('/', '\\')).filter(String::isNotEmpty).joinToString("\\")
            val folderCoverKey = cover?.let { hash("$folder/${it.fileName}|${it.endOfFile}|${it.lastWriteTime.toEpochMillis()}") }
            val key = hash("$id|${entry.endOfFile}|${entry.lastWriteTime.toEpochMillis()}")
            val metadata = catalogueFile(source.id, "$key.json")
            val embeddedCover = catalogueFile(source.id, "$key.cover")
            var incomplete = false
            val cachedTags = runCatching { JSONObject(metadata.readText()) }.getOrNull()
                ?.takeUnless {
                    if (it.optBoolean("cover")) !usableCover(embeddedCover)
                    else it.optInt("artworkVersion") < ARTWORK_CACHE_VERSION
                }
            val tags = cachedTags ?: run {
                val tag = JSONObject()
                Handles().use { files ->
                    var readFailure: IOException? = null
                    val input = reader(disk, listOf(path, name).filter(String::isNotEmpty).joinToString("\\"), files,
                        knownLength = entry.endOfFile, onReadFailure = { readFailure = it })
                    if (name.endsWith(".mp3", true)) {
                        try {
                            val mp3 = readSmbMp3Metadata(input)
                            tag.put("lyrics", mp3?.lyrics)
                            mp3?.artwork?.let(::prepareCover)?.let { picture ->
                                save(embeddedCover, picture)
                                tag.put("cover", true)
                                publishCover(source.id, key)
                            }
                        } catch (e: RuntimeException) {
                            readFailure?.let { throw it }
                            if (e is kotlinx.coroutines.CancellationException || e is SecurityException) throw e
                            incomplete = true
                            android.util.Log.w("ErhuSmb", "Lyrics parser failed: " + e.javaClass.simpleName)
                        }
                    }
                    readFailure?.let { throw it }
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(input)
                        // Lyrics parsing and audio metadata extraction fail independently.
                        tag.put("genre", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE))
                        tag.put("year", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR))
                        tag.put("title", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
                        tag.put("artist", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
                        tag.put("album", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
                        tag.put("duration", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
                        tag.put("track", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER))
                        tag.put("disc", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER))
                        if (!tag.optBoolean("cover")) {
                            retriever.embeddedPicture?.let(::prepareCover)?.let {
                                save(embeddedCover, it)
                                tag.put("cover", true)
                                publishCover(source.id, key)
                            }
                        }
                    } catch (e: RuntimeException) {
                        readFailure?.let { throw it }
                        if (e is kotlinx.coroutines.CancellationException || e is SecurityException) throw e
                        incomplete = true
                        android.util.Log.w("ErhuSmb", "Metadata parser failed: " + e.javaClass.simpleName)
                    } finally {
                        try {
                            retriever.release()
                        } catch (e: RuntimeException) {
                            readFailure?.let { throw it }
                            if (e is kotlinx.coroutines.CancellationException || e is SecurityException) throw e
                            incomplete = true
                            android.util.Log.w("ErhuSmb", "Metadata reader cleanup failed: " + e.javaClass.simpleName)
                        }
                    }
                    readFailure?.let { throw it }
                    if (!incomplete) {
                        tag.put("artworkVersion", ARTWORK_CACHE_VERSION)
                        save(metadata, tag.toString().toByteArray())
                    }
                }
                tag
            }
            val folderCoverFile = folderCoverKey?.let { catalogueFile(source.id, "$it.cover") }
            val art = if (tags.optBoolean("cover") && usableCover(embeddedCover)) key else folderCoverKey
            if (art != null && art == folderCoverKey && cover != null && folderCoverFile != null && !usableCover(folderCoverFile)) {
                Handles().use { handles ->
                    val artPath = listOf(path, cover.fileName).filter(String::isNotEmpty).joinToString("\\")
                    val input = reader(disk, artPath, handles, knownLength = cover.endOfFile)
                    if (input.size in 1L..MAX_COVER_INPUT_BYTES) {
                        val bytes = ByteArray(input.size.toInt())
                        var offset = 0
                        while (offset < bytes.size) {
                            val count = input.readAt(offset.toLong(), bytes, offset, bytes.size - offset)
                            if (count <= 0) break
                            offset += count
                        }
                        if (offset == bytes.size) {
                            prepareCover(bytes)?.let {
                                save(folderCoverFile, it)
                                publishCover(source.id, art)
                            }
                        }
                    }
                }
            }
            result += RemoteTrack(id, tags.optString("title").ifBlank { name.substringBeforeLast('.') },
                tags.optString("artist"), tags.optString("album").ifBlank { folder.substringAfterLast('/').ifBlank { source.name } },
                tags.optLong("duration"), tags.optString("track").substringBefore('/').toIntOrNull() ?: 0,
                tags.optString("disc").substringBefore('/').toIntOrNull() ?: 1,
                artworkKey = art?.takeIf { usableCover(catalogueFile(source.id, "$it.cover")) },
                genre = tags.optString("genre").takeIf { it.isNotBlank() }, year = tags.optInt("year"),
                embeddedLyrics = tags.optString("lyrics").takeIf { it.isNotBlank() }) to folder
            if (incomplete) metadataFailures++
            progress(discovered.size, result.size, true, metadataFailures)
        }
        val revision = hash(discovered.map { (folder, entry, _) ->
            "$folder/${entry.fileName}|${entry.endOfFile}|${entry.lastWriteTime.toEpochMillis()}"
        }.sorted().joinToString("\n"))
        audioCache.updateRevision(source.id, revision)
        result
    }

    fun indexingFailure(error: Throwable): String {
        val causes = generateSequence(error) { it.cause }.take(12).toList()
        val smbStatus = causes.filterIsInstance<SMBApiException>().firstOrNull()?.status?.name
        return listOfNotNull(
            causes.last().javaClass.simpleName,
            smbStatus,
            when {
                causes.any { it is java.net.SocketTimeoutException || it is java.util.concurrent.TimeoutException } -> "Server timed out"
                causes.any { it is java.net.SocketException || it is java.net.UnknownHostException } -> "Server unreachable"
                causes.any { it is SecurityException } -> "Permission denied"
                else -> null
            },
        ).distinct().joinToString(" · ")
    }

    private fun save(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try { output.write(bytes); atomic.finishWrite(output) } catch (e: Exception) { atomic.failWrite(output); throw e }
    }

    private fun publishCover(sourceId: Long, key: String) {
        val uri = RemoteRef.artworkUri(provider, sourceId, key)
        com.erhu.erhu.core.common.artwork.ArtworkLoader.invalidate(uri)
        com.erhu.erhu.core.common.artwork.ArtworkLoader.notifyRemoteCoversChanged()
    }

    private fun usableCover(file: File): Boolean {
        if (!file.isFile || file.length() !in 1L..MAX_COVER_BYTES) return false
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    private fun prepareCover(bytes: ByteArray): ByteArray? {
        if (bytes.isEmpty() || bytes.size > MAX_COVER_INPUT_BYTES) return null
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        if (bytes.size <= MAX_COVER_BYTES) return bytes
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > 2048) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return try {
            val output = java.io.ByteArrayOutputStream()
            if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, output)) null
            else output.toByteArray().takeIf { it.size <= MAX_COVER_BYTES }
        } finally {
            bitmap.recycle()
        }
    }

    /** Promote surviving files from the older, evictable catalogue as they are needed. */
    @Synchronized
    private fun catalogueFile(sourceId: Long, name: String): File {
        val target = File(File(cache, sourceId.toString()), name)
        if (target.isFile) return target
        val legacy = File(File(legacyCache, sourceId.toString()), name)
        if (legacy.isFile) {
            target.parentFile?.mkdirs()
            if (!legacy.renameTo(target)) {
                runCatching {
                    save(target, legacy.readBytes())
                    legacy.delete()
                }
            }
            if (!target.isFile) return legacy
        }
        return target
    }

    private val editDirectory = File(context.noBackupFilesDir, "smb-edits")

    fun editingEnabled(sourceId: Long) = editSettings.getBoolean(sourceId.toString(), false)

    fun isWritableUri(uri: String?): Boolean {
        val ref = RemoteRef.parseStream(uri) ?: return false
        return ref.provider == provider && editingEnabled(ref.sourceId)
    }

    fun setEditingEnabled(sourceId: Long, enabled: Boolean) {
        editSettings.edit().putBoolean(sourceId.toString(), enabled).apply()
    }

    fun lyricsEditingEnabled(sourceId: Long) = editingEnabled(sourceId)

    fun setLyricsEditing(sourceId: Long, enabled: Boolean) = setEditingEnabled(sourceId, enabled)

    private fun smbWorkDir(): File = File(editDirectory, "work")

    private fun resolveEditablePath(ref: RemoteRef, requireEditEnabled: Boolean = true): Pair<RemoteSource, String> {
        require(ref.provider == provider) { "Unsupported remote provider" }
        if (requireEditEnabled && !editingEnabled(ref.sourceId)) {
            throw IOException("Enable file editing for this share in Remote Libraries")
        }
        val source = sources.source(ref.sourceId)?.takeIf { it.provider == provider } ?: throw IOException("Share was removed")
        val parts = ref.remoteId.split('/')
        require(parts.all(::validName)) { "Invalid remote file path" }
        val path = (listOf(root(source)) + parts).filter(String::isNotEmpty).joinToString("\\")
        return source to path
    }

    @Synchronized
    fun readMetadata(ref: RemoteRef): SmbTrackMetadata {
        val (source, path) = resolveEditablePath(ref, requireEditEnabled = false)
        return Handles().use { handles ->
            val disk = share(handles, source, password(source.id))
            readSmbMetadata(disk, path, smbWorkDir())
        }
    }

    @Synchronized
    fun editLyrics(ref: RemoteRef, expectedRevision: String? = null, lyrics: String? = null): SmbLyricsEdit {
        require(ref.provider == provider && ref.remoteId.endsWith(".mp3", true)) { "Embedded editing supports MP3 files" }
        val (source, path) = resolveEditablePath(ref, requireEditEnabled = lyrics != null)
        val journal = File(editDirectory, hash(ref.streamUri()))
        if (lyrics != null) {
            forgetPlaybackSession(ref.sourceId)
            audioCache.invalidateSource(ref.sourceId)
        }
        return Handles().use { handles ->
            val disk = share(handles, source, password(source.id))
            updateSmbLyrics(disk, path, journal, expectedRevision, lyrics)
        }
    }

    @Synchronized
    fun editArtwork(
        ref: RemoteRef,
        artworkRef: RemoteRef?,
        imageBytes: ByteArray,
        mimeType: String,
    ): String = editTagsAndArtwork(ref, artworkRef, emptyMap(), imageBytes, mimeType)

    @Synchronized
    fun editTags(
        ref: RemoteRef,
        updates: Map<org.jaudiotagger.tag.FieldKey, String>,
    ): String = editTagsAndArtwork(ref, null, updates, null, "image/jpeg")

    @Synchronized
    fun editTagsAndArtwork(
        ref: RemoteRef,
        artworkRef: RemoteRef?,
        updates: Map<org.jaudiotagger.tag.FieldKey, String>,
        artworkBytes: ByteArray?,
        mimeType: String = "image/jpeg",
    ): String {
        val (source, path) = resolveEditablePath(ref)
        val journal = File(editDirectory, hash(ref.streamUri()))
        forgetPlaybackSession(ref.sourceId)
        audioCache.invalidateSource(ref.sourceId)
        val revision =
            Handles().use { handles ->
                val disk = share(handles, source, password(source.id))
                updateSmbTagsAndArtwork(disk, path, journal, smbWorkDir(), updates, artworkBytes, mimeType)
            }
        if (artworkBytes != null && artworkRef != null && artworkRef.provider == provider && artworkRef.remoteId.matches(Regex("[0-9a-f]{64}"))) {
            val coverFile = catalogueFile(artworkRef.sourceId, "${artworkRef.remoteId}.cover")
            if (artworkBytes.isEmpty()) {
                coverFile.delete()
            } else {
                val coverBytes = prepareCover(artworkBytes) ?: artworkBytes
                save(coverFile, coverBytes)
            }
            publishCover(artworkRef.sourceId, artworkRef.remoteId)
        }
        return revision
    }

    @Synchronized
    fun renameFile(ref: RemoteRef, newFileName: String): RemoteRef {
        val (source, path) = resolveEditablePath(ref)
        forgetPlaybackSession(ref.sourceId)
        audioCache.invalidateSource(ref.sourceId)
        Handles().use { handles ->
            val disk = share(handles, source, password(source.id))
            renameSmbFile(disk, path, newFileName)
        }
        val parent = ref.remoteId.substringBeforeLast('/', "")
        val newRemoteId = listOf(parent, newFileName).filter(String::isNotEmpty).joinToString("/")
        return ref.copy(remoteId = newRemoteId)
    }

    @Synchronized
    fun deleteFile(ref: RemoteRef) {
        val (source, path) = resolveEditablePath(ref)
        forgetPlaybackSession(ref.sourceId)
        audioCache.invalidateSource(ref.sourceId)
        Handles().use { handles ->
            val disk = share(handles, source, password(source.id))
            deleteSmbFile(disk, path)
        }
    }

    override fun fetch(ref: RemoteRef, sizePx: Int): ByteArray? {
        if (!ref.remoteId.matches(Regex("[0-9a-f]{64}"))) return null
        val file = catalogueFile(ref.sourceId, "${ref.remoteId}.cover")
        if (!usableCover(file)) throw IOException("SMB artwork needs to be refreshed")
        return file.readBytes()
    }

    fun forget(id: Long) {
        forgetPlaybackSession(id)
        audioCache.invalidateSource(id)
        editSettings.edit().remove(id.toString()).apply()
        File(cache, id.toString()).deleteRecursively()
        File(legacyCache, id.toString()).deleteRecursively()
    }

    private fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private val formats = setOf("mp3", "flac", "m4a", "ogg", "opus", "wav", "aac", "aiff", "alac")
    private val folderCovers = setOf("cover.jpg", "cover.png", "folder.jpg", "folder.png", "front.jpg")

    private companion object {
        const val MAX_COVER_BYTES = 4L * 1024 * 1024
        const val MAX_COVER_INPUT_BYTES = 16L * 1024 * 1024
        const val ARTWORK_CACHE_VERSION = 2
    }
}
