package com.erhu.erhu.core.playback.service

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.erhu.erhu.core.common.artwork.ArtworkLoader
import com.erhu.erhu.core.playback.artworkUriFromExtras
import com.erhu.erhu.core.playback.songUriFromExtras
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Artwork for the media notification / lock screen.
 *
 * Uses [ArtworkLoader]'s size-keyed cache on a worker. Notification artwork must
 * not reuse an arbitrary hero-sized bitmap and parcel it during a swipe callback.
 */
@UnstableApi
internal class SongArtworkBitmapLoader(
    private val context: Context,
) : BitmapLoader {
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val fallback = DataSourceBitmapLoader(context)

    private val pending = mutableMapOf<Pair<String, String?>, ListenableFuture<Bitmap>>()
    private data class PreparedArtwork(val source: Bitmap, val result: Bitmap)
    private val ready = android.util.LruCache<Pair<String, String?>, PreparedArtwork>(12)

    fun cachedArtwork(metadata: MediaMetadata): Bitmap? {
        val extras = metadata.extras ?: return null
        val song = extras.songUriFromExtras() ?: return null
        val art = extras.artworkUriFromExtras() ?: metadata.artworkUri?.toString()
        return cachedArtwork(song, art)
    }

    private fun cachedArtwork(song: String, art: String?): Bitmap? {
        val source = ArtworkLoader.peekAtSize(song, art, ARTWORK_SIZE_PX) ?: return null
        if (maxOf(source.width, source.height) <= ARTWORK_SIZE_PX) return source
        return ready.get(song to art)?.takeIf { it.source === source }?.result
    }

    @Synchronized
    fun isPending(metadata: MediaMetadata): Boolean {
        val extras = metadata.extras ?: return false
        val song = extras.songUriFromExtras() ?: return false
        return pending[song to (extras.artworkUriFromExtras() ?: metadata.artworkUri?.toString())]?.isDone == false
    }

    override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = fallback.loadBitmap(uri)

    @Synchronized
    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        val extras = metadata.extras
        val songUri = extras?.songUriFromExtras() ?: return super.loadBitmapFromMetadata(metadata)
        val albumArtUri = extras.artworkUriFromExtras() ?: metadata.artworkUri?.toString()

        val key = songUri to albumArtUri
        val cached = cachedArtwork(songUri, albumArtUri)
        if (cached != null) return Futures.immediateFuture(cached)
        pending[key]?.let { return Futures.nonCancellationPropagating(it) }

        val task =
            executor.submit<Bitmap> {
                val bitmap =
                    runBlocking {
                        ArtworkLoader.load(context, songUri, albumArtUri, ARTWORK_SIZE_PX)
                    } ?: throw IOException("No artwork for $songUri")
                // Embedded-image sampling can return more than the requested size.
                val largest = maxOf(bitmap.width, bitmap.height)
                val result = if (largest > ARTWORK_SIZE_PX) {
                    val scale = ARTWORK_SIZE_PX.toFloat() / largest
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * scale).toInt().coerceAtLeast(1),
                        (bitmap.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    bitmap
                }
                ready.put(key, PreparedArtwork(bitmap, result))
                result
            }
        pending[key] = task
        task.addListener({ synchronized(this) { if (pending[key] === task) pending.remove(key) } }, MoreExecutors.directExecutor())
        return Futures.nonCancellationPropagating(task)
    }

    companion object {
        private const val ARTWORK_SIZE_PX = 512
    }
}
