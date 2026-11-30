package com.erhu.erhu.core.playback.service

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class SessionArtworkPlayerTest {
    private val first = cover(Color.RED)
    private val second = cover(Color.GREEN)
    private val third = cover(Color.BLUE)

    @Test fun android11SessionBitmapHandoffIsImmediateDuringASkip() {
        val loader = SongArtworkBitmapLoader(RuntimeEnvironment.getApplication())
        val player = TestPlayer()
        val artwork = TestArtwork(loader::publish).apply { request("a").set(first) }
        val presentation = SessionArtworkPlayer(player, artwork)
        fun assertImmediateCover(expected: SessionArtwork) {
            val future = loader.loadBitmapFromMetadata(presentation.mediaMetadata)
            assertNotNull(future)
            // Media3's legacy session publishes a null bitmap if this future is pending.
            assertTrue(future!!.isDone)
            assertSame(expected.bitmap, Futures.getDone(future))
            assertSame(expected.bitmap, loader.cachedArtwork(presentation.mediaMetadata))
        }
        try {
            assertImmediateCover(first)
            player.select(1)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("b", presentation.mediaMetadata.title.toString())
            assertImmediateCover(first)
            artwork.request("b").set(second)
            shadowOf(Looper.getMainLooper()).idle()
            assertImmediateCover(second)
        } finally {
            presentation.close()
            loader.close()
        }
    }

    @Test fun delayedCoverKeepsBitmapAndPublishesCompleteMetadataWhenReady() {
        val player = TestPlayer()
        val artwork = TestArtwork().apply { request("a").set(first) }
        val session = SessionArtworkPlayer(player, artwork)
        val published = mutableListOf<MediaMetadata>()
        session.addListener(object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) { published += mediaMetadata }
        })
        assertArrayEquals(first.encoded, session.mediaMetadata.artworkData)
        player.select(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("b", session.mediaMetadata.title.toString())
        assertArrayEquals(first.encoded, session.mediaMetadata.artworkData)
        assertSame(first, artwork.published(session.mediaMetadata))

        artwork.request("b").set(second)
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(second.encoded, session.mediaMetadata.artworkData)
        assertEquals("b", session.mediaMetadata.title.toString())
        assertTrue(published.isNotEmpty())
        published.forEach { assertNotNull(it.artworkData) }
        assertEquals(1_234L, session.currentPosition)
        assertEquals(3, player.mediaItemCount)
        assertEquals(null, player.mediaMetadata.artworkData)
        session.close()
    }

    @Test fun lateCoverFromSkippedSongCannotReplaceTheCurrentSong() {
        val player = TestPlayer()
        val artwork = TestArtwork().apply { request("a").set(first) }
        val session = SessionArtworkPlayer(player, artwork)
        assertArrayEquals(first.encoded, session.mediaMetadata.artworkData)
        player.select(1)
        shadowOf(Looper.getMainLooper()).idle()
        player.select(2)
        shadowOf(Looper.getMainLooper()).idle()
        artwork.request("b").set(second)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("c", session.mediaMetadata.title.toString())
        assertArrayEquals(first.encoded, session.mediaMetadata.artworkData)
        artwork.request("c").set(third)
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(third.encoded, session.mediaMetadata.artworkData)
        session.close()
    }

    @Test fun cachedCoverIsPresentOnTheFirstUpdateForTheNewTrack() {
        val player = TestPlayer()
        val artwork = TestArtwork().apply { request("a").set(first); request("b").set(second) }
        val session = SessionArtworkPlayer(player, artwork)
        assertArrayEquals(first.encoded, session.mediaMetadata.artworkData)
        player.select(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(second.encoded, session.mediaMetadata.artworkData)
        session.close()
    }

    @Test fun missingCoverUsesPlaceholderAndCloseDetachesWithoutReleasingAudio() {
        val player = TestPlayer()
        val artwork = TestArtwork()
        val session = SessionArtworkPlayer(player, artwork)
        assertArrayEquals(artwork.placeholder.encoded, session.mediaMetadata.artworkData)
        artwork.request("a").setException(IOException("No cover"))
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(artwork.placeholder.encoded, session.mediaMetadata.artworkData)
        session.close()
        player.select(1)
        assertEquals("a", session.mediaMetadata.title.toString())
        assertFalse(player.wasReleased)
    }

    @Test fun sessionTransportStillControlsTheUnderlyingPlayer() {
        val player = TestPlayer()
        val artwork = TestArtwork().apply { request("a").set(first) }
        val session = SessionArtworkPlayer(player, artwork)
        session.play()
        assertTrue(player.playWhenReady)
        session.seekTo(1, 5_000)
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(5_000L, player.currentPosition)
        session.close()
    }

    private class TestArtwork(
        private val publishImage: ((MediaMetadata, SessionArtwork) -> MediaMetadata)? = null,
    ) : SessionArtworkSource {
        override val placeholder = cover(Color.DKGRAY)
        private val requests = mutableMapOf<String, SettableFuture<SessionArtwork>>()
        private val images = mutableMapOf<Long, SessionArtwork>()
        fun request(title: String): SettableFuture<SessionArtwork> = requests.getOrPut(title) { SettableFuture.create() }
        override fun prepare(metadata: MediaMetadata): ListenableFuture<SessionArtwork> = request(metadata.title.toString())
        override fun publish(metadata: MediaMetadata, artwork: SessionArtwork): MediaMetadata {
            images[artwork.id] = artwork
            publishImage?.let { return it(metadata, artwork) }
            return metadata.buildUpon().setArtworkData(artwork.encoded, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                .setExtras(Bundle().apply { putLong(SessionArtwork.EXTRA_ID, artwork.id) }).build()
        }
        fun published(metadata: MediaMetadata): SessionArtwork? = images[metadata.extras!!.getLong(SessionArtwork.EXTRA_ID)]
    }

    private class TestPlayer : SimpleBasePlayer(Looper.getMainLooper()) {
        private val items = listOf("a", "b", "c").map { title ->
            val metadata = MediaMetadata.Builder().setTitle(title).build()
            MediaItemData.Builder(title).setMediaItem(MediaItem.Builder().setMediaId(title).setMediaMetadata(metadata).build())
                .setDurationUs(120_000_000).build()
        }
        private var index = 0
        private var position = 1_234L
        private var playing = false
        var wasReleased = false

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAll(
                Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_METADATA,
                Player.COMMAND_GET_TRACKS, Player.COMMAND_PLAY_PAUSE, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            ).build())
            .setPlaylist(items).setCurrentMediaItemIndex(index).setContentPositionMs(position)
            .setPlaybackState(Player.STATE_READY).setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST).build()

        fun select(index: Int) { this.index = index; invalidateState() }
        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            playing = playWhenReady
            return Futures.immediateVoidFuture()
        }
        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            index = mediaItemIndex
            position = positionMs
            return Futures.immediateVoidFuture()
        }
        override fun handleRelease(): ListenableFuture<*> { wasReleased = true; return Futures.immediateVoidFuture() }
    }

    companion object {
        private fun cover(color: Int): SessionArtwork {
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            val data = ByteArrayOutputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream); stream.toByteArray() }
            return SessionArtwork(bitmap, data)
        }
    }
}
