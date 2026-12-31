package com.erhu.erhu.core.playback.transition

import android.os.Handler
import android.os.Looper
import com.erhu.erhu.core.model.TempoMath
import com.erhu.erhu.core.model.TrackAutomation
import com.erhu.erhu.core.model.TransitionRole
import kotlin.math.abs

/**
 * Smoothly modulates a player's playback speed (and pitch when Key Lock is off) along a track's
 * [TrackAutomation.tempoCurve] during a transition. Runs on the main looper every [TICK_MS] and
 * guarantees restoring base speed/pitch when finished or cancelled.
 */
internal class TempoRampDriver(
    private val role: TransitionRole,
    private val track: TrackAutomation,
    private val baseSpeed: Float,
    private val basePitch: Float,
    private val startMediaMs: Long,
    private val durationMs: Int,
    private val positionProvider: () -> Long,
    private val applySpeedPitch: (speed: Float, pitch: Float) -> Unit,
    private val onRestore: () -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var lastAppliedSpeed = Float.NaN
    private var lastAppliedPitch = Float.NaN

    private val tickRunnable =
        object : Runnable {
            override fun run() {
                if (!running) return
                val pos = positionProvider()
                val rawT = (pos - startMediaMs).toFloat() / durationMs.coerceAtLeast(1)
                val t = rawT.coerceIn(0f, 1f)
                val ratio = track.tempoRatioAt(t).coerceIn(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO)
                val speed = (baseSpeed * ratio).coerceIn(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO)
                val pitch = if (track.keyLock) basePitch else (basePitch * ratio).coerceIn(TempoMath.MIN_RATIO, TempoMath.MAX_RATIO)
                if (lastAppliedSpeed.isNaN() || abs(speed - lastAppliedSpeed) > EPSILON || abs(pitch - lastAppliedPitch) > EPSILON) {
                    lastAppliedSpeed = speed
                    lastAppliedPitch = pitch
                    applySpeedPitch(speed, pitch)
                }
                if (role == TransitionRole.INCOMING && rawT >= 1f) {
                    stop(restore = true)
                } else {
                    handler.postDelayed(this, TICK_MS)
                }
            }
        }

    fun start(delayFirstTick: Boolean = false) {
        if (running || !track.hasTempoRamp) return
        running = true
        if (delayFirstTick) {
            handler.postDelayed(tickRunnable, TICK_MS)
        } else {
            tickRunnable.run()
        }
    }

    fun stop(restore: Boolean) {
        if (!running) return
        running = false
        handler.removeCallbacks(tickRunnable)
        if (restore) onRestore()
    }

    private companion object {
        const val TICK_MS = 25L
        const val EPSILON = 0.002f
    }
}
