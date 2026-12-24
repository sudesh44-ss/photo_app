package com.example.photo.engine.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight, non-blocking coordinator for safe AI/ML native resource lifecycle management.
 *
 * - Never closes an active Interpreter / GPU Delegate mid-inference: each registered releaser
 *   must use non-blocking `tryLock()` and return `false` if busy.
 * - Tracks fullscreen video playback state so optional background AI work can defer cleanly.
 * - Exposes lightweight counters for debug diagnostics and JVM unit testing.
 */
object AiResourceLifecycleCoordinator {

    private val releasers = ConcurrentHashMap<String, () -> Boolean>()
    private val activePlaybackSessions = AtomicInteger(0)

    private val _isVideoPlaybackActive = MutableStateFlow(false)
    val isVideoPlaybackActive: StateFlow<Boolean> = _isVideoPlaybackActive.asStateFlow()

    val releaseAttempts = AtomicInteger(0)
    val releasedCount = AtomicInteger(0)
    val skippedBusyCount = AtomicInteger(0)

    fun registerIdleReleaser(name: String, releaser: () -> Boolean) {
        releasers[name] = releaser
    }

    fun unregisterIdleReleaser(name: String) {
        releasers.remove(name)
    }

    fun activePlaybackSessionCount(): Int = activePlaybackSessions.get()

    fun onVideoPlaybackStarted() {
        val count = activePlaybackSessions.incrementAndGet()
        _isVideoPlaybackActive.value = count > 0
        if (count == 1) {
            releaseIdleResources()
        }
    }

    fun onVideoPlaybackStopped() {
        val count = activePlaybackSessions.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
        _isVideoPlaybackActive.value = count > 0
    }

    fun shouldDeferBackgroundAi(): Boolean = activePlaybackSessions.get() > 0

    /**
     * Releases only currently-idle AI/ML resources under memory pressure.
     * Safe to call repeatedly and from any thread.
     */
    fun releaseIdleResources(): Int {
        var released = 0
        for ((_, releaser) in releasers) {
            releaseAttempts.incrementAndGet()
            val didRelease = runCatching { releaser() }.getOrDefault(false)
            if (didRelease) {
                released++
                releasedCount.incrementAndGet()
            } else {
                skippedBusyCount.incrementAndGet()
            }
        }
        return released
    }

    /**
     * Handles Android `ComponentCallbacks2` trim levels conservatively:
     * releases idle AI delegates ONLY on `RUNNING_LOW` (10), `RUNNING_CRITICAL` (15),
     * or `BACKGROUND` (>= 40) — NOT on transient `TRIM_MEMORY_UI_HIDDEN` (20).
     */
    fun onTrimMemory(level: Int): Int {
        return if (level == 10 || level == 15 || level >= 40) {
            releaseIdleResources()
        } else {
            0
        }
    }

    fun resetDiagnosticsForTest() {
        releasers.clear()
        activePlaybackSessions.set(0)
        _isVideoPlaybackActive.value = false
        releaseAttempts.set(0)
        releasedCount.set(0)
        skippedBusyCount.set(0)
    }
}
