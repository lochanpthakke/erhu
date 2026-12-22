package com.erhu.erhu.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import com.erhu.erhu.core.model.PlaybackState
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.playback.repository.PlaybackRepository

/*
 * The playback position ticks four times per second. Composables that read the
 * full PlaybackState in composition recompose on every tick, so observation is
 * split with derivedStateOf: a reader is only invalidated when the value it
 * reads actually changes. Collecting the flow itself does not recompose the
 * caller; only reading `.value` in composition does.
 */

/**
 * Playback state without position, duration refinements, or transient BUFFERING flickers:
 * changes only when the song, play/pause state, queue, or shuffle/repeat mode change.
 */
@Composable
fun PlaybackRepository.collectStablePlaybackState(): State<PlaybackState> {
    val full = playbackState.collectAsState()
    return remember(full) {
        derivedStateOf {
            val s = full.value
            s.copy(
                status = if (s.status == PlaybackStatus.BUFFERING) PlaybackStatus.PLAYING else s.status,
                positionMs = 0L,
                durationMs = 0L,
            )
        }
    }
}

/** Current playback position in ms. Read `.value` as late as possible (e.g. in a lambda). */
@Composable
fun PlaybackRepository.collectPlaybackPosition(): State<Long> {
    val full = playbackState.collectAsState()
    return remember(full) { derivedStateOf { full.value.positionMs } }
}

/** Current track duration in ms, isolated so ExoPlayer duration refinements only recompose progress bars. */
@Composable
fun PlaybackRepository.collectPlaybackDuration(): State<Long> {
    val full = playbackState.collectAsState()
    return remember(full) { derivedStateOf { full.value.durationMs } }
}
