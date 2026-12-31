package com.erhu.erhu.feature.library.transition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.GlassFloatingPanel
import com.erhu.erhu.core.designsystem.component.SearchField
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.GlassLevel
import com.erhu.erhu.core.designsystem.theme.glassPanel
import com.erhu.erhu.core.model.CollectionKind
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.playback.transition.PreviewState
import com.erhu.erhu.feature.library.formatTimestamp

private enum class PickerSlot { OUTGOING, INCOMING }

/**
 * Direct Transition Studio interface reachable from the main sidebar.
 * Opens straight into the editor layout: Outgoing & Incoming slots start empty with a Search icon
 * in place of the album cover; tapping either loads a song immediately into the live editor.
 * Saved standalone transitions & global settings live in the top-bar "Saved" sheet.
 */
@Composable
@Suppress("LongMethod")
fun StandaloneTransitionStudioScreen(
    viewModel: TransitionStudioViewModel,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by viewModel.config.collectAsState()
    val allSongs by viewModel.allSongs.collectAsState()
    val savedPairs by viewModel.savedSongPairs.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val previewState by viewModel.previewState.collectAsState()
    val previewingKey by viewModel.previewingKey.collectAsState()
    val detectedBpms by viewModel.detectedBpms.collectAsState()

    var outgoingSong by remember { mutableStateOf<Song?>(null) }
    var incomingSong by remember { mutableStateOf<Song?>(null) }
    var pickingSlot by remember { mutableStateOf<PickerSlot?>(null) }
    var showSavedSheet by remember { mutableStateOf(false) }

    // Whenever both tracks are selected, open them directly inside the live TransitionEditorScreen!
    LaunchedEffect(outgoingSong?.id, incomingSong?.id) {
        val from = outgoingSong
        val to = incomingSong
        if (from != null && to != null) {
            val currentTarget = draft?.target as? EditorTarget.SongPair
            if (currentTarget?.from?.id != from.id || currentTarget.to.id != to.id) {
                viewModel.openSongPairEditor(from, to)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPreview() }
    }

    val activeDraft = draft
    if (activeDraft != null && outgoingSong != null && incomingSong != null) {
        TransitionEditorScreen(
            viewModel = viewModel,
            draft = activeDraft,
            collectionKind = CollectionKind.PLAYLIST,
            modifier = modifier,
            onOpenDrawer = onOpenDrawer,
            onPickOutgoing = { pickingSlot = PickerSlot.OUTGOING },
            onPickIncoming = { pickingSlot = PickerSlot.INCOMING },
            savedCount = savedPairs.size,
            onOpenSaved = { showSavedSheet = true },
        )
    } else {
        // Empty direct editor shell: exact same layout with Search icons in place of album covers
        EmptyDirectEditorShell(
            outgoing = outgoingSong,
            incoming = incomingSong,
            detectedBpms = detectedBpms,
            savedCount = savedPairs.size,
            onOpenDrawer = onOpenDrawer,
            onOpenSaved = { showSavedSheet = true },
            onPickOutgoing = { pickingSlot = PickerSlot.OUTGOING },
            onPickIncoming = { pickingSlot = PickerSlot.INCOMING },
            modifier = modifier,
        )
    }

    pickingSlot?.let { slot ->
        TrackSearchPickerDialog(
            title = if (slot == PickerSlot.OUTGOING) "Select Outgoing Track" else "Select Incoming Track",
            songs = allSongs,
            detectedBpms = detectedBpms,
            onSelect = { song ->
                if (slot == PickerSlot.OUTGOING) outgoingSong = song else incomingSong = song
                pickingSlot = null
            },
            onDismiss = { pickingSlot = null },
        )
    }

    if (showSavedSheet) {
        SavedTransitionsSheet(
            savedPairs = savedPairs,
            masterEnabled = config.global.masterEnabled,
            detectedBpms = detectedBpms,
            previewState = previewState,
            previewingKey = previewingKey,
            onToggleMaster = viewModel::setMasterEnabled,
            onLoadPair = { item ->
                outgoingSong = item.from
                incomingSong = item.to
                viewModel.openSongPairEditor(item.from, item.to)
                showSavedSheet = false
            },
            onPreview = { item -> viewModel.toggleListPreview(item.key.key, item.from, item.to, item.spec) },
            onQueue = { item ->
                viewModel.queuePair(item.from, item.to)
                showSavedSheet = false
            },
            onDelete = { item -> viewModel.deleteSongPair(item.key) },
            onDismiss = { showSavedSheet = false },
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun EmptyDirectEditorShell(
    outgoing: Song?,
    incoming: Song?,
    detectedBpms: Map<Long, Int>,
    savedCount: Int,
    onOpenDrawer: () -> Unit,
    onOpenSaved: () -> Unit,
    onPickOutgoing: () -> Unit,
    onPickIncoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Same top bar structure as TransitionEditorScreen
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(Icons.Default.Menu, contentDescription = "Open menu")
            }
            Surface(
                onClick = onOpenSaved,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    if (savedCount > 0) "Saved ($savedCount)" else "Saved",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {},
                enabled = false,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.padding(end = Spacing.xs),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }

        // Outgoing track slot (Search icon in place of album cover when empty)
        if (outgoing != null) {
            SelectedSingleTrackRow(
                song = outgoing,
                roleLabel = stringResource(R.string.transition_role_outgoing),
                bpm = detectedBpms[outgoing.id] ?: outgoing.bpm,
                durationText = formatTimestamp(outgoing.durationMs, locale),
                onClick = onPickOutgoing,
            )
        } else {
            EmptyTrackSlotCard(
                roleLabel = stringResource(R.string.transition_role_outgoing),
                placeholderText = "Search outgoing track…",
                onPickTrack = onPickOutgoing,
            )
        }

        // Center transition pill preview shell
        val pillShape = RoundedCornerShape(22.dp)
        val fallback = if (ErhuGlass.isActive) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().height(360.dp).padding(vertical = Spacing.sm),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .fillMaxWidth(0.62f)
                        .height(340.dp)
                        .glassPanel(pillShape, level = GlassLevel.Medium, elevated = false, backdrop = null)
                        .background(fallback, pillShape),
            ) {
                Text(
                    "Load two tracks to mix",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Incoming track slot (Search icon in place of album cover when empty)
        if (incoming != null) {
            SelectedSingleTrackRow(
                song = incoming,
                roleLabel = stringResource(R.string.transition_role_incoming),
                bpm = detectedBpms[incoming.id] ?: incoming.bpm,
                durationText = formatTimestamp(incoming.durationMs, locale),
                onClick = onPickIncoming,
            )
        } else {
            EmptyTrackSlotCard(
                roleLabel = stringResource(R.string.transition_role_incoming),
                placeholderText = "Search incoming track…",
                onPickTrack = onPickIncoming,
            )
        }
    }
}

@Composable
private fun SelectedSingleTrackRow(
    song: Song,
    roleLabel: String,
    bpm: Int?,
    durationText: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        SongArtwork(song, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentDescription = null)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                buildString {
                    append(song.artist)
                    if (bpm != null) append(" · $bpm BPM")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(roleLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(durationText, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun SavedTransitionsSheet(
    savedPairs: List<SavedSongPair>,
    masterEnabled: Boolean,
    detectedBpms: Map<Long, Int>,
    previewState: PreviewState,
    previewingKey: String?,
    onToggleMaster: (Boolean) -> Unit,
    onLoadPair: (SavedSongPair) -> Unit,
    onPreview: (SavedSongPair) -> Unit,
    onQueue: (SavedSongPair) -> Unit,
    onDelete: (SavedSongPair) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassFloatingPanel(onDismissRequest = onDismiss) {
        Text("Saved Transitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.transition_automatic_crossfades), style = MaterialTheme.typography.titleSmall)
                Text(
                    "Enable saved transitions during playback",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = masterEnabled, onCheckedChange = onToggleMaster)
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm))
        if (savedPairs.isEmpty()) {
            Text(
                "No saved transitions yet. Load two tracks and tap Save.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.md),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(savedPairs, key = { it.key.key }) { item ->
                    val isPlaying = previewingKey == item.key.key && previewState is PreviewState.Playing
                    SavedSongPairCard(
                        item = item,
                        detectedBpms = detectedBpms,
                        isPlaying = isPlaying,
                        onPreview = { onPreview(item) },
                        onEdit = { onLoadPair(item) },
                        onQueue = { onQueue(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun SavedSongPairCard(
    item: SavedSongPair,
    detectedBpms: Map<Long, Int>,
    isPlaying: Boolean,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onQueue: () -> Unit,
    onDelete: () -> Unit,
) {
    val bpmA = detectedBpms[item.from.id] ?: item.from.bpm
    val bpmB = detectedBpms[item.to.id] ?: item.to.bpm
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SongArtwork(item.from, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${item.from.title} → ${item.to.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val bpmPart = if (bpmA != null && bpmB != null) " · $bpmA→$bpmB BPM" else ""
                    Text(
                        "${localizedSpecSummary(item.spec)}$bpmPart",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SongArtwork(item.to, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(onClick = onPreview, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Icon(
                        if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPlaying) "Stop" else "Preview", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onQueue) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Pair", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete transition")
                }
            }
        }
    }
}

@Composable
private fun TrackSearchPickerDialog(
    title: String,
    songs: List<Song>,
    detectedBpms: Map<Long, Int>,
    onSelect: (Song) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val filtered =
        remember(songs, query) {
            val q = query.trim()
            if (q.isEmpty()) {
                songs.take(80)
            } else {
                songs.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }.take(80)
            }
        }
    GlassFloatingPanel(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(Spacing.sm))
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search title, artist, or album…",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Spacing.sm))
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(filtered, key = { it.id }) { song ->
                val bpm = detectedBpms[song.id] ?: song.bpm
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(song) }
                            .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                ) {
                    SongArtwork(song, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(song.artist)
                                append(" · ")
                                append(formatTimestamp(song.durationMs, locale))
                                if (bpm != null) append(" · $bpm BPM")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
internal fun TempoCompatibilityStrip(
    bpmA: Int,
    bpmB: Int,
    modifier: Modifier = Modifier,
) {
    val ratio = bpmB.toDouble() / bpmA.coerceAtLeast(1)
    val (label, containerColor) =
        when {
            kotlin.math.abs(ratio - 1.0) <= 0.04 ->
                "$bpmA → $bpmB BPM · Tight beatmatch" to MaterialTheme.colorScheme.primaryContainer
            kotlin.math.abs(ratio - 2.0) <= 0.06 || kotlin.math.abs(ratio - 0.5) <= 0.04 ->
                "$bpmA → $bpmB BPM · Half/Double-time match" to MaterialTheme.colorScheme.primaryContainer
            kotlin.math.abs(ratio - 1.0) <= 0.09 ->
                "$bpmA → $bpmB BPM · Close tempo (${((ratio - 1.0) * 100).toInt()}%)" to MaterialTheme.colorScheme.secondaryContainer
            else ->
                "$bpmA → $bpmB BPM · Large tempo jump (try Echo/Filter/Cut)" to MaterialTheme.colorScheme.surfaceContainerHigh
        }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
    }
}
