package com.erhu.erhu.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private const val DEFAULT_SCROLL_STEP_DP = 160
private const val SCROLL_ANIM_MS = 380
private const val FADE_ANIM_MS = 180
private const val NUDGE_UP_MS = 240
private const val NUDGE_DOWN_MS = 280
private const val NUDGE_DISTANCE_DP = 3
private const val FADE_ALPHA_BASE = 0.85f
private const val ARROW_ALPHA = 0.90f

/**
 * Wraps vertically scrollable content with a soft bottom edge fade and a minimal floating downward
 * chevron whenever more items remain below the fold. Tapping the chevron smoothly scrolls down.
 */
@Composable
fun ScrollMoreContainer(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    fadeHeight: Dp = 40.dp,
    scrollStep: Dp = DEFAULT_SCROLL_STEP_DP.dp,
    contentModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { scrollStep.toPx() }
    Box(modifier = modifier) {
        Column(
            modifier = contentModifier.verticalScroll(scrollState),
            content = content,
        )
        ScrollMoreOverlay(
            canScrollMore = scrollState.canScrollForward,
            onScrollMore = {
                scope.launch {
                    scrollState.animateScrollBy(
                        value = stepPx,
                        animationSpec = tween(durationMillis = SCROLL_ANIM_MS, easing = FastOutSlowInEasing),
                    )
                }
            },
            fadeColor = fadeColor,
            fadeHeight = fadeHeight,
        )
    }
}

/**
 * Low-level overlay drawn at the bottom center of a [Box] (e.g. for [LazyColumn] or custom
 * scrollable layouts) to indicate additional content below with a minimal downward chevron.
 */
@Composable
fun BoxScope.ScrollMoreOverlay(
    canScrollMore: Boolean,
    onScrollMore: () -> Unit,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    fadeHeight: Dp = 40.dp,
) {
    val visibility by animateFloatAsState(
        targetValue = if (canScrollMore) 1f else 0f,
        animationSpec = tween(durationMillis = FADE_ANIM_MS),
        label = "ScrollMoreVisibility",
    )
    if (visibility <= 0.01f && !canScrollMore) return

    val nudgePx = remember { Animatable(0f) }
    val maxNudgePx = with(LocalDensity.current) { NUDGE_DISTANCE_DP.dp.toPx() }
    LaunchedEffect(canScrollMore) {
        if (canScrollMore) {
            nudgePx.animateTo(maxNudgePx, tween(durationMillis = NUDGE_DOWN_MS))
            nudgePx.animateTo(0f, tween(durationMillis = NUDGE_UP_MS))
        } else {
            nudgePx.snapTo(0f)
        }
    }

    Box(
        modifier =
            modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(fadeHeight)
                .graphicsLayer { alpha = visibility }
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to fadeColor.copy(alpha = fadeColor.alpha * FADE_ALPHA_BASE),
                    ),
                ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier =
                Modifier
                    .padding(bottom = 2.dp)
                    .graphicsLayer { translationY = nudgePx.value }
                    .width(56.dp)
                    .height(26.dp)
                    .clickable(
                        enabled = canScrollMore,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onScrollMore,
                    ).semantics { contentDescription = "More options below" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = ARROW_ALPHA),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
