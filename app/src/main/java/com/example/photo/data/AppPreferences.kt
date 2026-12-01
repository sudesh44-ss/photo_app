package com.example.photo.data

import android.content.Context
import android.content.SharedPreferences
import com.example.photo.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages persistent user preferences with SharedPreferences persistence.
 */
class AppPreferences(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.getSharedPreferences("photo_app_preferences", Context.MODE_PRIVATE)
    )

    // Appearance
    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _gridColumns = MutableStateFlow(prefs.getInt(KEY_GRID_COLUMNS, 3))
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    // Scanning & Library
    private val _autoDetectScreenshots = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DETECT, true))
    val autoDetectScreenshots: StateFlow<Boolean> = _autoDetectScreenshots.asStateFlow()

    private val _includeNonScreenshots = MutableStateFlow(prefs.getBoolean(KEY_INCLUDE_NON_SCREENSHOTS, false))
    val includeNonScreenshots: StateFlow<Boolean> = _includeNonScreenshots.asStateFlow()

    // Auto-Index Notifications
    private val _autoIndexNotifications = MutableStateFlow(prefs.getBoolean(KEY_AUTO_INDEX_NOTIFICATIONS, true))
    val autoIndexNotifications: StateFlow<Boolean> = _autoIndexNotifications.asStateFlow()

    private val _notifyOnNewCategories = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_NEW_CATEGORIES, true))
    val notifyOnNewCategories: StateFlow<Boolean> = _notifyOnNewCategories.asStateFlow()

    private val _notifyOnNewScreenshots = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_NEW_SCREENSHOTS, true))
    val notifyOnNewScreenshots: StateFlow<Boolean> = _notifyOnNewScreenshots.asStateFlow()

    // Search & Suggestions
    private val _searchHistoryEnabled = MutableStateFlow(prefs.getBoolean(KEY_SEARCH_HISTORY_ENABLED, true))
    val searchHistoryEnabled: StateFlow<Boolean> = _searchHistoryEnabled.asStateFlow()

    private val _searchHistory = MutableStateFlow(loadSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _ocrSearchEnabled = MutableStateFlow(prefs.getBoolean(KEY_OCR_SEARCH_ENABLED, true))
    val ocrSearchEnabled: StateFlow<Boolean> = _ocrSearchEnabled.asStateFlow()

    private val _topicSearchEnabled = MutableStateFlow(prefs.getBoolean(KEY_TOPIC_SEARCH_ENABLED, true))
    val topicSearchEnabled: StateFlow<Boolean> = _topicSearchEnabled.asStateFlow()

    // Intelligence & Classification
    private val _analysisDepth = MutableStateFlow(prefs.getString(KEY_ANALYSIS_DEPTH, "Balanced") ?: "Balanced")
    val analysisDepth: StateFlow<String> = _analysisDepth.asStateFlow()

    private val _multiCategoryEnabled = MutableStateFlow(prefs.getBoolean(KEY_MULTI_CATEGORY, true))
    val multiCategoryEnabled: StateFlow<Boolean> = _multiCategoryEnabled.asStateFlow()

    private val _learnFromCorrections = MutableStateFlow(prefs.getBoolean(KEY_LEARN_CORRECTIONS, true))
    val learnFromCorrections: StateFlow<Boolean> = _learnFromCorrections.asStateFlow()

    private val _allowSimilarityLearning = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_SIMILARITY_LEARNING, true))
    val allowSimilarityLearning: StateFlow<Boolean> = _allowSimilarityLearning.asStateFlow()

    private val _reviewUncertainClassifications = MutableStateFlow(prefs.getBoolean(KEY_REVIEW_UNCERTAIN, true))
    val reviewUncertainClassifications: StateFlow<Boolean> = _reviewUncertainClassifications.asStateFlow()

    // Performance & Battery
    private val _batterySaverMode = MutableStateFlow(prefs.getBoolean(KEY_BATTERY_SAVER, false))
    val batterySaverMode: StateFlow<Boolean> = _batterySaverMode.asStateFlow()

    private val _analyzeWhileChargingOnly = MutableStateFlow(prefs.getBoolean(KEY_CHARGE_ONLY, false))
    val analyzeWhileChargingOnly: StateFlow<Boolean> = _analyzeWhileChargingOnly.asStateFlow()

    private val _pauseOnLowBattery = MutableStateFlow(prefs.getBoolean(KEY_PAUSE_LOW_BATTERY, true))
    val pauseOnLowBattery: StateFlow<Boolean> = _pauseOnLowBattery.asStateFlow()

    // Privacy & Security
    private val _hideAppInRecents = MutableStateFlow(prefs.getBoolean(KEY_HIDE_IN_RECENTS, false))
    val hideAppInRecents: StateFlow<Boolean> = _hideAppInRecents.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setGridColumns(columns: Int) {
        val safe = columns.coerceIn(2, 5)
        prefs.edit().putInt(KEY_GRID_COLUMNS, safe).apply()
        _gridColumns.value = safe
    }

    fun setAutoDetectScreenshots(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DETECT, enabled).apply()
        _autoDetectScreenshots.value = enabled
    }

    fun setIncludeNonScreenshots(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_NON_SCREENSHOTS, enabled).apply()
        _includeNonScreenshots.value = enabled
    }

    fun setAutoIndexNotifications(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_INDEX_NOTIFICATIONS, enabled).apply()
        _autoIndexNotifications.value = enabled
    }

    fun setNotifyOnNewCategories(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_NEW_CATEGORIES, enabled).apply()
        _notifyOnNewCategories.value = enabled
    }

    fun setNotifyOnNewScreenshots(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_NEW_SCREENSHOTS, enabled).apply()
        _notifyOnNewScreenshots.value = enabled
    }

    fun setOcrSearchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OCR_SEARCH_ENABLED, enabled).apply()
        _ocrSearchEnabled.value = enabled
    }

    fun setTopicSearchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TOPIC_SEARCH_ENABLED, enabled).apply()
        _topicSearchEnabled.value = enabled
    }

    fun setAnalysisDepth(depth: String) {
        prefs.edit().putString(KEY_ANALYSIS_DEPTH, depth).apply()
        _analysisDepth.value = depth
    }

    fun setMultiCategoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MULTI_CATEGORY, enabled).apply()
        _multiCategoryEnabled.value = enabled
    }

    fun setLearnFromCorrections(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LEARN_CORRECTIONS, enabled).apply()
        _learnFromCorrections.value = enabled
    }

    fun setAllowSimilarityLearning(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_SIMILARITY_LEARNING, enabled).apply()
        _allowSimilarityLearning.value = enabled
    }

    fun setReviewUncertainClassifications(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REVIEW_UNCERTAIN, enabled).apply()
        _reviewUncertainClassifications.value = enabled
    }

    fun setBatterySaverMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_SAVER, enabled).apply()
        _batterySaverMode.value = enabled
    }

    fun setAnalyzeWhileChargingOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHARGE_ONLY, enabled).apply()
        _analyzeWhileChargingOnly.value = enabled
    }

    fun setPauseOnLowBattery(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_LOW_BATTERY, enabled).apply()
        _pauseOnLowBattery.value = enabled
    }

    fun setHideAppInRecents(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_IN_RECENTS, enabled).apply()
        _hideAppInRecents.value = enabled
    }

    fun setSearchHistoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_HISTORY_ENABLED, enabled).apply()
        _searchHistoryEnabled.value = enabled
        if (!enabled) {
            clearSearchHistory()
        }
    }

    fun addSearchQuery(query: String) {
        if (!_searchHistoryEnabled.value) return
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val updated = (listOf(trimmed) + _searchHistory.value.filter { !it.equals(trimmed, ignoreCase = true) }).take(10)
        prefs.edit().putString(KEY_SEARCH_HISTORY, updated.joinToString(";;;")).apply()
        _searchHistory.value = updated
    }

    fun removeSearchQuery(query: String) {
        val updated = _searchHistory.value.filter { !it.equals(query, ignoreCase = true) }.take(10)
        prefs.edit().putString(KEY_SEARCH_HISTORY, updated.joinToString(";;;")).apply()
        _searchHistory.value = updated
    }

    fun clearSearchHistory() {
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
        _searchHistory.value = emptyList()
    }

    // Persistent Scan State for Background Scanning & Process Recovery
    fun saveScanProgress(info: com.example.photo.model.ScanProgressInfo) {
        prefs.edit()
            .putString(KEY_LAST_SCAN_STATE, info.state.name)
            .putString(KEY_LAST_SCAN_PHASE, info.phase.name)
            .putInt(KEY_LAST_SCAN_TOTAL, info.totalDiscovered)
            .putInt(KEY_LAST_SCAN_PROCESSED, info.imagesProcessed)
            .putInt(KEY_LAST_SCAN_PENDING, info.pendingAnalysis)
            .putInt(KEY_LAST_SCAN_DUPLICATES, info.duplicateImages)
            .putInt(KEY_LAST_SCAN_FAILED, info.failedImages)
            .putString(KEY_LAST_SCAN_FILENAME, info.currentFileName)
            .putString(KEY_LAST_SCAN_MESSAGE, info.statusMessage)
            .putString(KEY_LAST_SCAN_ERROR, info.errorMessage)
            .putLong(KEY_LAST_SCAN_TIMESTAMP, info.timestamp)
            .apply()
    }

    fun loadLastScanProgress(): com.example.photo.model.ScanProgressInfo? {
        val stateName = prefs.getString(KEY_LAST_SCAN_STATE, null) ?: return null
        val state = try {
            com.example.photo.model.ScanState.valueOf(stateName)
        } catch (_: Exception) {
            com.example.photo.model.ScanState.INITIAL
        }
        val phaseName = prefs.getString(KEY_LAST_SCAN_PHASE, null)
        val phase = try {
            if (phaseName != null) com.example.photo.model.ScanPhase.valueOf(phaseName) else com.example.photo.model.ScanPhase.IDLE
        } catch (_: Exception) {
            com.example.photo.model.ScanPhase.IDLE
        }
        val total = prefs.getInt(KEY_LAST_SCAN_TOTAL, 0)
        val processed = prefs.getInt(KEY_LAST_SCAN_PROCESSED, 0)
        val pending = prefs.getInt(KEY_LAST_SCAN_PENDING, 0)
        val duplicates = prefs.getInt(KEY_LAST_SCAN_DUPLICATES, 0)
        val failed = prefs.getInt(KEY_LAST_SCAN_FAILED, 0)
        val fileName = prefs.getString(KEY_LAST_SCAN_FILENAME, null)
        val message = prefs.getString(KEY_LAST_SCAN_MESSAGE, "Ready to scan") ?: "Ready to scan"
        val error = prefs.getString(KEY_LAST_SCAN_ERROR, null)
        val timestamp = prefs.getLong(KEY_LAST_SCAN_TIMESTAMP, System.currentTimeMillis())

        return com.example.photo.model.ScanProgressInfo(
            state = state,
            phase = phase,
            totalDiscovered = total,
            imagesProcessed = processed,
            pendingAnalysis = pending,
            duplicateImages = duplicates,
            failedImages = failed,
            currentFileName = fileName,
            statusMessage = message,
            errorMessage = error,
            timestamp = timestamp
        )
    }

    fun clearScanProgress() {
        prefs.edit()
            .remove(KEY_LAST_SCAN_STATE)
            .remove(KEY_LAST_SCAN_PHASE)
            .remove(KEY_LAST_SCAN_TOTAL)
            .remove(KEY_LAST_SCAN_PROCESSED)
            .remove(KEY_LAST_SCAN_PENDING)
            .remove(KEY_LAST_SCAN_DUPLICATES)
            .remove(KEY_LAST_SCAN_FAILED)
            .remove(KEY_LAST_SCAN_FILENAME)
            .remove(KEY_LAST_SCAN_MESSAGE)
            .remove(KEY_LAST_SCAN_ERROR)
            .remove(KEY_LAST_SCAN_TIMESTAMP)
            .apply()
    }

    // App Update State
    fun getLastNotifiedUpdateVersion(): String? =
        prefs.getString(KEY_LAST_NOTIFIED_UPDATE_VERSION, null)

    fun setLastNotifiedUpdateVersion(version: String) {
        prefs.edit().putString(KEY_LAST_NOTIFIED_UPDATE_VERSION, version).apply()
    }

    fun getLastUpdateCheckAt(): Long =
        prefs.getLong(KEY_LAST_UPDATE_CHECK_AT, 0L)

    fun setLastUpdateCheckAt(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_AT, timestampMs).apply()
    }

    private fun loadThemeMode(): ThemeMode {
        val saved = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return try {
            ThemeMode.valueOf(saved)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    }

    private fun loadSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, null) ?: return emptyList()
        return raw.split(";;;").filter { it.isNotBlank() }.take(10)
    }

    companion object {
        const val KEY_THEME_MODE = "key_theme_mode"
        const val KEY_GRID_COLUMNS = "key_grid_columns"
        const val KEY_AUTO_DETECT = "key_auto_detect"
        const val KEY_INCLUDE_NON_SCREENSHOTS = "key_include_non_screenshots"
        const val KEY_SEARCH_HISTORY = "key_search_history"
        const val KEY_SEARCH_HISTORY_ENABLED = "key_search_history_enabled"
        const val KEY_OCR_SEARCH_ENABLED = "key_ocr_search_enabled"
        const val KEY_TOPIC_SEARCH_ENABLED = "key_topic_search_enabled"
        const val KEY_ANALYSIS_DEPTH = "key_analysis_depth"
        const val KEY_MULTI_CATEGORY = "key_multi_category"
        const val KEY_LEARN_CORRECTIONS = "key_learn_corrections"
        const val KEY_ALLOW_SIMILARITY_LEARNING = "key_allow_similarity_learning"
        const val KEY_REVIEW_UNCERTAIN = "key_review_uncertain"
        const val KEY_BATTERY_SAVER = "key_battery_saver"
        const val KEY_CHARGE_ONLY = "key_charge_only"
        const val KEY_PAUSE_LOW_BATTERY = "key_pause_low_battery"
        const val KEY_HIDE_IN_RECENTS = "key_hide_in_recents"

        // Scan progress keys
        const val KEY_LAST_SCAN_STATE = "key_last_scan_state"
        const val KEY_LAST_SCAN_PHASE = "key_last_scan_phase"
        const val KEY_LAST_SCAN_TOTAL = "key_last_scan_total"
        const val KEY_LAST_SCAN_PROCESSED = "key_last_scan_processed"
        const val KEY_LAST_SCAN_PENDING = "key_last_scan_pending"
        const val KEY_LAST_SCAN_DUPLICATES = "key_last_scan_duplicates"
        const val KEY_LAST_SCAN_FAILED = "key_last_scan_failed"
        const val KEY_LAST_SCAN_FILENAME = "key_last_scan_filename"
        const val KEY_LAST_SCAN_MESSAGE = "key_last_scan_message"
        const val KEY_LAST_SCAN_ERROR = "key_last_scan_error"
        const val KEY_LAST_SCAN_TIMESTAMP = "key_last_scan_timestamp"

        // App Update keys
        const val KEY_LAST_NOTIFIED_UPDATE_VERSION = "key_last_notified_update_version"
        const val KEY_LAST_UPDATE_CHECK_AT = "key_last_update_check_at"

        // Auto-Index Notification keys
        const val KEY_AUTO_INDEX_NOTIFICATIONS = "key_auto_index_notifications"
        const val KEY_NOTIFY_NEW_CATEGORIES = "key_notify_new_categories"
        const val KEY_NOTIFY_NEW_SCREENSHOTS = "key_notify_new_screenshots"
    }
}
