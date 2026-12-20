package com.example.photo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GalleryDisplaySettings(
    // 1. Photos view
    val stackSimilarPhotos: Boolean = true,
    val showDatesInGrid: Boolean = true,
    val featurePhotos: Boolean = true,
    val showShimmer: Boolean = true,
    val showMotionPreview: Boolean = true,
    val showContentFromOtherApps: Boolean = true,
    val onlyShowBackedUpContent: Boolean = false,
    val hideClutterFromOtherApps: Boolean = false,
    val disabledOtherAppFolders: Set<String> = emptySet(),
    // 2. Photo grid playback
    val gridAutoPlayVideos: Boolean = true,
    val gridAutoPlayMotionPhotos: Boolean = true,
    // 3. Memories
    val memoriesBackgroundMusic: Boolean = true,
    val hiddenMemoryDateRanges: Set<String> = emptySet(),
    // 4. Memory types
    val memoryTypeTimeBased: Boolean = true,
    val memoryTypeThemed: Boolean = true,
    val memoryTypeInteractive: Boolean = true,
    // 5. Creations
    val creationAnimations: Boolean = true,
    val creationCinematics: Boolean = true,
    val creationCollages: Boolean = true,
    val creationColorPops: Boolean = true,
    val creationRemix: Boolean = true,
    val creationStylizedPhotos: Boolean = true,
    // 6. Organize your outfits
    val organizeOutfitsEnabled: Boolean = false
)

/**
 * Single persisted repository for the 6 Gallery & Memories Settings screens.
 * Uses `SharedPreferences` with reactive `StateFlow`s so toggles persist across restarts
 * and can be observed cleanly by `HomeScreen` and `MemoryStoriesCarousel`.
 */
class GalleryPreferencesRepository(private val prefs: SharedPreferences) {

    private val _settings = MutableStateFlow(readAll())
    val settings: StateFlow<GalleryDisplaySettings> = _settings.asStateFlow()

    private fun readAll(): GalleryDisplaySettings = GalleryDisplaySettings(
        stackSimilarPhotos = prefs.getBoolean(KEY_STACK_SIMILAR_PHOTOS, true),
        showDatesInGrid = prefs.getBoolean(KEY_SHOW_DATES_IN_GRID, true),
        featurePhotos = prefs.getBoolean(KEY_FEATURE_PHOTOS, true),
        showShimmer = prefs.getBoolean(KEY_SHOW_SHIMMER, true),
        showMotionPreview = prefs.getBoolean(KEY_SHOW_MOTION_PREVIEW, true),
        showContentFromOtherApps = prefs.getBoolean(KEY_SHOW_OTHER_APPS, true),
        onlyShowBackedUpContent = prefs.getBoolean(KEY_ONLY_BACKED_UP, false),
        hideClutterFromOtherApps = prefs.getBoolean(KEY_HIDE_CLUTTER_OTHER_APPS, false),
        disabledOtherAppFolders = prefs.getStringSet(KEY_DISABLED_OTHER_FOLDERS, emptySet())?.toSet().orEmpty(),
        gridAutoPlayVideos = prefs.getBoolean(KEY_GRID_PLAYBACK_VIDEOS, true),
        gridAutoPlayMotionPhotos = prefs.getBoolean(KEY_GRID_PLAYBACK_MOTION, true),
        memoriesBackgroundMusic = prefs.getBoolean(KEY_MEMORIES_BG_MUSIC, true),
        hiddenMemoryDateRanges = prefs.getStringSet(KEY_HIDDEN_MEMORY_DATES, emptySet())?.toSet().orEmpty(),
        memoryTypeTimeBased = prefs.getBoolean(KEY_MEM_TYPE_TIME_BASED, true),
        memoryTypeThemed = prefs.getBoolean(KEY_MEM_TYPE_THEMED, true),
        memoryTypeInteractive = prefs.getBoolean(KEY_MEM_TYPE_INTERACTIVE, true),
        creationAnimations = prefs.getBoolean(KEY_CREATION_ANIMATIONS, true),
        creationCinematics = prefs.getBoolean(KEY_CREATION_CINEMATICS, true),
        creationCollages = prefs.getBoolean(KEY_CREATION_COLLAGES, true),
        creationColorPops = prefs.getBoolean(KEY_CREATION_COLOR_POPS, true),
        creationRemix = prefs.getBoolean(KEY_CREATION_REMIX, true),
        creationStylizedPhotos = prefs.getBoolean(KEY_CREATION_STYLIZED, true),
        organizeOutfitsEnabled = prefs.getBoolean(KEY_ORGANIZE_OUTFITS, false)
    )

    fun setBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        _settings.value = readAll()
    }

    fun toggleOtherAppFolder(folderName: String, enabled: Boolean) {
        val current = _settings.value.disabledOtherAppFolders.toMutableSet()
        if (enabled) current.remove(folderName) else current.add(folderName)
        prefs.edit().putStringSet(KEY_DISABLED_OTHER_FOLDERS, current).apply()
        _settings.value = readAll()
    }

    fun addHiddenDateRange(rangeLabel: String) {
        val trimmed = rangeLabel.trim()
        if (trimmed.isEmpty()) return
        val current = _settings.value.hiddenMemoryDateRanges.toMutableSet()
        current.add(trimmed)
        prefs.edit().putStringSet(KEY_HIDDEN_MEMORY_DATES, current).apply()
        _settings.value = readAll()
    }

    fun removeHiddenDateRange(rangeLabel: String) {
        val current = _settings.value.hiddenMemoryDateRanges.toMutableSet()
        current.remove(rangeLabel)
        prefs.edit().putStringSet(KEY_HIDDEN_MEMORY_DATES, current).apply()
        _settings.value = readAll()
    }

    companion object {
        const val PREFS_NAME = "glimpse_gallery_display_prefs"

        const val KEY_STACK_SIMILAR_PHOTOS = "stack_similar_photos"
        const val KEY_SHOW_DATES_IN_GRID = "show_dates_in_grid"
        const val KEY_FEATURE_PHOTOS = "feature_photos"
        const val KEY_SHOW_SHIMMER = "show_shimmer"
        const val KEY_SHOW_MOTION_PREVIEW = "show_motion_preview"
        const val KEY_SHOW_OTHER_APPS = "show_content_from_other_apps"
        const val KEY_ONLY_BACKED_UP = "only_show_backed_up_content"
        const val KEY_HIDE_CLUTTER_OTHER_APPS = "hide_clutter_from_other_apps"
        const val KEY_DISABLED_OTHER_FOLDERS = "disabled_other_app_folders"
        const val KEY_GRID_PLAYBACK_VIDEOS = "grid_playback_videos"
        const val KEY_GRID_PLAYBACK_MOTION = "grid_playback_motion_photos"
        const val KEY_MEMORIES_BG_MUSIC = "memories_background_music"
        const val KEY_HIDDEN_MEMORY_DATES = "hidden_memory_date_ranges"
        const val KEY_MEM_TYPE_TIME_BASED = "memory_type_time_based"
        const val KEY_MEM_TYPE_THEMED = "memory_type_themed"
        const val KEY_MEM_TYPE_INTERACTIVE = "memory_type_interactive"
        const val KEY_CREATION_ANIMATIONS = "creation_animations"
        const val KEY_CREATION_CINEMATICS = "creation_cinematics"
        const val KEY_CREATION_COLLAGES = "creation_collages"
        const val KEY_CREATION_COLOR_POPS = "creation_color_pops"
        const val KEY_CREATION_REMIX = "creation_remix"
        const val KEY_CREATION_STYLIZED = "creation_stylized_photos"
        const val KEY_ORGANIZE_OUTFITS = "organize_your_outfits"

        @Volatile
        private var instance: GalleryPreferencesRepository? = null

        fun getInstance(context: Context): GalleryPreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: GalleryPreferencesRepository(
                    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ).also { instance = it }
            }
        }
    }
}
