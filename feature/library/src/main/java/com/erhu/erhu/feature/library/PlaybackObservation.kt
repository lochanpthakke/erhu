package com.erhu.erhu.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erhu.erhu.core.model.PlaybackState
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.playback.repository.PlaybackRepository

/*
 * The playback position ticks four times per second. Composables that read the
 * full PlaybackState in composition recompose on every tick, so observation is
 * split with derivedStateOf and tied to the host lifecycle: collection pauses
 * automatically while the app is backgrounded or screen-off.
 */

/**
 * Playback state without position, duration refinements, or transient BUFFERING flickers:
 * changes only when the song, play/pause state, queue, or shuffle/repeat mode change.
 */
@Composable
fun PlaybackRepository.collectStablePlaybackState(): State<PlaybackState> {
    val full = playbackState.collectAsStateWithLifecycle()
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
    val full = playbackState.collectAsStateWithLifecycle()
    return remember(full) { derivedStateOf { full.value.positionMs } }
}

/** Current track duration in ms, isolated so ExoPlayer duration refinements only recompose progress bars. */
@Composable
fun PlaybackRepository.collectPlaybackDuration(): State<Long> {
    val full = playbackState.collectAsStateWithLifecycle()
    return remember(full) { derivedStateOf { full.value.durationMs } }
}
