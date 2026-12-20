package com.example.photo.navigation

import android.os.SystemClock

/**
 * Prevents accidental rapid double-taps from pushing duplicate routes or stuttering
 * Jetpack Compose transitions on 120Hz displays.
 */
class NavigationDebounceGuard(
    private val debounceWindowMs: Long = DEFAULT_DEBOUNCE_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    companion object {
        const val DEFAULT_DEBOUNCE_MS: Long = 350L
    }

    @Volatile
    private var lastNavTimeMs: Long = Long.MIN_VALUE

    @Volatile
    private var lastTarget: Any? = null

    fun shouldAllowNavigation(target: Any, nowMs: Long = clockMs()): Boolean {
        val elapsed = if (lastNavTimeMs == Long.MIN_VALUE) Long.MAX_VALUE else (nowMs - lastNavTimeMs)
        if (elapsed in 0L until debounceWindowMs && lastTarget == target) {
            return false
        }
        if (elapsed in 0L until (debounceWindowMs / 2L)) {
            return false
        }
        lastNavTimeMs = nowMs
        lastTarget = target
        return true
    }

    fun reset() {
        lastNavTimeMs = Long.MIN_VALUE
        lastTarget = null
    }
}
