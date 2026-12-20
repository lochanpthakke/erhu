package com.erhu.erhu.core.designsystem.artwork

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext

/** Placeholder icon takes this fraction of the artwork width. */
private const val PLACEHOLDER_ICON_FRACTION = 3

/**
 * Album cover from the album's MediaStore artwork uri, loaded asynchronously
 * through the shared [ArtworkLoader] cache. Shows a neutral album placeholder
 * while loading or when there is no artwork. Size comes from [modifier].
 */
@Composable
fun AlbumArtwork(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    placeholderIcon: ImageVector = Icons.Default.Album,
) {
    var sizePx by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier.onSizeChanged { size -> if (size.width > 0) sizePx = size.width },
        contentAlignment = Alignment.Center,
    ) {
        val context = LocalContext.current
        val revision by ArtworkLoader.revision.collectAsState()
        val bitmap by produceState(initialValue = artworkUri?.let(ArtworkLoader::peek), artworkUri, sizePx, revision) {
            if (sizePx > 0) {
                // A cover that fails for now (network, storage not ready at launch) is retried, not left blank.
                value = artworkUri?.let { ArtworkLoader.loadWithRetry(context, it, it, sizePx) }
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
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxSize(1f / PLACEHOLDER_ICON_FRACTION),
                )
            }
        }
    }
}
