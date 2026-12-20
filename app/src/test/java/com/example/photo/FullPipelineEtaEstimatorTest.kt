package com.example.photo

import com.example.photo.data.ScanStageRates
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.model.FullPipelineEtaEstimator
import com.example.photo.model.FullPipelinePendingCounts
import com.example.photo.model.PipelineBenchmarkStage
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullPipelineEtaEstimatorTest {

    @Test
    fun `cold start defaults calculate immediate end-to-end remaining time across all 3 stages`() {
        val defaults = ScanStageRates()
        assertEquals(45f, defaults.hashRate, 0.001f)
        assertEquals(10f, defaults.ocrRate, 0.001f)
        assertEquals(6f, defaults.categoryRate, 0.001f)

        // 450/45 (10s) + 100/10 (10s) + 60/6 (10s) = 30s immediately without '--:--'
        val sec = FullPipelineEtaEstimator.computeTotalRemainingSeconds(
            pendingHash = 450,
            pendingOcr = 100,
            pendingCategory = 60,
            rates = defaults,
            isCompleted = false
        )
        assertEquals(30L, sec)
    }

    @Test
    fun `never hits zero while any pipeline stage still has pending work`() {
        val estimator = FullPipelineEtaEstimator()
        // Hashing finished, OCR finished, Category/Face discovery still has 6 items remaining -> 1s minimum, not 00:00
        val catStage = estimator.update(
            pendingCounts = FullPipelinePendingCounts(pendingHash = 0, pendingOcr = 0, pendingCategory = 6),
            activeStage = PipelineBenchmarkStage.CATEGORY,
            processedInActiveStage = 0,
            isCompleted = false,
            nowMs = 1_000L
        )
        assertEquals(1L, catStage.totalRemainingSeconds)
        assertEquals("00:01", catStage.badgeText)
        assertFalse(catStage.isCompleted)

        // Only when completed AND all pending == 0 does it reach 00:00
        val done = estimator.update(
            pendingCounts = FullPipelinePendingCounts(0, 0, 0),
            activeStage = PipelineBenchmarkStage.CATEGORY,
            processedInActiveStage = 6,
            isCompleted = true,
            nowMs = 2_000L
        )
        assertEquals(0L, done.totalRemainingSeconds)
        assertEquals("00:00", done.badgeText)
        assertTrue(done.isCompleted)
    }

    @Test
    fun `batch completion updates individual stage EMA rate with alpha 0_25`() {
        val estimator = FullPipelineEtaEstimator(ScanStageRates(hashRate = 40f, ocrRate = 10f, categoryRate = 6f))
        // Process 20 OCR items in 1000ms -> instant rate 20f -> 0.25*20 + 0.75*10 = 12.5f
        val updated = estimator.recordBatchCompletion(
            stage = PipelineBenchmarkStage.OCR,
            itemsProcessedInBatch = 20,
            batchDurationMs = 1_000L
        )
        assertEquals(40f, updated.hashRate, 0.001f)
        assertEquals(12.5f, updated.ocrRate, 0.001f)
        assertEquals(6f, updated.categoryRate, 0.001f)
    }

    @Test
    fun `pause freezes multi-stage countdown and resume recalculates cleanly`() {
        val estimator = FullPipelineEtaEstimator()
        val running = estimator.update(
            pendingCounts = FullPipelinePendingCounts(pendingHash = 90, pendingOcr = 50, pendingCategory = 30),
            activeStage = PipelineBenchmarkStage.HASH,
            processedInActiveStage = 10,
            nowMs = 1_000L
        )
        assertEquals(12L, running.totalRemainingSeconds)

        val paused = estimator.onPause(FullPipelinePendingCounts(pendingHash = 90, pendingOcr = 50, pendingCategory = 30))
        assertTrue(paused.isPaused)
        assertEquals("Paused · 00:12", paused.badgeText)

        val resumed = estimator.onResume(
            pendingCounts = FullPipelinePendingCounts(pendingHash = 0, pendingOcr = 40, pendingCategory = 12),
            processedCountInActiveStage = 60,
            activeStage = PipelineBenchmarkStage.OCR,
            nowMs = 10_000L
        )
        assertFalse(resumed.isPaused)
        // 40/10 (4s) + 12/6 (2s) = 6s
        assertEquals(6L, resumed.totalRemainingSeconds)
        assertEquals("00:06", resumed.badgeText)
    }

    @Test
    fun `deriveStagePendingCounts projects all 3 stages immediately on discovery`() {
        val discoveryInfo = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 1_000,
            imagesProcessed = 0,
            pendingAnalysis = 1_000,
            discoveryFraction = 0.5f
        )
        val derived = FullPipelineEtaEstimator.deriveStagePendingCounts(discoveryInfo)
        assertTrue(derived.pendingHash >= 1000)
        assertEquals(1_000, derived.pendingOcr)
        assertTrue(derived.pendingCategory > 0)
    }

    @Test
    fun `development registry includes Full-Pipeline Multi-Stage ETA entry v8_26_0`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.26.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Multi-Stage"))
    }
}
