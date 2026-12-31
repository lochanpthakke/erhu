package com.erhu.erhu.feature.library.transition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.erhu.erhu.core.designsystem.component.MinimalSlider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.AutomationCurve
import com.erhu.erhu.core.model.TempoMath
import com.erhu.erhu.core.model.TrackAutomation
import com.erhu.erhu.core.model.TrackFilterType
import com.erhu.erhu.core.model.TransitionCurve
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.model.VolumeCurve
import kotlin.math.roundToInt

/**
 * Non-blocking per-track inline tray rendered inside the editor below the timeline.
 * Every control here modifies ONLY [role]'s independent [TrackAutomation] rack!
 */
@Composable
@Suppress("LongParameterList")
internal fun TransitionOptionsInlineTray(
    viewModel: TransitionStudioViewModel,
    draft: EditorDraft,
    role: TransitionRole,
    section: EditorSection,
    thisBpm: Int?,
    otherBpm: Int?,
    onDismiss: () -> Unit,
) {
    val track = (draft.shown ?: draft.editBase()).effectiveTrack(role)
    val trackLabel = if (role == TransitionRole.OUTGOING) "Track 1 · Outgoing" else "Track 2 · Incoming"
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(trackLabel, style = MaterialTheme.typography.labelMedium, color = section.color)
            when (section) {
                EditorSection.VOLUME -> TrackVolumePage(role, viewModel)
                EditorSection.EQ -> TrackEqPage(role, track, viewModel)
                EditorSection.FILTER -> TrackFilterPage(role, track, viewModel)
                EditorSection.TEMPO -> TrackTempoPage(role, track, thisBpm, otherBpm, viewModel)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackVolumePage(
    role: TransitionRole,
    viewModel: TransitionStudioViewModel,
) {
    SheetTitle(EditorSection.VOLUME)
    HorizontalDivider()
    val presets: List<Pair<String, VolumeCurve>> =
        if (role == TransitionRole.OUTGOING) {
            listOf(
                "Smooth Fade Out" to VolumeCurve.sampled(TransitionCurve.EQUAL_POWER, TransitionRole.OUTGOING),
                "Linear Fade Out" to VolumeCurve.of(0f to 1f, 1f to 0f),
                "Hold Full & Cut" to VolumeCurve.of(0f to 1f, 0.96f to 1f, 1f to 0f),
                "Late Drop" to VolumeCurve.of(0f to 1f, 0.65f to 0.95f, 1f to 0f),
                "Center Cut" to VolumeCurve.of(0f to 1f, 0.48f to 1f, 0.52f to 0f, 1f to 0f),
                "Quick Exit" to VolumeCurve.of(0f to 1f, 0.4f to 0f, 1f to 0f),
            )
        } else {
            listOf(
                "Smooth Fade In" to VolumeCurve.sampled(TransitionCurve.EQUAL_POWER, TransitionRole.INCOMING),
                "Linear Fade In" to VolumeCurve.of(0f to 0f, 1f to 1f),
                "Full Overlap" to VolumeCurve.of(0f to 0f, 0.04f to 1f, 1f to 1f),
                "Early Rise" to VolumeCurve.of(0f to 0f, 0.35f to 0.9f, 1f to 1f),
                "Center Cut" to VolumeCurve.of(0f to 0f, 0.48f to 0f, 0.52f to 1f, 1f to 1f),
                "Instant In" to VolumeCurve.of(0f to 1f, 1f to 1f),
            )
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.padding(top = Spacing.sm),
    ) {
        presets.forEach { (label, curve) ->
            Surface(
                onClick = { viewModel.setTrackVolumeCurve(role, curve) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
    Text(
        "Drag the highlighted blue handles on the timeline to shape this track's volume independently.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.sm),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackEqPage(
    role: TransitionRole,
    track: TrackAutomation,
    viewModel: TransitionStudioViewModel,
) {
    SheetTitle(EditorSection.EQ)
    HorizontalDivider()
    val bassPresets: List<Pair<String, AutomationCurve?>> =
        listOf(
            "No Bass Cut" to null,
            "Cut at Start" to TrackAutomation.defaultBassCutCurve(role, 0.15f),
            "Cut at Center" to TrackAutomation.defaultBassCutCurve(role, 0.5f),
            "Cut at End" to TrackAutomation.defaultBassCutCurve(role, 0.85f),
            "Full Bass Cut" to AutomationCurve.of(0f to 1f, 1f to 1f),
        )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.padding(top = Spacing.sm),
    ) {
        bassPresets.forEach { (label, curve) ->
            val selected = (curve == null && !track.hasBassCut) || (curve != null && curve == track.bassCutCurve)
            Surface(
                onClick = { viewModel.setTrackBassCutCurve(role, curve) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) AutomationColors.eq.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
    Text(
        "Drag the highlighted yellow curve handles to draw exact bass cuts for this track alone.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Spacing.sm),
    )
    HorizontalDivider()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Mid / Vocal Duck", style = MaterialTheme.typography.titleMedium)
            Text(
                "Dips vocals (~1.2 kHz) on this track so two singers don't clash.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = track.midDuck,
            onCheckedChange = { viewModel.setTrackMidDuck(role, it) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackFilterPage(
    role: TransitionRole,
    track: TrackAutomation,
    viewModel: TransitionStudioViewModel,
) {
    SheetTitle(EditorSection.FILTER)
    HorizontalDivider()
    TrackFilterType.entries.forEach { type ->
        OptionRow(type.label, selected = track.filterType == type) {
            viewModel.setTrackFilter(role, type)
        }
    }
    if (track.filterType != TrackFilterType.NONE) {
        Text(
            "Drag the highlighted pink curve handles to control where the filter opens or closes on this track.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Spacing.xs),
        )
    }
    HorizontalDivider(modifier = Modifier.padding(top = Spacing.xs))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Echo Out (Delay Tail)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Warm feedback echo tail on this track — great for mixing different tempos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = track.echoOut,
            onCheckedChange = { enabled -> viewModel.setTrackEcho(role, enabled) },
        )
    }
    if (track.echoOut) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.padding(top = Spacing.xs),
        ) {
            listOf(200, 300, 350, 450, 600).forEach { delayMs ->
                val selected = track.echoDelayMs == delayMs
                Surface(
                    onClick = { viewModel.setTrackEcho(role, true, delayMs) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        "${delayMs}ms",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
@Suppress("LongMethod")
private fun TrackTempoPage(
    role: TransitionRole,
    track: TrackAutomation,
    thisBpm: Int?,
    otherBpm: Int?,
    viewModel: TransitionStudioViewModel,
) {
    SheetTitle(EditorSection.TEMPO)
    HorizontalDivider()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tempo Automation Curve", style = MaterialTheme.typography.titleMedium)
            val curve = track.tempoCurve
            val desc =
                if (curve != null) {
                    val s = curve.valueAt(0f)
                    val e = curve.valueAt(1f)
                    if (thisBpm != null) {
                        "${(thisBpm * s).roundToInt()} BPM → ${(thisBpm * e).roundToInt()} BPM"
                    } else {
                        "${"%.2f".format(s)}× → ${"%.2f".format(e)}×"
                    }
                } else {
                    "Off — track plays at native speed (1.0×)"
                }
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = track.tempoCurve != null,
            onCheckedChange = { enabled ->
                if (enabled) {
                    val initial =
                        if (thisBpm != null && otherBpm != null && thisBpm != otherBpm) {
                            TempoMath.matchBpmCurve(thisBpm, otherBpm, role)
                        } else {
                            AutomationCurve.of(0f to 1f, 0.5f to 1f, 1f to 1f)
                        }
                    viewModel.setTrackTempoCurve(role, initial)
                } else {
                    viewModel.setTrackTempoCurve(role, null)
                }
            },
        )
    }

    if (thisBpm != null && otherBpm != null && thisBpm != otherBpm) {
        val otherLabel = if (role == TransitionRole.OUTGOING) "Track 2 ($otherBpm BPM)" else "Track 1 ($otherBpm BPM)"
        Button(
            onClick = { viewModel.matchTrackTempoToOther(role, thisBpm, otherBpm) },
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        ) {
            Text("Match $otherLabel")
        }
    }

    if (track.tempoCurve != null) {
        val targetRatio =
            if (thisBpm != null && otherBpm != null) {
                (otherBpm.toFloat() / thisBpm).coerceIn(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO)
            } else {
                0.85f
            }
        val shapes: List<Pair<String, AutomationCurve>> =
            if (role == TransitionRole.OUTGOING) {
                listOf(
                    "Smooth Ramp" to AutomationCurve.of(0f to 1f, 0.2f to 1f, 0.85f to targetRatio, 1f to targetRatio),
                    "Late Slowdown" to AutomationCurve.of(0f to 1f, 0.55f to 1f, 1f to targetRatio),
                    "Vinyl Brake" to AutomationCurve.of(0f to 1f, 0.5f to 0.9f, 1f to 0.5f),
                    "Flat 1.0×" to AutomationCurve.of(0f to 1f, 1f to 1f),
                )
            } else {
                listOf(
                    "Match & Settle" to AutomationCurve.of(0f to targetRatio, 0.15f to targetRatio, 0.8f to 1f, 1f to 1f),
                    "Quick Settle" to AutomationCurve.of(0f to targetRatio, 0.45f to 1f, 1f to 1f),
                    "Flat 1.0×" to AutomationCurve.of(0f to 1f, 1f to 1f),
                )
            }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.padding(top = Spacing.xs),
        ) {
            shapes.forEach { (label, curve) ->
                Surface(
                    onClick = { viewModel.setTrackTempoCurve(role, curve) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Key Lock (Preserve Pitch)", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (track.keyLock) "Keeps vocals in key while tempo changes" else "Vinyl mode: pitch drops as track slows",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = track.keyLock,
                onCheckedChange = { viewModel.setTrackKeyLock(role, it) },
            )
        }
        Text(
            if (role == TransitionRole.INCOMING) {
                "Drag the emerald curve points (center line = native speed). Incoming always settles to 1.0× at the end."
            } else {
                "Drag the emerald curve points to control exactly where and how much this track slows down or speeds up."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(vertical = Spacing.sm),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = stringResource(R.string.transition_cd_selected),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Non-blocking inline duration picker with seconds presets, BPM beat-locked chips, and fine slider. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DurationInlineTray(
    durationMs: Int,
    bpm: Int?,
    onDuration: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (bpm != null) {
                val beatPresets = remember(bpm) { BeatGridHelper.beatDurationPresetsMs(bpm) }
                Text("Beat-locked ($bpm BPM)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    beatPresets.forEach { (label, ms) ->
                        val selected = kotlin.math.abs(ms - durationMs) <= TransitionSpec.DURATION_STEP_MS
                        Surface(
                            onClick = { onDuration(ms) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(
                                "$label · ${localizedDurationLabel(ms)}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            Text("Seconds", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TransitionSpec.DURATION_PRESETS_MS.forEach { ms ->
                    val selected = ms == durationMs
                    val chipText = if (ms <= 50) "Cut" else localizedDurationLabel(ms)
                    Surface(
                        onClick = { onDuration(ms) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surface,
                        contentColor = if (selected) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(width = 72.dp, height = 40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(chipText, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            var custom by remember(durationMs) { mutableFloatStateOf(durationMs.toFloat()) }
            Text(
                stringResource(
                    R.string.transition_duration_custom,
                    localizedDurationLabel(TransitionSpec.clampDuration(custom.roundToInt())),
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            MinimalSlider(
                value = custom,
                onValueChange = { custom = it },
                onValueChangeFinished = { onDuration(custom.roundToInt()) },
                valueRange = TransitionSpec.MIN_DURATION_MS.toFloat()..TransitionSpec.MAX_DURATION_MS.toFloat(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.transition_duration_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Spacing.sm))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
            }
        }
    }
}
