package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.model.ScanEtaCalculator
import com.example.photo.model.ScanPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanEtaCalculatorTest {

    @Test
    fun `warmup returns Estimating when elapsed under 2s or processed under 15`() {
        val calc = ScanEtaCalculator()
        val s1 = calc.update(processedCount = 10, pendingCount = 200, activeElapsedMs = 1_500L, nowMs = 1_000L)
        assertTrue(s1.isWarmingUp)
        assertEquals("Estimating...", s1.badgeText)

        val s2 = calc.update(processedCount = 25, pendingCount = 185, activeElapsedMs = 1_800L, nowMs = 2_000L)
        assertTrue(s2.isWarmingUp)
        assertEquals("Estimating...", s2.badgeText)

        val s3 = calc.update(processedCount = 40, pendingCount = 170, activeElapsedMs = 2_500L, nowMs = 3_500L)
        assertFalse(s3.isWarmingUp)
        assertTrue(s3.remainingSeconds >= 1L)
    }

    @Test
    fun `ema smoothing dampens sudden folder throughput spikes with alpha 0_25`() {
        val r1 = ScanEtaCalculator.updateEmaRate(previousRate = 0f, instantRate = 20f)
        assertEquals(20f, r1, 0.001f)

        val r2 = ScanEtaCalculator.updateEmaRate(previousRate = 20f, instantRate = 100f)
        // 0.25 * 100 + 0.75 * 20 = 25 + 15 = 40
        assertEquals(40f, r2, 0.001f)
    }

    @Test
    fun `remaining seconds clamps to at least 00_01 during active stages and 00_00 only on completion`() {
        assertEquals(1L, ScanEtaCalculator.computeRemainingSeconds(pendingCount = 0, smoothedItemsPerSec = 25f, isCompleted = false))
        assertEquals(0L, ScanEtaCalculator.computeRemainingSeconds(pendingCount = 0, smoothedItemsPerSec = 25f, isCompleted = true))

        val calc = ScanEtaCalculator()
        calc.update(processedCount = 0, pendingCount = 120, activeElapsedMs = 0L, nowMs = 1_000L)
        val mid = calc.update(
            processedCount = 20,
            pendingCount = 100,
            activeElapsedMs = 2_100L,
            phase = ScanPhase.CATEGORY_DISCOVERY,
            nowMs = 3_100L
        )
        assertFalse(mid.isWarmingUp)
        assertTrue(mid.remainingSeconds >= 1L)

        val organizingAtZeroPending = calc.update(
            processedCount = 120,
            pendingCount = 0,
            activeElapsedMs = 5_000L,
            phase = ScanPhase.CATEGORY_DISCOVERY,
            isCompleted = false,
            nowMs = 6_000L
        )
        assertEquals("00:01", organizingAtZeroPending.badgeText)

        val finished = calc.update(
            processedCount = 120,
            pendingCount = 0,
            activeElapsedMs = 5_200L,
            phase = ScanPhase.IDLE,
            isCompleted = true,
            nowMs = 6_200L
        )
        assertEquals(0L, finished.remainingSeconds)
        assertEquals("00:00", finished.badgeText)
    }

    @Test
    fun `pause freezes remaining countdown and resume recalculates from pendingCount`() {
        val calc = ScanEtaCalculator()
        calc.update(processedCount = 0, pendingCount = 200, activeElapsedMs = 0L, nowMs = 1_000L)
        val running = calc.update(processedCount = 20, pendingCount = 180, activeElapsedMs = 2_200L, nowMs = 3_000L)
        assertFalse(running.isWarmingUp)

        val paused = calc.onPause(pendingCount = 180)
        assertTrue(paused.isPaused)
        assertTrue(paused.badgeText.startsWith("Paused · "))

        val resumed = calc.onResume(processedCount = 20, pendingCount = 90, activeElapsedMs = 2_200L, nowMs = 20_000L)
        assertFalse(resumed.isPaused)
        assertEquals(9L, resumed.remainingSeconds)
        assertEquals("00:09", resumed.badgeText)
    }

    @Test
    fun `development registry contains Scan ETA Countdown v8_25_0`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.25.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("ETA"))
    }
}
