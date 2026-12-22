package com.erhu.erhu.core.designsystem.component

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.erhu.erhu.core.model.MetadataTextField
import com.erhu.erhu.core.model.TextDisplayPreferences

val LocalTextDisplayPreferences = compositionLocalOf { TextDisplayPreferences() }

@Composable
fun Modifier.metadataMarquee(
    field: MetadataTextField,
    active: Boolean = true,
): Modifier {
    if (!active) return this
    val preferences = LocalTextDisplayPreferences.current
    val enabled =
        when (field) {
            MetadataTextField.SONG_TITLE -> preferences.songTitles
            MetadataTextField.ALBUM_TITLE -> preferences.albumTitles
            MetadataTextField.ARTIST -> preferences.artists
        }
    // Isolate marquee draw ticks into their own RenderNode so 60/120 fps text scrolling
    // never re-records parent glassPanel / shadow / card surfaces.
    return if (enabled) graphicsLayer().basicMarquee(iterations = Int.MAX_VALUE) else this
}

/** Each piece has its own viewport so disabling album scrolling does not also stop artists. */
@Composable
fun MetadataSubtitle(
    artist: String,
    album: String,
    style: TextStyle,
    color: Color,
) {
    val preferences = LocalTextDisplayPreferences.current
    if (!preferences.artists && !preferences.albumTitles) {
        val text =
            when {
                artist.isNotBlank() && album.isNotBlank() -> "$artist · $album"
                artist.isNotBlank() -> artist
                else -> album
            }
        if (text.isNotEmpty()) {
            Text(
                text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Row {
        if (artist.isNotBlank()) {
            Text(
                artist,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).metadataMarquee(MetadataTextField.ARTIST),
            )
        }
        if (artist.isNotBlank() && album.isNotBlank()) Text(" · ", style = style, color = color)
        if (album.isNotBlank()) {
            Text(
                album,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).metadataMarquee(MetadataTextField.ALBUM_TITLE),
            )
        }
    }
}
