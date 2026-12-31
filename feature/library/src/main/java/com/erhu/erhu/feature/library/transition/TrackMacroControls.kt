package com.erhu.erhu.feature.library.transition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.WaveformLoad
import com.erhu.erhu.feature.library.formatTimestamp

/**
 * Empty track slot rendered directly inside Transition Studio when opened from the sidebar:
 * shows a Search icon in place of the album cover so tapping immediately loads a track.
 */
@Composable
internal fun EmptyTrackSlotCard(
    roleLabel: String,
    placeholderText: String,
    onPickTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onPickTrack,
                )
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = placeholderText,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(roleLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                placeholderText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Track header + full-track macro overview waveform scrubber + fine nudges + Solo + BPM controls.
 * Dragging the macro scrubber updates cue smoothly and only re-decodes waveforms on release.
 */
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun TrackMacroCard(
    track: StudioTrack,
    role: TransitionRole,
    roleLabel: String,
    cueLabel: String?,
    cueTrackMs: Long,
    windowStartTrackMs: Long,
    windowEndTrackMs: Long,
    overview: WaveformLoad,
    bpm: Int?,
    detectingBpm: Boolean,
    isSoloing: Boolean,
    onDragCueStart: () -> Unit,
    onDragCue: (Long) -> Unit,
    onDragCueEnd: () -> Unit,
    onJumpCue: (Long) -> Unit,
    onNudgeCue: (Long) -> Unit,
    onToggleSolo: () -> Unit,
    onDetectBpm: () -> Unit,
    onReplaceTrack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val durationMs = track.song.durationMs.coerceAtLeast(1L)
    val canDetectBpm = track.song.uri.isNotBlank() || !track.song.filePath.isNullOrBlank()
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (onReplaceTrack != null) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onReplaceTrack,
                                )
                            } else {
                                Modifier
                            },
                        ),
            ) {
                SongArtwork(track.song, modifier = Modifier.size(54.dp), contentDescription = null)
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        track.song.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .weight(1f, fill = false)
                                .then(
                                    if (onReplaceTrack != null) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onReplaceTrack,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                    )
                    if (bpm != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                "$bpm BPM",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else if (detectingBpm) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
                    } else if (canDetectBpm) {
                        Surface(
                            onClick = onDetectBpm,
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                "BPM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    track.song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(roleLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    cueLabel ?: formatTimestamp(cueTrackMs, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = onToggleSolo,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Default.Headphones,
                    contentDescription = if (isSoloing) "Unsolo $roleLabel" else "Solo $roleLabel",
                    tint = if (isSoloing) AutomationColors.volume else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Full-track overview waveform scrubber (shows the entire song's waveform)
        FullTrackOverviewBar(
            overview = overview,
            durationMs = durationMs,
            windowStartMs = windowStartTrackMs,
            windowEndMs = windowEndTrackMs,
            cueMs = cueTrackMs,
            isOutgoing = role == TransitionRole.OUTGOING,
            onDragStart = onDragCueStart,
            onDragTrackMs = onDragCue,
            onDragEnd = onDragCueEnd,
            onTapTrackMs = onJumpCue,
        )

        // Compact fine nudge row
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            NudgeChip("−1s") { onNudgeCue(-1_000L) }
            NudgeChip("−100ms") { onNudgeCue(-100L) }
            NudgeChip("+100ms") { onNudgeCue(100L) }
            NudgeChip("+1s") { onNudgeCue(1_000L) }
            Spacer(Modifier.weight(1f))
            Text(
                "${formatTimestamp(cueTrackMs, locale)} / ${formatTimestamp(durationMs, locale)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NudgeChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(PaddingValues(horizontal = 10.dp, vertical = 5.dp)),
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun FullTrackOverviewBar(
    overview: WaveformLoad,
    durationMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
    cueMs: Long,
    isOutgoing: Boolean,
    onDragStart: () -> Unit,
    onDragTrackMs: (Long) -> Unit,
    onDragEnd: () -> Unit,
    onTapTrackMs: (Long) -> Unit,
) {
    val unplayedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    val playedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val windowColor = AutomationColors.volume.copy(alpha = 0.28f)
    val cueColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragTrackMs by rememberUpdatedState(onDragTrackMs)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnTapTrackMs by rememberUpdatedState(onTapTrackMs)

    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        currentOnTapTrackMs((frac * durationMs).toLong())
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { currentOnDragStart() },
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragEnd() },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            currentOnDragTrackMs((frac * durationMs).toLong())
                        },
                    )
                },
    ) {
        drawRoundRect(bgColor, cornerRadius = CornerRadius(14f, 14f))
        val w = size.width
        val h = size.height
        val mid = h / 2f
        val startX = (windowStartMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
        val endX = (windowEndMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
        val cueX = (cueMs.toFloat() / durationMs).coerceIn(0f, 1f) * w

        // Highlight active transition window
        drawRect(windowColor, topLeft = Offset(startX, 0f), size = Size((endX - startX).coerceAtLeast(4f), h))

        // Full-track waveform bars
        val levels = (overview as? WaveformLoad.Ready)?.waveform?.levels
        if (levels != null && levels.isNotEmpty()) {
            val targetBars = 140
            val step = (levels.size / targetBars).coerceAtLeast(1)
            val barCount = (levels.size + step - 1) / step
            val barW = (w / barCount.coerceAtLeast(1)).coerceAtLeast(1.8f)
            var i = 0
            while (i < levels.size) {
                var peak = 0f
                val endIdx = minOf(levels.size, i + step)
                for (j in i until endIdx) if (levels[j] > peak) peak = levels[j]
                val frac = i.toFloat() / levels.size
                val x = frac * w
                val amp = peak.coerceIn(0.06f, 1f) * (h * 0.44f)
                val inPlayed = if (isOutgoing) x <= cueX else x >= cueX
                drawLine(
                    color = if (inPlayed) playedColor else unplayedColor,
                    start = Offset(x, mid - amp),
                    end = Offset(x, mid + amp),
                    strokeWidth = barW * 0.72f,
                )
                i += step
            }
        } else {
            val isLoading = overview is WaveformLoad.Loading
            drawLine(
                color = if (isLoading) playedColor.copy(alpha = 0.45f) else unplayedColor,
                start = Offset(0f, mid),
                end = Offset(w, mid),
                strokeWidth = if (isLoading) 3f else 2f,
                pathEffect = if (isLoading) OVERVIEW_LOADING_DASH else null,
            )
        }

        // Bold cue handle line
        drawLine(cueColor, Offset(cueX, 0f), Offset(cueX, h), strokeWidth = 5f)
    }
}

private val OVERVIEW_LOADING_DASH = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
