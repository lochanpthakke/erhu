package com.erhu.erhu.feature.library.transition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.model.AutomationCurve
import com.erhu.erhu.core.model.AutomationKind
import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.CollectionRef
import com.erhu.erhu.core.model.EqMove
import com.erhu.erhu.core.model.GlobalTransitionSettings
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.SongPairKey
import com.erhu.erhu.core.model.TempoMath
import com.erhu.erhu.core.model.TrackAutomation
import com.erhu.erhu.core.model.TrackFilterType
import com.erhu.erhu.core.model.TrackOccurrence
import com.erhu.erhu.core.model.TransitionChoice
import com.erhu.erhu.core.model.TransitionConfig
import com.erhu.erhu.core.model.TransitionCurve
import com.erhu.erhu.core.model.TransitionFilter
import com.erhu.erhu.core.model.TransitionPairKey
import com.erhu.erhu.core.model.TransitionPreset
import com.erhu.erhu.core.model.TransitionResolver
import com.erhu.erhu.core.model.TransitionRole
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.model.VolumeCurve
import com.erhu.erhu.core.model.VolumeShape
import com.erhu.erhu.core.network.bpm.PcmSource
import com.erhu.erhu.core.network.bpm.TempoEstimate
import com.erhu.erhu.core.network.bpm.TempoEstimator
import com.erhu.erhu.core.playback.repository.PlaybackRepository
import com.erhu.erhu.core.playback.transition.PreviewState
import com.erhu.erhu.core.playback.transition.TransitionPreview
import com.erhu.erhu.core.playback.transition.TransitionSettingsRepository
import com.erhu.erhu.core.playback.transition.specOrNull
import com.erhu.erhu.core.playback.waveform.WaveformRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The collection a Studio is open for, with its tracks in timeline order. */
data class StudioInput(
    val collection: CollectionRef,
    val title: String,
    val tracks: List<StudioTrack>,
) {
    fun pair(
        key: TransitionPairKey,
        config: TransitionConfig,
    ): StudioPair? = studioPairs(collection, tracks, config).firstOrNull { it.key == key }
}

data class StudioUi(
    val input: StudioInput,
    val global: GlobalTransitionSettings,
    val collectionChoice: TransitionChoice,
    /** What this collection's pairs inherit (its own setting, or the global default); null: no crossfade. */
    val collectionDefault: TransitionSpec?,
    val pairs: List<StudioPair>,
    /** Whether this collection is what is playing now. */
    val isPlaying: Boolean,
    val collectionEnabled: Boolean,
)

/** A saved standalone song-to-song transition resolved with its library songs. */
data class SavedSongPair(
    val key: SongPairKey,
    val from: Song,
    val to: Song,
    val choice: TransitionChoice,
    val spec: TransitionSpec?,
)

/** What the editor is editing. */
sealed interface EditorTarget {
    data object Global : EditorTarget

    data class Collection(
        val collection: CollectionRef,
    ) : EditorTarget

    data class Pair(
        val pair: StudioPair,
    ) : EditorTarget

    /** A standalone song-to-song pair created/edited from the sidebar Transition Studio page. */
    data class SongPair(
        val key: SongPairKey,
        val from: Song,
        val to: Song,
    ) : EditorTarget
}

internal fun EditorTarget.pairSongs(): Pair<Song, Song>? =
    when (this) {
        is EditorTarget.Pair -> pair.from.song to pair.to.song
        is EditorTarget.SongPair -> from to to
        else -> null
    }

internal fun EditorTarget.pairTracks(): Pair<StudioTrack, StudioTrack>? =
    when (this) {
        is EditorTarget.Pair -> pair.from to pair.to
        is EditorTarget.SongPair -> StudioTrack(from, TrackOccurrence(from.id)) to StudioTrack(to, TrackOccurrence(to.id))
        else -> null
    }

/** A preset card in the editor. */
sealed interface PresetChoice {
    data object Auto : PresetChoice

    data object Off : PresetChoice

    data class Preset(
        val preset: TransitionPreset,
    ) : PresetChoice
}

/** Whether the edited level inherits, is off, or has its own transition. */
enum class EditorMode { INHERIT, OFF, CUSTOM }

/** Unsaved editor state. Nothing is written until Save. */
data class EditorDraft(
    val target: EditorTarget,
    val mode: EditorMode,
    /** The custom transition being edited (kept while another mode is selected, so switching back loses nothing). */
    val spec: TransitionSpec,
    /** What the level would play when it inherits. */
    val inherited: TransitionSpec?,
    val original: TransitionChoice,
    val undo: List<Pair<EditorMode, TransitionSpec>> = emptyList(),
    val redo: List<Pair<EditorMode, TransitionSpec>> = emptyList(),
) {
    /** What an edit starts from: the inherited transition while inheriting (so "tweak Auto" works), else this level's own. */
    fun editBase(): TransitionSpec = if (mode == EditorMode.INHERIT) inherited ?: spec else spec

    /** What plays with the current choice (null: no transition). */
    val shown: TransitionSpec?
        get() =
            when (mode) {
                EditorMode.INHERIT -> inherited
                EditorMode.OFF -> null
                EditorMode.CUSTOM -> spec
            }
    val choice: TransitionChoice
        get() =
            when (mode) {
                EditorMode.INHERIT -> TransitionChoice.Inherit
                EditorMode.OFF -> TransitionChoice.Off
                EditorMode.CUSTOM -> TransitionChoice.Custom(spec)
            }

    val isDirty: Boolean get() = choice != original
}

/** A loaded waveform window of one track: [startMs] and [lengthMs] in track time. */
data class LaneWindow(
    val load: BandWaveformLoad = BandWaveformLoad.Loading,
    val startMs: Long = 0L,
    val lengthMs: Long = 0L,
) {
    fun covers(
        fromMs: Long,
        toMs: Long,
    ): Boolean = load !is BandWaveformLoad.Unavailable && lengthMs > 0 && fromMs >= startMs && toMs <= startMs + lengthMs
}

/** Waveform windows of the edited pair, around the outgoing and incoming cue points. */
data class PairWaveforms(
    val outgoing: LaneWindow = LaneWindow(),
    val incoming: LaneWindow = LaneWindow(),
)

/**
 * Transition Studio for one album/playlist or standalone song-to-song mashups: global switch and
 * default, collection settings, standalone song pairs, waveforms, preview, and the editor.
 */
@HiltViewModel
@Suppress("TooManyFunctions")
class TransitionStudioViewModel
    @Inject
    constructor(
        private val settings: TransitionSettingsRepository,
        private val playbackRepository: PlaybackRepository,
        private val libraryRepository: LibraryRepository,
        private val waveforms: WaveformRepository,
        private val preview: TransitionPreview,
        private val pcmSource: PcmSource,
    ) : ViewModel() {
        private val input = MutableStateFlow<StudioInput?>(null)

        val ui: StateFlow<StudioUi?> =
            combine(
                input,
                settings.config,
                playbackRepository.playbackState.map { it.currentCollection }.distinctUntilChanged(),
            ) { input, config, playing ->
                input?.let { buildUi(it, config, playing) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        val allSongs: StateFlow<List<Song>> =
            libraryRepository
                .getAllSongs()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        val savedSongPairs: StateFlow<List<SavedSongPair>> =
            combine(settings.config, allSongs) { config, songs ->
                val byId = songs.associateBy { it.id }
                config.songPairs.entries.mapNotNull { (key, choice) ->
                    val from = byId[key.fromSongId] ?: return@mapNotNull null
                    val to = byId[key.toSongId] ?: return@mapNotNull null
                    SavedSongPair(key, from, to, choice, choice.specOrNull())
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        private val _draft = MutableStateFlow<EditorDraft?>(null)
        val draft: StateFlow<EditorDraft?> = _draft.asStateFlow()

        private val _pairWaveforms = MutableStateFlow(PairWaveforms())
        val pairWaveforms: StateFlow<PairWaveforms> = _pairWaveforms.asStateFlow()

        private val _overviewWaveforms = MutableStateFlow(PairOverviewWaveforms())
        val overviewWaveforms: StateFlow<PairOverviewWaveforms> = _overviewWaveforms.asStateFlow()

        private val laneLoader = PairWaveformLoader(waveforms, viewModelScope, _pairWaveforms, _overviewWaveforms)

        val previewState: StateFlow<PreviewState> = preview.state
        val previewLooping: StateFlow<Boolean> = preview.looping

        /** Key of the pair currently being previewed from a list (studio or standalone), or null. */
        private val _previewingKey = MutableStateFlow<String?>(null)
        val previewingKey: StateFlow<String?> = _previewingKey.asStateFlow()

        /** In-session detected BPM overrides (until Room re-emits the updated Song). */
        private val _detectedBpms = MutableStateFlow<Map<Long, Int>>(emptyMap())
        val detectedBpms: StateFlow<Map<Long, Int>> = _detectedBpms.asStateFlow()

        private val _detectingBpmIds = MutableStateFlow<Set<Long>>(emptySet())
        val detectingBpmIds: StateFlow<Set<Long>> = _detectingBpmIds.asStateFlow()

        private var previewRestartJob: Job? = null

        /** All transition settings, for the entry rows on album and playlist pages. */
        val config: StateFlow<TransitionConfig> = settings.config

        fun open(
            input: StudioInput,
            initialPair: TransitionPairKey? = null,
        ) {
            this.input.value = input
            initialPair?.let { key ->
                input
                    .pair(key, settings.config.value)
                    ?.let { openEditor(EditorTarget.Pair(it)) }
            }
        }

        fun setCollectionEnabled(
            collection: CollectionRef,
            enabled: Boolean,
        ) = settings.setCollectionEnabled(collection, enabled)

        fun close() {
            cancelEditor()
            input.value = null
        }

        // Global level

        fun setMasterEnabled(enabled: Boolean) =
            settings.setGlobal(
                settings.config.value.global
                    .copy(masterEnabled = enabled),
            )

        // Collection and pair quick actions

        fun setCollectionChoice(choice: TransitionChoice) {
            val collection = input.value?.collection ?: return
            settings.setCollection(collection, choice)
        }

        fun resetPair(key: TransitionPairKey) = settings.setPair(key, TransitionChoice.Inherit)

        fun deleteSongPair(key: SongPairKey) = settings.setSongPair(key, TransitionChoice.Inherit)

        fun openSongPairEditor(
            from: Song,
            to: Song,
        ) {
            openEditor(EditorTarget.SongPair(SongPairKey(from.id, to.id), from, to))
        }

        fun queuePair(
            from: Song,
            to: Song,
        ) {
            preview.stop()
            _previewingKey.value = null
            playbackRepository.playSongs(listOf(from, to))
        }

        /** Inline preview from the Studio list or Standalone saved list. */
        fun toggleListPreview(
            key: String,
            from: Song,
            to: Song,
            spec: TransitionSpec?,
        ) {
            if (_previewingKey.value == key && preview.state.value is PreviewState.Playing) {
                preview.stop()
                _previewingKey.value = null
                return
            }
            val effectiveSpec = spec ?: TransitionSpec()
            _previewingKey.value = key
            preview.start(from, to, effectiveSpec)
        }

        fun stopPreview() {
            previewRestartJob?.cancel()
            preview.stop()
            _previewingKey.value = null
        }

        // Editor

        fun openEditor(target: EditorTarget) {
            previewRestartJob?.cancel()
            preview.stop()
            _previewingKey.value = null
            val config = settings.config.value
            val (original, inherited) =
                when (target) {
                    EditorTarget.Global -> config.global.default to null
                    is EditorTarget.Collection -> config.collection(target.collection) to config.global.default.specOrNull()
                    is EditorTarget.Pair ->
                        config.pair(target.pair.key) to
                            TransitionResolver.collectionDefault(config, target.pair.key.collection)
                    is EditorTarget.SongPair ->
                        config.songPair(target.key) to config.global.default.specOrNull()
                }
            val mode =
                when (original) {
                    // For a brand-new standalone pair, start active in Custom so the user can immediately tune & save.
                    TransitionChoice.Inherit ->
                        if (target is EditorTarget.SongPair) EditorMode.CUSTOM else EditorMode.INHERIT
                    TransitionChoice.Off -> EditorMode.OFF
                    is TransitionChoice.Custom -> EditorMode.CUSTOM
                }
            val spec = original.specOrNull() ?: inherited ?: TransitionSpec()
            _draft.value = EditorDraft(target, mode, spec, inherited, original)
            _pairWaveforms.value = PairWaveforms()
            _overviewWaveforms.value = PairOverviewWaveforms()
            val songs = target.pairSongs()
            if (songs != null) {
                refreshWaveforms()
                // Auto-detect missing BPMs in the background after the center-pill waveforms grab first bandwidth.
                viewModelScope.launch {
                    delay(AUTO_BPM_DELAY_MS)
                    if (songs.first.bpm == null && _detectedBpms.value[songs.first.id] == null) detectBpm(songs.first)
                    if (songs.second.bpm == null && _detectedBpms.value[songs.second.id] == null) detectBpm(songs.second)
                }
            } else {
                laneLoader.cancel()
            }
        }

        /** Moves to the previous (-1) or next (+1) pair in a collection Studio. */
        fun openAdjacentPair(
            delta: Int,
            saveFirst: Boolean = false,
        ) {
            val currentTarget = _draft.value?.target as? EditorTarget.Pair ?: return
            val pairs = ui.value?.pairs ?: return
            val currentIndex = pairs.indexOfFirst { it.key == currentTarget.pair.key }
            val nextPair = pairs.getOrNull(currentIndex + delta) ?: return
            if (saveFirst) save(keepOpen = true)
            // Refresh pair from latest config so saved changes are reflected.
            val refreshed = ui.value?.pairs?.firstOrNull { it.key == nextPair.key } ?: nextPair
            openEditor(EditorTarget.Pair(refreshed))
        }

        fun pairNavigationState(): Pair<Boolean, Boolean> {
            val currentTarget = _draft.value?.target as? EditorTarget.Pair ?: return false to false
            val pairs = ui.value?.pairs ?: return false to false
            val index = pairs.indexOfFirst { it.key == currentTarget.pair.key }
            return (index > 0) to (index in 0 until pairs.lastIndex)
        }

        /** Slides a track under the transition: moves the outgoing hand-over point or the incoming start. */
        fun shiftCue(
            role: TransitionRole,
            deltaMs: Float,
        ) {
            val (from, to) = _draft.value?.target?.pairSongs() ?: return
            drag { TransitionEditing.shiftCue(it, role, deltaMs, from.durationMs, to.durationMs) }
        }

        /** Jumps a track's cue directly to a specific track timestamp (used by the macro overview scrubber). */
        fun setCuePosition(
            role: TransitionRole,
            trackPositionMs: Long,
            refreshNow: Boolean = true,
        ) {
            val (from, to) = _draft.value?.target?.pairSongs() ?: return
            val updateSpec: (TransitionSpec) -> TransitionSpec = { spec ->
                when (role) {
                    TransitionRole.OUTGOING -> {
                        val minEnd = minOf(spec.durationMs.toLong() * 2L, from.durationMs).coerceAtLeast(TransitionEditing.MIN_PLAYED_MS)
                        val clampedEnd = trackPositionMs.coerceIn(minEnd, from.durationMs.coerceAtLeast(minEnd))
                        val cut = (from.durationMs - clampedEnd).coerceAtLeast(0L)
                        spec.copy(outgoingCutMs = cut.toInt())
                    }
                    TransitionRole.INCOMING -> {
                        val maxStart = (to.durationMs - minOf(spec.durationMs.toLong() * 2L, to.durationMs)).coerceAtLeast(0L)
                        val start = trackPositionMs.coerceIn(0L, maxStart)
                        spec.copy(incomingStartMs = start.toInt())
                    }
                }
            }
            if (refreshNow) {
                edit(updateSpec)
                refreshWaveforms()
            } else {
                drag(updateSpec)
            }
        }

        /** Nudges a cue point by a discrete ms amount (positive = later in the track). */
        fun nudgeCue(
            role: TransitionRole,
            deltaTrackMs: Long,
        ) {
            val (from, to) = _draft.value?.target?.pairSongs() ?: return
            edit { spec ->
                when (role) {
                    TransitionRole.OUTGOING -> {
                        val minEnd = minOf(spec.durationMs.toLong() * 2L, from.durationMs).coerceAtLeast(TransitionEditing.MIN_PLAYED_MS)
                        val newEnd = (spec.outgoingEndMs(from.durationMs) + deltaTrackMs)
                            .coerceIn(minEnd, from.durationMs.coerceAtLeast(minEnd))
                        spec.copy(outgoingCutMs = (from.durationMs - newEnd).coerceAtLeast(0L).toInt())
                    }
                    TransitionRole.INCOMING -> {
                        val minIncomingMs = -(spec.durationMs - 100).coerceAtLeast(0).toLong()
                        val maxStart = (to.durationMs - minOf(spec.durationMs.toLong() * 2L, to.durationMs)).coerceAtLeast(0L)
                        val newStart =
                            (spec.incomingStartMs + deltaTrackMs)
                                .coerceIn(minIncomingMs, maxStart)
                        spec.copy(incomingStartMs = newStart.toInt())
                    }
                }
            }
            refreshWaveforms()
        }

        fun resetCues() {
            edit { it.copy(outgoingCutMs = 0, incomingStartMs = 0) }
            refreshWaveforms()
        }

        /** 1-tap Smart Cue: trims trailing silence on Outgoing and leading silence on Incoming. */
        fun autoTrimSilence() {
            val (from, to) = _draft.value?.target?.pairSongs() ?: return
            val overview = _overviewWaveforms.value
            val outWave = (overview.outgoing as? com.erhu.erhu.core.model.WaveformLoad.Ready)?.waveform
            val inWave = (overview.incoming as? com.erhu.erhu.core.model.WaveformLoad.Ready)?.waveform
            val (outCut, inStart) = BeatGridHelper.findSilenceTrimCues(outWave, inWave, from.durationMs, to.durationMs)
            edit { it.copy(outgoingCutMs = outCut, incomingStartMs = inStart) }
            refreshWaveforms()
        }

        /** 1-tap Beat Snap: nudges Incoming cue point to lock its kick transients onto Outgoing's kicks. */
        fun snapBeats(): Long {
            val draft = _draft.value ?: return 0L
            val (from, to) = draft.target.pairSongs() ?: return 0L
            val spec = draft.shown ?: draft.editBase()
            val effectiveMs = spec.effectiveDurationMs(from.durationMs, to.durationMs).coerceAtLeast(1)
            val outStartMs = spec.outgoingEndMs(from.durationMs) - effectiveMs
            val inStartMs = spec.incomingStartMs.toLong()
            val bpm = _detectedBpms.value[from.id] ?: from.bpm ?: _detectedBpms.value[to.id] ?: to.bpm
            val waves = _pairWaveforms.value
            val delta = BeatGridHelper.findBeatSnapDeltaMs(waves.outgoing, waves.incoming, outStartMs, inStartMs, effectiveMs, bpm)
            if (delta != 0L) nudgeCue(TransitionRole.INCOMING, delta)
            return delta
        }

        /** A preset card: Auto (inherit), Off, or a preset, which becomes this level's own transition. */
        fun choose(choice: PresetChoice) {
            record { draft ->
                when (choice) {
                    PresetChoice.Auto -> draft.copy(mode = EditorMode.INHERIT)
                    PresetChoice.Off -> draft.copy(mode = EditorMode.OFF)
                    is PresetChoice.Preset ->
                        draft.copy(mode = EditorMode.CUSTOM, spec = TransitionEditing.applyPreset(draft.editBase(), choice.preset))
                }
            }
            scheduleLivePreviewRestart()
        }

        /** One discrete edit (a tap, or the end of a drag), recorded for undo; it makes the level custom. */
        fun edit(transform: (TransitionSpec) -> TransitionSpec) {
            record { draft -> draft.copy(mode = EditorMode.CUSTOM, spec = transform(draft.editBase()).sanitized()) }
            scheduleLivePreviewRestart()
        }

        private fun record(change: (EditorDraft) -> EditorDraft) =
            _draft.update { draft ->
                draft?.let {
                    val next = change(it)
                    if (next.mode == it.mode && next.spec == it.spec) {
                        it
                    } else {
                        next.copy(
                            undo = (it.undo + (it.mode to it.spec)).takeLast(UNDO_LIMIT),
                            redo = emptyList(),
                        )
                    }
                }
            }

        /** A drag in progress: updates without filling the undo history; [beginDrag] recorded the state before it. */
        fun drag(transform: (TransitionSpec) -> TransitionSpec) =
            _draft.update { draft -> draft?.copy(mode = EditorMode.CUSTOM, spec = transform(draft.editBase()), redo = emptyList()) }

        fun beginDrag() = _draft.update { it?.copy(undo = (it.undo + (it.mode to it.spec)).takeLast(UNDO_LIMIT), redo = emptyList()) }

        fun undo() {
            _draft.update { draft ->
                draft?.undo?.lastOrNull()?.let { (mode, spec) ->
                    draft.copy(
                        mode = mode,
                        spec = spec,
                        undo = draft.undo.dropLast(1),
                        redo = (draft.redo + (draft.mode to draft.spec)).takeLast(UNDO_LIMIT),
                    )
                } ?: draft
            }
            refreshWaveforms()
            scheduleLivePreviewRestart()
        }

        fun redo() {
            _draft.update { draft ->
                draft?.redo?.lastOrNull()?.let { (mode, spec) ->
                    draft.copy(
                        mode = mode,
                        spec = spec,
                        redo = draft.redo.dropLast(1),
                        undo = (draft.undo + (draft.mode to draft.spec)).takeLast(UNDO_LIMIT),
                    )
                } ?: draft
            }
            refreshWaveforms()
            scheduleLivePreviewRestart()
        }

        fun setDuration(durationMs: Int) {
            edit { TransitionEditing.setDuration(it, durationMs) }
            refreshWaveforms()
        }

        fun setVolumeShape(shape: VolumeShape) = edit { TransitionEditing.setVolumeShape(it, shape) }

        /** Turns the volume curves into editable points (the shape is kept as the starting point). */
        fun customizeVolume() = edit { TransitionEditing.setCurve(it, TransitionCurve.CUSTOM) }

        fun setEqMove(move: EqMove) = edit { TransitionEditing.setEqMove(it, move) }

        fun setBassSwapAt(at: Float) = drag { TransitionEditing.setBassSwapAt(it, at) }

        fun setFilter(filter: TransitionFilter) = edit { TransitionEditing.setFilter(it, filter) }

        fun setMidDuck(enabled: Boolean) = edit { TransitionEditing.setMidDuck(it, enabled) }

        fun setEchoOut(
            enabled: Boolean,
            delayMs: Int? = null,
        ) = edit { TransitionEditing.setEchoOut(it, enabled, delayMs ?: it.echoDelayMs) }

        fun moveAutomationPoint(
            role: TransitionRole,
            kind: AutomationKind,
            index: Int,
            t: Float,
            yNorm: Float,
        ) = drag { TransitionEditing.moveAutomationPoint(it, role, kind, index, t, yNorm) }

        fun addAutomationPoint(
            role: TransitionRole,
            kind: AutomationKind,
            t: Float,
        ) = edit { TransitionEditing.addAutomationPoint(it, role, kind, t) }

        fun removeAutomationPoint(
            role: TransitionRole,
            kind: AutomationKind,
            index: Int,
        ) = edit { TransitionEditing.removeAutomationPoint(it, role, kind, index) }

        fun setTrackVolumeCurve(
            role: TransitionRole,
            curve: VolumeCurve,
        ) = edit { TransitionEditing.updateTrack(it, role) { t -> t.copy(volumeCurve = curve) } }

        fun setTrackBassCutCurve(
            role: TransitionRole,
            curve: AutomationCurve?,
        ) = edit { TransitionEditing.updateTrack(it, role) { t -> t.copy(bassCutCurve = curve) } }

        fun setTrackMidDuck(
            role: TransitionRole,
            enabled: Boolean,
        ) = edit { TransitionEditing.updateTrack(it, role) { t -> t.copy(midDuck = enabled) } }

        fun setTrackFilter(
            role: TransitionRole,
            type: TrackFilterType,
            curve: AutomationCurve? = null,
        ) = edit {
            TransitionEditing.updateTrack(it, role) { track ->
                val resolvedCurve =
                    if (type == TrackFilterType.NONE) {
                        null
                    } else {
                        curve ?: track.filterCurve ?: TrackAutomation.defaultFilterCurve(role)
                    }
                track.copy(filterType = type, filterCurve = resolvedCurve)
            }
        }

        fun setTrackTempoCurve(
            role: TransitionRole,
            curve: AutomationCurve?,
        ) = edit {
            TransitionEditing.updateTrack(it, role) { track ->
                track.copy(tempoCurve = curve?.let { c -> TempoMath.sanitizedTempoCurve(c, role) })
            }
        }

        fun setTrackKeyLock(
            role: TransitionRole,
            keyLock: Boolean,
        ) = edit { TransitionEditing.updateTrack(it, role) { t -> t.copy(keyLock = keyLock) } }

        fun setTrackEcho(
            role: TransitionRole,
            enabled: Boolean,
            delayMs: Int? = null,
        ) = edit {
            TransitionEditing.updateTrack(it, role) { t ->
                t.copy(echoOut = enabled, echoDelayMs = delayMs ?: t.echoDelayMs)
            }
        }

        fun matchTrackTempoToOther(
            role: TransitionRole,
            thisBpm: Int,
            otherBpm: Int,
        ) = setTrackTempoCurve(role, TempoMath.matchBpmCurve(thisBpm, otherBpm, role))

        fun movePoint(
            role: TransitionRole,
            index: Int,
            t: Float,
            gain: Float,
        ) = drag { TransitionEditing.movePoint(it, role, index, t, gain) }

        fun addPoint(
            role: TransitionRole,
            t: Float,
        ) = edit { TransitionEditing.addPoint(it, role, t) }

        fun removePoint(
            role: TransitionRole,
            index: Int,
        ) = edit { TransitionEditing.removePoint(it, role, index) }

        /** Back to the current preset's own settings (or Fade for a custom one). */
        fun resetToPreset() =
            edit { spec ->
                val preset = if (spec.preset == TransitionPreset.CUSTOM) TransitionPreset.FADE else spec.preset
                TransitionEditing.applyPreset(spec, preset)
            }

        fun save(keepOpen: Boolean = false) {
            val draft = _draft.value ?: return
            when (val target = draft.target) {
                EditorTarget.Global -> {
                    val default = if (draft.mode == EditorMode.CUSTOM) TransitionChoice.Custom(draft.spec) else TransitionChoice.Off
                    settings.setGlobal(
                        settings.config.value.global
                            .copy(default = default),
                    )
                }
                is EditorTarget.Collection -> settings.setCollection(target.collection, draft.choice)
                is EditorTarget.Pair -> settings.setPair(target.pair.key, draft.choice)
                is EditorTarget.SongPair -> settings.setSongPair(target.key, draft.choice)
            }
            if (!keepOpen) cancelEditor()
        }

        /** Discards unsaved edits. */
        fun cancelEditor() {
            previewRestartJob?.cancel()
            preview.stop()
            _previewingKey.value = null
            laneLoader.cancel()
            _draft.value = null
        }

        fun setPreviewLooping(enabled: Boolean) = preview.setLooping(enabled)

        /** Stops a running preview, or previews what the editor shows now bounded to the visible timeline span. */
        fun togglePreview(
            startOffsetMs: Long? = null,
            visibleContextMs: Long = 3_000L,
        ) {
            if (preview.state.value is PreviewState.Playing) {
                previewRestartJob?.cancel()
                return preview.stop()
            }
            val draft = _draft.value ?: return
            val (from, to) = draft.target.pairSongs() ?: return
            val spec = draft.shown ?: return
            _previewingKey.value = null
            preview.start(
                from = from,
                to = to,
                spec = spec,
                startOffsetMs = startOffsetMs,
                maxLeadInMs = visibleContextMs.coerceAtLeast(500L),
                maxTailOutMs = visibleContextMs.coerceAtLeast(200L),
            )
        }

        /** Auditions a single track (Outgoing or Incoming) around its cue point. */
        fun toggleSolo(role: TransitionRole) {
            val current = preview.state.value as? PreviewState.Playing
            if (current?.soloRole == role) {
                preview.stop()
                return
            }
            val draft = _draft.value ?: return
            val (from, to) = draft.target.pairSongs() ?: return
            val spec = draft.shown ?: draft.editBase()
            val effectiveMs = spec.effectiveDurationMs(from.durationMs, to.durationMs).coerceAtLeast(1)
            val song = if (role == TransitionRole.OUTGOING) from else to
            val transitionStartRef =
                if (role == TransitionRole.OUTGOING) {
                    spec.outgoingEndMs(from.durationMs) - effectiveMs
                } else {
                    spec.incomingStartMs.toLong()
                }
            val soloStart =
                if (role == TransitionRole.OUTGOING) {
                    (transitionStartRef - SOLO_LEAD_IN_MS).coerceAtLeast(0L)
                } else {
                    transitionStartRef.coerceAtLeast(0L)
                }
            preview.startSolo(song, role, soloStart, transitionStartRef, effectiveMs)
        }

        /** If preview is actively playing (not solo), restart it smoothly after a tweak settles. */
        fun scheduleLivePreviewRestart() {
            val state = preview.state.value as? PreviewState.Playing ?: return
            if (state.soloRole != null) return
            val draft = _draft.value ?: return
            val (from, to) = draft.target.pairSongs() ?: return
            val spec = draft.shown ?: run {
                preview.stop()
                return
            }
            previewRestartJob?.cancel()
            previewRestartJob =
                viewModelScope.launch {
                    delay(LIVE_RESTART_DEBOUNCE_MS)
                    if (preview.state.value is PreviewState.Playing) {
                        preview.start(from, to, spec)
                    }
                }
        }

        /** Runs on-device tempo estimation for [song] (using content URI or file path) and persists its BPM to Room. */
        fun detectBpm(song: Song) {
            val source = song.uri.takeIf { it.isNotBlank() } ?: song.filePath?.takeIf { it.isNotBlank() } ?: return
            if (song.id in _detectingBpmIds.value) return
            _detectingBpmIds.update { it + song.id }
            viewModelScope.launch {
                try {
                    val bpm =
                        withContext(Dispatchers.Default) {
                            val pcm = pcmSource.decode(source)
                            (TempoEstimator.estimate(pcm.samples, pcm.sampleRate) as? TempoEstimate.Found)?.bpm
                        }
                    if (bpm != null) {
                        _detectedBpms.update { it + (song.id to bpm) }
                        libraryRepository.updateSongBpm(song.id, bpm)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") _: Exception,
                ) {
                    // Best-effort BPM detection; ignore unreadable/non-rhythmic tracks.
                } finally {
                    _detectingBpmIds.update { it - song.id }
                }
            }
        }

        /** Loads waveform windows if the cue points moved off what is loaded (after a drag, an edit or undo). */
        fun refreshWaveforms(extraMarginMs: Long = 0L) {
            val draft = _draft.value
            val (from, to) = draft?.target?.pairSongs() ?: return
            laneLoader.sync(from, to, draft.shown ?: draft.editBase(), extraMarginMs)
            scheduleLivePreviewRestart()
        }

        override fun onCleared() {
            previewRestartJob?.cancel()
            preview.stop()
        }

        companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val UNDO_LIMIT = 30
            private const val LIVE_RESTART_DEBOUNCE_MS = 260L
            private const val SOLO_LEAD_IN_MS = 2_000L
            private const val AUTO_BPM_DELAY_MS = 1_200L

            /** Audio shown around the transition window (each side). */
            const val CONTEXT_MS = 8_000

            /** Waveform windows: 60 s of a track at ~37 ms per bin, wide enough for 24s transitions + full context. */
            const val WAVEFORM_BINS = 1_600
            const val WINDOW_MS = 60_000L

            fun buildUi(
                input: StudioInput,
                config: TransitionConfig,
                playing: CollectionRef?,
            ) = StudioUi(
                input = input,
                global = config.global,
                collectionChoice = config.collection(input.collection),
                collectionDefault = TransitionResolver.collectionDefault(config, input.collection),
                pairs = studioPairs(input.collection, input.tracks, config),
                isPlaying = playing == input.collection,
                collectionEnabled = config.collectionEnabled(input.collection),
            )
        }
    }
