package com.example.photo.model

import com.example.photo.data.ScanStageRates
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PipelineBenchmarkStage {
    HASH,
    OCR,
    CATEGORY
}

data class FullPipelinePendingCounts(
    val pendingHash: Int = 0,
    val pendingOcr: Int = 0,
    val pendingCategory: Int = 0
) {
    val totalPendingAcrossStages: Int
        get() = pendingHash.coerceAtLeast(0) +
            pendingOcr.coerceAtLeast(0) +
            pendingCategory.coerceAtLeast(0)
}

data class FullPipelineEtaSnapshot(
    val totalRemainingSeconds: Long = 0L,
    val stageRates: ScanStageRates = ScanStageRates(),
    val pendingCounts: FullPipelinePendingCounts = FullPipelinePendingCounts(),
    val activeStage: PipelineBenchmarkStage = PipelineBenchmarkStage.HASH,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val badgeText: String = "00:00"
)

/**
 * Multi-Stage End-to-End Pipeline ETA Estimator across **Duplicate Hashing + OCR Text Extraction +
 * Smart Category & Face Discovery**.
 *
 * - Initializes with device-specific DataStore historical rates (or calibrated cold-start defaults:
 *   `hashRate = 45f`, `ocrRate = 10f`, `categoryRate = 6f`) so remaining time is available
 *   immediately when `totalDiscovered > 0` without showing `--:--`.
 * - Updates each stage's throughput via Exponential Moving Average (`alpha = 0.25f`).
 * - Computes `ceil((pendingHash / hashRate) + (pendingOcr / ocrRate) + (pendingCategory / categoryRate))`,
 *   clamped to `>= 00:01` while any pipeline stage has `pending > 0`, and hits `00:00` only when all
 *   stages finish (`Pending == 0`).
 */
class FullPipelineEtaEstimator(
    initialRates: ScanStageRates = ScanStageRates(),
    private val alpha: Float = DEFAULT_EMA_ALPHA
) {

    @Volatile
    private var currentRates: ScanStageRates = sanitizeRates(initialRates)
    private var lastRemainingSec: Long = 0L
    private var lastStageWallMs: Long = 0L
    private var lastStageProcessedCount: Int = 0
    private var lastObservedStage: PipelineBenchmarkStage? = null
    private var isPausedState: Boolean = false

    @Synchronized
    fun seedPersistedRates(rates: ScanStageRates) {
        currentRates = sanitizeRates(rates)
    }

    @Synchronized
    fun getStageRates(): ScanStageRates = currentRates

    @Synchronized
    fun resetSession() {
        lastRemainingSec = 0L
        lastStageWallMs = 0L
        lastStageProcessedCount = 0
        lastObservedStage = null
        isPausedState = false
    }

    @Synchronized
    fun recordBatchCompletion(
        stage: PipelineBenchmarkStage,
        itemsProcessedInBatch: Int,
        batchDurationMs: Long
    ): ScanStageRates {
        if (itemsProcessedInBatch <= 0 || batchDurationMs <= 0L) return currentRates
        val instantRate = (itemsProcessedInBatch.toFloat() / (batchDurationMs.toFloat() / 1000f))
            .coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE)
        currentRates = when (stage) {
            PipelineBenchmarkStage.HASH -> currentRates.copy(
                hashRate = updateEmaStageRate(currentRates.hashRate, instantRate, alpha)
            )
            PipelineBenchmarkStage.OCR -> currentRates.copy(
                ocrRate = updateEmaStageRate(currentRates.ocrRate, instantRate, alpha)
            )
            PipelineBenchmarkStage.CATEGORY -> currentRates.copy(
                categoryRate = updateEmaStageRate(currentRates.categoryRate, instantRate, alpha)
            )
        }
        return currentRates
    }

    @Synchronized
    fun onPause(pendingCounts: FullPipelinePendingCounts): FullPipelineEtaSnapshot {
        isPausedState = true
        val frozenSec = lastRemainingSec.coerceAtLeast(if (pendingCounts.totalPendingAcrossStages > 0) 1L else 0L)
        lastRemainingSec = frozenSec
        return FullPipelineEtaSnapshot(
            totalRemainingSeconds = frozenSec,
            stageRates = currentRates,
            pendingCounts = pendingCounts,
            activeStage = lastObservedStage ?: PipelineBenchmarkStage.OCR,
            isPaused = true,
            isCompleted = false,
            badgeText = if (frozenSec > 0L) {
                "Paused · ${ScanEtaCalculator.formatCountdownClock(frozenSec)}"
            } else {
                "Paused"
            }
        )
    }

    @Synchronized
    fun onResume(
        pendingCounts: FullPipelinePendingCounts,
        processedCountInActiveStage: Int,
        activeStage: PipelineBenchmarkStage,
        nowMs: Long = System.currentTimeMillis()
    ): FullPipelineEtaSnapshot {
        isPausedState = false
        lastStageWallMs = nowMs
        lastStageProcessedCount = processedCountInActiveStage.coerceAtLeast(0)
        lastObservedStage = activeStage

        val remaining = computeTotalRemainingSeconds(
            pendingHash = pendingCounts.pendingHash,
            pendingOcr = pendingCounts.pendingOcr,
            pendingCategory = pendingCounts.pendingCategory,
            rates = currentRates,
            isCompleted = false
        )
        lastRemainingSec = remaining
        return FullPipelineEtaSnapshot(
            totalRemainingSeconds = remaining,
            stageRates = currentRates,
            pendingCounts = pendingCounts,
            activeStage = activeStage,
            isPaused = false,
            isCompleted = false,
            badgeText = ScanEtaCalculator.formatCountdownClock(remaining)
        )
    }

    @Synchronized
    fun update(
        pendingCounts: FullPipelinePendingCounts,
        activeStage: PipelineBenchmarkStage,
        processedInActiveStage: Int,
        isPaused: Boolean = false,
        isCompleted: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): FullPipelineEtaSnapshot {
        if (isCompleted && pendingCounts.totalPendingAcrossStages <= 0) {
            isPausedState = false
            lastRemainingSec = 0L
            return FullPipelineEtaSnapshot(
                totalRemainingSeconds = 0L,
                stageRates = currentRates,
                pendingCounts = pendingCounts,
                activeStage = PipelineBenchmarkStage.CATEGORY,
                isPaused = false,
                isCompleted = true,
                badgeText = "00:00"
            )
        }

        if (isPaused) {
            return onPause(pendingCounts)
        }

        if (isPausedState || lastObservedStage != activeStage) {
            isPausedState = false
            lastObservedStage = activeStage
            lastStageWallMs = nowMs
            lastStageProcessedCount = processedInActiveStage.coerceAtLeast(0)
        } else {
            val dtMs = nowMs - lastStageWallMs
            val safeProcessed = processedInActiveStage.coerceAtLeast(0)
            if (dtMs >= ROLLING_INTERVAL_MS) {
                val deltaItems = (safeProcessed - lastStageProcessedCount).coerceAtLeast(0)
                if (deltaItems > 0) {
                    recordBatchCompletion(
                        stage = activeStage,
                        itemsProcessedInBatch = deltaItems,
                        batchDurationMs = dtMs
                    )
                }
                lastStageWallMs = nowMs
                lastStageProcessedCount = safeProcessed
            }
        }

        val remaining = computeTotalRemainingSeconds(
            pendingHash = pendingCounts.pendingHash,
            pendingOcr = pendingCounts.pendingOcr,
            pendingCategory = pendingCounts.pendingCategory,
            rates = currentRates,
            isCompleted = false
        )
        lastRemainingSec = remaining
        return FullPipelineEtaSnapshot(
            totalRemainingSeconds = remaining,
            stageRates = currentRates,
            pendingCounts = pendingCounts,
            activeStage = activeStage,
            isPaused = false,
            isCompleted = false,
            badgeText = ScanEtaCalculator.formatCountdownClock(remaining)
        )
    }

    fun advanceDisplayTick(
        currentDisplayedSec: Long,
        targetRemainingSec: Long,
        hasAnyPendingWork: Boolean
    ): Long {
        if (!hasAnyPendingWork) return 0L
        val safeTarget = targetRemainingSec.coerceAtLeast(1L)
        if (currentDisplayedSec <= 0L) return safeTarget
        val stepped = (currentDisplayedSec - 1L).coerceAtLeast(1L)
        val drift = abs(safeTarget - stepped)
        return when {
            drift <= 2L -> stepped
            safeTarget < stepped -> max(1L, stepped - min(drift, 3L))
            else -> stepped + min(drift, 3L)
        }
    }

    companion object {
        const val DEFAULT_EMA_ALPHA = 0.25f
        const val MIN_STAGE_RATE = 0.5f
        const val MAX_STAGE_RATE = 500f
        const val ROLLING_INTERVAL_MS = 1_000L

        fun sanitizeRates(rates: ScanStageRates): ScanStageRates = ScanStageRates(
            hashRate = rates.hashRate.coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE),
            ocrRate = rates.ocrRate.coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE),
            categoryRate = rates.categoryRate.coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE)
        )

        fun updateEmaStageRate(
            previousRate: Float,
            instantRate: Float,
            alpha: Float = DEFAULT_EMA_ALPHA
        ): Float {
            val safeInstant = instantRate.coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE)
            val safePrev = previousRate.coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE)
            return ((alpha * safeInstant) + ((1f - alpha) * safePrev))
                .coerceIn(MIN_STAGE_RATE, MAX_STAGE_RATE)
        }

        fun computeTotalRemainingSeconds(
            pendingHash: Int,
            pendingOcr: Int,
            pendingCategory: Int,
            hashRate: Float,
            ocrRate: Float,
            categoryRate: Float,
            isCompleted: Boolean = false
        ): Long {
            val pHash = pendingHash.coerceAtLeast(0)
            val pOcr = pendingOcr.coerceAtLeast(0)
            val pCat = pendingCategory.coerceAtLeast(0)
            if (isCompleted && pHash == 0 && pOcr == 0 && pCat == 0) return 0L
            if (pHash == 0 && pOcr == 0 && pCat == 0) return 1L

            val hSec = pHash.toDouble() / max(hashRate, MIN_STAGE_RATE).toDouble()
            val oSec = pOcr.toDouble() / max(ocrRate, MIN_STAGE_RATE).toDouble()
            val cSec = pCat.toDouble() / max(categoryRate, MIN_STAGE_RATE).toDouble()
            return ceil(hSec + oSec + cSec).toLong().coerceAtLeast(1L)
        }

        fun computeTotalRemainingSeconds(
            pendingHash: Int,
            pendingOcr: Int,
            pendingCategory: Int,
            rates: ScanStageRates,
            isCompleted: Boolean = false
        ): Long = computeTotalRemainingSeconds(
            pendingHash = pendingHash,
            pendingOcr = pendingOcr,
            pendingCategory = pendingCategory,
            hashRate = rates.hashRate,
            ocrRate = rates.ocrRate,
            categoryRate = rates.categoryRate,
            isCompleted = isCompleted
        )

        fun mapScanPhaseToBenchmarkStage(phase: ScanPhase): PipelineBenchmarkStage = when (phase) {
            ScanPhase.DISCOVERING_IMAGES,
            ScanPhase.SCANNING_SCREENSHOTS,
            ScanPhase.SCANNING_NON_SCREENSHOTS,
            ScanPhase.INDEXING -> PipelineBenchmarkStage.HASH
            ScanPhase.OCR_PROCESSING,
            ScanPhase.AI_IMAGE_ANALYSIS,
            ScanPhase.CLASSIFICATION -> PipelineBenchmarkStage.OCR
            ScanPhase.CATEGORY_DISCOVERY,
            ScanPhase.SEARCH_INDEXING,
            ScanPhase.FINALIZING,
            ScanPhase.IDLE -> PipelineBenchmarkStage.CATEGORY
        }

        /**
         * Derives accurate non-zero remaining counts across all three pipeline stages even when
         * only partial telemetry (`totalDiscovered`, `discoveryFraction`, or `pendingAnalysis`)
         * is currently populated.
         */
        fun deriveStagePendingCounts(
            info: ScanProgressInfo,
            displayDiscovered: Int = info.totalDiscovered,
            displayPending: Int = info.pendingAnalysis
        ): FullPipelinePendingCounts {
            if (info.state == ScanState.COMPLETED && displayPending <= 0 &&
                info.pendingHashCount <= 0 && info.pendingOcrCount <= 0 && info.pendingCategoryCount <= 0
            ) {
                return FullPipelinePendingCounts(0, 0, 0)
            }

            if (info.pendingHashCount > 0 || info.pendingOcrCount > 0 || info.pendingCategoryCount > 0) {
                return FullPipelinePendingCounts(
                    pendingHash = info.pendingHashCount.coerceAtLeast(0),
                    pendingOcr = info.pendingOcrCount.coerceAtLeast(0),
                    pendingCategory = info.pendingCategoryCount.coerceAtLeast(0)
                )
            }

            val total = displayDiscovered.coerceAtLeast(0)
            val pending = displayPending.coerceAtLeast(0)
            val frac = info.discoveryFraction

            return when (mapScanPhaseToBenchmarkStage(info.phase)) {
                PipelineBenchmarkStage.HASH -> {
                    val remHash = if (frac != null && frac in 0.01f..0.99f && total > 0) {
                        val estTotal = (total / frac).roundToInt().coerceAtLeast(total)
                        (estTotal - total).coerceAtLeast(1)
                    } else {
                        maxOf(pending, if (total > 0) (total / 4).coerceAtLeast(1) else 0)
                    }
                    val estOcr = pending
                    val estCat = maxOf(pending / 3, if (total > 0) maxOf(total / 10, 1) else 0)
                    FullPipelinePendingCounts(remHash, estOcr, estCat)
                }
                PipelineBenchmarkStage.OCR -> {
                    val estCat = maxOf(pending / 3, if (total > 0) 1 else 0)
                    FullPipelinePendingCounts(0, pending, estCat)
                }
                PipelineBenchmarkStage.CATEGORY -> {
                    val remCat = maxOf(pending, 1)
                    FullPipelinePendingCounts(0, 0, remCat)
                }
            }
        }
    }
}
