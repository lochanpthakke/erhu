package com.erhu.erhu.core.network.remote.smb

import android.content.Context
import android.net.ConnectivityManager
import com.erhu.erhu.core.model.RemoteRef
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SmbCacheSettings(
    val sizeMb: Int = 256,
    val preload: Boolean = true,
    val mobileData: Boolean = false,
) {
    val upcomingTracks: Int get() = sizeMb / 256 * 10
    val maxBytes: Long get() = sizeMb * 1024L * 1024L
}

/** Shared disk cache of bounded byte ranges. Cached bytes can also be read while the server is offline. */
@Singleton
class SmbAudioCache @Inject constructor(@ApplicationContext context: Context) {
    private val directory = File(context.cacheDir, "smb-audio")
    private val prefs = context.getSharedPreferences("smb-audio-cache", Context.MODE_PRIVATE)
    private val networks = context.getSystemService(ConnectivityManager::class.java)
    private val mutableSettings = MutableStateFlow(
        SmbCacheSettings(prefs.getInt("size", 256).takeIf { it in sizes } ?: 256,
            prefs.getBoolean("preload", true), prefs.getBoolean("mobile", false)),
    )
    val settings = mutableSettings.asStateFlow()
    @Volatile var playbackBuffering: Boolean = false

    internal data class Key(val sourceId: Long, val generation: String, val digest: String) {
        val prefix get() = "$sourceId-$digest"
    }

    private val entries = LinkedHashMap<String, Long>(16, 0.75f, true)
    private var initialized = false
    private var bytes = 0L
    private var epoch = prefs.getLong("epoch", 0L)

    @Synchronized
    fun configure(value: SmbCacheSettings) {
        require(value.sizeMb in sizes)
        prefs.edit().putInt("size", value.sizeMb).putBoolean("preload", value.preload)
            .putBoolean("mobile", value.mobileData).apply()
        mutableSettings.value = value
        initialize()
        trim()
    }

    @Synchronized
    fun updateSettings(transform: (SmbCacheSettings) -> SmbCacheSettings) = configure(transform(settings.value))

    fun mayPrefetch(): Boolean = settings.value.preload && !playbackBuffering &&
        (settings.value.mobileData || runCatching { networks?.isActiveNetworkMetered == false }.getOrDefault(false))

    @Synchronized
    internal fun key(ref: RemoteRef): Key {
        val revision = prefs.getString("revision_${ref.sourceId}", null).orEmpty()
        val generation = "$revision:$epoch"
        return Key(ref.sourceId, generation, hash(ref.streamUri() + "|" + generation))
    }

    @Synchronized
    fun updateRevision(sourceId: Long, revision: String) {
        if (prefs.getString("revision_$sourceId", null) == revision) return
        invalidateSource(sourceId)
        prefs.edit().putString("revision_$sourceId", revision).apply()
    }

    @Synchronized
    fun invalidateSource(sourceId: Long) {
        prefs.edit().putString("revision_$sourceId", UUID.randomUUID().toString()).apply()
        initialize()
        entries.keys.filter { it.startsWith("$sourceId-") }.forEach(::remove)
    }

    @Synchronized
    fun clear() {
        epoch++
        prefs.edit().putLong("epoch", epoch).apply()
        initialize()
        entries.keys.toList().forEach(::remove)
    }

    @Synchronized
    internal fun length(key: Key): Long? =
        read(key, "size")?.toString(Charsets.US_ASCII)?.toLongOrNull()?.takeIf { it >= 0 }

    @Synchronized
    internal fun rememberLength(key: Key, length: Long) = write(key, "size", length.toString().toByteArray(Charsets.US_ASCII))

    @Synchronized
    internal fun block(key: Key, position: Long): ByteArray? = read(key, position.toString())

    @Synchronized
    internal fun rememberBlock(key: Key, position: Long, data: ByteArray) = write(key, position.toString(), data)

    private fun valid(key: Key): Boolean =
        key.generation == "${prefs.getString("revision_${key.sourceId}", null).orEmpty()}:$epoch"

    private fun read(key: Key, suffix: String): ByteArray? {
        if (!valid(key)) return null
        initialize()
        val name = "${key.prefix}-$suffix"
        if (entries[name] == null) return null
        val file = File(directory, name)
        return try {
            file.readBytes().also { file.setLastModified(System.currentTimeMillis()) }
        } catch (_: java.io.IOException) {
            remove(name)
            null
        }
    }

    private fun write(key: Key, suffix: String, data: ByteArray) {
        if (!valid(key)) return
        initialize()
        val name = "${key.prefix}-$suffix"
        val file = File(directory, name)
        val temp = File(directory, "$name.${java.util.UUID.randomUUID()}.tmp")
        try {
            // Skip flash fsync on every 256 KB block: this is an evictable cacheDir audio cache.
            temp.outputStream().use { it.write(data) }
            if (!temp.renameTo(file)) {
                file.delete()
                if (!temp.renameTo(file)) throw java.io.IOException("Failed to commit SMB cache block")
            }
            bytes -= entries.put(name, data.size.toLong()) ?: 0L
            bytes += data.size
            trim()
        } catch (_: java.io.IOException) {
            // Playback must continue if the device cannot write its temporary cache.
        } finally {
            temp.delete()
        }
    }

    private fun initialize() {
        if (initialized) return
        initialized = true
        directory.mkdirs()
        directory.listFiles()?.filter { it.isFile && it.name.matches(BLOCK_FILE_REGEX) }
            ?.sortedBy { it.lastModified() }?.forEach {
                entries[it.name] = it.length()
                bytes += it.length()
            }
        trim()
    }

    private fun trim() {
        if (bytes <= settings.value.maxBytes) return
        for (name in entries.keys.toList()) {
            if (bytes <= settings.value.maxBytes) break
            remove(name)
        }
    }

    private fun remove(name: String) {
        val file = File(directory, name)
        if (!file.exists() || file.delete()) bytes -= entries.remove(name) ?: 0L
    }

    private fun hash(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        val sizes = listOf(256, 512, 1024)
        const val BLOCK_BYTES = 256 * 1024
        private val BLOCK_FILE_REGEX = Regex("[0-9]+-[a-f0-9]{64}-(size|[0-9]+)")
    }
}

