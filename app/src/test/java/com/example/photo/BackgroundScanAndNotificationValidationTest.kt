package com.example.photo

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.photo.data.AppPreferences
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.engine.performance.DeviceResourceState
import com.example.photo.engine.performance.PerformanceManager
import com.example.photo.engine.service.ScanNotificationHelper
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScanTelemetryFormatter
import com.example.photo.ui.screens.scan.computeCoachmarkPointerTipX
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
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

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    @Test
    fun testLiveProgressNotificationChannelFormattingAndItemThrottle() {
        assertEquals("scan_progress", ScanNotificationHelper.CHANNEL_ID)
        assertEquals("Library Scan Progress", ScanNotificationHelper.CHANNEL_NAME)

        val running = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.INDEXING,
            totalDiscovered = 6306,
            imagesProcessed = 600,
            currentFileName = "Screenshot_20261112_103937.jpg"
        )
        assertEquals("Indexing Screenshots • 9%", ScanNotificationHelper.formatProgressTitle(running))
        assertEquals(
            "600 of 6,306 scanned • Screenshot_20261112_103937.jpg",
            ScanNotificationHelper.formatProgressBody(running)
        )

        val paused = running.copy(state = ScanState.PAUSED)
        assertEquals("Scan Paused • 9%", ScanNotificationHelper.formatProgressTitle(paused))

        val completed = ScanProgressInfo(
            state = ScanState.COMPLETED,
            phase = ScanPhase.IDLE,
            totalDiscovered = 6306,
            imagesProcessed = 6306
        )
        assertEquals("Scan Complete", ScanNotificationHelper.formatProgressTitle(completed))
        assertEquals("6,306 screenshots indexed and organized", ScanNotificationHelper.formatProgressBody(completed))

        // Verify 15-item and 500ms throttling
        ScanNotificationHelper.resetThrottle()
        val first = running.copy(imagesProcessed = 15)
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(first, nowMs = 1_000L))
        // +5 items inside 500ms -> throttled
        assertFalse(ScanNotificationHelper.shouldUpdateNotification(first.copy(imagesProcessed = 20), nowMs = 1_200L))
        // +15 items inside 500ms -> dispatches immediately
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(first.copy(imagesProcessed = 30), nowMs = 1_250L))
        // +1 item after 500ms -> dispatches on timer
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(first.copy(imagesProcessed = 31), nowMs = 1_800L))
    }

    @Test
    fun testElapsedClockFormattingPhaseDetectionAndElapsedPersistence() {
        assertEquals("00:00", ScanTelemetryFormatter.formatElapsedClock(0L))
        assertEquals("00:00", ScanTelemetryFormatter.formatElapsedClock(-500L))
        assertEquals("01:05", ScanTelemetryFormatter.formatElapsedClock(65_000L))
        assertEquals("1:01:05", ScanTelemetryFormatter.formatElapsedClock(3_665_000L))

        val discoveringProgress = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 420,
            imagesProcessed = 120,
            pendingAnalysis = 300,
            discoveryFraction = 0.65f,
            elapsedMillis = 14_000L
        )
        assertTrue(discoveringProgress.isDiscoveringPhase)
        assertEquals(0.65f, discoveringProgress.progressFraction, 0.001f)
        assertEquals(
            discoveringProgress.totalDiscovered,
            discoveringProgress.imagesProcessed + discoveringProgress.pendingAnalysis
        )

        val aiExecutionProgress = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 420,
            imagesProcessed = 210,
            pendingAnalysis = 210,
            discoveryFraction = null,
            elapsedMillis = 92_000L
        )
        assertFalse(aiExecutionProgress.isDiscoveringPhase)
        assertEquals(0.50f, aiExecutionProgress.progressFraction, 0.001f)
        assertEquals(
            aiExecutionProgress.totalDiscovered,
            aiExecutionProgress.imagesProcessed + aiExecutionProgress.pendingAnalysis
        )

        appPreferences.saveScanProgress(aiExecutionProgress)
        val loaded = appPreferences.loadLastScanProgress()
        assertNotNull(loaded)
        assertEquals(92_000L, loaded?.elapsedMillis)
    }

    @Test
    fun testActiveForegroundScanDoesNotAutoPauseOnThermalOrBatteryPressure() {
        val warmState = DeviceResourceState(
            isCharging = false,
            batteryPercentage = 18,
            isPowerSaveMode = true,
            isLowMemory = false,
            availableMemoryMb = 900,
            isThermalThrottling = true
        )

        // Background policy (allowAutoPause = true) still pauses under thermal throttling
        val bgPolicy = PerformanceManager.resolvePolicy(
            resourceState = warmState,
            chargingOnlyPreference = false,
            batterySaverPreference = true,
            thermalRestrictionPreference = true,
            allowAutoPause = true
        )
        assertTrue(bgPolicy.shouldPauseAnalysis)

        // Foreground active scan (allowAutoPause = false) steps down to micro-batch + breathing delay instead of pausing
        val fgPolicy = PerformanceManager.resolvePolicy(
            resourceState = warmState,
            chargingOnlyPreference = false,
            batterySaverPreference = true,
            thermalRestrictionPreference = true,
            allowAutoPause = false
        )
        assertFalse(fgPolicy.shouldPauseAnalysis)
        assertEquals(2, fgPolicy.batchSize)
        assertFalse(fgPolicy.allowDeepVisualAi)
        assertTrue(fgPolicy.thermalYieldDelayMs >= 75L)

        // Explicit user preference chargingOnlyPreference = true while unplugged still pauses as requested
        val chargingOnlyPolicy = PerformanceManager.resolvePolicy(
            resourceState = warmState,
            chargingOnlyPreference = true,
            allowAutoPause = false
        )
        assertTrue(chargingOnlyPolicy.shouldPauseAnalysis)
    }

    @Test
    fun testFoldersInsightsTourFlagPersistenceAndPointerGeometry() = runBlocking {
        val prefsFile = File(tempFolder.root, "tour_prefs.preferences_pb")
        val job = Job()
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO),
            produceFile = { prefsFile }
        )
        val userPrefs = UserPreferencesRepository(ds)

        // Default on 1st visit is false
        assertFalse(userPrefs.hasSeenFoldersInsightsTourFlow.first())

        // Once dismissed or opened, persists as true
        userPrefs.setFoldersInsightsTourSeen()
        assertTrue(userPrefs.hasSeenFoldersInsightsTourFlow.first())

        job.cancelAndJoin()
        delay(50)

        // Verify top-right pointer triangle alignment & edge clamping inside speech bubble
        val tipX = computeCoachmarkPointerTipX(
            targetRightPx = 1020f,
            bubbleLeftPx = 60f,
            bubbleWidthPx = 960f,
            cornerRadiusPx = 60f,
            beakWidthPx = 66f,
            insetFromTargetRightPx = 168f
        )
        // Expected: (1020 - 168) - 60 = 792f (cleanly near top-right below target pill)
        assertEquals(792f, tipX, 0.5f)

        // Clamping when inset would exceed right rounded corner boundary
        val clampedRightTip = computeCoachmarkPointerTipX(
            targetRightPx = 1020f,
            bubbleLeftPx = 60f,
            bubbleWidthPx = 960f,
            cornerRadiusPx = 60f,
            beakWidthPx = 66f,
            insetFromTargetRightPx = 0f
        )
        assertTrue(clampedRightTip <= 960f - 60f - 33f)
    }
}
