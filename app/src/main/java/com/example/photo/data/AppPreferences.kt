package com.example.photo.data

import android.content.Context
import android.content.SharedPreferences
import com.example.photo.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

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

    private val _includeNonScreenshots = MutableStateFlow(prefs.getBoolean(KEY_INCLUDE_NON_SCREENSHOTS, true))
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
    private val _analysisDepth = MutableStateFlow(prefs.getString(KEY_ANALYSIS_DEPTH, DEFAULT_ANALYSIS_DEPTH) ?: DEFAULT_ANALYSIS_DEPTH)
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

    private val _autoHideVaultInRecents = MutableStateFlow(prefs.getBoolean(KEY_AUTO_HIDE_VAULT_IN_RECENTS, true))
    val autoHideVaultInRecents: StateFlow<Boolean> = _autoHideVaultInRecents.asStateFlow()

    private val _defaultStripShareMetadata = MutableStateFlow(
        prefs.getBoolean(KEY_DEFAULT_STRIP_SHARE_METADATA, true)
    )
    val defaultStripShareMetadata: StateFlow<Boolean> = _defaultStripShareMetadata.asStateFlow()

    // Video Smart Skipper
    private val _autoSkipIntroOutro = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SKIP_INTRO_OUTRO, false))
    val autoSkipIntroOutro: StateFlow<Boolean> = _autoSkipIntroOutro.asStateFlow()

    fun setAutoSkipIntroOutro(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SKIP_INTRO_OUTRO, enabled).apply()
        _autoSkipIntroOutro.value = enabled
    }

    private val _autoSkipSponsors = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SKIP_SPONSORS, false))
    val autoSkipSponsors: StateFlow<Boolean> = _autoSkipSponsors.asStateFlow()

    fun setAutoSkipSponsors(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SKIP_SPONSORS, enabled).apply()
        _autoSkipSponsors.value = enabled
    }

    // Video Player Smart Auto-Rotate (default ON)
    private val _videoAutoRotateEnabled = MutableStateFlow(prefs.getBoolean(KEY_VIDEO_AUTO_ROTATE, true))
    val videoAutoRotateEnabled: StateFlow<Boolean> = _videoAutoRotateEnabled.asStateFlow()

    fun setVideoAutoRotateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_AUTO_ROTATE, enabled).apply()
        _videoAutoRotateEnabled.value = enabled
    }

    // Optional TMDB Read Access Token / API Key & strict 16/day lookup quota guard
    private val _tmdbReadToken = MutableStateFlow(prefs.getString(KEY_TMDB_READ_TOKEN, "") ?: "")
    val tmdbReadToken: StateFlow<String> = _tmdbReadToken.asStateFlow()

    fun setTmdbReadToken(token: String) {
        val cleaned = token.trim()
        prefs.edit().putString(KEY_TMDB_READ_TOKEN, cleaned).apply()
        _tmdbReadToken.value = cleaned
    }

    // Optional Fanart.tv Personal API Key for transparent PNG ClearLogos
    private val _fanartApiKey = MutableStateFlow(prefs.getString(KEY_FANART_API_KEY, "") ?: "")
    val fanartApiKey: StateFlow<String> = _fanartApiKey.asStateFlow()

    fun setFanartApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit().putString(KEY_FANART_API_KEY, cleaned).apply()
        _fanartApiKey.value = cleaned
    }

    // One-time Videos folder blurred spotlight coach mark for random/gibberish filenames
    private val _hasSeenRandomTitleHint = MutableStateFlow(prefs.getBoolean(KEY_HAS_SEEN_RANDOM_TITLE_HINT, false))
    val hasSeenRandomTitleHint: StateFlow<Boolean> = _hasSeenRandomTitleHint.asStateFlow()

    fun setHasSeenRandomTitleHint(seen: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_SEEN_RANDOM_TITLE_HINT, seen).apply()
        _hasSeenRandomTitleHint.value = seen
    }

    @Synchronized
    fun getTmdbQuotaUsedToday(todayDateStr: String): Int {
        val storedDate = prefs.getString(KEY_TMDB_QUOTA_DATE, "") ?: ""
        return if (storedDate == todayDateStr) {
            prefs.getInt(KEY_TMDB_QUOTA_USED, 0).coerceAtLeast(0)
        } else {
            0
        }
    }

    @Synchronized
    fun tryConsumeTmdbLookupQuota(todayDateStr: String, dailyLimit: Int = 16): Boolean {
        val storedDate = prefs.getString(KEY_TMDB_QUOTA_DATE, "") ?: ""
        val currentUsed = if (storedDate == todayDateStr) {
            prefs.getInt(KEY_TMDB_QUOTA_USED, 0).coerceAtLeast(0)
        } else {
            0
        }
        if (currentUsed >= dailyLimit) return false
        prefs.edit()
            .putString(KEY_TMDB_QUOTA_DATE, todayDateStr)
            .putInt(KEY_TMDB_QUOTA_USED, currentUsed + 1)
            .apply()
        return true
    }

    // Pinned My Face (Current User) Cluster ID (0L / null when unset)
    private val _myFaceClusterId = MutableStateFlow(
        prefs.getLong(KEY_MY_FACE_CLUSTER_ID, 0L).takeIf { it > 0L }
    )
    val myFaceClusterId: StateFlow<Long?> = _myFaceClusterId.asStateFlow()

    // Opt-in anonymized face feedback dataset export (strictly OFF by default)
    private val _helpImproveFaceAccuracy = MutableStateFlow(
        prefs.getBoolean(KEY_HELP_IMPROVE_FACE_ACCURACY, false)
    )
    val helpImproveFaceAccuracy: StateFlow<Boolean> = _helpImproveFaceAccuracy.asStateFlow()

    fun setHelpImproveFaceAccuracy(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HELP_IMPROVE_FACE_ACCURACY, enabled).apply()
        _helpImproveFaceAccuracy.value = enabled
    }

    fun setMyFaceClusterId(personId: Long?) {
        val normalized = personId?.takeIf { it > 0L }
        prefs.edit().putLong(KEY_MY_FACE_CLUSTER_ID, normalized ?: 0L).apply()
        _myFaceClusterId.value = normalized
    }

    // Smart Intent Expiry (Context-Aware Ephemeral Self-Destruct — default OFF)
    private val _smartIntentExpiryEnabled = MutableStateFlow(prefs.getBoolean(KEY_SMART_INTENT_EXPIRY_ENABLED, false))
    val smartIntentExpiryEnabled: StateFlow<Boolean> = _smartIntentExpiryEnabled.asStateFlow()

    private val _smartIntentExpiryWindowHours = MutableStateFlow(prefs.getInt(KEY_SMART_INTENT_EXPIRY_WINDOW_HOURS, 72))
    val smartIntentExpiryWindowHours: StateFlow<Int> = _smartIntentExpiryWindowHours.asStateFlow()

    private val _smartIntentExpiryAction = MutableStateFlow(
        prefs.getString(KEY_SMART_INTENT_EXPIRY_ACTION, "RECYCLE_BIN") ?: "RECYCLE_BIN"
    )
    val smartIntentExpiryAction: StateFlow<String> = _smartIntentExpiryAction.asStateFlow()

    private val _smartIntentEnabledCategories = MutableStateFlow(loadSmartIntentEnabledCategories())
    val smartIntentEnabledCategories: StateFlow<Set<String>> = _smartIntentEnabledCategories.asStateFlow()

    private fun loadSmartIntentEnabledCategories(): Set<String> {
        val raw = prefs.getString(KEY_SMART_INTENT_ENABLED_CATEGORIES, null)
            ?: return com.example.photo.engine.intelligence.EphemeralCategory.defaultEnabledIds()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setSmartIntentExpiryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_INTENT_EXPIRY_ENABLED, enabled).apply()
        _smartIntentExpiryEnabled.value = enabled
    }

    fun setSmartIntentExpiryWindowHours(hours: Int) {
        val safe = hours.coerceIn(24, 168)
        prefs.edit().putInt(KEY_SMART_INTENT_EXPIRY_WINDOW_HOURS, safe).apply()
        _smartIntentExpiryWindowHours.value = safe
    }

    fun setSmartIntentExpiryAction(action: String) {
        val resolved = com.example.photo.engine.intelligence.EphemeralExpiryAction.fromId(action).id
        prefs.edit().putString(KEY_SMART_INTENT_EXPIRY_ACTION, resolved).apply()
        _smartIntentExpiryAction.value = resolved
    }

    fun setSmartIntentCategoryEnabled(categoryId: String, enabled: Boolean) {
        val updated = _smartIntentEnabledCategories.value.toMutableSet().apply {
            if (enabled) add(categoryId) else remove(categoryId)
        }
        prefs.edit().putString(KEY_SMART_INTENT_ENABLED_CATEGORIES, updated.joinToString(",")).apply()
        _smartIntentEnabledCategories.value = updated
    }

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

    fun setAutoHideVaultInRecents(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_HIDE_VAULT_IN_RECENTS, enabled).apply()
        _autoHideVaultInRecents.value = enabled
    }

    fun setDefaultStripShareMetadata(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEFAULT_STRIP_SHARE_METADATA, enabled).apply()
        _defaultStripShareMetadata.value = enabled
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
            .putLong(KEY_LAST_SCAN_DUPLICATE_BYTES, info.duplicateBytes)
            .putInt(KEY_LAST_SCAN_FAILED, info.failedImages)
            .putString(KEY_LAST_SCAN_FILENAME, info.currentFileName)
            .putString(KEY_LAST_SCAN_MESSAGE, info.statusMessage)
            .putString(KEY_LAST_SCAN_ERROR, info.errorMessage)
            .putLong(KEY_LAST_SCAN_TIMESTAMP, info.timestamp)
            .putLong(KEY_LAST_SCAN_ELAPSED_MS, info.elapsedMillis)
            .apply()
        if (info.lastCompletedTimestampMs != null && info.lastCompletedTimestampMs > 0L) {
            prefs.edit().putLong(KEY_LAST_SCAN_COMPLETED_AT, info.lastCompletedTimestampMs).apply()
        }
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
        val duplicateBytes = prefs.getLong(KEY_LAST_SCAN_DUPLICATE_BYTES, 0L).coerceAtLeast(0L)
        val failed = prefs.getInt(KEY_LAST_SCAN_FAILED, 0)
        val fileName = prefs.getString(KEY_LAST_SCAN_FILENAME, null)
        val message = prefs.getString(KEY_LAST_SCAN_MESSAGE, "Ready to scan") ?: "Ready to scan"
        val error = prefs.getString(KEY_LAST_SCAN_ERROR, null)
        val timestamp = prefs.getLong(KEY_LAST_SCAN_TIMESTAMP, System.currentTimeMillis())
        val elapsedMs = prefs.getLong(KEY_LAST_SCAN_ELAPSED_MS, 0L).coerceAtLeast(0L)
        val completedAt = prefs.getLong(KEY_LAST_SCAN_COMPLETED_AT, 0L).takeIf { it > 0L }

        return com.example.photo.model.ScanProgressInfo(
            state = state,
            phase = phase,
            totalDiscovered = total,
            imagesProcessed = processed,
            pendingAnalysis = pending,
            duplicateImages = duplicates,
            duplicateBytes = duplicateBytes,
            failedImages = failed,
            currentFileName = fileName,
            statusMessage = message,
            errorMessage = error,
            elapsedMillis = elapsedMs,
            timestamp = timestamp,
            lastCompletedTimestampMs = completedAt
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
            .remove(KEY_LAST_SCAN_DUPLICATE_BYTES)
            .remove(KEY_LAST_SCAN_FAILED)
            .remove(KEY_LAST_SCAN_FILENAME)
            .remove(KEY_LAST_SCAN_MESSAGE)
            .remove(KEY_LAST_SCAN_ERROR)
            .remove(KEY_LAST_SCAN_TIMESTAMP)
            .remove(KEY_LAST_SCAN_ELAPSED_MS)
            .remove(KEY_LAST_SCAN_COMPLETED_AT)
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

    fun isAutoCheckUpdatesEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_CHECK_UPDATES_ENABLED, true)

    fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES_ENABLED, enabled).apply()
    }

    fun isIncludePreReleaseUpdatesEnabled(): Boolean =
        prefs.getBoolean(KEY_INCLUDE_PRE_RELEASE_UPDATES, false)

    fun setIncludePreReleaseUpdatesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_PRE_RELEASE_UPDATES, enabled).apply()
    }

    fun getFaceEngineVersion(): Int =
        prefs.getInt(KEY_FACE_ENGINE_VERSION, 0)

    fun setFaceEngineVersion(version: Int) {
        prefs.edit().putInt(KEY_FACE_ENGINE_VERSION, version).apply()
    }

    /**
     * Tracks multimodal visual/event/search intelligence upgrades separately from
     * user data & named face clusters so upgrades trigger non-destructive background enrichment.
     */
    fun getIntelligenceEngineVersion(): Int =
        prefs.getInt(KEY_INTELLIGENCE_ENGINE_VERSION, 1)

    fun setIntelligenceEngineVersion(version: Int) {
        prefs.edit().putInt(KEY_INTELLIGENCE_ENGINE_VERSION, version).apply()
    }

    fun isScanPausedByUser(): Boolean =
        prefs.getBoolean(KEY_SCAN_PAUSED_BY_USER, false)

    fun setScanPausedByUser(pausedByUser: Boolean) {
        prefs.edit().putBoolean(KEY_SCAN_PAUSED_BY_USER, pausedByUser).apply()
    }

    fun isFaceReindexInProgress(): Boolean =
        prefs.getBoolean(KEY_FACE_REINDEX_IN_PROGRESS, false)

    fun setFaceReindexInProgress(inProgress: Boolean) {
        prefs.edit().putBoolean(KEY_FACE_REINDEX_IN_PROGRESS, inProgress).apply()
    }

    fun isReinstallBackupPromptDismissed(): Boolean =
        prefs.getBoolean(KEY_REINSTALL_BACKUP_PROMPT_DISMISSED, false)

    fun setReinstallBackupPromptDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_REINSTALL_BACKUP_PROMPT_DISMISSED, dismissed).apply()
    }

    fun hasSeenBokehPinchHint(): Boolean =
        prefs.getBoolean(KEY_HAS_SEEN_BOKEH_PINCH_HINT, false)

    fun setHasSeenBokehPinchHint(seen: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_SEEN_BOKEH_PINCH_HINT, seen).apply()
    }

    fun hasPromptedAllFilesAccess(): Boolean =
        prefs.getBoolean(KEY_HAS_PROMPTED_ALL_FILES_ACCESS, false)

    fun setHasPromptedAllFilesAccess(prompted: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_PROMPTED_ALL_FILES_ACCESS, prompted).apply()
    }

    fun getExternalBackupDocumentUri(): String? =
        prefs.getString(KEY_BACKUP_DOCUMENT_URI, null)

    fun setExternalBackupDocumentUri(uriString: String?) {
        val editor = prefs.edit()
        if (uriString.isNullOrBlank()) {
            editor.remove(KEY_BACKUP_DOCUMENT_URI)
        } else {
            editor.putString(KEY_BACKUP_DOCUMENT_URI, uriString)
        }
        editor.apply()
    }

    fun getLastExternalBackupTimestamp(): Long =
        prefs.getLong(KEY_LAST_EXTERNAL_BACKUP_TIMESTAMP, 0L)

    fun getLastExternalBackupSizeBytes(): Long =
        prefs.getLong(KEY_LAST_EXTERNAL_BACKUP_SIZE_BYTES, 0L)

    fun setLastExternalBackupInfo(timestampMs: Long, sizeBytes: Long) {
        prefs.edit()
            .putLong(KEY_LAST_EXTERNAL_BACKUP_TIMESTAMP, timestampMs)
            .putLong(KEY_LAST_EXTERNAL_BACKUP_SIZE_BYTES, sizeBytes)
            .apply()
    }

    /**
     * Exports every persisted `SharedPreferences` entry with its exact primitive type so UI theme,
     * viewer rules, security flags, smart skippers, and scan rules restore cleanly.
     */
    fun exportAllSharedPreferencesJson(): JSONArray {
        val arr = JSONArray()
        for ((k, v) in prefs.all) {
            if (k.startsWith("key_last_scan_")) continue
            val obj = JSONObject().put("k", k)
            when (v) {
                is Boolean -> obj.put("t", "B").put("v", v)
                is Int -> obj.put("t", "I").put("v", v)
                is Long -> obj.put("t", "L").put("v", v)
                is Float -> obj.put("t", "F").put("v", v.toDouble())
                is String -> obj.put("t", "S").put("v", v)
                is Set<*> -> {
                    val setArr = JSONArray()
                    v.filterIsInstance<String>().forEach { setArr.put(it) }
                    obj.put("t", "SS").put("v", setArr)
                }
                else -> continue
            }
            arr.put(obj)
        }
        return arr
    }

    /**
     * Atomically applies all backed-up `SharedPreferences` entries and synchronizes live StateFlows.
     */
    fun restoreAllSharedPreferencesJson(arr: JSONArray): Int {
        if (arr.length() == 0) return 0
        val editor = prefs.edit()
        var count = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val k = obj.optString("k").takeIf { it.isNotBlank() } ?: continue
            when (obj.optString("t")) {
                "B" -> { editor.putBoolean(k, obj.optBoolean("v")); count++ }
                "I" -> { editor.putInt(k, obj.optInt("v")); count++ }
                "L" -> { editor.putLong(k, obj.optLong("v")); count++ }
                "F" -> { editor.putFloat(k, obj.optDouble("v").toFloat()); count++ }
                "S" -> { editor.putString(k, obj.optString("v")); count++ }
                "SS" -> {
                    val setArr = obj.optJSONArray("v") ?: JSONArray()
                    val set = LinkedHashSet<String>(setArr.length())
                    for (j in 0 until setArr.length()) set.add(setArr.optString(j))
                    editor.putStringSet(k, set)
                    count++
                }
            }
        }
        if (count > 0) {
            editor.commit()
            reloadFlowsFromPrefs()
        }
        return count
    }

    private fun reloadFlowsFromPrefs() {
        _themeMode.value = loadThemeMode()
        _gridColumns.value = prefs.getInt(KEY_GRID_COLUMNS, 3)
        _autoDetectScreenshots.value = prefs.getBoolean(KEY_AUTO_DETECT, true)
        _includeNonScreenshots.value = prefs.getBoolean(KEY_INCLUDE_NON_SCREENSHOTS, true)
        _autoIndexNotifications.value = prefs.getBoolean(KEY_AUTO_INDEX_NOTIFICATIONS, true)
        _notifyOnNewCategories.value = prefs.getBoolean(KEY_NOTIFY_NEW_CATEGORIES, true)
        _notifyOnNewScreenshots.value = prefs.getBoolean(KEY_NOTIFY_NEW_SCREENSHOTS, true)
        _searchHistoryEnabled.value = prefs.getBoolean(KEY_SEARCH_HISTORY_ENABLED, true)
        _searchHistory.value = loadSearchHistory()
        _ocrSearchEnabled.value = prefs.getBoolean(KEY_OCR_SEARCH_ENABLED, true)
        _topicSearchEnabled.value = prefs.getBoolean(KEY_TOPIC_SEARCH_ENABLED, true)
        _analysisDepth.value = prefs.getString(KEY_ANALYSIS_DEPTH, DEFAULT_ANALYSIS_DEPTH) ?: DEFAULT_ANALYSIS_DEPTH
        _multiCategoryEnabled.value = prefs.getBoolean(KEY_MULTI_CATEGORY, true)
        _learnFromCorrections.value = prefs.getBoolean(KEY_LEARN_CORRECTIONS, true)
        _allowSimilarityLearning.value = prefs.getBoolean(KEY_ALLOW_SIMILARITY_LEARNING, true)
        _reviewUncertainClassifications.value = prefs.getBoolean(KEY_REVIEW_UNCERTAIN, true)
        _batterySaverMode.value = prefs.getBoolean(KEY_BATTERY_SAVER, false)
        _analyzeWhileChargingOnly.value = prefs.getBoolean(KEY_CHARGE_ONLY, false)
        _pauseOnLowBattery.value = prefs.getBoolean(KEY_PAUSE_LOW_BATTERY, true)
        _hideAppInRecents.value = prefs.getBoolean(KEY_HIDE_IN_RECENTS, false)
        _autoHideVaultInRecents.value = prefs.getBoolean(KEY_AUTO_HIDE_VAULT_IN_RECENTS, true)
        _defaultStripShareMetadata.value = prefs.getBoolean(KEY_DEFAULT_STRIP_SHARE_METADATA, true)
        _autoSkipIntroOutro.value = prefs.getBoolean(KEY_AUTO_SKIP_INTRO_OUTRO, false)
        _autoSkipSponsors.value = prefs.getBoolean(KEY_AUTO_SKIP_SPONSORS, false)
        _videoAutoRotateEnabled.value = prefs.getBoolean(KEY_VIDEO_AUTO_ROTATE, true)
        _tmdbReadToken.value = prefs.getString(KEY_TMDB_READ_TOKEN, "") ?: ""
        _myFaceClusterId.value = prefs.getLong(KEY_MY_FACE_CLUSTER_ID, 0L).takeIf { it > 0L }
        _smartIntentExpiryEnabled.value = prefs.getBoolean(KEY_SMART_INTENT_EXPIRY_ENABLED, false)
        _smartIntentExpiryWindowHours.value = prefs.getInt(KEY_SMART_INTENT_EXPIRY_WINDOW_HOURS, 72)
        _smartIntentExpiryAction.value = prefs.getString(KEY_SMART_INTENT_EXPIRY_ACTION, "RECYCLE_BIN") ?: "RECYCLE_BIN"
        _smartIntentEnabledCategories.value = loadSmartIntentEnabledCategories()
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
        const val DEFAULT_ANALYSIS_DEPTH = "Deep (Full concepts)"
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
        const val KEY_AUTO_HIDE_VAULT_IN_RECENTS = "key_auto_hide_vault_in_recents"

        // Scan progress keys
        const val KEY_LAST_SCAN_STATE = "key_last_scan_state"
        const val KEY_LAST_SCAN_PHASE = "key_last_scan_phase"
        const val KEY_LAST_SCAN_TOTAL = "key_last_scan_total"
        const val KEY_LAST_SCAN_PROCESSED = "key_last_scan_processed"
        const val KEY_LAST_SCAN_PENDING = "key_last_scan_pending"
        const val KEY_LAST_SCAN_DUPLICATES = "key_last_scan_duplicates"
        const val KEY_LAST_SCAN_DUPLICATE_BYTES = "key_last_scan_duplicate_bytes"
        const val KEY_LAST_SCAN_FAILED = "key_last_scan_failed"
        const val KEY_LAST_SCAN_FILENAME = "key_last_scan_filename"
        const val KEY_LAST_SCAN_MESSAGE = "key_last_scan_message"
        const val KEY_LAST_SCAN_ERROR = "key_last_scan_error"
        const val KEY_LAST_SCAN_TIMESTAMP = "key_last_scan_timestamp"
        const val KEY_LAST_SCAN_ELAPSED_MS = "key_last_scan_elapsed_ms"
        const val KEY_LAST_SCAN_COMPLETED_AT = "key_last_scan_completed_at"

        // App Update keys
        const val KEY_LAST_NOTIFIED_UPDATE_VERSION = "key_last_notified_update_version"
        const val KEY_LAST_UPDATE_CHECK_AT = "key_last_update_check_at"
        const val KEY_AUTO_CHECK_UPDATES_ENABLED = "key_auto_check_updates_enabled"
        const val KEY_INCLUDE_PRE_RELEASE_UPDATES = "key_include_pre_release_updates"

        // Auto-Index Notification keys
        const val KEY_AUTO_INDEX_NOTIFICATIONS = "key_auto_index_notifications"
        const val KEY_NOTIFY_NEW_CATEGORIES = "key_notify_new_categories"
        const val KEY_NOTIFY_NEW_SCREENSHOTS = "key_notify_new_screenshots"

        // Strict Real-Human Face Engine Version
        const val KEY_FACE_ENGINE_VERSION = "key_face_engine_version"
        const val KEY_FACE_REINDEX_IN_PROGRESS = "key_face_reindex_in_progress"
        const val KEY_HELP_IMPROVE_FACE_ACCURACY = "key_help_improve_face_accuracy"

        // Multimodal Visual / Concept / Event Intelligence Version (Non-Destructive Incremental Enrichment)
        const val KEY_INTELLIGENCE_ENGINE_VERSION = "key_intelligence_engine_version"
        const val CURRENT_INTELLIGENCE_ENGINE_VERSION = 2

        // Explicit user-triggered scan pause guard (distinguishes user pause from OS restart)
        const val KEY_SCAN_PAUSED_BY_USER = "key_scan_paused_by_user"

        // Photo Editor Bokeh Hint
        const val KEY_HAS_SEEN_BOKEH_PINCH_HINT = "key_has_seen_bokeh_pinch_hint"
        const val KEY_HAS_PROMPTED_ALL_FILES_ACCESS = "key_has_prompted_all_files_access"

        // Video Smart Segment Auto-Skip
        const val KEY_AUTO_SKIP_INTRO_OUTRO = "key_auto_skip_intro_outro"
        const val KEY_AUTO_SKIP_SPONSORS = "key_auto_skip_sponsors"
        const val KEY_VIDEO_AUTO_ROTATE = "key_video_auto_rotate"
        const val KEY_TMDB_READ_TOKEN = "key_tmdb_read_token"
        const val KEY_TMDB_QUOTA_DATE = "tmdb_quota_date"
        const val KEY_TMDB_QUOTA_USED = "tmdb_quota_used"
        const val KEY_FANART_API_KEY = "key_fanart_api_key"
        const val KEY_HAS_SEEN_RANDOM_TITLE_HINT = "key_has_seen_random_title_hint"

        // Smart Intent Expiry (Ephemeral Self-Destruct)
        const val KEY_SMART_INTENT_EXPIRY_ENABLED = "key_smart_intent_expiry_enabled"
        const val KEY_SMART_INTENT_EXPIRY_WINDOW_HOURS = "key_smart_intent_expiry_window_hours"
        const val KEY_SMART_INTENT_EXPIRY_ACTION = "key_smart_intent_expiry_action"
        const val KEY_SMART_INTENT_ENABLED_CATEGORIES = "key_smart_intent_enabled_categories"

        // Uninstall-Surviving External Backup
        const val KEY_REINSTALL_BACKUP_PROMPT_DISMISSED = "key_reinstall_backup_prompt_dismissed"
        const val KEY_BACKUP_DOCUMENT_URI = "key_external_backup_document_uri"
        const val KEY_LAST_EXTERNAL_BACKUP_TIMESTAMP = "key_last_external_backup_timestamp"
        const val KEY_LAST_EXTERNAL_BACKUP_SIZE_BYTES = "key_last_external_backup_size_bytes"

        // Pinned My Face cluster
        const val KEY_MY_FACE_CLUSTER_ID = "key_my_face_cluster_id"

        // Pre-Share Metadata Privacy Strip Default
        const val KEY_DEFAULT_STRIP_SHARE_METADATA = "key_default_strip_share_metadata"
    }
}
