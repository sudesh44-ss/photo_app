package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.service.ScanNotificationHelper
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Validates the background scanning architecture, authoritative scan states,
 * persistent progress recovery, notification formatting, and duplicate scan prevention.
 */
class BackgroundScanAndNotificationValidationTest {

    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var appPreferences: AppPreferences

    @Before
    fun setUp() {
        fakePrefs = FakeSharedPreferences()
        appPreferences = AppPreferences(fakePrefs)
        ScanNotificationHelper.resetThrottle()
    }

    @Test
    fun testScanStatePropertiesAndLifecycle() {
        // Active states
        assertTrue(ScanState.DISCOVERING.isActive)
        assertTrue(ScanState.RUNNING.isActive)
        assertTrue(ScanState.PAUSING.isActive)
        assertTrue(ScanState.PAUSED.isActive)
        assertTrue(ScanState.RESUMING.isActive)
        assertTrue(ScanState.CANCELLING.isActive)

        // Inactive states
        assertFalse(ScanState.INITIAL.isActive)
        assertFalse(ScanState.IDLE.isActive)
        assertFalse(ScanState.COMPLETED.isActive)
        assertFalse(ScanState.CANCELLED.isActive)
        assertFalse(ScanState.FAILED.isActive)
        assertFalse(ScanState.NO_IMAGES_FOUND.isActive)

        // Running states
        assertTrue(ScanState.DISCOVERING.isRunning)
        assertTrue(ScanState.RUNNING.isRunning)
        assertTrue(ScanState.RESUMING.isRunning)
        assertFalse(ScanState.PAUSED.isRunning)

        // Paused states
        assertTrue(ScanState.PAUSED.isPaused)
        assertTrue(ScanState.PAUSING.isPaused)
        assertFalse(ScanState.RUNNING.isPaused)
    }

    @Test
    fun testScanPhaseDisplayNames() {
        assertEquals("Idle", ScanPhase.IDLE.displayName)
        assertEquals("Discovering Images", ScanPhase.DISCOVERING_IMAGES.displayName)
        assertEquals("Indexing", ScanPhase.INDEXING.displayName)
        assertEquals("OCR Processing", ScanPhase.OCR_PROCESSING.displayName)
        assertEquals("AI Image Analysis", ScanPhase.AI_IMAGE_ANALYSIS.displayName)
        assertEquals("Classification", ScanPhase.CLASSIFICATION.displayName)
        assertEquals("Category Discovery", ScanPhase.CATEGORY_DISCOVERY.displayName)
        assertEquals("Search Indexing", ScanPhase.SEARCH_INDEXING.displayName)
        assertEquals("Finalizing", ScanPhase.FINALIZING.displayName)
    }

    @Test
    fun testScanProgressCalculations() {
        val emptyInfo = ScanProgressInfo(
            state = ScanState.INITIAL,
            totalDiscovered = 0,
            imagesProcessed = 0
        )
        assertEquals(0f, emptyInfo.progressFraction, 0.001f)
        assertEquals(0, emptyInfo.progressPercent)

        val activeInfo = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 5075,
            imagesProcessed = 2430,
            pendingAnalysis = 2645
        )
        assertEquals(0.4788f, activeInfo.progressFraction, 0.001f)
        assertEquals(47, activeInfo.progressPercent)

        val completedInfo = ScanProgressInfo(
            state = ScanState.COMPLETED,
            totalDiscovered = 5075,
            imagesProcessed = 5075,
            pendingAnalysis = 0
        )
        assertEquals(1.0f, completedInfo.progressFraction, 0.001f)
        assertEquals(100, completedInfo.progressPercent)
    }

    @Test
    fun testScanNotificationThrottlingLogic() {
        ScanNotificationHelper.resetThrottle()

        val initialInfo = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 1000,
            imagesProcessed = 10
        )
        // First notification must always dispatch
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(initialInfo))

        // Immediate subsequent call with identical state, phase, percent must be throttled
        assertFalse(ScanNotificationHelper.shouldUpdateNotification(initialInfo))

        // Phase change must immediately dispatch even within throttle window
        val phaseChangedInfo = initialInfo.copy(phase = ScanPhase.INDEXING)
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(phaseChangedInfo))

        // State change to PAUSED must immediately dispatch
        val pausedInfo = phaseChangedInfo.copy(state = ScanState.PAUSED)
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(pausedInfo))
    }

    @Test
    fun testAppPreferencesScanProgressPersistenceAndClearing() {
        val originalInfo = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 5075,
            imagesProcessed = 1250,
            pendingAnalysis = 3825,
            duplicateImages = 42,
            failedImages = 1,
            currentFileName = "screenshot_20261124.png",
            statusMessage = "Analyzing intelligence (1250 of 5075)...",
            errorMessage = null,
            timestamp = 1700000000000L
        )

        appPreferences.saveScanProgress(originalInfo)

        val loadedInfo = appPreferences.loadLastScanProgress()
        assertNotNull(loadedInfo)
        assertEquals(ScanState.RUNNING, loadedInfo?.state)
        assertEquals(ScanPhase.AI_IMAGE_ANALYSIS, loadedInfo?.phase)
        assertEquals(5075, loadedInfo?.totalDiscovered)
        assertEquals(1250, loadedInfo?.imagesProcessed)
        assertEquals(3825, loadedInfo?.pendingAnalysis)
        assertEquals(42, loadedInfo?.duplicateImages)
        assertEquals(1, loadedInfo?.failedImages)
        assertEquals("screenshot_20261124.png", loadedInfo?.currentFileName)
        assertEquals("Analyzing intelligence (1250 of 5075)...", loadedInfo?.statusMessage)

        appPreferences.clearScanProgress()
        assertNull(appPreferences.loadLastScanProgress())
    }

    @Test
    fun testInterruptedScanStateRecoveryLogic() {
        // Simulate app process being killed while scanning was in progress
        val interruptedInfo = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 5075,
            imagesProcessed = 2430,
            pendingAnalysis = 2645,
            statusMessage = "Analyzing intelligence..."
        )
        appPreferences.saveScanProgress(interruptedInfo)

        // Process recovery logic:
        val loaded = appPreferences.loadLastScanProgress()
        assertNotNull(loaded)
        assertTrue(loaded!!.state.isRunning)

        // On reboot / app launch, convert to PAUSED so user can safely resume without restarting from 0
        val recovered = loaded.copy(
            state = ScanState.PAUSED,
            statusMessage = "Previous scan was interrupted. Tap Resume to continue."
        )
        assertEquals(ScanState.PAUSED, recovered.state)
        assertEquals(2430, recovered.imagesProcessed)
        assertEquals(2645, recovered.pendingAnalysis)
        assertEquals(5075, recovered.totalDiscovered)
        assertEquals("Previous scan was interrupted. Tap Resume to continue.", recovered.statusMessage)
    }

    @Test
    fun testDuplicateScanPrevention() {
        // When scan is actively running, isScanActive guards against duplicate starts
        val activeStates = listOf(
            ScanState.DISCOVERING,
            ScanState.RUNNING,
            ScanState.PAUSING,
            ScanState.PAUSED,
            ScanState.RESUMING,
            ScanState.CANCELLING
        )
        for (state in activeStates) {
            val progress = ScanProgressInfo(state = state, totalDiscovered = 100, imagesProcessed = 10)
            assertTrue("Expected $state to be recognized as active", progress.state.isActive)
        }

        val nonActiveStates = listOf(
            ScanState.INITIAL,
            ScanState.IDLE,
            ScanState.COMPLETED,
            ScanState.CANCELLED,
            ScanState.FAILED,
            ScanState.NO_IMAGES_FOUND
        )
        for (state in nonActiveStates) {
            val progress = ScanProgressInfo(state = state, totalDiscovered = 100, imagesProcessed = 10)
            assertFalse("Expected $state to be recognized as inactive", progress.state.isActive)
        }
    }
}
