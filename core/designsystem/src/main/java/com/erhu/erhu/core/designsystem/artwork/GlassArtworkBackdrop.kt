package com.erhu.erhu.core.designsystem.artwork

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.designsystem.theme.LocalGlassTokens
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val BACKDROP_SOURCE_PX = 192
private const val DEFAULT_BLUR_RADIUS_DP = 40
private const val DEFAULT_FALLBACK_SCRIM_ALPHA = 0.85f
private const val MAX_SOFTWARE_RASTER_EDGE_PX = 384
private const val BOX_BLUR_PASSES = 3

/**
 * The flattened backdrop is rendered at this share of the screen's size and drawn scaled up.
 * This limits processing and readback to about a sixteenth of the screen's pixels.
 */
private const val RASTER_SCALE = 0.25f

/** Rendered backdrops kept: the current track's, upcoming/previous neighbours, and recently left tracks. */
private const val RASTER_CACHE_SIZE = 6

/** Leave the card transition time to settle before preparing neighbouring backdrops. */
private const val PREWARM_DELAY_MS = 700L

/**
 * Full-bleed, blurred album art behind the Now Playing screen.
 *
 * Both renderers prepare a small bitmap for the glass consumers to sample. Queue neighbours
 * are prepared after the current backdrop. On a cache miss, the last finished image stays visible
 * while the current artwork loads. Missing artwork uses the opaque theme background.
 */
@Composable
fun GlassArtworkBackdrop(
    song: Song?,
    modifier: Modifier = Modifier,
    upcoming: List<Song?> = emptyList(),
    deferMissWhile: (() -> Boolean)? = null,
) {
    val glass = LocalGlassTokens.current
    val context = LocalContext.current
    val opaqueBackground = MaterialTheme.colorScheme.background.copy(alpha = 1f)
    val blurRadius = (glass?.artworkBlurRadiusDp ?: DEFAULT_BLUR_RADIUS_DP).dp
    val scrimColor =
        glass?.let { Color(it.artworkScrim) }
            ?: MaterialTheme.colorScheme.background.copy(alpha = DEFAULT_FALLBACK_SCRIM_ALPHA)
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val graphics = LocalGraphicsContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val cache = remember { BackdropCache() }
    val style = BackdropStyle(viewport, with(density) { blurRadius.toPx().coerceAtLeast(0f) }, opaqueBackground, scrimColor)
    val current = song?.let { BackdropKey.forSong(it, style) }
    val neighbours = upcoming.mapNotNull { it?.let { next -> BackdropKey.forSong(next, style) } }
    val requests = (listOfNotNull(current) + neighbours).distinct()
    val activeKey by rememberUpdatedState(current)
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val raster = current?.let { cache.get(it) ?: shown }

    LaunchedEffect(current, requests) {
        if (current == null || viewport.width <= 0 || viewport.height <= 0) {
            shown = null
            return@LaunchedEffect
        }
        // A single worker gives the latest current track priority and avoids competing renders.
        for ((index, request) in requests.withIndex()) {
            // The first request is the current track; all remaining requests are speculative.
            if (index == 1) delay(PREWARM_DELAY_MS)
            ensureActive()
            if (activeKey != current) break
            val cached = cache.get(request)
            if (cached == null && deferMissWhile?.invoke() == true) {
                snapshotFlow { !deferMissWhile() }.first { it }
                ensureActive()
                if (activeKey != current) break
            }
            val image =
                cached ?: ArtworkLoader.load(context, request.uri, request.artworkUri, BACKDROP_SOURCE_PX)?.let { source ->
                    renderBackdrop(graphics, density, direction, source, request.style)
                }
            ensureActive()
            if (activeKey != current) break
            if (cached == null && image != null) cache.put(request, image)
            if (request == current) shown = image
        }
    }

    Box(modifier = modifier.fillMaxSize().background(opaqueBackground).onSizeChanged { viewport = it }) {
        if (raster != null) {
            Image(
                bitmap = raster,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Low,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private data class BackdropStyle(
    val viewport: IntSize,
    val radiusPx: Float,
    val background: Color,
    val scrim: Color,
)

private data class BackdropKey(
    val uri: String,
    val artworkUri: String?,
    val style: BackdropStyle,
) {
    companion object {
        fun forSong(
            song: Song,
            style: BackdropStyle,
        ): BackdropKey {
            val artworkUri = song.artworkUri
            // Remote covers have their own identity. Local tracks can have distinct embedded
            // images even when MediaStore reports the same album artwork URI for all of them.
            val remoteCover =
                artworkUri?.takeIf {
                    RemoteRef.isStreamUri(song.uri) && it.startsWith("${RemoteRef.ARTWORK_SCHEME}://")
                }
            return BackdropKey(remoteCover ?: song.uri, artworkUri, style)
        }
    }
}

/** A few flattened backdrops; the least recently used is dropped first. */
private class BackdropCache {
    private val entries = LinkedHashMap<BackdropKey, ImageBitmap>(RASTER_CACHE_SIZE, 0.75f, true)

    fun get(key: BackdropKey): ImageBitmap? = entries[key]

    fun put(
        key: BackdropKey,
        raster: ImageBitmap,
    ) {
        entries[key] = raster
        while (entries.size > RASTER_CACHE_SIZE) entries.remove(entries.keys.first())
    }
}

/** Flatten the static blur once (at [RASTER_SCALE]), instead of running it again through every glass consumer. */
private suspend fun renderBackdrop(
    graphics: GraphicsContext,
    density: Density,
    direction: LayoutDirection,
    source: Bitmap,
    style: BackdropStyle,
): ImageBitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            return renderHardwareBackdrop(graphics, density, direction, source, style)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: RuntimeException) {
            Log.w("ArtworkBackdrop", "Hardware backdrop unavailable, using software blur", error)
        }
    }
    return withContext(Dispatchers.Default) { renderSoftwareBackdrop(source, style) }
}

private suspend fun renderHardwareBackdrop(
    graphics: GraphicsContext,
    density: Density,
    direction: LayoutDirection,
    source: Bitmap,
    style: BackdropStyle,
): ImageBitmap {
    val size =
        IntSize(
            (style.viewport.width * RASTER_SCALE).toInt().coerceAtLeast(1),
            (style.viewport.height * RASTER_SCALE).toInt().coerceAtLeast(1),
        )
    val image = source.asImageBitmap()
    val blurred = graphics.createGraphicsLayer()
    return try {
        val px = style.radiusPx * RASTER_SCALE
        if (px > 0f) blurred.renderEffect = BlurEffect(px, px, TileMode.Decal)
        blurred.clip = true
        blurred.record(density, direction, size) {
            val scale = maxOf(size.width.toFloat() / image.width, size.height.toFloat() / image.height)
            val scaled = IntSize(kotlin.math.round(image.width * scale).toInt(), kotlin.math.round(image.height * scale).toInt())
            clipRect {
                drawImage(
                    image,
                    dstSize = scaled,
                    dstOffset = IntOffset((size.width - scaled.width) / 2, (size.height - scaled.height) / 2),
                    filterQuality = FilterQuality.Low,
                )
            }
        }
        val frame = graphics.createGraphicsLayer()
        try {
            frame.record(density, direction, size) {
                drawRect(style.background)
                drawLayer(blurred)
                drawRect(style.scrim)
            }
            frame.toImageBitmap()
        } finally {
            graphics.releaseGraphicsLayer(frame)
        }
    } finally {
        graphics.releaseGraphicsLayer(blurred)
    }
}

private suspend fun renderSoftwareBackdrop(
    source: Bitmap,
    style: BackdropStyle,
): ImageBitmap? {
    val softwareSource =
        if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            source
        }
    val viewport = style.viewport
    val scale = minOf(RASTER_SCALE, MAX_SOFTWARE_RASTER_EDGE_PX.toFloat() / maxOf(viewport.width, viewport.height))
    val width = (viewport.width * scale).roundToInt().coerceAtLeast(1)
    val height = (viewport.height * scale).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(style.background.toArgb())

    val cropScale = maxOf(width.toFloat() / softwareSource.width, height.toFloat() / softwareSource.height)
    val scaledWidth = softwareSource.width * cropScale
    val scaledHeight = softwareSource.height * cropScale
    val left = (width - scaledWidth) / 2f
    val top = (height - scaledHeight) / 2f
    val crop = RectF(left, top, left + scaledWidth, top + scaledHeight)
    canvas.drawBitmap(softwareSource, null, crop, Paint(Paint.FILTER_BITMAP_FLAG))

    val radius = (style.radiusPx * scale).roundToInt().coerceIn(0, MAX_SOFTWARE_RASTER_EDGE_PX)
    if (radius > 0) {
        val pixels = IntArray(width * height)
        val scratch = IntArray(pixels.size)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        // Three separable box passes approximate a Gaussian. Each pass transposes its output
        // so both horizontal and vertical passes read contiguous rows.
        repeat(BOX_BLUR_PASSES) {
            blurRowsAndTranspose(pixels, scratch, width, height, radius)
            blurRowsAndTranspose(scratch, pixels, height, width, radius)
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }
    canvas.drawColor(style.scrim.toArgb())
    return bitmap.asImageBitmap()
}

/** Sliding window with edge extension. The input is opaque because it is drawn over the theme surface. */
private suspend fun blurRowsAndTranspose(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    val context = currentCoroutineContext()
    val diameter = radius * 2 + 1
    val lastColumn = width - 1
    for (row in 0 until height) {
        context.ensureActive()
        val start = row * width
        // Starting at half the divisor rounds each channel to the nearest integer.
        var red = radius
        var green = radius
        var blue = radius
        for (offset in -radius..radius) {
            val pixel = source[start + offset.coerceIn(0, lastColumn)]
            red += (pixel ushr 16) and 0xff
            green += (pixel ushr 8) and 0xff
            blue += pixel and 0xff
        }
        for (column in 0 until width) {
            target[column * height + row] =
                (0xff shl 24) or ((red / diameter) shl 16) or ((green / diameter) shl 8) or (blue / diameter)
            val entering = source[start + (column + radius + 1).coerceAtMost(lastColumn)]
            val leaving = source[start + (column - radius).coerceAtLeast(0)]
            red += ((entering ushr 16) and 0xff) - ((leaving ushr 16) and 0xff)
            green += ((entering ushr 8) and 0xff) - ((leaving ushr 8) and 0xff)
            blue += (entering and 0xff) - (leaving and 0xff)
        }
    }
}
