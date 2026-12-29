package com.erhu.erhu.feature.settings.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Minimal slider matching Theme Settings (12dp circle thumb + 4dp rounded-cap track).
 *
 * When [centerOrigin] is true (used strictly for the Left / right audio balance slider),
 * the active track grows outward from the center instead of from the start edge, leaving
 * no active color when centered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    centerOrigin: Boolean = false,
) {
    val activeColor = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f)
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f

    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).background(activeColor, CircleShape))
            }
        },
        track = { state ->
            val fraction = ((state.value - valueRange.start) / span).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2f
                    drawLine(inactiveColor, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                    val thumbX = if (rtl) size.width * (1f - fraction) else size.width * fraction
                    val startX = if (centerOrigin) size.width / 2f else if (rtl) size.width else 0f
                    if (!centerOrigin || abs(thumbX - startX) > 0.5f) {
                        drawLine(activeColor, Offset(startX, y), Offset(thumbX, y), size.height, StrokeCap.Round)
                    }
                }
            }
        },
    )
}
