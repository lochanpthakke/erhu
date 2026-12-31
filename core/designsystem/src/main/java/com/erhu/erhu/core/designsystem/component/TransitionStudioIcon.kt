package com.erhu.erhu.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom Transition Studio icon: clean person headshot silhouette wearing over-ear headphones.
 */
val TransitionStudioIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TransitionStudioHeadphonesPerson",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val fill = SolidColor(Color.Black)

        // Headphone headband arch
        path(
            stroke = fill,
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5.2f, 11.4f)
            arcTo(6.8f, 6.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18.8f, 11.4f)
        }

        // Left earcup
        path(fill = fill) {
            moveTo(4.6f, 9.6f)
            horizontalLineTo(6.1f)
            arcTo(0.8f, 0.8f, 0f, false, true, 6.9f, 10.4f)
            verticalLineTo(13.8f)
            arcTo(0.8f, 0.8f, 0f, false, true, 6.1f, 14.6f)
            horizontalLineTo(4.6f)
            arcTo(1.6f, 1.6f, 0f, false, true, 3.0f, 13.0f)
            verticalLineTo(11.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 4.6f, 9.6f)
            close()
        }

        // Right earcup
        path(fill = fill) {
            moveTo(17.9f, 9.6f)
            horizontalLineTo(19.4f)
            arcTo(1.6f, 1.6f, 0f, false, true, 21.0f, 11.2f)
            verticalLineTo(13.0f)
            arcTo(1.6f, 1.6f, 0f, false, true, 19.4f, 14.6f)
            horizontalLineTo(17.9f)
            arcTo(0.8f, 0.8f, 0f, false, true, 17.1f, 13.8f)
            verticalLineTo(10.4f)
            arcTo(0.8f, 0.8f, 0f, false, true, 17.9f, 9.6f)
            close()
        }

        // Person head (circle centered at 12, 11.3, radius 3.6)
        path(fill = fill) {
            moveTo(12.0f, 7.7f)
            arcTo(3.6f, 3.6f, 0f, true, true, 11.99f, 7.7f)
            close()
        }

        // Person shoulders silhouette
        path(fill = fill) {
            moveTo(5.2f, 20.8f)
            curveTo(5.2f, 17.4f, 8.1f, 15.8f, 12.0f, 15.8f)
            curveTo(15.9f, 15.8f, 18.8f, 17.4f, 18.8f, 20.8f)
            arcTo(0.8f, 0.8f, 0f, false, true, 18.0f, 21.6f)
            horizontalLineTo(6.0f)
            arcTo(0.8f, 0.8f, 0f, false, true, 5.2f, 20.8f)
            close()
        }
    }.build()
}
