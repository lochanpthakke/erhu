package com.erhu.erhu.core.playback.service

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList

/** Keeps the artwork slot occupied while a cold cover loads, retaining Media3's actions and updates. */
@UnstableApi
internal class StableArtworkNotificationProvider(
    private val context: Context,
    private val loader: SongArtworkBitmapLoader,
) : MediaNotification.Provider {
    private val delegate = DefaultMediaNotificationProvider(context)
    private var lastArtwork: Bitmap? = null
    private var generation = 0L

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val request = ++generation
        val result = delegate.createNotification(mediaSession, mediaButtonPreferences, actionFactory) { updated ->
            if (request == generation) onNotificationChangedCallback.onNotificationChanged(withStableArtwork(updated, mediaSession))
        }
        return withStableArtwork(result, mediaSession)
    }

    private fun withStableArtwork(result: MediaNotification, session: MediaSession): MediaNotification {
        val artwork = loader.cachedArtwork(session.player.mediaMetadata)
        if (artwork != null) {
            lastArtwork = artwork
            return if (result.notification.getLargeIcon() != null) result else withArtwork(result, artwork)
        }
        val previous = lastArtwork
        if (previous != null && loader.isPending(session.player.mediaMetadata)) {
            return withArtwork(result, previous)
        }
        lastArtwork = null
        return result
    }

    private fun withArtwork(result: MediaNotification, artwork: Bitmap): MediaNotification {
        val notification = Notification.Builder.recoverBuilder(context, result.notification).setLargeIcon(artwork).build()
        return MediaNotification(result.notificationId, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        delegate.handleCustomCommand(session, action, extras)
}
