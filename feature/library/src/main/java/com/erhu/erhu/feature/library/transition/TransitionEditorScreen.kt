package com.erhu.erhu.feature.library.transition

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.animateScrollBy
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.designsystem.component.GlassAlertDialog
import com.erhu.erhu.core.designsystem.component.GlassMenu
import com.erhu.erhu.core.designsystem.component.GlassMenuAnchor
import com.erhu.erhu.core.designsystem.component.GlassMenuItem
import com.erhu.erhu.core.designsystem.component.ScrollMoreOverlay
import com.erhu.erhu.core.designsystem.component.glassMenuTrigger
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.GlassLevel
import com.erhu.erhu.core.designsystem.theme.glassPanel
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.CollectionKind
import com.erhu.erhu.core.model.TransitionCurve
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.playback.transition.PreviewState
import com.erhu.erhu.feature.library.formatTimestamp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The DJ transition editor for a collection pair, standalone song pair, collection default, or
 * global default: full-track macro cue scrubbers, large 3-band waveform pill with BPM-synced
 * 1st & 3rd beat grid lines, movable DAW playhead cursor, explicit Align/Volume/EQ tools,
 * Loop & Solo preview, smart silence trim & kick snap, non-blocking inline trays, and a scroll-more arrow.
 */
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
internal fun TransitionEditorScreen(
    viewModel: TransitionStudioViewModel,
    draft: EditorDraft,
    collectionKind: CollectionKind,
    modifier: Modifier = Modifier,
    onOpenDrawer: (() -> Unit)? = null,
    onPickOutgoing: (() -> Unit)? = null,
    onPickIncoming: (() -> Unit)? = null,
    savedCount: Int = 0,
    onOpenSaved: (() -> Unit)? = null,
    onSaveComplete: (() -> Unit)? = null,
) {
    val waves by viewModel.pairWaveforms.collectAsState()
    val overviews by viewModel.overviewWaveforms.collectAsState()
    val preview by viewModel.previewState.collectAsState()
    val previewLooping by viewModel.previewLooping.collectAsState()
    val detectedBpms by viewModel.detectedBpms.collectAsState()
    val detectingBpmIds by viewModel.detectingBpmIds.collectAsState()

    var openSection by remember { mutableStateOf<EditorSection?>(null) }
    var durationTrayOpen by remember { mutableStateOf(false) }
    var precisionEditor by remember(draft.target) { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var selectedCurve by remember(draft.target) { mutableStateOf(SelectedCurve(TransitionRole.OUTGOING, AutomationKind.VOLUME)) }
    var zoom by remember(draft.target) { mutableFloatStateOf(1f) }
    var showBeatGrid by remember { mutableStateOf(true) }
    /** Persistent DAW playhead anchor (default: -500 ms right before transition start for instant playback). */
    var playheadAnchorMs by remember(draft.target) { mutableLongStateOf(DEFAULT_PLAYHEAD_ANCHOR_MS) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { 260.dp.toPx() }
    val canScrollMore by remember { derivedStateOf { listState.canScrollForward } }

    val isSidebarDirect = onOpenDrawer != null
    val requestClose: () -> Unit = {
        if (isSidebarDirect) {
            onOpenDrawer?.invoke()
        } else if (draft.isDirty) {
            confirmDiscard = true
        } else {
            viewModel.cancelEditor()
        }
        Unit
    }
    BackHandler(enabled = !isSidebarDirect, onBack = requestClose)

    val pairTracks = draft.target.pairTracks()
    val pairSongs = draft.target.pairSongs()
    val shown = draft.shown
    val base = shown ?: draft.editBase()
    val requestedMs = base.durationMs
    val effectiveMs = pairSongs?.let { (from, to) -> base.effectiveDurationMs(from.durationMs, to.durationMs) } ?: requestedMs

    val outBpm = pairSongs?.first?.let { detectedBpms[it.id] ?: it.bpm }
    val inBpm = pairSongs?.second?.let { detectedBpms[it.id] ?: it.bpm }
    val referenceBpm = outBpm ?: inBpm

    val outGrid =
        remember(waves.outgoing, outBpm, base.outgoingCutMs, effectiveMs, pairSongs?.first?.durationMs) {
            val song = pairSongs?.first ?: return@remember null
            val bpm = outBpm ?: return@remember null
            val anchor = BeatGridHelper.estimateBeatAnchorMs(waves.outgoing, bpm)
            val transitionStartTrackMs = base.outgoingEndMs(song.durationMs) - effectiveMs
            LaneBeatGrid(bpm, anchor, transitionStartTrackMs)
        }
    val inGrid =
        remember(waves.incoming, inBpm, base.incomingStartMs) {
            val bpm = inBpm ?: return@remember null
            val anchor = BeatGridHelper.estimateBeatAnchorMs(waves.incoming, bpm)
            LaneBeatGrid(bpm, anchor, base.incomingStartMs.toLong())
        }

    val loudnessDeltaDb = remember(waves.outgoing, waves.incoming) { BeatGridHelper.loudnessDeltaDb(waves.outgoing, waves.incoming) }
    val playingState = preview as? PreviewState.Playing

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 64.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "bar") {
                EditorTopBar(
                    viewModel = viewModel,
                    draft = draft,
                    collectionKind = collectionKind,
                    onRequestClose = requestClose,
                    onOpenDrawer = onOpenDrawer,
                    savedCount = savedCount,
                    onOpenSaved = onOpenSaved,
                    onSave = {
                        viewModel.save(keepOpen = isSidebarDirect)
                        onSaveComplete?.invoke()
                    },
                )
            }
            pairTracks?.let { (fromTrack, _) ->
                item(key = "out") {
                    val outEnd = base.outgoingEndMs(fromTrack.song.durationMs)
                    val outStart = (outEnd - effectiveMs).coerceAtLeast(0L)
                    TrackMacroCard(
                        track = fromTrack,
                        role = TransitionRole.OUTGOING,
                        roleLabel = stringResource(R.string.transition_role_outgoing),
                        cueLabel = cueLabel(base, fromTrack.song.durationMs, outgoing = true),
                        cueTrackMs = outEnd,
                        windowStartTrackMs = outStart,
                        windowEndTrackMs = outEnd,
                        overview = overviews.outgoing,
                        bpm = outBpm,
                        detectingBpm = fromTrack.song.id in detectingBpmIds,
                        isSoloing = playingState?.soloRole == TransitionRole.OUTGOING,
                        onDragCueStart = viewModel::beginDrag,
                        onDragCue = { viewModel.setCuePosition(TransitionRole.OUTGOING, it, refreshNow = false) },
                        onDragCueEnd = { viewModel.refreshWaveforms() },
                        onJumpCue = { viewModel.setCuePosition(TransitionRole.OUTGOING, it, refreshNow = true) },
                        onNudgeCue = { viewModel.nudgeCue(TransitionRole.OUTGOING, it) },
                        onToggleSolo = { viewModel.toggleSolo(TransitionRole.OUTGOING) },
                        onDetectBpm = { viewModel.detectBpm(fromTrack.song) },
                        onReplaceTrack = onPickOutgoing,
                    )
                }
            }
            if (pairSongs != null && outBpm != null && inBpm != null) {
                item(key = "tempo-compat") {
                    TempoCompatibilityStrip(
                        bpmA = outBpm,
                        bpmB = inBpm,
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = 2.dp),
                    )
                }
            }
            item(key = "tool-strip") {
                TimelineToolBar(
                    selectedCurve = selectedCurve,
                    zoom = zoom,
                    onCycleZoom = {
                        zoom =
                            when {
                                zoom < 1.5f -> 2f
                                zoom < 3f -> 3.5f
                                else -> 1f
                            }
                    },
                    showBeatGrid = showBeatGrid,
                    onToggleBeatGrid = { showBeatGrid = !showBeatGrid },
                )
            }
            item(key = "timeline") {
                val visibleContextMs = contextFor(effectiveMs.coerceAtLeast(1), zoom).toLong()
                val clampedAnchorMs = playheadAnchorMs.coerceIn(-visibleContextMs, effectiveMs.toLong() + visibleContextMs)
                TimelineBlock(
                    viewModel = viewModel,
                    draft = draft,
                    waves = waves,
                    preview = preview,
                    effectiveMs = effectiveMs,
                    requestedMs = requestedMs,
                    playheadAnchorMs = clampedAnchorMs,
                    selectedCurve = selectedCurve,
                    onSelectCurve = { picked ->
                        selectedCurve = picked
                        durationTrayOpen = false
                        openSection = EditorSection.entries.firstOrNull { it.kind == picked.kind }
                    },
                    onMovePlayheadAnchor = { playheadAnchorMs = it },
                    onTogglePreview = {
                        viewModel.togglePreview(
                            startOffsetMs = clampedAnchorMs,
                            visibleContextMs = visibleContextMs,
                        )
                    },
                    onOpenDuration = {
                        openSection = null
                        durationTrayOpen = !durationTrayOpen
                    },
                    zoom = zoom,
                    showBeatGrid = showBeatGrid,
                    outgoingGrid = outGrid,
                    incomingGrid = inGrid,
                )
            }
            if (durationTrayOpen) {
                item(key = "duration-tray") {
                    DurationInlineTray(
                        durationMs = draft.editBase().durationMs,
                        bpm = referenceBpm,
                        onDuration = viewModel::setDuration,
                        onDismiss = { durationTrayOpen = false },
                    )
                }
            }
            item(key = "actions-bar") {
                TimelineQuickActionsBar(
                    draft = draft,
                    preview = preview,
                    looping = previewLooping,
                    requestedMs = requestedMs,
                    effectiveMs = effectiveMs,
                    hasPair = pairSongs != null,
                    loudnessDeltaDb = loudnessDeltaDb,
                    onToggleLoop = { viewModel.setPreviewLooping(!previewLooping) },
                    onAutoTrim = viewModel::autoTrimSilence,
                    onSnapBeats = { viewModel.snapBeats() },
                )
            }
            pairTracks?.let { (_, toTrack) ->
                item(key = "in") {
                    val inStart = base.incomingStartMs.toLong().coerceAtLeast(0L)
                    val inEnd = (inStart + effectiveMs).coerceAtMost(toTrack.song.durationMs)
                    TrackMacroCard(
                        track = toTrack,
                        role = TransitionRole.INCOMING,
                        roleLabel = stringResource(R.string.transition_role_incoming),
                        cueLabel = cueLabel(base, toTrack.song.durationMs, outgoing = false),
                        cueTrackMs = inStart,
                        windowStartTrackMs = inStart,
                        windowEndTrackMs = inEnd,
                        overview = overviews.incoming,
                        bpm = inBpm,
                        detectingBpm = toTrack.song.id in detectingBpmIds,
                        isSoloing = playingState?.soloRole == TransitionRole.INCOMING,
                        onDragCueStart = viewModel::beginDrag,
                        onDragCue = { viewModel.setCuePosition(TransitionRole.INCOMING, it, refreshNow = false) },
                        onDragCueEnd = { viewModel.refreshWaveforms() },
                        onJumpCue = { viewModel.setCuePosition(TransitionRole.INCOMING, it, refreshNow = true) },
                        onNudgeCue = { viewModel.nudgeCue(TransitionRole.INCOMING, it) },
                        onToggleSolo = { viewModel.toggleSolo(TransitionRole.INCOMING) },
                        onDetectBpm = { viewModel.detectBpm(toTrack.song) },
                        onReplaceTrack = onPickIncoming,
                    )
                }
            }
            item(key = "presets") { PresetCards(draft, viewModel::choose) }
            item(key = "status") { StatusLine(draft) }
            item(key = "track-selector") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                ) {
                    val tracks = listOf(TransitionRole.OUTGOING to "Track 1 · Outgoing", TransitionRole.INCOMING to "Track 2 · Incoming")
                    tracks.forEachIndexed { idx, (role, label) ->
                        SegmentedButton(
                            selected = selectedCurve.role == role,
                            onClick = { selectedCurve = selectedCurve.copy(role = role) },
                            shape = SegmentedButtonDefaults.itemShape(idx, tracks.size),
                        ) { Text(label, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            items(EditorSection.entries, key = { it.name }) { section ->
                val activeRole = selectedCurve.role
                val activeBpm = if (activeRole == TransitionRole.OUTGOING) outBpm else inBpm
                val otherBpm = if (activeRole == TransitionRole.OUTGOING) inBpm else outBpm
                val isHighlighted = selectedCurve.kind == section.kind
                SectionRow(
                    section = section,
                    value = trackSectionValue(section, shown, activeRole, activeBpm),
                    highlighted = isHighlighted,
                ) {
                    durationTrayOpen = false
                    selectedCurve = SelectedCurve(activeRole, section.kind)
                    openSection = if (openSection == section) null else section
                }
                if (openSection == section) {
                    TransitionOptionsInlineTray(
                        viewModel = viewModel,
                        draft = draft,
                        role = activeRole,
                        section = section,
                        thisBpm = activeBpm,
                        otherBpm = otherBpm,
                        onDismiss = { openSection = null },
                    )
                }
            }
            if (selectedCurve.kind == AutomationKind.VOLUME && (draft.mode == EditorMode.CUSTOM && draft.spec.curve == TransitionCurve.CUSTOM)) {
                item(key = "hint") {
                    Column {
                        Text(
                            "Tap any grey curve to switch · drag highlighted dots · tap curve to add · hold dot to remove",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                        )
                        TextButton(
                            onClick = { precisionEditor = true },
                            enabled = effectiveMs > 0,
                            modifier = Modifier.padding(horizontal = Spacing.lg),
                        ) {
                            Text(stringResource(R.string.transition_edit_exact_point))
                        }
                    }
                }
            }
        }

        // Scrollable-page downward arrow indicating Volume / EQ / Filter / Tempo controls below the fold
        ScrollMoreOverlay(
            canScrollMore = canScrollMore,
            onScrollMore = {
                coroutineScope.launch { listState.animateScrollBy(scrollStepPx) }
            },
            fadeColor = MaterialTheme.colorScheme.surface,
            fadeHeight = 44.dp,
        )
    }

    if (precisionEditor) {
        TransitionPointEditor(draft.spec, effectiveMs, onApply = { edit ->
            viewModel.edit { current -> TransitionPointPrecision.updated(current, edit, effectiveMs) }
            precisionEditor = false
        }, onDismiss = { precisionEditor = false })
    }

    if (confirmDiscard) {
        GlassAlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("You have unsaved edits to this transition.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.save()
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.cancelEditor()
                }) { Text("Discard") }
            },
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun TimelineToolBar(
    selectedCurve: SelectedCurve,
    zoom: Float,
    onCycleZoom: () -> Unit,
    showBeatGrid: Boolean,
    onToggleBeatGrid: () -> Unit,
) {
    val activeColor = AutomationColors.forKind(selectedCurve.kind)
    val trackName = if (selectedCurve.role == TransitionRole.OUTGOING) "Track 1" else "Track 2"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = activeColor.copy(alpha = 0.18f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Box(Modifier.size(8.dp).background(activeColor, RoundedCornerShape(4.dp)))
                Spacer(Modifier.width(6.dp))
                Text(
                    "$trackName · ${selectedCurve.kind.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = activeColor,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        FilterChip(
            selected = showBeatGrid,
            onClick = onToggleBeatGrid,
            label = { Text("1·3", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = "Toggle beat grid", modifier = Modifier.size(16.dp)) },
        )
        Surface(
            onClick = onCycleZoom,
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Default.ZoomIn, contentDescription = "Zoom", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text(
                    if (zoom <= 1.05f) "1×" else if (zoom <= 2.5f) "2×" else "3.5×",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Larger Spotify-style center waveform pill with Play/Stop button in the middle and Duration pill at the bottom edge. */
@Composable
@Suppress("LongParameterList")
private fun TimelineBlock(
    viewModel: TransitionStudioViewModel,
    draft: EditorDraft,
    waves: PairWaveforms,
    preview: PreviewState,
    effectiveMs: Int,
    requestedMs: Int,
    playheadAnchorMs: Long,
    selectedCurve: SelectedCurve,
    onSelectCurve: (SelectedCurve) -> Unit,
    onMovePlayheadAnchor: (Long) -> Unit,
    onTogglePreview: () -> Unit,
    onOpenDuration: () -> Unit,
    zoom: Float,
    showBeatGrid: Boolean,
    outgoingGrid: LaneBeatGrid?,
    incomingGrid: LaneBeatGrid?,
) {
    val pairSongs = draft.target.pairSongs()
    val shown = draft.shown
    Box(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs, bottom = Spacing.md)) {
        if (shown != null) TransitionWindowGlass(effectiveMs.coerceAtLeast(1), zoom)
        TransitionTimelineCanvas(
            spec = shown,
            durationMs = effectiveMs.coerceAtLeast(1),
            outgoingWave =
                pairSongs?.let { (from, _) ->
                    laneWave(
                        waves.outgoing,
                        (shown ?: draft.editBase()).outgoingEndMs(from.durationMs) - effectiveMs,
                    )
                },
            incomingWave = pairSongs?.let { laneWave(waves.incoming, (shown ?: draft.editBase()).incomingStartMs.toLong()) },
            playheadMs = (preview as? PreviewState.Playing)?.positionMs,
            playheadAnchorMs = playheadAnchorMs,
            selectedCurve = selectedCurve,
            zoom = zoom,
            showBeatGrid = showBeatGrid,
            outgoingGrid = outgoingGrid,
            incomingGrid = incomingGrid,
            lanesDraggable = pairSongs != null,
            handlers =
                TimelineHandlers(
                    onDragStart = viewModel::beginDrag,
                    onSelectCurve = onSelectCurve,
                    onMovePoint = viewModel::moveAutomationPoint,
                    onAddPoint = viewModel::addAutomationPoint,
                    onRemovePoint = viewModel::removeAutomationPoint,
                    onLaneDrag = viewModel::shiftCue,
                    onMovePlayheadAnchor = onMovePlayheadAnchor,
                    onDragEnd = { viewModel.refreshWaveforms() },
                ),
            modifier = Modifier.fillMaxWidth().height(TIMELINE_HEIGHT),
        )
        if (pairSongs != null && shown != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                PreviewButton(preview, onTogglePreview)
            }
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter).offset(y = 14.dp)) {
            DurationPill(requestedMs, enabled = shown != null, onClick = onOpenDuration)
        }
    }
}

/** Loop toggle + Smart Cue (Auto-Trim Silence) + Snap Beats (Align Kicks). */
@Composable
@Suppress("LongParameterList")
private fun TimelineQuickActionsBar(
    draft: EditorDraft,
    preview: PreviewState,
    looping: Boolean,
    requestedMs: Int,
    effectiveMs: Int,
    hasPair: Boolean,
    loudnessDeltaDb: Float?,
    onToggleLoop: () -> Unit,
    onAutoTrim: () -> Unit,
    onSnapBeats: () -> Unit,
) {
    val shown = draft.shown
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
        if (hasPair) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "loop") {
                    FilterChip(
                        selected = looping,
                        onClick = onToggleLoop,
                        label = { Text("Loop", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                item(key = "trim") {
                    FilterChip(
                        selected = false,
                        onClick = onAutoTrim,
                        label = { Text("Trim Silence", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                item(key = "snap") {
                    FilterChip(
                        selected = false,
                        onClick = onSnapBeats,
                        label = { Text("Snap Beats", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }
        }
        if (hasPair && shown != null && effectiveMs < requestedMs) {
            Text(
                stringResource(R.string.transition_shortened_for_tracks, localizedDurationLabel(effectiveMs)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
        if (loudnessDeltaDb != null && abs(loudnessDeltaDb) >= 3.5f) {
            val louder =
                if (loudnessDeltaDb > 0f) {
                    "Incoming is +${"%.1f".format(loudnessDeltaDb)} dB louder"
                } else {
                    "Outgoing is +${"%.1f".format(-loudnessDeltaDb)} dB louder"
                }
            Text(
                louder,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        (preview as? PreviewState.Unavailable)?.let {
            Text(stringResource(it.reasonRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/**
 * The transition window as a Liquid Glass panel behind the waveforms (rim, edge light and tint,
 * without blurring the waveforms drawn over it); a soft tint when the Glass Effect is off.
 */
@Composable
private fun TransitionWindowGlass(
    durationMs: Int,
    zoom: Float,
) {
    val context = contextFor(durationMs, zoom)
    val span = (durationMs + 2f * context).coerceAtLeast(1f)
    val shape = RoundedCornerShape(WINDOW_CORNER)
    val fallback = if (ErhuGlass.isActive) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = FALLBACK_ALPHA)
    BoxWithConstraints(Modifier.fillMaxWidth().height(TIMELINE_HEIGHT)) {
        Box(
            Modifier
                .offset(x = maxWidth * (context / span))
                .width(maxWidth * (durationMs / span))
                .fillMaxHeight()
                .glassPanel(shape, level = GlassLevel.Medium, elevated = false, backdrop = null)
                .background(fallback, shape),
        )
    }
}

/** Places a loaded waveform window on the transition axis: [transitionStartMs] is the track time where the transition starts. */
private fun laneWave(
    window: LaneWindow,
    transitionStartMs: Long,
): LaneWave {
    val binMs = if (window.lengthMs > 0) window.lengthMs.toFloat() / TransitionStudioViewModel.WAVEFORM_BINS else 0f
    return LaneWave(window.load, (window.startMs - transitionStartMs).toFloat(), binMs)
}

@Composable
@Suppress("LongParameterList")
private fun EditorTopBar(
    viewModel: TransitionStudioViewModel,
    draft: EditorDraft,
    collectionKind: CollectionKind,
    onRequestClose: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    savedCount: Int = 0,
    onOpenSaved: (() -> Unit)? = null,
    onSave: () -> Unit = { viewModel.save() },
) {
    val (hasPrev, hasNext) = viewModel.pairNavigationState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs),
    ) {
        IconButton(onClick = onOpenDrawer ?: onRequestClose) {
            Icon(
                if (onOpenDrawer != null) Icons.Default.Menu else Icons.Default.Close,
                contentDescription = if (onOpenDrawer != null) "Open menu" else stringResource(R.string.transition_cd_cancel_discard),
            )
        }
        if (onOpenSaved != null) {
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
        } else if (draft.target is EditorTarget.Pair) {
            IconButton(onClick = { viewModel.openAdjacentPair(-1, saveFirst = draft.isDirty) }, enabled = hasPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous transition")
            }
            IconButton(onClick = { viewModel.openAdjacentPair(1, saveFirst = draft.isDirty) }, enabled = hasNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next transition")
            }
        } else {
            EditorTargetBadge(draft.target, collectionKind)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = viewModel::undo, enabled = draft.undo.isNotEmpty()) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.action_undo))
        }
        IconButton(onClick = viewModel::redo, enabled = draft.redo.isNotEmpty()) {
            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
        }
        EditorOverflowMenu(viewModel, draft)
        Button(
            onClick = onSave,
            enabled = draft.isDirty,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs),
        ) {
            Text(stringResource(R.string.action_save))
        }
    }
}

@Composable
private fun EditorTargetBadge(
    target: EditorTarget,
    collectionKind: CollectionKind,
) {
    val labelRes =
        when (target) {
            EditorTarget.Global -> R.string.transition_scope_all_music
            is EditorTarget.Collection ->
                if (collectionKind == CollectionKind.ALBUM) {
                    R.string.transition_scope_whole_album
                } else {
                    R.string.transition_scope_whole_playlist
                }
            is EditorTarget.Pair, is EditorTarget.SongPair -> R.string.transition_scope_this_pair
        }
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        )
    }
}

@Composable
private fun EditorOverflowMenu(
    viewModel: TransitionStudioViewModel,
    draft: EditorDraft,
) {
    var menu by remember { mutableStateOf(false) }
    GlassMenuAnchor {
        IconButton(modifier = Modifier.glassMenuTrigger(), onClick = {
            menu = true
        }) { Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.player_cd_more_options)) }
        GlassMenu(
            label = stringResource(R.string.transition_menu_label),
            expanded = menu,
            onDismissRequest = { menu = false },
        ) {
            if (draft.target.pairSongs() != null) {
                GlassMenuItem(
                    icon = Icons.Default.RestartAlt,
                    text = { Text(stringResource(R.string.transition_reset_cues)) },
                    onClick = {
                        menu = false
                        viewModel.resetCues()
                    },
                )
            }
            GlassMenuItem(
                icon = Icons.Default.RestartAlt,
                text = { Text(stringResource(R.string.transition_reset_to_preset)) },
                enabled = draft.mode == EditorMode.CUSTOM,
                onClick = {
                    menu = false
                    viewModel.resetToPreset()
                },
            )
        }
    }
}

/** Where the outgoing track hands over or the incoming one starts, when moved from the default. */
@Composable
private fun cueLabel(
    spec: TransitionSpec,
    trackDurationMs: Long,
    outgoing: Boolean,
): String? {
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    return if (outgoing) {
        spec.outgoingCutMs.takeIf { it > 0 }?.let {
            stringResource(R.string.transition_cue_hands_over, formatTimestamp(spec.outgoingEndMs(trackDurationMs), locale))
        }
    } else {
        when {
            spec.incomingStartMs > 0 ->
                stringResource(R.string.transition_cue_starts_at, formatTimestamp(spec.incomingStartMs.toLong(), locale))
            spec.incomingStartMs < 0 ->
                "Enters +${localizedDurationLabel(-spec.incomingStartMs)} in"
            else -> null
        }
    }
}

private val TIMELINE_HEIGHT = 360.dp
private val WINDOW_CORNER = 22.dp
private const val FALLBACK_ALPHA = 0.35f
private const val DEFAULT_PLAYHEAD_ANCHOR_MS = -500L
