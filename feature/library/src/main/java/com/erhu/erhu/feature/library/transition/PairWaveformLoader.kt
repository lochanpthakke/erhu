package com.erhu.erhu.feature.library.transition

import com.erhu.erhu.core.model.BandWaveformLoad
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.TransitionSpec
import com.erhu.erhu.core.model.WaveformLoad
import com.erhu.erhu.core.playback.waveform.WaveformRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Full-track overview waveforms for the macro cue scrubbers. */
data class PairOverviewWaveforms(
    val outgoingSongId: Long? = null,
    val incomingSongId: Long? = null,
    val outgoing: WaveformLoad = WaveformLoad.Loading,
    val incoming: WaveformLoad = WaveformLoad.Loading,
)

/**
 * Keeps the edited pair's waveform windows around the cue points and full-track overview waveforms:
 * when the timeline needs audio the loaded window does not cover (a cue point was dragged far), it
 * loads a new window centred on it. Decoding runs on the waveform thread; a new request cancels the
 * previous one of that lane.
 */
internal class PairWaveformLoader(
    private val waveforms: WaveformRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<PairWaveforms>,
    private val overviewState: MutableStateFlow<PairOverviewWaveforms>,
) {
    private var outJob: Job? = null
    private var inJob: Job? = null
    private var outOverviewJob: Job? = null
    private var inOverviewJob: Job? = null

    fun sync(
        from: Song,
        to: Song,
        spec: TransitionSpec,
        extraMarginMs: Long = 0L,
    ) {
        val outDuration = from.durationMs
        val inDuration = to.durationMs
        val duration = spec.effectiveDurationMs(outDuration, inDuration).coerceAtLeast(1)
        val margin = maxOf(contextFor(duration).toLong(), extraMarginMs)
        val outEnd = spec.outgoingEndMs(outDuration)
        val inStart = spec.incomingStartMs.toLong().coerceAtLeast(0L)
        // Adaptive window snapped to 2s buckets so small cue/duration tweaks hit the waveform memory cache.
        val rawWindowMs = (duration + 2L * margin + 8_000L).coerceIn(MIN_WINDOW_MS, TransitionStudioViewModel.WINDOW_MS)
        val desiredWindowMs = ((rawWindowMs + WINDOW_BUCKET_MS - 1L) / WINDOW_BUCKET_MS) * WINDOW_BUCKET_MS
        val waves = state.value
        if (!waves.outgoing.covers((outEnd - duration - margin).coerceAtLeast(0L), (outEnd + margin).coerceAtMost(outDuration))) {
            outJob = load(from, outDuration, outEnd - duration / 2, desiredWindowMs, outJob) { w -> copy(outgoing = w) }
        }
        if (!waves.incoming.covers((inStart - margin).coerceAtLeast(0L), (inStart + duration + margin).coerceAtMost(inDuration))) {
            inJob = load(to, inDuration, inStart + duration / 2, desiredWindowMs, inJob) { w -> copy(incoming = w) }
        }
        syncOverview(from, to)
    }

    private fun syncOverview(
        from: Song,
        to: Song,
    ) {
        val current = overviewState.value
        if (current.outgoingSongId != from.id) {
            outOverviewJob?.cancel()
            overviewState.update { it.copy(outgoingSongId = from.id, outgoing = WaveformLoad.Loading) }
            outOverviewJob =
                scope.launch {
                    // Yield briefly so the center-pill band segment grabs SMB bandwidth first.
                    kotlinx.coroutines.delay(OVERVIEW_START_DELAY_MS)
                    waveforms.waveform(from).collect { load ->
                        overviewState.update { it.copy(outgoing = load) }
                    }
                }
        }
        if (current.incomingSongId != to.id) {
            inOverviewJob?.cancel()
            overviewState.update { it.copy(incomingSongId = to.id, incoming = WaveformLoad.Loading) }
            inOverviewJob =
                scope.launch {
                    kotlinx.coroutines.delay(OVERVIEW_START_DELAY_MS)
                    waveforms.waveform(to).collect { load ->
                        overviewState.update { it.copy(incoming = load) }
                    }
                }
        }
    }

    fun cancel() {
        outJob?.cancel()
        inJob?.cancel()
        outOverviewJob?.cancel()
        inOverviewJob?.cancel()
    }

    private fun load(
        song: Song,
        trackMs: Long,
        centerMs: Long,
        windowMs: Long,
        previous: Job?,
        set: PairWaveforms.(LaneWindow) -> PairWaveforms,
    ): Job {
        previous?.cancel()
        val length = windowMs.coerceAtMost(trackMs.coerceAtLeast(1L))
        val rawStart = (centerMs - length / 2).coerceIn(0L, (trackMs - length).coerceAtLeast(0L))
        // Quantize start to 2s buckets (when not clamped to track edges) to maximize segment LRU cache hits.
        val start =
            if (rawStart == 0L || rawStart >= trackMs - length) {
                rawStart
            } else {
                (rawStart / WINDOW_BUCKET_MS) * WINDOW_BUCKET_MS
            }
        state.update { it.set(LaneWindow(BandWaveformLoad.Loading, start, length)) }
        return scope.launch {
            waveforms.segment(song, start, start + length, TransitionStudioViewModel.WAVEFORM_BINS).collect { load ->
                state.update { it.set(LaneWindow(load, start, length)) }
            }
        }
    }

    private companion object {
        const val MIN_WINDOW_MS = 14_000L
        const val WINDOW_BUCKET_MS = 2_000L
        const val OVERVIEW_START_DELAY_MS = 350L
    }
}
