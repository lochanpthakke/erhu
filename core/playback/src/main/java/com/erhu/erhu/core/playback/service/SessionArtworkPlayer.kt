package com.erhu.erhu.core.playback.service

import android.graphics.Bitmap
import android.os.Handler
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ForwardingTimeline
import com.erhu.erhu.core.playback.artworkUriFromExtras
import com.erhu.erhu.core.playback.songUriFromExtras
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.atomic.AtomicLong

/** Artwork bytes make the legacy session's metadata update observable when only the cover changes. */
internal class SessionArtwork(val bitmap: Bitmap, val encoded: ByteArray) {
    val id: Long = nextId.incrementAndGet()

    companion object {
        const val EXTRA_ID = "erhu.session_artwork_id"
        private val nextId = AtomicLong()
    }
}

@UnstableApi
internal interface SessionArtworkSource {
    val placeholder: SessionArtwork
    fun prepare(metadata: MediaMetadata): ListenableFuture<SessionArtwork>
    fun publish(metadata: MediaMetadata, artwork: SessionArtwork): MediaMetadata
}

/** Session-only state. The underlying player's timeline and queue never receive image payloads. */
@UnstableApi
internal class SessionArtworkPlayer private constructor(
    private val delegate: SessionPlayerDelegate,
    private val artwork: SessionArtworkSource,
) : ForwardingSimpleBasePlayer(delegate) {
    constructor(player: Player, artwork: SessionArtworkSource) : this(SessionPlayerDelegate(player), artwork)

    private val handler = Handler(delegate.applicationLooper)
    private var requestMetadata: MediaMetadata? = null
    private var requestMediaId: String? = null
    private var requestIndex = -1
    private var requestSource: Pair<String?, String?>? = null
    private var requestGeneration = 0L
    private var shown: SessionArtwork? = null
    private var closed = false
    private var prefetchRunnable: Runnable? = null

    override fun getState(): State {
        val state = super.getState()
        if (closed || state.timeline.isEmpty || !state.availableCommands.contains(Player.COMMAND_GET_METADATA)) return state
        val index = state.currentMediaItemIndex.coerceAtLeast(0)
        val item = state.timeline.getWindow(index, Timeline.Window()).mediaItem
        val metadata = state.currentMetadata
        val source = metadata.extras?.songUriFromExtras() to metadata.extras?.artworkUriFromExtras()
        if (requestMetadata != metadata || requestMediaId != item.mediaId || requestIndex != index || requestSource != source) {
            requestMetadata = metadata
            requestMediaId = item.mediaId
            requestIndex = index
            requestSource = source
            val generation = ++requestGeneration
            val future = artwork.prepare(metadata)
            if (future.isDone) {
                shown = completedArtwork(future)
            } else {
                // Keep the preceding image until the new bitmap and its encoded bytes are both ready.
                future.addListener({
                    if (!closed && requestGeneration == generation) {
                        shown = completedArtwork(future)
                        invalidateState()
                    }
                }, handler::post)
            }
            schedulePrefetchNeighbours(index, state.timeline, generation)
        }
        val presentation = artwork.publish(metadata, shown ?: artwork.placeholder)
        // SimpleBasePlayer clones its own playlist timelines from their items when clearing a
        // discontinuity. A forwarding timeline preserves our session-only current metadata too.
        val timeline = object : ForwardingTimeline(state.timeline) {}
        return state.buildUpon().setPlaylist(timeline, state.currentTracks, presentation).build()
    }

    private fun completedArtwork(future: ListenableFuture<SessionArtwork>): SessionArtwork =
        try {
            Futures.getDone(future)
        } catch (_: java.util.concurrent.ExecutionException) {
            artwork.placeholder
        } catch (_: java.util.concurrent.CancellationException) {
            artwork.placeholder
        }

    private fun schedulePrefetchNeighbours(
        index: Int,
        timeline: Timeline,
        generation: Long,
    ) {
        prefetchRunnable?.let(handler::removeCallbacks)
        val task =
            Runnable {
                if (!closed && requestGeneration == generation) {
                    prefetchNeighbours(index, timeline)
                }
            }
        prefetchRunnable = task
        handler.postDelayed(task, PREFETCH_NEIGHBOURS_DELAY_MS)
    }

    private fun prefetchNeighbours(index: Int, timeline: Timeline) {
        val next = timeline.getNextWindowIndex(index, delegate.repeatMode, delegate.shuffleModeEnabled)
        val previous = timeline.getPreviousWindowIndex(index, delegate.repeatMode, delegate.shuffleModeEnabled)
        listOf(next, previous).distinct().filter { it >= 0 && it != index }.forEach { neighbour ->
            artwork.prepare(timeline.getWindow(neighbour, Timeline.Window()).mediaItem.mediaMetadata)
        }
    }

    /** Detaches this service's observers without releasing the app-wide audio player. */
    fun close() {
        closed = true
        requestGeneration++
        prefetchRunnable = null
        delegate.detach()
        handler.removeCallbacksAndMessages(null)
        shown = null
    }

    private companion object {
        const val PREFETCH_NEIGHBOURS_DELAY_MS = 700L
    }
}

@UnstableApi
private class SessionPlayerDelegate(player: Player) : ForwardingPlayer(player) {
    private val listeners = mutableSetOf<Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        listeners += listener
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners -= listener
        super.removeListener(listener)
    }

    fun detach() {
        listeners.toList().forEach(::removeListener)
    }
}
