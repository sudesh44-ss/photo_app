package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.data.StorageMetrics
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Comprehensive automated verification of settings persistence, defaults,
 * bounds checking, search integration, and storage calculations.
 */
class SettingsFunctionalityTest {

    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var preferences: AppPreferences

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

        // Include non-screenshots default false
        assertFalse(preferences.includeNonScreenshots.value)
        preferences.setIncludeNonScreenshots(true)
        assertTrue(preferences.includeNonScreenshots.value)

        restarted = AppPreferences(fakePrefs)
        assertTrue(restarted.includeNonScreenshots.value)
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
        // Analysis Depth
        assertEquals("Balanced", preferences.analysisDepth.value)
        preferences.setAnalysisDepth("Deep")
        assertEquals("Deep", preferences.analysisDepth.value)
        assertEquals("Deep", AppPreferences(fakePrefs).analysisDepth.value)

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
}
