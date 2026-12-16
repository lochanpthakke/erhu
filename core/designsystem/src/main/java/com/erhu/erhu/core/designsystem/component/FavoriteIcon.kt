@file:Suppress("MagicNumber")

package com.erhu.erhu.core.designsystem.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** When true, favorite actions and shelves render rounded star icons instead of hearts. */
val LocalUseStarFavoriteIcon = compositionLocalOf { false }

/** Returns the active favorite glyph (heart or rounded star) for the current [filled] state. */
@Composable
fun favoriteIcon(filled: Boolean): ImageVector =
    if (LocalUseStarFavoriteIcon.current) {
        if (filled) RoundedStarFilled else RoundedStarOutline
    } else {
        if (filled) Icons.Default.Favorite else Icons.Default.FavoriteBorder
    }

/** Outlined 5-point star with rounded corners matching Material 24dp icon proportions. */
val RoundedStarOutline: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "RoundedStarOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                starPath()
            }
        }.build()
}

/** Filled 5-point star with matching rounded corners. */
val RoundedStarFilled: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "RoundedStarFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                starPath()
            }
        }.build()
}

private fun PathBuilder.starPath() {
    moveTo(12.0f, 3.2f)
    lineTo(14.59f, 8.64f)
    lineTo(20.56f, 9.42f)
    lineTo(16.18f, 13.56f)
    lineTo(17.29f, 19.48f)
    lineTo(12.0f, 16.6f)
    lineTo(6.71f, 19.48f)
    lineTo(7.82f, 13.56f)
    lineTo(3.44f, 9.42f)
    lineTo(9.41f, 8.64f)
    close()
}
