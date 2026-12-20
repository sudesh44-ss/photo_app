package com.example.photo.model

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class ScanEtaSnapshot(
    val remainingSeconds: Long = 0L,
    val smoothedItemsPerSec: Float = 0f,
    val isWarmingUp: Boolean = true,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val badgeText: String = "Estimating..."
)

/**
 * Exponential Moving Average (`EMA`, alpha = 0.25f) throughput & Remaining Time (`ETA`) estimator
 * over rolling 1-second windows. Smooths out per-folder I/O bursts (`WhatsApp`, `Screenshots`,
 * `DCIM`), suppresses early jitter (`< 2s` or `< 15` items -> `"Estimating..."`), freezes cleanly
 * on Pause, recalculates on Resume, and clamps active post-analysis stages at `>= 00:01` until
 * `pendingCount == 0` completion (`00:00`).
 */
class ScanEtaCalculator(
    private val alpha: Float = DEFAULT_EMA_ALPHA,
    private val minRateItemsPerSec: Float = MIN_SMOOTHED_ITEMS_PER_SEC
) {

    private var smoothedRate: Float = 0f
    private var lastWindowWallMs: Long = 0L
    private var lastWindowProcessedCount: Int = 0
    private var warmedUpInSession: Boolean = false
    private var lastRemainingSec: Long = 0L
    private var isPausedState: Boolean = false

    @Synchronized
    fun reset() {
        smoothedRate = 0f
        lastWindowWallMs = 0L
        lastWindowProcessedCount = 0
        warmedUpInSession = false
        lastRemainingSec = 0L
        isPausedState = false
    }

    @Synchronized
    fun onPause(pendingCount: Int): ScanEtaSnapshot {
        isPausedState = true
        val frozenRemaining = if (warmedUpInSession) {
            lastRemainingSec.coerceAtLeast(if (pendingCount > 0) 1L else 0L)
        } else {
            0L
        }
        lastRemainingSec = frozenRemaining
        return ScanEtaSnapshot(
            remainingSeconds = frozenRemaining,
            smoothedItemsPerSec = smoothedRate,
            isWarmingUp = !warmedUpInSession,
            isPaused = true,
            isCompleted = false,
            badgeText = if (warmedUpInSession) {
                "Paused · ${formatCountdownClock(frozenRemaining)}"
            } else {
                "Paused"
            }
        )
    }

    @Synchronized
    fun onResume(
        processedCount: Int,
        pendingCount: Int,
        activeElapsedMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): ScanEtaSnapshot {
        isPausedState = false
        lastWindowWallMs = nowMs
        lastWindowProcessedCount = processedCount.coerceAtLeast(0)
        if (activeElapsedMs >= WARMUP_MIN_ELAPSED_MS && processedCount >= WARMUP_MIN_PROCESSED_COUNT) {
            warmedUpInSession = true
        }
        if (!warmedUpInSession) {
            return ScanEtaSnapshot(
                remainingSeconds = 0L,
                smoothedItemsPerSec = smoothedRate,
                isWarmingUp = true,
                isPaused = false,
                isCompleted = false,
                badgeText = "Estimating..."
            )
        }
        val recalculated = computeRemainingSeconds(
            pendingCount = pendingCount,
            smoothedItemsPerSec = smoothedRate,
            isCompleted = false
        )
        lastRemainingSec = recalculated
        return ScanEtaSnapshot(
            remainingSeconds = recalculated,
            smoothedItemsPerSec = smoothedRate,
            isWarmingUp = false,
            isPaused = false,
            isCompleted = false,
            badgeText = formatCountdownClock(recalculated)
        )
    }

    @Synchronized
    fun update(
        processedCount: Int,
        pendingCount: Int,
        activeElapsedMs: Long,
        phase: ScanPhase = ScanPhase.AI_IMAGE_ANALYSIS,
        discoveryFraction: Float? = null,
        isPaused: Boolean = false,
        isCompleted: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): ScanEtaSnapshot {
        if (isCompleted && pendingCount <= 0) {
            isPausedState = false
            lastRemainingSec = 0L
            return ScanEtaSnapshot(
                remainingSeconds = 0L,
                smoothedItemsPerSec = smoothedRate,
                isWarmingUp = false,
                isPaused = false,
                isCompleted = true,
                badgeText = "00:00"
            )
        }

        if (isPaused) {
            return onPause(pendingCount)
        }

        val safeProcessed = processedCount.coerceAtLeast(0)
        val safePending = pendingCount.coerceAtLeast(0)

        // Exclude paused idle gaps if transitioning directly from PAUSED back to RUNNING
        if (isPausedState) {
            isPausedState = false
            lastWindowWallMs = nowMs
            lastWindowProcessedCount = safeProcessed
        }

        if (lastWindowWallMs <= 0L) {
            lastWindowWallMs = nowMs
            lastWindowProcessedCount = safeProcessed
        } else {
            val dtMs = nowMs - lastWindowWallMs
            if (dtMs >= ROLLING_INTERVAL_MS) {
                val deltaItems = (safeProcessed - lastWindowProcessedCount).coerceAtLeast(0)
                val instantRate = deltaItems.toFloat() / (dtMs.toFloat() / 1000f)
                if (deltaItems > 0 || safeProcessed >= WARMUP_MIN_PROCESSED_COUNT) {
                    smoothedRate = updateEmaRate(smoothedRate, instantRate, alpha)
                }
                lastWindowWallMs = nowMs
                lastWindowProcessedCount = safeProcessed
            }
        }

        // Fallback cumulative rate if batches are huge before the first full 1-second boundary
        if (smoothedRate <= 0f && safeProcessed > 0 && activeElapsedMs >= 500L) {
            smoothedRate = safeProcessed.toFloat() / (activeElapsedMs.toFloat() / 1000f)
        }

        if (!warmedUpInSession &&
            activeElapsedMs >= WARMUP_MIN_ELAPSED_MS &&
            safeProcessed >= WARMUP_MIN_PROCESSED_COUNT
        ) {
            warmedUpInSession = true
        }

        if (!warmedUpInSession) {
            return ScanEtaSnapshot(
                remainingSeconds = 0L,
                smoothedItemsPerSec = smoothedRate,
                isWarmingUp = true,
                isPaused = false,
                isCompleted = false,
                badgeText = "Estimating..."
            )
        }

        // Estimate remaining discovery + classification workload so stage transitions never hit 00:00 early
        val stagePending = when {
            phase == ScanPhase.DISCOVERING_IMAGES && discoveryFraction != null && discoveryFraction in 0.05f..0.99f -> {
                val projectedTotal = (safeProcessed / discoveryFraction).roundToInt().coerceAtLeast(safeProcessed + safePending)
                (projectedTotal - safeProcessed).coerceAtLeast(safePending)
            }
            phase == ScanPhase.CATEGORY_DISCOVERY || phase == ScanPhase.SEARCH_INDEXING || phase == ScanPhase.FINALIZING -> {
                safePending.coerceAtLeast(1)
            }
            else -> safePending
        }

        val etaSeconds = computeRemainingSeconds(
            pendingCount = stagePending,
            smoothedItemsPerSec = smoothedRate,
            isCompleted = false,
            minRateItemsPerSec = minRateItemsPerSec
        )
        lastRemainingSec = etaSeconds
        return ScanEtaSnapshot(
            remainingSeconds = etaSeconds,
            smoothedItemsPerSec = smoothedRate,
            isWarmingUp = false,
            isPaused = false,
            isCompleted = false,
            badgeText = formatCountdownClock(etaSeconds)
        )
    }

    /**
     * Advances a UI 1000ms synchronized countdown display tick without wild upward jitter while
     * still converging smoothly toward the latest EMA calculation when rate drifts by `>= 3s`.
     */
    fun advanceDisplayTick(
        currentDisplayedSec: Long,
        latestEmaSec: Long,
        hasPendingWork: Boolean
    ): Long {
        if (!hasPendingWork) return 0L
        val target = latestEmaSec.coerceAtLeast(1L)
        if (currentDisplayedSec <= 0L) return target
        val stepped = (currentDisplayedSec - 1L).coerceAtLeast(1L)
        val drift = kotlin.math.abs(target - stepped)
        return when {
            drift <= 2L -> stepped
            target < stepped -> max(1L, stepped - kotlin.math.min(drift, 3L))
            else -> stepped + kotlin.math.min(drift, 3L)
        }
    }

    companion object {
        const val DEFAULT_EMA_ALPHA = 0.25f
        const val MIN_SMOOTHED_ITEMS_PER_SEC = 0.5f
        const val WARMUP_MIN_ELAPSED_MS = 2_000L
        const val WARMUP_MIN_PROCESSED_COUNT = 15
        const val ROLLING_INTERVAL_MS = 1_000L

        fun updateEmaRate(
            previousRate: Float,
            instantRate: Float,
            alpha: Float = DEFAULT_EMA_ALPHA
        ): Float {
            val safeInstant = instantRate.coerceAtLeast(0f)
            return if (previousRate <= 0f) {
                safeInstant
            } else {
                (alpha * safeInstant) + ((1f - alpha) * previousRate)
            }
        }

        fun computeRemainingSeconds(
            pendingCount: Int,
            smoothedItemsPerSec: Float,
            isCompleted: Boolean = false,
            minRateItemsPerSec: Float = MIN_SMOOTHED_ITEMS_PER_SEC
        ): Long {
            if (isCompleted && pendingCount <= 0) return 0L
            if (pendingCount <= 0) return 1L
            val safeRate = max(smoothedItemsPerSec, minRateItemsPerSec)
            return ceil(pendingCount.toDouble() / safeRate.toDouble())
                .toLong()
                .coerceAtLeast(1L)
        }

        fun formatCountdownClock(totalSeconds: Long): String {
            val clamped = totalSeconds.coerceAtLeast(0L).toInt()
            val hours = clamped / 3600
            val mins = (clamped % 3600) / 60
            val secs = clamped % 60
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }
    }
}
