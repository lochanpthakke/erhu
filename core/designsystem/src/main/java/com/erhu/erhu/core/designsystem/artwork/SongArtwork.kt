package com.erhu.erhu.core.designsystem.artwork

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.erhu.erhu.core.model.Song
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Album art for [song], loaded asynchronously; shows a music-note placeholder
 * while loading or when the file has no artwork. Size comes from [modifier].
 * Supports custom artwork overrides, including animated GIF and WebP.
 */
@Composable
fun SongArtwork(
    song: Song?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    customArtworkPath: String? = null,
    isAnimated: Boolean = false,
    deferUpdateWhile: (() -> Boolean)? = null,
) {
    var sizePx by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier.onSizeChanged { size -> if (size.width > 0) sizePx = size.width },
        contentAlignment = Alignment.Center,
    ) {
        val context = LocalContext.current

            if (isAnimated && !customArtworkPath.isNullOrBlank()) {
                val request =
                    remember(context, customArtworkPath) {
                        ImageRequest
                            .Builder(context)
                            .data(File(customArtworkPath))
                            .crossfade(true)
                            .decoderFactory(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    ImageDecoderDecoder.Factory()
                                } else {
                                    GifDecoder.Factory()
                                },
                            ).build()
                    }
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
            val cacheKey = customArtworkPath ?: song?.uri
            val revision by ArtworkLoader.revision.collectAsState()
            val bitmap by produceState(
                initialValue = cacheKey?.let { ArtworkLoader.peekForDisplay(it, song?.artworkUri) },
                key1 = cacheKey,
                key2 = sizePx,
                key3 = revision,
            ) {
                if (sizePx > 0 && song != null) {
                    val exactCached = cacheKey?.let { ArtworkLoader.peekForDisplayAtSize(it, song.artworkUri, sizePx) }
                    if (exactCached != null) {
                        if (exactCached != value) value = exactCached
                    } else {
                        // Defer cold disk decode and GPU hardware upload until carousel motion settles.
                        if (deferUpdateWhile?.invoke() == true) {
                            snapshotFlow { !deferUpdateWhile() }.first { it }
                        }
                        val loaded = ArtworkLoader.loadForDisplay(context, song.uri, song.artworkUri, sizePx, customArtworkPath)
                        if (loaded != value) {
                            if (deferUpdateWhile?.invoke() == true) {
                                snapshotFlow { !deferUpdateWhile() }.first { it }
                            }
                            value = loaded
                        }
                    }
                }
            }
            val loaded = bitmap
            if (loaded != null) {
                val imageBitmap = remember(loaded) { loaded.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxSize(0.5f),
                    )
                }
            }
        }
    }
}
