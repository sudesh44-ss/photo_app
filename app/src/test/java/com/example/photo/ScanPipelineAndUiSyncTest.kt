package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.performance.DeviceResourceState
import com.example.photo.engine.performance.PerformanceManager
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScanTelemetryFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanPipelineAndUiSyncTest {

    @Test
    fun `active foreground scan never auto-pauses after discovery even when charging-only or low battery applies`() {
        val drainedUnpluggedState = DeviceResourceState(
            isCharging = false,
            batteryPercentage = 15,
            isPowerSaveMode = true,
            isLowMemory = false,
            availableMemoryMb = 1200L,
            isThermalThrottling = true,
            isLightThermalWarm = true
        )

        val foregroundPolicy = PerformanceManager.resolvePolicy(
            resourceState = drainedUnpluggedState,
            chargingOnlyPreference = false,
            batterySaverPreference = true,
            thermalRestrictionPreference = true,
            configuredAnalysisMode = "Balanced",
            allowAutoPause = false
        )

        assertFalse(foregroundPolicy.shouldPauseAnalysis)
        assertTrue(foregroundPolicy.thermalYieldDelayMs >= 75L)
        assertEquals(2, foregroundPolicy.batchSize)

        val backgroundPolicy = PerformanceManager.resolvePolicy(
            resourceState = drainedUnpluggedState,
            chargingOnlyPreference = true,
            batterySaverPreference = true,
            thermalRestrictionPreference = true,
            configuredAnalysisMode = "Balanced",
            allowAutoPause = true
        )
        assertTrue(backgroundPolicy.shouldPauseAnalysis)
    }

    @Test
    fun `phase discovery vs AI processing flags switch cleanly at handoff`() {
        val discovering = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 1000,
            imagesProcessed = 200,
            pendingAnalysis = 800,
            discoveryFraction = 0.65f
        )
        assertTrue(discovering.isDiscoveringPhase)
        assertEquals(0.65f, discovering.progressFraction, 0.0001f)

        val aiProcessing = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 1000,
            imagesProcessed = 450,
            pendingAnalysis = 550,
            discoveryFraction = null
        )
        assertFalse(aiProcessing.isDiscoveringPhase)
        assertEquals(0.45f, aiProcessing.progressFraction, 0.0001f)
    }

    @Test
    fun `withLockStepCounters enforces processed + pending == discovered atomically with filename`() {
        val synced = ScanProgressInfo().withLockStepCounters(
            discovered = 3355,
            processed = 812,
            fileName = "1000008369.jpg",
            folderLabel = "Camera",
            nextPhase = ScanPhase.OCR_PROCESSING,
            nextState = ScanState.RUNNING,
            nextDiscoveryFraction = null,
            nextElapsedMillis = 102_400L
        )

        assertEquals(3355, synced.totalDiscovered)
        assertEquals(812, synced.imagesProcessed)
        assertEquals(2543, synced.pendingAnalysis)
        assertEquals(synced.totalDiscovered, synced.imagesProcessed + synced.pendingAnalysis)
        assertEquals("1000008369.jpg", synced.currentFileName)
        assertEquals("Camera", synced.currentFolderLabel)
        assertEquals("Camera • 1000008369.jpg", synced.statusMessage)
        assertEquals("01:42", ScanTelemetryFormatter.formatElapsedClock(synced.elapsedMillis))
    }

    @Test
    fun `DevelopmentRegistry includes v8_3_0 scan pipeline telemetry and handoff entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.3.0" }
        assertTrue(entry != null)
        assertTrue(entry!!.summary.contains("allowAutoPause=false"))
    }
}
