package com.erhu.erhu.feature.library.transition

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.EqMove
import com.erhu.erhu.core.model.TrackFilterType
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.model.VolumeShape
import com.erhu.erhu.core.playback.transition.PreviewState
import com.erhu.erhu.feature.library.formatTimestamp
import kotlin.math.roundToInt

// Building blocks of the transition editor (see TransitionEditorScreen).

/** The editor's independent per-track automation sections. */
internal enum class EditorSection(
    val kind: AutomationKind,
    val color: Color,
) {
    VOLUME(AutomationKind.VOLUME, AutomationColors.volume),
    EQ(AutomationKind.EQ, AutomationColors.eq),
    FILTER(AutomationKind.FILTER, AutomationColors.filter),
    TEMPO(AutomationKind.TEMPO, AutomationColors.tempo),
}

@Composable
internal fun EditorSection.displayTitle(): String =
    when (this) {
        EditorSection.VOLUME -> stringResource(R.string.transition_section_volume)
        EditorSection.EQ -> stringResource(R.string.transition_section_eq)
        EditorSection.FILTER -> stringResource(R.string.transition_section_filter)
        EditorSection.TEMPO -> "Tempo"
    }

@Composable
internal fun TrackRow(
    track: StudioTrack,
    role: String,
    cue: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    ) {
        SongArtwork(track.song, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentDescription = null)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(track.song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                track.song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            cue?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(formatTimestamp(track.song.durationMs), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun PreviewButton(
    state: PreviewState,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = state is PreviewState.Playing
    // Just the symbol, no container: it sits in the gap between the two waveforms.
    PressIconButton(onClick = onToggle, modifier = modifier.size(PREVIEW_TOUCH)) {
        Icon(
            if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
            contentDescription = stringResource(if (playing) R.string.transition_cd_stop_preview else R.string.transition_cd_start_preview),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(PREVIEW_ICON),
        )
    }
}

private val PREVIEW_TOUCH = 56.dp
private val PREVIEW_ICON = 40.dp

@Composable
internal fun DurationPill(
    durationMs: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            Text(localizedDurationLabel(durationMs), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.transition_cd_change_duration))
        }
    }
}

@Composable
internal fun trackSectionValue(
    section: EditorSection,
    spec: TransitionSpec?,
    role: TransitionRole,
    trackBpm: Int?,
): String {
    if (spec == null) return stringResource(R.string.transition_none)
    val track = spec.effectiveTrack(role)
    return when (section) {
        EditorSection.VOLUME -> {
            val vol = track.volumeCurve
            if (vol != null) {
                "Custom (${vol.points.size} pts)"
            } else {
                VolumeShape.of(spec)?.labelRes()?.let { stringResource(it) } ?: stringResource(R.string.transition_custom_curve)
            }
        }
        EditorSection.EQ -> {
            val parts =
                buildList {
                    if (track.hasBassCut) add("Bass curve")
                    if (track.midDuck) add("Mid duck")
                }
            if (parts.isEmpty()) stringResource(R.string.transition_none) else parts.joinToString(" · ")
        }
        EditorSection.FILTER -> {
            val parts =
                buildList {
                    if (track.filterType != TrackFilterType.NONE) add(track.filterType.label)
                    if (track.echoOut) add("Echo ${track.echoDelayMs}ms")
                }
            if (parts.isEmpty()) stringResource(R.string.transition_none) else parts.joinToString(" · ")
        }
        EditorSection.TEMPO -> {
            val curve = track.tempoCurve ?: return "Normal (1.0×)"
            val startR = curve.valueAt(0f)
            val endR = curve.valueAt(1f)
            if (trackBpm != null) {
                "${(trackBpm * startR).roundToInt()} → ${(trackBpm * endR).roundToInt()} BPM"
            } else {
                "${"%.2f".format(startR)}× → ${"%.2f".format(endR)}×"
            }
        }
    }
}

@Composable
internal fun SectionRow(
    section: EditorSection,
    value: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val title = section.displayTitle()
    val clickLabel = stringResource(R.string.transition_cd_change_section, title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (highlighted) section.color.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(onClickLabel = clickLabel, onClick = onClick)
                .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
    ) {
        ColorBar(if (highlighted) section.color else AutomationColors.inactiveCurve.copy(alpha = 0.6f))
        Spacer(Modifier.width(Spacing.md))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
        )
        Spacer(Modifier.width(Spacing.lg))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = if (highlighted) section.color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Effects, looping and beatmatching are listed so their absence is clear, never offered as working. */
@Composable
internal fun SectionRowUnavailable() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.lg),
    ) {
        ColorBar(AutomationColors.unavailable)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.transition_unavailable_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.transition_unavailable_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ColorBar(color: Color) {
    Box(
        Modifier
            .size(width = 4.dp, height = 22.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color),
    )
}

/** Bold section title used by the option sheet pages, with an optional action on the right. */
@Composable
internal fun SheetTitle(
    section: EditorSection,
    action: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm)) {
        ColorBar(section.color)
        Spacer(Modifier.width(Spacing.md))
        Text(
            section.displayTitle(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}
