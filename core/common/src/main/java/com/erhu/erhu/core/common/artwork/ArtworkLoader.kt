package com.erhu.erhu.core.common.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import com.erhu.erhu.core.common.perf.Interactions
import com.erhu.erhu.core.common.perf.traced
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Loads album artwork for a song off the main thread, with an in-memory cache.
 *
 * Missing or unreadable artwork is never an error: it simply yields null and
 * the caller shows a placeholder.
 */
object ArtworkLoader {
    private const val CACHE_SIZE_KB = 16 * 1024
    private const val MISS_CACHE_SIZE = 512
    private const val BYTES_PER_KB = 1024
    private const val LATEST_CACHE_ENTRIES = 64
    private const val DISPLAY_CACHE_SIZE_KB = 24 * 1024
    private const val DISPLAY_BUCKET_SMALL_PX = 192
    private const val DISPLAY_BUCKET_MEDIUM_PX = 384
    private const val DISPLAY_BUCKET_HERO_PX = 768

    private val bitmapCache =
        object : LruCache<String, Bitmap>(CACHE_SIZE_KB) {
            override fun sizeOf(
                key: String,
                value: Bitmap,
            ): Int = (value.byteCount / BYTES_PER_KB).coerceAtLeast(1)
        }

    /**
     * Most recently loaded cache key per song or album art URI, any size.
     * Stores keys (not strong Bitmap references) so eviction from [bitmapCache] immediately frees memory.
     */
    private val latestBySong = LruCache<String, String>(LATEST_CACHE_ENTRIES)

    private fun latestBitmap(
        keyCache: LruCache<String, String>,
        bitmapStore: LruCache<String, Bitmap>,
        uri: String,
    ): Bitmap? {
        val targetKey = keyCache.get(uri) ?: return null
        val bmp = bitmapStore.get(targetKey)
        if (bmp == null || bmp.isRecycled) {
            keyCache.remove(uri)
            return null
        }
        return bmp
    }

    /** Any already-loaded bitmap for [songUri] or [albumArtUri], without loading anything. */
    fun peek(
        songUri: String,
        albumArtUri: String? = null,
    ): Bitmap? =
        latestBitmap(latestBySong, bitmapCache, songUri)
            ?: albumArtUri?.let { latestBitmap(latestBySong, bitmapCache, it) }

    /** Exact software cache entry for notification IPC, without decoding or resizing on main. */
    fun peekAtSize(songUri: String, albumArtUri: String?, sizePx: Int): Bitmap? {
        val source = albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) } ?: songUri
        return bitmapCache.get("$source@$sizePx")
    }

    /**
     * GPU (hardware) copies of [bitmapCache] entries, for drawing only. A software bitmap is
     * uploaded to the GPU on the RenderThread in the first frame that draws it, and an artwork
     * card's bitmap can be 1500 px square: 6-11 ms of a 8 ms frame, exactly when the Now Playing
     * carousel brings a new card in. The copy does that upload on a worker instead.
     */
    private val displayCache =
        object : LruCache<String, Bitmap>(DISPLAY_CACHE_SIZE_KB) {
            override fun sizeOf(
                key: String,
                value: Bitmap,
            ): Int = (value.byteCount / BYTES_PER_KB).coerceAtLeast(1)
        }

    /** Most recently loaded display cache key per song, any size (see [peek]). */
    private val latestDisplayBySong = LruCache<String, String>(LATEST_CACHE_ENTRIES)

    /** Exact hardware display cache entry for [sizePx]'s bucket, without decoding or uploading. */
    fun peekForDisplayAtSize(
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
    ): Bitmap? {
        if (songUri.isBlank() || sizePx <= 0) return null
        val targetPx = displayBucketPx(sizePx)
        val cacheKeySource = albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) } ?: songUri
        return displayCache.get("$cacheKeySource@$targetPx")
    }

    /** Like [peek], preferring a display copy. */
    fun peekForDisplay(
        songUri: String,
        albumArtUri: String? = null,
    ): Bitmap? {
        val remoteKey = albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) }
        return remoteKey?.let { latestBitmap(latestDisplayBySong, displayCache, it) }
            ?: latestBitmap(latestDisplayBySong, displayCache, songUri)
            ?: peek(songUri, albumArtUri)
    }

    /** Releases cached artwork bitmaps under memory pressure or when the UI is hidden. */
    fun trimMemory(level: Int) {
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                displayCache.evictAll()
                bitmapCache.evictAll()
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                displayCache.evictAll()
                bitmapCache.trimToSize(bitmapCache.maxSize() / 2)
            }
        }
    }

    /** Canonical display cache tiers so preloaded hero covers hit on every screen density/width. */
    internal fun displayBucketPx(sizePx: Int): Int =
        when {
            sizePx <= DISPLAY_BUCKET_SMALL_PX -> DISPLAY_BUCKET_SMALL_PX
            sizePx <= DISPLAY_BUCKET_MEDIUM_PX -> DISPLAY_BUCKET_MEDIUM_PX
            else -> DISPLAY_BUCKET_HERO_PX
        }

    /** Never downgrade a song's latest cached cover to a smaller thumbnail (e.g., list row or mini player). */
    private fun putKeyIfAtLeastAsLarge(
        keyCache: LruCache<String, String>,
        bitmapStore: LruCache<String, Bitmap>,
        uri: String,
        cacheKey: String,
        bitmap: Bitmap,
    ) {
        val existing = latestBitmap(keyCache, bitmapStore, uri)
        if (existing == null || maxOf(bitmap.width, bitmap.height) >= maxOf(existing.width, existing.height)) {
            keyCache.put(uri, cacheKey)
        }
    }

    private val inFlightLoads = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Bitmap?>>()

    /**
     * [load], as a hardware bitmap for on-screen artwork. Its pixels cannot be read or drawn on a
     * software Canvas: callers that process the image (colours, widgets, notification) use [load].
     */
    @Suppress("ReturnCount")
    suspend fun loadForDisplay(
        context: Context,
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
        customArtworkPath: String? = null,
    ): Bitmap? {
        if ((songUri.isBlank() && customArtworkPath.isNullOrBlank()) || sizePx <= 0) return null
        val targetPx = displayBucketPx(sizePx)
        val cacheKeySource = customArtworkPath ?: albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) } ?: songUri
        val key = "$cacheKeySource@$targetPx"
        displayCache.get(key)?.let {
            putKeyIfAtLeastAsLarge(latestDisplayBySong, displayCache, cacheKeySource, key, it)
            if (cacheKeySource != songUri && songUri.isNotBlank()) {
                putKeyIfAtLeastAsLarge(latestDisplayBySong, displayCache, songUri, key, it)
            }
            return it
        }
        val bitmap =
            load(context, songUri, albumArtUri, targetPx, customArtworkPath)
                ?: awaitRemoteCover(context, songUri, albumArtUri, targetPx, customArtworkPath)
                ?: return null
        val shown =
            withContext(Dispatchers.Default) {
                traced("Artwork upload") { bitmap.copy(Bitmap.Config.HARDWARE, false) ?: bitmap }
            }
        displayCache.put(key, shown)
        putKeyIfAtLeastAsLarge(latestDisplayBySong, displayCache, cacheKeySource, key, shown)
        if (cacheKeySource != songUri && songUri.isNotBlank()) {
            putKeyIfAtLeastAsLarge(latestDisplayBySong, displayCache, songUri, key, shown)
        }
        return shown
    }

    /** Songs known to have no artwork, so lists don't retry them on every bind. */
    private val missCache = LruCache<String, Boolean>(MISS_CACHE_SIZE)

    private val _revision = MutableStateFlow(0L)

    /** Increments whenever cached artwork is invalidated so visible composables reload immediately. */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    /** Drops cached artwork (and "no artwork" results) for a song whose file changed. */
    fun invalidate(
        songUri: String,
        albumArtUri: String? = null,
        customArtworkPath: String? = null,
    ) {
        val targets =
            listOfNotNull(songUri, albumArtUri, customArtworkPath)
                .filter { it.isNotBlank() }
                .distinct()
        targets.forEach { target ->
            latestBySong.remove(target)
            latestDisplayBySong.remove(target)
            val prefix = "$target@"
            displayCache
                .snapshot()
                .keys
                .filter { it.startsWith(prefix) }
                .forEach { displayCache.remove(it) }
            bitmapCache
                .snapshot()
                .keys
                .filter { it.startsWith(prefix) }
                .forEach { bitmapCache.remove(it) }
            missCache
                .snapshot()
                .keys
                .filter { it.startsWith(prefix) }
                .forEach { missCache.remove(it) }
        }
        _revision.update { it + 1L }
    }

    @Suppress("ReturnCount")
    suspend fun load(
        context: Context,
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
        customArtworkPath: String? = null,
    ): Bitmap? {
        if ((songUri.isBlank() && customArtworkPath.isNullOrBlank()) || sizePx <= 0) return null
        val cacheKeySource = customArtworkPath ?: albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) } ?: songUri
        val key = "$cacheKeySource@$sizePx"
        bitmapCache.get(key)?.let {
            putKeyIfAtLeastAsLarge(latestBySong, bitmapCache, cacheKeySource, key, it)
            if (!albumArtUri.isNullOrBlank()) {
                putKeyIfAtLeastAsLarge(latestBySong, bitmapCache, albumArtUri, key, it)
            }
            return it
        }
        // Reuse an already-decoded larger software bitmap in memory (< 1 ms) instead of re-opening
        // the MP3 file with MediaMetadataRetriever for smaller sizes (512, 192, 64, 32).
        val largerCached =
            latestBitmap(latestBySong, bitmapCache, cacheKeySource)
                ?.takeIf { !it.isRecycled && it.config != Bitmap.Config.HARDWARE && maxOf(it.width, it.height) >= sizePx }
        if (largerCached != null) {
            val derived =
                withContext(Dispatchers.Default) {
                    scaleDownIfNeeded(largerCached, sizePx, recycleOriginal = false)
                }
            bitmapCache.put(key, derived)
            return derived
        }
        if (missCache.get(key) != null) return null

        // A cover that could not be fetched (offline, server down) is retried later, not remembered as missing.
        var failedForNow = false
        val bitmap =
            withContext(decodeDispatcher) {
                decoding(+1)
                try {
                    traced("Artwork decode") {
                        customArtworkPath?.takeIf { java.io.File(it).exists() }?.let { loadFromFile(it, sizePx) }
                            ?: if (songUri.startsWith(REMOTE_STREAM_PREFIX) || songUri.startsWith(REMOTE_ARTWORK_PREFIX)) {
                                // A remote track has no local file to read a picture from: only its provider's cover.
                                // A remote album or artist has no track at all and passes its cover as both arguments.
                                loadRemote(albumArtUri ?: songUri, sizePx) { failedForNow = true }
                            } else if (songUri == albumArtUri || isImageUri(songUri)) {
                                // An album or artist cover (no song): read the image itself. Opening it as a song
                                // (metadata reader, then thumbnail) only wasted seconds before this direct read.
                                // MediaStore album art opens reliably through the thumbnail API on Android 10+;
                                // reading its stream only works while the system still has the cover cached.
                                (if (songUri.startsWith("content://")) loadThumbnail(context, songUri, sizePx) else null)
                                    ?: loadFromStream(context, songUri, sizePx) { failedForNow = true }
                            } else {
                                loadEmbeddedPicture(context, songUri, sizePx)
                                    ?: loadThumbnail(context, songUri, sizePx)
                                    ?: albumArtUri?.let { loadFromStream(context, it, sizePx) { failedForNow = true } }
                            }
                    }
                } finally {
                    decoding(-1)
                }
            }
        if (bitmap != null) {
            bitmapCache.put(key, bitmap)
            putKeyIfAtLeastAsLarge(latestBySong, bitmapCache, cacheKeySource, key, bitmap)
            if (!albumArtUri.isNullOrBlank()) {
                putKeyIfAtLeastAsLarge(latestBySong, bitmapCache, albumArtUri, key, bitmap)
            }
        } else if (!failedForNow) {
            missCache.put(key, true)
        }
        return bitmap
    }

    private fun loadFromFile(
        path: String,
        sizePx: Int,
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) {
                sample *= 2
            }
            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    if (bounds.outMimeType == "image/jpeg") inPreferredConfig = Bitmap.Config.RGB_565
                }
            val decoded = BitmapFactory.decodeFile(path, options) ?: return null
            scaleDownIfNeeded(decoded, sizePx, recycleOriginal = true)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Fetches the bytes of a cover held by a remote library, given its `erhu-remote-art://` URI.
     * Returns null when the library has no cover for it and throws when it could not be reached.
     * Blocking; called on an IO thread.
     */
    fun interface RemoteArtworkFetcher {
        @Throws(java.io.IOException::class)
        fun fetch(
            artworkUri: String,
            sizePx: Int,
        ): ByteArray?
    }

    /** Set once at start-up by the remote libraries; null means remote covers show the placeholder. */
    @Volatile
    var remoteArtworkFetcher: RemoteArtworkFetcher? = null

    // Same schemes as core:model's RemoteRef, which this module cannot see.
    private const val REMOTE_STREAM_PREFIX = "erhu-remote://"
    private const val REMOTE_ARTWORK_PREFIX = "erhu-remote-art://"

    @Suppress("TooGenericExceptionCaught", "SwallowedException", "ReturnCount")
    private fun loadRemote(
        artworkUri: String?,
        sizePx: Int,
        onUnreachable: () -> Unit,
    ): Bitmap? {
        if (artworkUri == null || !artworkUri.startsWith(REMOTE_ARTWORK_PREFIX)) return null
        val fetcher = remoteArtworkFetcher
        if (fetcher == null) {
            onUnreachable()
            return null
        }
        return try {
            fetcher.fetch(artworkUri, sizePx)?.let { decodeSampled(it, sizePx) }
        } catch (e: Exception) {
            onUnreachable()
            null
        }
    }

    /** Decodes running right now, reported to frame diagnostics while there are any. */
    private var decodesInFlight = 0

    @Synchronized
    private fun decoding(change: Int) {
        val before = decodesInFlight
        decodesInFlight += change
        if ((before == 0) != (decodesInFlight == 0)) {
            Interactions.put(Interactions.ARTWORK, if (decodesInFlight > 0) "decoding" else null)
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun loadThumbnail(
        context: Context,
        songUri: String,
        sizePx: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            context.contentResolver.loadThumbnail(Uri.parse(songUri), Size(sizePx, sizePx), null)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Reads an image from a content, file or web address. Only "this cover does not exist" (a missing
     * file, HTTP 404) counts as no artwork; anything else (slow network, storage not ready right after
     * launch) calls [transient], so the cover is retried instead of staying blank until a restart.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun loadFromStream(
        context: Context,
        uri: String,
        sizePx: Int,
        transient: () -> Unit,
    ): Bitmap? =
        try {
        val parsedUri = Uri.parse(uri)
        val bytes =
            when (parsedUri.scheme) {
                "http", "https" -> {
                    val connection =
                        java.net.URL(uri).openConnection().apply {
                            connectTimeout = NETWORK_TIMEOUT_MS
                            readTimeout = NETWORK_TIMEOUT_MS
                        }
                    connection.getInputStream().use { readBounded(it, MAX_REMOTE_IMAGE_BYTES) }
                }
                null, "file" ->
                    java.io
                        .File(parsedUri.path ?: uri)
                        .takeIf { it.isFile && it.length() <= MAX_REMOTE_IMAGE_BYTES }
                        ?.readBytes()
                else -> context.contentResolver.openInputStream(parsedUri)?.use { readBounded(it, MAX_REMOTE_IMAGE_BYTES) }
            }
            val decoded = bytes?.let { decodeSampled(it, sizePx) }
            // Bytes that do not decode were most likely cut short.
            if (bytes != null && decoded == null) transient()
            decoded
        } catch (e: java.io.FileNotFoundException) {
            null
        } catch (e: Exception) {
            transient()
            null
        }

    private fun readBounded(
        input: java.io.InputStream,
        maxBytes: Int,
    ): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun isImageUri(uri: String): Boolean =
        uri.startsWith("http://") ||
            uri.startsWith("https://") ||
            uri.startsWith("/") ||
            uri.startsWith("file://") ||
            uri.startsWith("content://media/external/audio/albumart")

    /**
     * A failed cover that may load later is retried a few times, waiting longer each time: a blank
     * cover right after launch fills in by itself instead of waiting for the next app start.
     */
    @Suppress("ReturnCount")
    suspend fun loadWithRetry(
        context: Context,
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
        customArtworkPath: String? = null,
    ): Bitmap? {
        val key = missKey(songUri, albumArtUri, sizePx, customArtworkPath)
        RETRY_DELAYS_MS.forEach { wait ->
            load(context, songUri, albumArtUri, sizePx, customArtworkPath)?.let { return it }
            if (missCache.get(key) != null) return null
            kotlinx.coroutines.delay(wait)
        }
        return load(context, songUri, albumArtUri, sizePx, customArtworkPath)
            ?: awaitRemoteCover(context, songUri, albumArtUri, sizePx, customArtworkPath)
    }

    private fun missKey(
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
        customArtworkPath: String?,
    ) = "${customArtworkPath ?: albumArtUri?.takeIf { it.startsWith(REMOTE_ARTWORK_PREFIX) } ?: songUri}@$sizePx"

    /**
     * A remote cover not read yet (a Drive folder's tag pass is still going): waits for new covers
     * instead of staying blank until the row is scrolled away and back. Null at once for anything
     * else (local, or known to have no cover); otherwise ends with the caller's coroutine.
     */
    @Suppress("ReturnCount")
    private suspend fun awaitRemoteCover(
        context: Context,
        songUri: String,
        albumArtUri: String?,
        sizePx: Int,
        customArtworkPath: String?,
    ): Bitmap? {
        val key = missKey(songUri, albumArtUri, sizePx, customArtworkPath)
        if (missCache.get(key) != null || !isRemote(songUri, albumArtUri)) return null
        var seen = remoteCoversVersion.value
        while (true) {
            remoteCoversVersion.first { it != seen }
            // Covers arrive in bursts: one retry per short window, not one per new cover.
            kotlinx.coroutines.delay(REMOTE_COVER_WAKE_MS)
            seen = remoteCoversVersion.value
            load(context, songUri, albumArtUri, sizePx, customArtworkPath)?.let { return it }
            if (missCache.get(key) != null) return null
        }
    }

    private fun isRemote(
        songUri: String,
        albumArtUri: String?,
    ) = songUri.startsWith(REMOTE_STREAM_PREFIX) ||
        songUri.startsWith(REMOTE_ARTWORK_PREFIX) ||
        albumArtUri?.startsWith(REMOTE_ARTWORK_PREFIX) == true

    private val remoteCoversVersion = MutableStateFlow(0)

    /** A remote library cached new covers: placeholders still waiting on one try again. */
    fun notifyRemoteCoversChanged() {
        remoteCoversVersion.update { it + 1 }
    }

    /** At most a few covers decode at once, so the first screen after launch is not starved by dozens. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(DECODE_PARALLELISM)

    private const val MAX_REMOTE_IMAGE_BYTES = 10 * 1024 * 1024
    private const val NETWORK_TIMEOUT_MS = 10_000
    private const val DECODE_PARALLELISM = 6
    private val RETRY_DELAYS_MS = listOf(1_500L, 4_000L, 10_000L)
    private const val REMOTE_COVER_WAKE_MS = 750L

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun loadEmbeddedPicture(
        context: Context,
        songUri: String,
        sizePx: Int,
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(songUri))
            retriever.embeddedPicture?.let { decodeSampled(it, sizePx) }
        } catch (e: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Nothing useful to do if release fails.
            }
        }
    }

    private fun decodeSampled(
        bytes: ByteArray,
        sizePx: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) {
            sample *= 2
        }
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = sample
                // Opaque JPEGs never have alpha; RGB_565 halves RAM, GPU upload, and IPC size.
                if (bounds.outMimeType == "image/jpeg") inPreferredConfig = Bitmap.Config.RGB_565
            }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return scaleDownIfNeeded(decoded, sizePx, recycleOriginal = true)
    }

    /** Caps the longest edge to [maxEdgePx] so 1400-1500 px covers don't consume 8-9 MB each in cache/GPU. */
    private fun scaleDownIfNeeded(
        bitmap: Bitmap,
        maxEdgePx: Int,
        recycleOriginal: Boolean,
    ): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxEdgePx || maxEdgePx <= 0) return bitmap
        val scale = maxEdgePx.toFloat() / largest
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        if (recycleOriginal && scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
