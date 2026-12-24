package com.example.photo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.photo.engine.db.dao.NotificationCategory
import com.example.photo.engine.db.dao.NotificationType
import com.example.photo.engine.db.dao.SmartFolderFilterOption
import com.example.photo.engine.db.dao.SmartFolderLayoutMode
import com.example.photo.engine.db.dao.SmartFolderSortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences"
)

enum class SidebarEdgeSide(val displayName: String) {
    RIGHT("Right Edge"),
    LEFT("Left Edge")
}

enum class PinnedItemType {
    SMART,
    ALBUM,
    DEVICE_FOLDER,
    PERSON,
    PLACE,
    DOCUMENT,
    UTILITY
}

data class PinnedItem(
    val id: String,
    val type: PinnedItemType,
    val title: String,
    val iconKey: String
)

data class SmartSidebarConfig(
    val isEnabled: Boolean = false,
    val showRecentScreenshots: Boolean = true,
    val autoHideInFullscreen: Boolean = true,
    val idleOpacity: Float = 0.45f,
    val edgeSide: SidebarEdgeSide = SidebarEdgeSide.RIGHT,
    val verticalPositionFraction: Float = 0.36f
) {
    val clampedIdleOpacity: Float
        get() = idleOpacity.coerceIn(MIN_IDLE_OPACITY, MAX_IDLE_OPACITY)

    val idleOpacityPercent: Int
        get() = (clampedIdleOpacity * 100f).toInt()

    companion object {
        const val MIN_IDLE_OPACITY = 0.15f
        const val MAX_IDLE_OPACITY = 0.95f
        const val MIN_VERTICAL_FRACTION = 0.10f
        const val MAX_VERTICAL_FRACTION = 0.85f
    }
}

enum class NotificationToggleKey {
    MASTER,
    NEW_PEOPLE,
    SCAN_PROGRESS,
    MOMENTS,
    STORAGE_TIPS,
    CLOUD_BACKUP,
    BADGE_DOT
}

enum class BadgeMode(val label: String) {
    DOT("Dot"),
    COUNT("Count"),
    OFF("Off")
}

data class ScanStageRates(
    val hashRate: Float = DEFAULT_HASH_RATE,
    val ocrRate: Float = DEFAULT_OCR_RATE,
    val categoryRate: Float = DEFAULT_CATEGORY_RATE
) {
    companion object {
        const val DEFAULT_HASH_RATE = 45f
        const val DEFAULT_OCR_RATE = 10f
        const val DEFAULT_CATEGORY_RATE = 6f
    }
}

data class NotificationPreferences(
    val autoOrganization: Boolean = true,
    val peopleAndMoments: Boolean = true,
    val duplicatesAndCleanup: Boolean = true,
    val importsAndExports: Boolean = true,
    val masterEnabled: Boolean = true,
    val newPeopleEnabled: Boolean = true,
    val scanProgressEnabled: Boolean = true,
    val momentsEnabled: Boolean = true,
    val storageTipsEnabled: Boolean = true,
    val cloudBackupEnabled: Boolean = true,
    val badgeDotEnabled: Boolean = true,
    val badgeMode: BadgeMode = BadgeMode.DOT
) {
    fun isEnabled(category: NotificationCategory): Boolean {
        if (!masterEnabled) return false
        return when (category) {
            NotificationCategory.AUTO_ORGANIZATION -> autoOrganization && scanProgressEnabled
            NotificationCategory.PEOPLE_AND_MOMENTS -> peopleAndMoments && (newPeopleEnabled || momentsEnabled)
            NotificationCategory.DUPLICATES_AND_CLEANUP -> duplicatesAndCleanup && storageTipsEnabled
            NotificationCategory.IMPORTS_AND_EXPORTS -> importsAndExports && cloudBackupEnabled
        }
    }

    fun isTypeEnabled(type: NotificationType): Boolean {
        if (!masterEnabled) return false
        return when (type) {
            NotificationType.FACES_CLUSTERED -> peopleAndMoments && newPeopleEnabled
            NotificationType.MOMENT_CURATED -> peopleAndMoments && momentsEnabled
            NotificationType.SCAN_COMPLETE,
            NotificationType.SCAN_FAILED,
            NotificationType.SCREENSHOT_ORGANIZED,
            NotificationType.CATEGORY_CREATED,
            NotificationType.ALBUM_CREATED,
            NotificationType.APP_UPDATE,
            NotificationType.SYSTEM -> autoOrganization && scanProgressEnabled
            NotificationType.DUPLICATES_FOUND,
            NotificationType.RECYCLE_CLEANUP,
            NotificationType.VAULT_PRIVACY -> duplicatesAndCleanup && storageTipsEnabled
            NotificationType.CLOUD_IMPORT,
            NotificationType.EDITOR_EXPORT,
            NotificationType.CREATIVE_EXPORT -> importsAndExports && cloudBackupEnabled
        }
    }

    fun settingsSummary(): String {
        if (!masterEnabled) return "Paused"
        val enabledCategories = listOf(
            newPeopleEnabled && peopleAndMoments,
            scanProgressEnabled && autoOrganization,
            momentsEnabled && peopleAndMoments,
            storageTipsEnabled && duplicatesAndCleanup,
            cloudBackupEnabled && importsAndExports
        ).count { it }
        return when (enabledCategories) {
            5 -> "All alerts active"
            0 -> "All categories paused"
            else -> "$enabledCategories of 5 categories active"
        }
    }
}

/**
 * DataStore-backed repository for lifecycle, onboarding, notification preferences, and Smart Sidebar persistence.
 */
class UserPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this((context.applicationContext ?: context).userPreferencesDataStore)

    companion object {
        private val HAS_COMPLETED_INITIAL_SCAN = booleanPreferencesKey("has_completed_initial_scan")
        private val RECYCLE_BIN_GRID_VIEW = booleanPreferencesKey("recycle_bin_grid_view")
        private val ALBUMS_GRID_VIEW = booleanPreferencesKey("albums_grid_view")
        private val SIDEBAR_ENABLED = booleanPreferencesKey("smart_sidebar_enabled")
        private val SIDEBAR_SHOW_RECENTS = booleanPreferencesKey("smart_sidebar_show_recents")
        private val SIDEBAR_AUTO_HIDE_FULLSCREEN = booleanPreferencesKey("smart_sidebar_auto_hide_fullscreen")
        private val SIDEBAR_IDLE_OPACITY = floatPreferencesKey("smart_sidebar_idle_opacity")
        private val SIDEBAR_EDGE_SIDE = stringPreferencesKey("smart_sidebar_edge_side")
        private val SIDEBAR_VERTICAL_FRACTION = floatPreferencesKey("smart_sidebar_vertical_fraction")
        private val PINNED_COLLECTION_ITEMS_JSON = stringPreferencesKey("pinned_collection_items_json")
        private val GOOGLE_PHOTOS_CONNECTED = booleanPreferencesKey("google_photos_connected")
        private val NOTIF_PREF_AUTO_ORG = booleanPreferencesKey("notif_pref_auto_org")
        private val NOTIF_PREF_PEOPLE_MOMENTS = booleanPreferencesKey("notif_pref_people_moments")
        private val NOTIF_PREF_DUPLICATES_CLEANUP = booleanPreferencesKey("notif_pref_duplicates_cleanup")
        private val NOTIF_PREF_IMPORTS_EXPORTS = booleanPreferencesKey("notif_pref_imports_exports")
        private val NOTIF_MASTER_ENABLED = booleanPreferencesKey("notif_master_enabled")
        private val NOTIF_NEW_PEOPLE_ENABLED = booleanPreferencesKey("notif_new_people_enabled")
        private val NOTIF_SCAN_PROGRESS_ENABLED = booleanPreferencesKey("notif_scan_progress_enabled")
        private val NOTIF_MOMENTS_ENABLED = booleanPreferencesKey("notif_moments_enabled")
        private val NOTIF_STORAGE_TIPS_ENABLED = booleanPreferencesKey("notif_storage_tips_enabled")
        private val NOTIF_CLOUD_BACKUP_ENABLED = booleanPreferencesKey("notif_cloud_backup_enabled")
        private val NOTIF_BADGE_DOT_ENABLED = booleanPreferencesKey("notif_badge_dot_enabled")
        private val NOTIFICATION_BADGE_MODE = stringPreferencesKey("notification_badge_mode")
        private val VIDEO_AUTOPLAY_ENABLED = booleanPreferencesKey("video_autoplay_enabled")
        private val FAVORITE_VIDEO_URIS = stringSetPreferencesKey("favorite_video_uris")
        private val SAVED_VIDEO_URIS = stringSetPreferencesKey("saved_video_uris")
        private val DOCUMENTS_SORT_OPTION = stringPreferencesKey("documents_sort_option")
        private val DOCUMENTS_FILTER_OPTION = stringPreferencesKey("documents_filter_option")
        private val DOCUMENTS_LAYOUT_MODE = stringPreferencesKey("documents_layout_mode")
        private val PEOPLE_AVATAR_SCALE_FRACTION = floatPreferencesKey("people_avatar_scale_fraction")
        private val SHAKE_TO_ARRANGE_PEOPLE = booleanPreferencesKey("shake_to_arrange_people")
        private val SAFE_VIEW_LOCK_ENABLED = booleanPreferencesKey("safe_view_lock_enabled")
        private val HAS_SEEN_FOLDERS_INSIGHTS_TOUR = booleanPreferencesKey("has_seen_folders_insights_tour")
        private val IS_DEVELOPMENT_ENABLED = booleanPreferencesKey("is_development_enabled")
        private val ADVANCE_FEATURES_ENABLED = booleanPreferencesKey("advance_features_enabled")
        private val SUSPICIOUS_MODE_ENABLED = booleanPreferencesKey("suspicious_mode_enabled")
        private val SHOW_PROMPT_STUDIO_PRIVACY_NOTICE = booleanPreferencesKey("show_prompt_studio_privacy_notice")
        private val HAS_SEEN_PROMPT_STUDIO_INTRO = booleanPreferencesKey("has_seen_prompt_studio_intro")
        private val TRIPLE_TAP_PROMPT_STUDIO_ENABLED = booleanPreferencesKey("triple_tap_prompt_studio_enabled")
        private val KEEP_SCREEN_ON_VIEWING_PHOTOS = booleanPreferencesKey("keep_screen_on_viewing_photos")
        private val AUTO_ROTATE_VIEWING_PHOTOS = booleanPreferencesKey("auto_rotate_viewing_photos")
        private val AMBIENT_LIGHT_EFFECT_ENABLED = booleanPreferencesKey("ambient_light_effect_enabled")
        private val NEON_HEART_RIPPLE_ENABLED = booleanPreferencesKey("neon_heart_ripple_enabled")
        private val YT_VIDEO_EXPERIENCE_ENABLED = booleanPreferencesKey("yt_video_experience_enabled")
        private val REELS_FEED_ENABLED = booleanPreferencesKey("reels_feed_enabled")
        private val HAS_SEEN_REELS_ONBOARDING = booleanPreferencesKey("has_seen_reels_onboarding")
        private val UP_NEXT_VIEW_MODE = stringPreferencesKey("up_next_view_mode")
        private val WATCHED_MEMORY_STORY_IDS = stringSetPreferencesKey("watched_memory_story_ids")
        private val BACKUP_RETENTION_LIMIT = intPreferencesKey("backup_retention_limit")
        private val SCAN_BENCHMARK_HASH_RATE = floatPreferencesKey("scan_benchmark_hash_rate")
        private val SCAN_BENCHMARK_OCR_RATE = floatPreferencesKey("scan_benchmark_ocr_rate")
        private val SCAN_BENCHMARK_CATEGORY_RATE = floatPreferencesKey("scan_benchmark_category_rate")

        const val DEFAULT_PEOPLE_AVATAR_SCALE = 0.65f

        fun defaultPinnedItems(): List<PinnedItem> = listOf(
            PinnedItem(
                id = "smart:col_favorites",
                type = PinnedItemType.SMART,
                title = "Favorites",
                iconKey = "favorite"
            ),
            PinnedItem(
                id = "smart:screenshots",
                type = PinnedItemType.SMART,
                title = "Screenshots",
                iconKey = "screenshots"
            ),
            PinnedItem(
                id = "smart:recycle_bin",
                type = PinnedItemType.SMART,
                title = "Recycle Bin",
                iconKey = "trash"
            )
        )

        fun encodePinnedItems(items: List<PinnedItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("type", item.type.name)
                        put("title", item.title)
                        put("iconKey", item.iconKey)
                    }
                )
            }
            return arr.toString()
        }

        fun decodePinnedItems(rawJson: String?): List<PinnedItem> {
            if (rawJson == null) return defaultPinnedItems()
            return try {
                val arr = JSONArray(rawJson)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                        val type = runCatching {
                            PinnedItemType.valueOf(obj.optString("type"))
                        }.getOrNull() ?: continue
                        val iconKey = obj.optString("iconKey", "folder")
                        add(PinnedItem(id = id, type = type, title = title, iconKey = iconKey))
                    }
                }
            } catch (_: Exception) {
                defaultPinnedItems()
            }
        }

        fun applyPin(current: List<PinnedItem>, item: PinnedItem): List<PinnedItem> {
            if (current.any { it.id == item.id }) return current
            return current + item
        }

        fun applyUnpin(current: List<PinnedItem>, id: String): List<PinnedItem> {
            return current.filterNot { it.id == id }
        }

        fun applyReorder(current: List<PinnedItem>, fromIndex: Int, toIndex: Int): List<PinnedItem> {
            if (fromIndex == toIndex) return current
            if (fromIndex !in current.indices || toIndex !in current.indices) return current
            val mutable = current.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            return mutable
        }

        @Volatile
        private var instance: UserPreferencesRepository? = null

        fun getInstance(context: Context): UserPreferencesRepository {
            val appCtx = context.applicationContext ?: context
            return instance ?: synchronized(this) {
                instance ?: UserPreferencesRepository(appCtx).also { instance = it }
            }
        }
    }

    private val safeDataFlow: Flow<Preferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val hasCompletedInitialScanFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[HAS_COMPLETED_INITIAL_SCAN] ?: false }

    val isRecycleBinGridViewFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[RECYCLE_BIN_GRID_VIEW] ?: false }

    val showPromptStudioPrivacyNoticeFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[SHOW_PROMPT_STUDIO_PRIVACY_NOTICE] ?: true }

    val hasSeenPromptStudioIntroFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[HAS_SEEN_PROMPT_STUDIO_INTRO] ?: false }

    /**
     * Automatically enabled once the user has visited Prompt Studio (`hasSeenPromptStudioIntro == true`),
     * while letting the user disable it anytime in `Settings -> Accessibility -> Gestures & Quick Actions`.
     */
    val tripleTapPromptStudioEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs ->
            val seenIntro = prefs[HAS_SEEN_PROMPT_STUDIO_INTRO] ?: false
            if (!seenIntro) false else (prefs[TRIPLE_TAP_PROMPT_STUDIO_ENABLED] ?: true)
        }

    val keepScreenOnWhenViewingPhotosFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[KEEP_SCREEN_ON_VIEWING_PHOTOS] ?: false }

    val autoRotateWhenViewingPhotosFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[AUTO_ROTATE_VIEWING_PHOTOS] ?: false }

    val ambientLightEffectEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[AMBIENT_LIGHT_EFFECT_ENABLED] ?: true }

    val neonHeartRippleEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NEON_HEART_RIPPLE_ENABLED] ?: true }

    val ytVideoExperienceEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[YT_VIDEO_EXPERIENCE_ENABLED] ?: true }

    val backupRetentionLimitFlow: Flow<Int> = safeDataFlow
        .map { prefs -> prefs[BACKUP_RETENTION_LIMIT] ?: 3 }

    val isAlbumsGridViewFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[ALBUMS_GRID_VIEW] ?: true }

    val pinnedCollectionItemsFlow: Flow<List<PinnedItem>> = safeDataFlow
        .map { prefs -> decodePinnedItems(prefs[PINNED_COLLECTION_ITEMS_JSON]) }

    val isGooglePhotosConnectedFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[GOOGLE_PHOTOS_CONNECTED] ?: false }

    val videoAutoplayEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[VIDEO_AUTOPLAY_ENABLED] ?: true }

    val shakeToArrangePeopleFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[SHAKE_TO_ARRANGE_PEOPLE] ?: false }

    val safeViewLockEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[SAFE_VIEW_LOCK_ENABLED] ?: false }

    val hasSeenFoldersInsightsTourFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[HAS_SEEN_FOLDERS_INSIGHTS_TOUR] ?: false }

    val isDevelopmentEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[IS_DEVELOPMENT_ENABLED] ?: false }

    val advanceFeaturesEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[ADVANCE_FEATURES_ENABLED] ?: false }

    val suspiciousModeEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[SUSPICIOUS_MODE_ENABLED] ?: false }

    val favoriteVideoUrisFlow: Flow<Set<String>> = safeDataFlow
        .map { prefs -> prefs[FAVORITE_VIDEO_URIS] ?: emptySet() }

    val savedVideoUrisFlow: Flow<Set<String>> = safeDataFlow
        .map { prefs -> prefs[SAVED_VIDEO_URIS] ?: emptySet() }

    val notificationsMasterEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_MASTER_ENABLED] ?: true }

    val notifyNewPeopleEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_NEW_PEOPLE_ENABLED] ?: true }

    val notifyScanProgressEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_SCAN_PROGRESS_ENABLED] ?: true }

    val notifyMomentsEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_MOMENTS_ENABLED] ?: true }

    val notifyStorageTipsEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_STORAGE_TIPS_ENABLED] ?: true }

    val notifyCloudBackupEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_CLOUD_BACKUP_ENABLED] ?: true }

    val notifyBadgeDotEnabled: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[NOTIF_BADGE_DOT_ENABLED] ?: true }

    val notificationBadgeModeFlow: Flow<BadgeMode> = safeDataFlow
        .map { prefs ->
            val raw = prefs[NOTIFICATION_BADGE_MODE]
            BadgeMode.entries.find { it.name == raw }
                ?: if (prefs[NOTIF_BADGE_DOT_ENABLED] == false) BadgeMode.OFF else BadgeMode.DOT
        }

    val notificationPreferencesFlow: Flow<NotificationPreferences> = safeDataFlow
        .map { prefs ->
            val rawMode = prefs[NOTIFICATION_BADGE_MODE]
            val resolvedBadgeMode = BadgeMode.entries.find { it.name == rawMode }
                ?: if (prefs[NOTIF_BADGE_DOT_ENABLED] == false) BadgeMode.OFF else BadgeMode.DOT
            NotificationPreferences(
                autoOrganization = prefs[NOTIF_PREF_AUTO_ORG] ?: true,
                peopleAndMoments = prefs[NOTIF_PREF_PEOPLE_MOMENTS] ?: true,
                duplicatesAndCleanup = prefs[NOTIF_PREF_DUPLICATES_CLEANUP] ?: true,
                importsAndExports = prefs[NOTIF_PREF_IMPORTS_EXPORTS] ?: true,
                masterEnabled = prefs[NOTIF_MASTER_ENABLED] ?: true,
                newPeopleEnabled = prefs[NOTIF_NEW_PEOPLE_ENABLED] ?: true,
                scanProgressEnabled = prefs[NOTIF_SCAN_PROGRESS_ENABLED] ?: true,
                momentsEnabled = prefs[NOTIF_MOMENTS_ENABLED] ?: true,
                storageTipsEnabled = prefs[NOTIF_STORAGE_TIPS_ENABLED] ?: true,
                cloudBackupEnabled = prefs[NOTIF_CLOUD_BACKUP_ENABLED] ?: true,
                badgeDotEnabled = resolvedBadgeMode != BadgeMode.OFF,
                badgeMode = resolvedBadgeMode
            )
        }

    val documentsSortOptionFlow: Flow<SmartFolderSortOption> = safeDataFlow
        .map { prefs ->
            val raw = prefs[DOCUMENTS_SORT_OPTION]
            SmartFolderSortOption.entries.find { it.name == raw } ?: SmartFolderSortOption.CUSTOM_ORDER
        }

    val documentsFilterOptionFlow: Flow<SmartFolderFilterOption> = safeDataFlow
        .map { prefs ->
            val raw = prefs[DOCUMENTS_FILTER_OPTION]
            SmartFolderFilterOption.entries.find { it.name == raw } ?: SmartFolderFilterOption.ALL
        }

    val documentsLayoutModeFlow: Flow<SmartFolderLayoutMode> = safeDataFlow
        .map { prefs ->
            val raw = prefs[DOCUMENTS_LAYOUT_MODE]
            SmartFolderLayoutMode.entries.find { it.name == raw } ?: SmartFolderLayoutMode.GRID_2_COL
        }

    val peopleAvatarScaleFractionFlow: Flow<Float> = safeDataFlow
        .map { prefs ->
            (prefs[PEOPLE_AVATAR_SCALE_FRACTION] ?: DEFAULT_PEOPLE_AVATAR_SCALE).coerceIn(0f, 1f)
        }

    val scanStageRatesFlow: Flow<ScanStageRates> = safeDataFlow
        .map { prefs ->
            ScanStageRates(
                hashRate = (prefs[SCAN_BENCHMARK_HASH_RATE] ?: ScanStageRates.DEFAULT_HASH_RATE).coerceIn(0.5f, 500f),
                ocrRate = (prefs[SCAN_BENCHMARK_OCR_RATE] ?: ScanStageRates.DEFAULT_OCR_RATE).coerceIn(0.5f, 500f),
                categoryRate = (prefs[SCAN_BENCHMARK_CATEGORY_RATE] ?: ScanStageRates.DEFAULT_CATEGORY_RATE).coerceIn(0.5f, 500f)
            )
        }

    val smartSidebarConfigFlow: Flow<SmartSidebarConfig> = safeDataFlow
        .map { prefs ->
            val rawSide = prefs[SIDEBAR_EDGE_SIDE] ?: SidebarEdgeSide.RIGHT.name
            val edgeSide = try {
                SidebarEdgeSide.valueOf(rawSide)
            } catch (_: Exception) {
                SidebarEdgeSide.RIGHT
            }
            SmartSidebarConfig(
                isEnabled = prefs[SIDEBAR_ENABLED] ?: false,
                showRecentScreenshots = prefs[SIDEBAR_SHOW_RECENTS] ?: true,
                autoHideInFullscreen = prefs[SIDEBAR_AUTO_HIDE_FULLSCREEN] ?: true,
                idleOpacity = (prefs[SIDEBAR_IDLE_OPACITY] ?: 0.45f)
                    .coerceIn(SmartSidebarConfig.MIN_IDLE_OPACITY, SmartSidebarConfig.MAX_IDLE_OPACITY),
                edgeSide = edgeSide,
                verticalPositionFraction = (prefs[SIDEBAR_VERTICAL_FRACTION] ?: 0.36f)
                    .coerceIn(SmartSidebarConfig.MIN_VERTICAL_FRACTION, SmartSidebarConfig.MAX_VERTICAL_FRACTION)
            )
        }

    suspend fun getHasCompletedInitialScan(): Boolean {
        return hasCompletedInitialScanFlow.first()
    }

    suspend fun setHasCompletedInitialScan(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[HAS_COMPLETED_INITIAL_SCAN] = completed
        }
    }

    suspend fun getIsRecycleBinGridView(): Boolean {
        return isRecycleBinGridViewFlow.first()
    }

    suspend fun setIsRecycleBinGridView(isGridView: Boolean) {
        dataStore.edit { prefs ->
            prefs[RECYCLE_BIN_GRID_VIEW] = isGridView
        }
    }

    suspend fun getIsAlbumsGridView(): Boolean {
        return isAlbumsGridViewFlow.first()
    }

    suspend fun setIsAlbumsGridView(isGridView: Boolean) {
        dataStore.edit { prefs ->
            prefs[ALBUMS_GRID_VIEW] = isGridView
        }
    }

    suspend fun getSmartSidebarConfig(): SmartSidebarConfig {
        return smartSidebarConfigFlow.first()
    }

    suspend fun setSmartSidebarEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[SIDEBAR_ENABLED] = enabled
        }
    }

    suspend fun setSmartSidebarShowRecents(show: Boolean) {
        dataStore.edit { prefs ->
            prefs[SIDEBAR_SHOW_RECENTS] = show
        }
    }

    suspend fun setSmartSidebarAutoHideFullscreen(autoHide: Boolean) {
        dataStore.edit { prefs ->
            prefs[SIDEBAR_AUTO_HIDE_FULLSCREEN] = autoHide
        }
    }

    suspend fun setSmartSidebarIdleOpacity(opacity: Float) {
        val safe = opacity.coerceIn(SmartSidebarConfig.MIN_IDLE_OPACITY, SmartSidebarConfig.MAX_IDLE_OPACITY)
        dataStore.edit { prefs ->
            prefs[SIDEBAR_IDLE_OPACITY] = safe
        }
    }

    suspend fun setSmartSidebarEdgeSide(side: SidebarEdgeSide) {
        dataStore.edit { prefs ->
            prefs[SIDEBAR_EDGE_SIDE] = side.name
        }
    }

    suspend fun setSmartSidebarVerticalPosition(fraction: Float) {
        val safe = fraction.coerceIn(SmartSidebarConfig.MIN_VERTICAL_FRACTION, SmartSidebarConfig.MAX_VERTICAL_FRACTION)
        dataStore.edit { prefs ->
            prefs[SIDEBAR_VERTICAL_FRACTION] = safe
        }
    }

    suspend fun pinItem(item: PinnedItem) {
        dataStore.edit { prefs ->
            val current = decodePinnedItems(prefs[PINNED_COLLECTION_ITEMS_JSON])
            prefs[PINNED_COLLECTION_ITEMS_JSON] = encodePinnedItems(applyPin(current, item))
        }
    }

    suspend fun unpinItem(id: String) {
        dataStore.edit { prefs ->
            val current = decodePinnedItems(prefs[PINNED_COLLECTION_ITEMS_JSON])
            prefs[PINNED_COLLECTION_ITEMS_JSON] = encodePinnedItems(applyUnpin(current, id))
        }
    }

    suspend fun reorderPinnedItems(fromIndex: Int, toIndex: Int) {
        dataStore.edit { prefs ->
            val current = decodePinnedItems(prefs[PINNED_COLLECTION_ITEMS_JSON])
            prefs[PINNED_COLLECTION_ITEMS_JSON] = encodePinnedItems(applyReorder(current, fromIndex, toIndex))
        }
    }

    suspend fun setGooglePhotosConnected(connected: Boolean) {
        dataStore.edit { prefs ->
            prefs[GOOGLE_PHOTOS_CONNECTED] = connected
        }
    }

    suspend fun setNotificationCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        dataStore.edit { prefs ->
            when (category) {
                NotificationCategory.AUTO_ORGANIZATION -> {
                    prefs[NOTIF_PREF_AUTO_ORG] = enabled
                    prefs[NOTIF_SCAN_PROGRESS_ENABLED] = enabled
                }
                NotificationCategory.PEOPLE_AND_MOMENTS -> {
                    prefs[NOTIF_PREF_PEOPLE_MOMENTS] = enabled
                    prefs[NOTIF_NEW_PEOPLE_ENABLED] = enabled
                    prefs[NOTIF_MOMENTS_ENABLED] = enabled
                }
                NotificationCategory.DUPLICATES_AND_CLEANUP -> {
                    prefs[NOTIF_PREF_DUPLICATES_CLEANUP] = enabled
                    prefs[NOTIF_STORAGE_TIPS_ENABLED] = enabled
                }
                NotificationCategory.IMPORTS_AND_EXPORTS -> {
                    prefs[NOTIF_PREF_IMPORTS_EXPORTS] = enabled
                    prefs[NOTIF_CLOUD_BACKUP_ENABLED] = enabled
                }
            }
        }
    }

    suspend fun setNotificationToggle(toggle: NotificationToggleKey, enabled: Boolean) {
        dataStore.edit { prefs ->
            when (toggle) {
                NotificationToggleKey.MASTER -> prefs[NOTIF_MASTER_ENABLED] = enabled
                NotificationToggleKey.NEW_PEOPLE -> {
                    prefs[NOTIF_NEW_PEOPLE_ENABLED] = enabled
                    if (enabled) prefs[NOTIF_PREF_PEOPLE_MOMENTS] = true
                }
                NotificationToggleKey.SCAN_PROGRESS -> {
                    prefs[NOTIF_SCAN_PROGRESS_ENABLED] = enabled
                    prefs[NOTIF_PREF_AUTO_ORG] = enabled
                }
                NotificationToggleKey.MOMENTS -> {
                    prefs[NOTIF_MOMENTS_ENABLED] = enabled
                    if (enabled) prefs[NOTIF_PREF_PEOPLE_MOMENTS] = true
                }
                NotificationToggleKey.STORAGE_TIPS -> {
                    prefs[NOTIF_STORAGE_TIPS_ENABLED] = enabled
                    prefs[NOTIF_PREF_DUPLICATES_CLEANUP] = enabled
                }
                NotificationToggleKey.CLOUD_BACKUP -> {
                    prefs[NOTIF_CLOUD_BACKUP_ENABLED] = enabled
                    prefs[NOTIF_PREF_IMPORTS_EXPORTS] = enabled
                }
                NotificationToggleKey.BADGE_DOT -> {
                    prefs[NOTIF_BADGE_DOT_ENABLED] = enabled
                    prefs[NOTIFICATION_BADGE_MODE] = if (enabled) BadgeMode.DOT.name else BadgeMode.OFF.name
                }
            }
        }
    }

    suspend fun setNotificationBadgeMode(mode: BadgeMode) {
        dataStore.edit { prefs ->
            prefs[NOTIFICATION_BADGE_MODE] = mode.name
            prefs[NOTIF_BADGE_DOT_ENABLED] = (mode != BadgeMode.OFF)
        }
    }

    suspend fun setVideoAutoplayEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[VIDEO_AUTOPLAY_ENABLED] = enabled
        }
    }

    suspend fun toggleFavoriteVideoUri(uri: String): Boolean {
        var isNowFavorite = false
        dataStore.edit { prefs ->
            val current = prefs[FAVORITE_VIDEO_URIS]?.toMutableSet() ?: mutableSetOf()
            if (uri in current) {
                current.remove(uri)
                isNowFavorite = false
            } else {
                current.add(uri)
                isNowFavorite = true
            }
            prefs[FAVORITE_VIDEO_URIS] = current
        }
        return isNowFavorite
    }

    suspend fun toggleSavedVideoUri(uri: String): Boolean {
        var isNowSaved = false
        dataStore.edit { prefs ->
            val current = prefs[SAVED_VIDEO_URIS]?.toMutableSet() ?: mutableSetOf()
            if (uri in current) {
                current.remove(uri)
                isNowSaved = false
            } else {
                current.add(uri)
                isNowSaved = true
            }
            prefs[SAVED_VIDEO_URIS] = current
        }
        return isNowSaved
    }

    suspend fun setDocumentsSortOption(option: SmartFolderSortOption) {
        dataStore.edit { prefs -> prefs[DOCUMENTS_SORT_OPTION] = option.name }
    }

    suspend fun setDocumentsFilterOption(option: SmartFolderFilterOption) {
        dataStore.edit { prefs -> prefs[DOCUMENTS_FILTER_OPTION] = option.name }
    }

    suspend fun setDocumentsLayoutMode(mode: SmartFolderLayoutMode) {
        dataStore.edit { prefs -> prefs[DOCUMENTS_LAYOUT_MODE] = mode.name }
    }

    suspend fun getPeopleAvatarScaleFraction(): Float {
        return peopleAvatarScaleFractionFlow.first()
    }

    suspend fun setPeopleAvatarScaleFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        dataStore.edit { prefs -> prefs[PEOPLE_AVATAR_SCALE_FRACTION] = clamped }
    }

    suspend fun setShakeToArrangePeople(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[SHAKE_TO_ARRANGE_PEOPLE] = enabled }
    }

    suspend fun setSafeViewLockEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[SAFE_VIEW_LOCK_ENABLED] = enabled }
    }

    suspend fun setFoldersInsightsTourSeen() {
        dataStore.edit { prefs -> prefs[HAS_SEEN_FOLDERS_INSIGHTS_TOUR] = true }
    }

    suspend fun setDevelopmentEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[IS_DEVELOPMENT_ENABLED] = enabled }
    }

    suspend fun setAdvanceFeaturesEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[ADVANCE_FEATURES_ENABLED] = enabled }
    }

    suspend fun setSuspiciousModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[SUSPICIOUS_MODE_ENABLED] = enabled }
    }

    suspend fun setShowPromptStudioPrivacyNotice(show: Boolean) {
        dataStore.edit { prefs -> prefs[SHOW_PROMPT_STUDIO_PRIVACY_NOTICE] = show }
    }

    suspend fun markPromptStudioIntroSeen() {
        dataStore.edit { prefs -> prefs[HAS_SEEN_PROMPT_STUDIO_INTRO] = true }
    }

    suspend fun setTripleTapPromptStudioEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[TRIPLE_TAP_PROMPT_STUDIO_ENABLED] = enabled }
    }

    suspend fun setKeepScreenOnWhenViewingPhotos(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEEP_SCREEN_ON_VIEWING_PHOTOS] = enabled }
    }

    suspend fun setAutoRotateWhenViewingPhotos(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[AUTO_ROTATE_VIEWING_PHOTOS] = enabled }
    }

    suspend fun setAmbientLightEffectEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[AMBIENT_LIGHT_EFFECT_ENABLED] = enabled }
    }

    suspend fun setNeonHeartRippleEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[NEON_HEART_RIPPLE_ENABLED] = enabled }
    }

    suspend fun setYtVideoExperienceEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[YT_VIDEO_EXPERIENCE_ENABLED] = enabled }
    }

    val isReelsFeedEnabledFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[REELS_FEED_ENABLED] ?: false }

    suspend fun setReelsFeedEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[REELS_FEED_ENABLED] = enabled }
    }

    val upNextViewModeFlow: Flow<String> = safeDataFlow
        .map { prefs -> prefs[UP_NEXT_VIEW_MODE] ?: "COMPACT_LIST" }

    suspend fun setUpNextViewMode(mode: String) {
        dataStore.edit { prefs -> prefs[UP_NEXT_VIEW_MODE] = mode }
    }

    val hasSeenReelsOnboardingFlow: Flow<Boolean> = safeDataFlow
        .map { prefs -> prefs[HAS_SEEN_REELS_ONBOARDING] ?: false }

    suspend fun markReelsOnboardingSeen() {
        dataStore.edit { prefs -> prefs[HAS_SEEN_REELS_ONBOARDING] = true }
    }

    val watchedMemoryStoryIdsFlow: Flow<Set<String>> = safeDataFlow
        .map { prefs -> prefs[WATCHED_MEMORY_STORY_IDS] ?: emptySet() }

    suspend fun markMemoryStoryWatched(storyId: String) {
        if (storyId.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[WATCHED_MEMORY_STORY_IDS] ?: emptySet()
            if (storyId !in current) {
                prefs[WATCHED_MEMORY_STORY_IDS] = current + storyId
            }
        }
    }

    suspend fun setBackupRetentionLimit(limit: Int) {
        val safe = if (limit <= 0) 0 else limit.coerceIn(1, 50)
        dataStore.edit { prefs -> prefs[BACKUP_RETENTION_LIMIT] = safe }
    }

    suspend fun getScanStageRates(): ScanStageRates = scanStageRatesFlow.first()

    suspend fun saveScanStageRates(rates: ScanStageRates) {
        dataStore.edit { prefs ->
            prefs[SCAN_BENCHMARK_HASH_RATE] = rates.hashRate.coerceIn(0.5f, 500f)
            prefs[SCAN_BENCHMARK_OCR_RATE] = rates.ocrRate.coerceIn(0.5f, 500f)
            prefs[SCAN_BENCHMARK_CATEGORY_RATE] = rates.categoryRate.coerceIn(0.5f, 500f)
        }
    }

    suspend fun getPinnedItemsRawJson(): String? =
        safeDataFlow.first()[PINNED_COLLECTION_ITEMS_JSON]

    suspend fun restorePortableSettings(
        shakeToArrangePeople: Boolean?,
        peopleAvatarScaleFraction: Float?,
        videoAutoplayEnabled: Boolean?,
        pinnedCollectionItemsJson: String?
    ) {
        dataStore.edit { prefs ->
            shakeToArrangePeople?.let { prefs[SHAKE_TO_ARRANGE_PEOPLE] = it }
            peopleAvatarScaleFraction?.let { prefs[PEOPLE_AVATAR_SCALE_FRACTION] = it.coerceIn(0f, 1f) }
            videoAutoplayEnabled?.let { prefs[VIDEO_AUTOPLAY_ENABLED] = it }
            if (!pinnedCollectionItemsJson.isNullOrBlank()) {
                prefs[PINNED_COLLECTION_ITEMS_JSON] = pinnedCollectionItemsJson
            }
        }
    }

    /**
     * Serializes every single `DataStore<Preferences>` entry with exact type tags so notification badge style,
     * Ambient light effect, YouTube video experience, scan ETA rates, and favorites restore losslessly.
     */
    suspend fun exportAllDataStoreJson(): JSONArray {
        val entries = safeDataFlow.first().asMap()
        val arr = JSONArray()
        for ((prefKey, value) in entries) {
            val obj = JSONObject().put("k", prefKey.name)
            when (value) {
                is Boolean -> obj.put("t", "B").put("v", value)
                is Int -> obj.put("t", "I").put("v", value)
                is Long -> obj.put("t", "L").put("v", value)
                is Float -> obj.put("t", "F").put("v", value.toDouble())
                is Double -> obj.put("t", "D").put("v", value)
                is String -> obj.put("t", "S").put("v", value)
                is Set<*> -> {
                    val setArr = JSONArray()
                    value.filterIsInstance<String>().forEach { setArr.put(it) }
                    obj.put("t", "SS").put("v", setArr)
                }
                else -> continue
            }
            arr.put(obj)
        }
        return arr
    }

    /**
     * Atomically restores all `DataStore<Preferences>` entries in a single transaction.
     */
    suspend fun restoreAllDataStoreJson(arr: JSONArray): Int {
        if (arr.length() == 0) return 0
        var count = 0
        dataStore.edit { mutablePrefs ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val keyName = obj.optString("k").takeIf { it.isNotBlank() } ?: continue
                when (obj.optString("t")) {
                    "B" -> { mutablePrefs[booleanPreferencesKey(keyName)] = obj.optBoolean("v"); count++ }
                    "I" -> { mutablePrefs[intPreferencesKey(keyName)] = obj.optInt("v"); count++ }
                    "L" -> { mutablePrefs[longPreferencesKey(keyName)] = obj.optLong("v"); count++ }
                    "F" -> { mutablePrefs[floatPreferencesKey(keyName)] = obj.optDouble("v").toFloat(); count++ }
                    "D" -> { mutablePrefs[doublePreferencesKey(keyName)] = obj.optDouble("v"); count++ }
                    "S" -> { mutablePrefs[stringPreferencesKey(keyName)] = obj.optString("v"); count++ }
                    "SS" -> {
                        val setArr = obj.optJSONArray("v") ?: JSONArray()
                        val set = LinkedHashSet<String>(setArr.length())
                        for (j in 0 until setArr.length()) set.add(setArr.optString(j))
                        mutablePrefs[stringSetPreferencesKey(keyName)] = set
                        count++
                    }
                }
            }
        }
        return count
    }
}
