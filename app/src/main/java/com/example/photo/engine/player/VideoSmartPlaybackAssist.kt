package com.example.photo.engine.player

import kotlin.math.roundToLong

/**
 * Pure playback assist helpers for Video Player:
 * 1. Auto-Rewind 3s on Resume after prolonged (>= 15s) pause.
 * 2. One-Handed Thumb-Zone Edge-Dial Scrubber mapping vertical thumb motion to ±1s..±30s seek deltas.
 */
object VideoSmartPlaybackAssist {

    const val DEFAULT_PAUSE_THRESHOLD_MS = 15_000L
    const val DEFAULT_REWIND_ON_RESUME_MS = 3_000L
    const val MAX_EDGE_WHEEL_DELTA_MS = 30_000L

    fun computeResumeRewindTargetMs(
        currentPositionMs: Long,
        pausedDurationMs: Long,
        pauseThresholdMs: Long = DEFAULT_PAUSE_THRESHOLD_MS,
        rewindAmountMs: Long = DEFAULT_REWIND_ON_RESUME_MS
    ): Long? {
        if (pausedDurationMs < pauseThresholdMs) return null
        if (currentPositionMs <= 1_000L) return null
        return (currentPositionMs - rewindAmountMs).coerceAtLeast(0L)
    }

    /**
     * Maps vertical drag distance (`dyPx`, where dragging UP is negative = seek forward `+`)
     * to a discrete 1-second-stepped seek offset in `[-30_000ms .. +30_000ms]`.
     */
    fun mapWheelDragToSeekDeltaMs(
        cumulativeDyPx: Float,
        pxPerSecond: Float = 16f,
        maxRangeMs: Long = MAX_EDGE_WHEEL_DELTA_MS
    ): Long {
        val safePxPerSec = pxPerSecond.coerceAtLeast(4f)
        val seconds = (-cumulativeDyPx / safePxPerSec).roundToLong()
        val rawMs = seconds * 1_000L
        return rawMs.coerceIn(-maxRangeMs, maxRangeMs)
    }

    fun formatSeekDeltaLabel(deltaMs: Long): String {
        val sec = (deltaMs / 1_000L)
        return when {
            sec > 0L -> "+${sec}s"
            sec < 0L -> "${sec}s"
            else -> "0s"
        }
    }
}
