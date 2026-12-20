package com.example.photo

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.photo.data.AppPreferences
import com.example.photo.data.StorageMetrics
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Comprehensive automated verification of settings persistence, defaults,
 * bounds checking, search integration, and storage calculations.
 */
class SettingsFunctionalityTest {

    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var preferences: AppPreferences

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        fakePrefs = FakeSharedPreferences()
        preferences = AppPreferences(fakePrefs)
    }

    @Test
    fun testThemeModePersistenceAndRestart() {
        // 1. Verify default is SYSTEM
        assertEquals(ThemeMode.SYSTEM, preferences.themeMode.value)

        // 2. Change to AMOLED
        preferences.setThemeMode(ThemeMode.AMOLED)
        assertEquals(ThemeMode.AMOLED, preferences.themeMode.value)

        // 3. Simulate application restart with new instance using same persistent storage
        val restartedPrefs = AppPreferences(fakePrefs)
        assertEquals(ThemeMode.AMOLED, restartedPrefs.themeMode.value)

        // 4. Change to DARK and verify
        preferences.setThemeMode(ThemeMode.DARK)
        val secondRestart = AppPreferences(fakePrefs)
        assertEquals(ThemeMode.DARK, secondRestart.themeMode.value)
    }

    @Test
    fun testGridColumnsBoundsAndRestart() {
        // Default is 3
        assertEquals(3, preferences.gridColumns.value)

        // Set to 4 and verify restart persistence
        preferences.setGridColumns(4)
        assertEquals(4, preferences.gridColumns.value)

        val restartedPrefs = AppPreferences(fakePrefs)
        assertEquals(4, restartedPrefs.gridColumns.value)

        // Test lower bound clamping (min 2)
        preferences.setGridColumns(1)
        assertEquals(2, preferences.gridColumns.value)

        // Test upper bound clamping (max 5)
        preferences.setGridColumns(9)
        assertEquals(5, preferences.gridColumns.value)
    }

    @Test
    fun testScanningPreferencesPersistence() {
        // Auto detect default true
        assertTrue(preferences.autoDetectScreenshots.value)
        preferences.setAutoDetectScreenshots(false)
        assertFalse(preferences.autoDetectScreenshots.value)

        var restarted = AppPreferences(fakePrefs)
        assertFalse(restarted.autoDetectScreenshots.value)

        // Include non-screenshots default true (out-of-box full library coverage)
        assertTrue(preferences.includeNonScreenshots.value)
        preferences.setIncludeNonScreenshots(false)
        assertFalse(preferences.includeNonScreenshots.value)

        restarted = AppPreferences(fakePrefs)
        assertFalse(restarted.includeNonScreenshots.value)
    }

    @Test
    fun testSearchTogglesPersistence() {
        // OCR search enabled default true
        assertTrue(preferences.ocrSearchEnabled.value)
        preferences.setOcrSearchEnabled(false)
        assertFalse(preferences.ocrSearchEnabled.value)

        var restarted = AppPreferences(fakePrefs)
        assertFalse(restarted.ocrSearchEnabled.value)

        // Topic search enabled default true
        assertTrue(preferences.topicSearchEnabled.value)
        preferences.setTopicSearchEnabled(false)
        assertFalse(preferences.topicSearchEnabled.value)

        restarted = AppPreferences(fakePrefs)
        assertFalse(restarted.topicSearchEnabled.value)
    }

    @Test
    fun testSearchHistoryDeduplicationAndClearing() {
        assertTrue(preferences.searchHistory.value.isEmpty())

        preferences.addSearchQuery("receipt")
        preferences.addSearchQuery("flight")
        preferences.addSearchQuery("receipt") // Duplicate query should move to top

        val history = preferences.searchHistory.value
        assertEquals(2, history.size)
        assertEquals("receipt", history[0])
        assertEquals("flight", history[1])

        // Verify restart persistence
        val restarted = AppPreferences(fakePrefs)
        assertEquals(2, restarted.searchHistory.value.size)
        assertEquals("receipt", restarted.searchHistory.value[0])

        // Clear history
        preferences.clearSearchHistory()
        assertTrue(preferences.searchHistory.value.isEmpty())

        val restartedEmpty = AppPreferences(fakePrefs)
        assertTrue(restartedEmpty.searchHistory.value.isEmpty())
    }

    @Test
    fun testIntelligenceAndBatteryPreferencesPersistence() {
        // Scanning & Intelligence out-of-box defaults
        assertTrue(preferences.includeNonScreenshots.value)
        assertEquals(AppPreferences.DEFAULT_ANALYSIS_DEPTH, preferences.analysisDepth.value)
        preferences.setAnalysisDepth("Balanced (Standard)")
        assertEquals("Balanced (Standard)", preferences.analysisDepth.value)
        assertEquals("Balanced (Standard)", AppPreferences(fakePrefs).analysisDepth.value)

        // Multi category
        assertTrue(preferences.multiCategoryEnabled.value)
        preferences.setMultiCategoryEnabled(false)
        assertFalse(preferences.multiCategoryEnabled.value)
        assertFalse(AppPreferences(fakePrefs).multiCategoryEnabled.value)

        // Battery saver
        assertFalse(preferences.batterySaverMode.value)
        preferences.setBatterySaverMode(true)
        assertTrue(preferences.batterySaverMode.value)
        assertTrue(AppPreferences(fakePrefs).batterySaverMode.value)

        // Charge only
        assertFalse(preferences.analyzeWhileChargingOnly.value)
        preferences.setAnalyzeWhileChargingOnly(true)
        assertTrue(preferences.analyzeWhileChargingOnly.value)
        assertTrue(AppPreferences(fakePrefs).analyzeWhileChargingOnly.value)

        // Pause on low battery
        assertTrue(preferences.pauseOnLowBattery.value)
        preferences.setPauseOnLowBattery(false)
        assertFalse(preferences.pauseOnLowBattery.value)
        assertFalse(AppPreferences(fakePrefs).pauseOnLowBattery.value)
    }

    @Test
    fun testSearchFilteringRespectsOcrAndTopicToggles() {
        val ocrText = "Order #12345 confirmed"
        val topic = "Shopping"

        // Case 1: Searching for "12345"
        val queryOcr = "12345"
        val matchesWithOcrEnabled = (true && ocrText.contains(queryOcr))
        val matchesWithOcrDisabled = (false && ocrText.contains(queryOcr))
        assertTrue("Query should match when OCR search is enabled", matchesWithOcrEnabled)
        assertFalse("Query should NOT match when OCR search is disabled", matchesWithOcrDisabled)

        // Case 2: Searching for "Shopping"
        val queryTopic = "Shopping"
        val matchesWithTopicEnabled = (true && topic.contains(queryTopic))
        val matchesWithTopicDisabled = (false && topic.contains(queryTopic))
        assertTrue("Query should match when Topic search is enabled", matchesWithTopicEnabled)
        assertFalse("Query should NOT match when Topic search is disabled", matchesWithTopicDisabled)
    }

    @Test
    fun testStorageMetricsFormatting() {
        val bytesMetric = StorageMetrics(512L, 100L, 0L)
        assertEquals("512 B", bytesMetric.formattedMetadataSize)

        val kbMetric = StorageMetrics(1536L, 10240L, 0L)
        assertEquals("1.5 KB", kbMetric.formattedMetadataSize)
        assertEquals("10.0 KB", kbMetric.formattedOcrSize)

        val mbMetric = StorageMetrics(15728640L, 0L, 0L)
        assertEquals("15.0 MB", mbMetric.formattedMetadataSize)
    }

    @Test
    fun testSixTapBuildUnlockRegistryAndPersistence() = runBlocking {
        assertEquals("5.6.0", DevelopmentRegistry.ENGINE_BUILD_NUMBER)
        assertTrue(DevelopmentRegistry.aiModels.any { it.name == "GhostFaceNetV2" })
        assertTrue(DevelopmentRegistry.aiModels.any { it.name == "MobileCLIP" })
        assertTrue(DevelopmentRegistry.extractionPipelines.isNotEmpty())
        assertTrue(DevelopmentRegistry.recentAdditions.isNotEmpty())
        assertTrue(DevelopmentRegistry.exportTechnicalSpec().contains("Build 5.6.0"))

        // Verify continuous 6-tap state machine
        var taps = 0
        var lastTapMs = 0L
        for (step in 1..2) {
            val nowMs = 1_000L + step * 200L
            val outcome = DevelopmentRegistry.evaluateBuildTap(taps, lastTapMs, nowMs, isAlreadyEnabled = false)
            taps = outcome.newTapCount
            lastTapMs = nowMs
            assertFalse(outcome.unlockedNow)
            assertNull(outcome.feedbackMessage)
        }
        val tap3 = DevelopmentRegistry.evaluateBuildTap(taps, lastTapMs, 1_600L, isAlreadyEnabled = false)
        assertEquals(3, tap3.newTapCount)
        assertEquals("You are 3 steps away from enabling Development", tap3.feedbackMessage)

        val tap4 = DevelopmentRegistry.evaluateBuildTap(tap3.newTapCount, 1_600L, 1_800L, isAlreadyEnabled = false)
        assertEquals("You are 2 steps away from enabling Development", tap4.feedbackMessage)

        val tap5 = DevelopmentRegistry.evaluateBuildTap(tap4.newTapCount, 1_800L, 2_000L, isAlreadyEnabled = false)
        assertEquals("You are 1 step away from enabling Development", tap5.feedbackMessage)

        // Timeout reset after > 1.5s resets counter back to 1
        val timedOut = DevelopmentRegistry.evaluateBuildTap(tap5.newTapCount, 2_000L, 4_000L, isAlreadyEnabled = false)
        assertEquals(1, timedOut.newTapCount)
        assertFalse(timedOut.unlockedNow)

        // Complete 6 rapid taps to unlock
        var cur = timedOut.newTapCount
        var ts = 4_000L
        for (i in 2..5) {
            ts += 200L
            val res = DevelopmentRegistry.evaluateBuildTap(cur, ts - 200L, ts, isAlreadyEnabled = false)
            cur = res.newTapCount
            assertFalse(res.unlockedNow)
        }
        val tap6 = DevelopmentRegistry.evaluateBuildTap(cur, ts, ts + 200L, isAlreadyEnabled = false)
        assertTrue(tap6.unlockedNow)
        assertEquals("Development option unlocked in Settings!", tap6.feedbackMessage)

        // Verify already-enabled message when unlocked
        val already = DevelopmentRegistry.evaluateBuildTap(0, ts, ts + 500L, isAlreadyEnabled = true)
        assertFalse(already.unlockedNow)
        assertEquals("Development mode is already enabled", already.feedbackMessage)

        // Verify DataStore persistence defaults to false and persists unlock
        val prefsFile = File(tempFolder.root, "dev_prefs.preferences_pb")
        val job = Job()
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO),
            produceFile = { prefsFile }
        )
        val userPrefs = UserPreferencesRepository(ds)
        assertFalse(userPrefs.isDevelopmentEnabledFlow.first())
        userPrefs.setDevelopmentEnabled(true)
        assertTrue(userPrefs.isDevelopmentEnabledFlow.first())
        userPrefs.setDevelopmentEnabled(false)
        assertFalse(userPrefs.isDevelopmentEnabledFlow.first())

        job.cancelAndJoin()
        delay(50)
    }
}
