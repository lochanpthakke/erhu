package com.erhu.erhu.feature.library

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.erhu.erhu.core.designsystem.theme.polishedSurface
import kotlinx.coroutines.launch

/** Opaque polished backing: artwork and text never share a filtered backdrop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueGlossSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val surface = Color(0xFF111111)
    val scheme =
        MaterialTheme.colorScheme.copy(
            surface = surface,
            surfaceContainer = Color(0xFF1B1B1B),
            surfaceContainerHigh = Color(0xFF232323),
            onSurface = Color(0xFFF2F3F5),
            onSurfaceVariant = Color(0xFFBAC0C8),
            outline = Color(0xFF737A84),
            outlineVariant = Color(0xFF3C424B),
        )
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    MaterialTheme(colorScheme = scheme) {
        if (isLandscape) {
            LandscapeInWindowQueueSheet(
                shape = shape,
                onDismissRequest = onDismissRequest,
                content = content,
            )
        } else {
            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                sheetState = sheetState,
                shape = shape,
                containerColor = Color.Transparent,
                contentColor = scheme.onSurface,
                tonalElevation = 0.dp,
                scrimColor = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.polishedSurface(shape),
                content = content,
            )
        }
    }
}

/**
 * In-window bottom sheet for landscape mode: avoids creating a separate Dialog window that breaks
 * immersive mode and stalls WindowManager with status-bar insets relayouts.
 */
@Composable
private fun LandscapeInWindowQueueSheet(
    shape: RoundedCornerShape,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val progress = remember { Animatable(0f) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }

    fun dismiss() {
        scope.launch {
            progress.animateTo(0f, animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing))
            onDismissRequest()
        }
    }

    BackHandler(onBack = ::dismiss)

    Box(modifier = Modifier.fillMaxSize().zIndex(10f)) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value }
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::dismiss,
                    ),
        )
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f)
                        .graphicsLayer {
                            translationY = ((1f - progress.value) * size.height + dragOffset).coerceAtLeast(0f)
                        }.clip(shape)
                        .polishedSurface(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (dragOffset > dismissThresholdPx) {
                                            dismiss()
                                        } else {
                                            dragOffset = 0f
                                        }
                                    },
                                    onDragCancel = { dragOffset = 0f },
                                ) { _, dragAmount ->
                                    dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                                }
                            }.padding(top = 12.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                    )
                }
                content()
            }
        }
    }
}
