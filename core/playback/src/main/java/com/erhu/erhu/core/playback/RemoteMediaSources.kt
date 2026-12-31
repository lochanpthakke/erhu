package com.erhu.erhu.core.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import com.erhu.erhu.core.model.RemoteAccessException
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.RemoteStreamResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Media sources for every erhu player (main, transition tail, transition preview). Device files
 * open exactly as before. An `erhu-remote://` entry is turned into its real request by the
 * provider's [RemoteStreamResolver] each time the stream is opened, so the address, credentials
 * and tokens exist only inside that one request: never in the queue, the saved state or the
 * media session.
 */
@Singleton
@OptIn(UnstableApi::class)
class RemoteMediaSources
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val smb: com.erhu.erhu.core.network.remote.smb.SmbLibrary,
        resolvers: Set<@JvmSuppressWildcards RemoteStreamResolver>,
        artworkSources: Set<@JvmSuppressWildcards com.erhu.erhu.core.model.RemoteArtworkSource>,
    ) {
        private val byProvider = resolvers.associateBy { it.provider }

        init {
            // This object exists as soon as the player does, so remote covers work everywhere artwork is loaded
            // (lists, Now Playing, the notification) without each caller knowing about providers.
            val artwork = artworkSources.associateBy { it.provider }
            com.erhu.erhu.core.common.artwork.ArtworkLoader.remoteArtworkFetcher =
                com.erhu.erhu.core.common.artwork.ArtworkLoader.RemoteArtworkFetcher { uri, sizePx ->
                    val ref = RemoteRef.parseArtwork(uri) ?: return@RemoteArtworkFetcher null
                    artwork[ref.provider]?.fetch(ref, sizePx)
                }
        }

        fun dataSourceFactory(): DataSource.Factory =
            ResolvingDataSource.Factory(
                DefaultDataSource.Factory(
                    context,
                    DataSource.Factory {
                        SmbPlaybackSource(smb, DefaultHttpDataSource.Factory()
                            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
                            .setReadTimeoutMs(READ_TIMEOUT_MS).createDataSource())
                    },
                ),
                ::resolve,
            )

        fun mediaSourceFactory(): MediaSource.Factory =
            DefaultMediaSourceFactory(
                context,
                DefaultExtractorsFactory()
                    .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING),
            ).setDataSourceFactory(dataSourceFactory())

        internal val smbCacheSettings get() = smb.audioCache.settings
        private val smbPrefetchMutex = kotlinx.coroutines.sync.Mutex()

        internal fun setSmbPlaybackBuffering(buffering: Boolean) {
            smb.audioCache.playbackBuffering = buffering
        }

        internal suspend fun prefetchSmb(ref: RemoteRef, byteLimit: Long) {
            if (com.erhu.erhu.core.common.storage.SmbDownloadedFiles.available(context, ref.streamUri()) != null) return
            smbPrefetchMutex.lock()
            try {
                smb.prefetch(ref, byteLimit)
            } finally {
                smbPrefetchMutex.unlock()
            }
        }

        private fun resolve(dataSpec: DataSpec): DataSpec {
            val ref = RemoteRef.parseStream(dataSpec.uri.toString()) ?: return dataSpec
            if (ref.provider == com.erhu.erhu.core.model.RemoteProvider.SMB) {
                val downloaded = com.erhu.erhu.core.common.storage.SmbDownloadedFiles.available(context, ref.streamUri())
                return if (downloaded == null) dataSpec else dataSpec.buildUpon().setUri(downloaded).build()
            }
            val resolver =
                byProvider[ref.provider]
                    ?: throw RemoteAccessException(RemoteAccessException.Reason.SOURCE_MISSING, "No remote library for this track")
            val stream = resolver.resolve(ref)
            return dataSpec
                .buildUpon()
                .setUri(Uri.parse(stream.url))
                .setHttpRequestHeaders(stream.headers)
                .build()
        }

        private companion object {
            const val CONNECT_TIMEOUT_MS = 15_000
            const val READ_TIMEOUT_MS = 20_000
        }
    }
