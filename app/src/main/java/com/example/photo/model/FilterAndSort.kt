package com.example.photo.model

/**
 * Supported sorting options for screenshots and libraries.
 */
enum class SortOrder(val displayName: String) {
    RELEVANCE("Relevance"),
    RECENTLY_ADDED("Recently Added"),
    OLDEST("Oldest First"),
    NAME("Name (A-Z)"),
    RECENTLY_ANALYZED("Recently Analyzed")
}

/**
 * Sorting options for Categories and Collections.
 */
enum class FolderSortOrder(val displayName: String) {
    DEFAULT("Newest & Most Items (Default)"),
    NEWEST_FIRST("Newest First"),
    MOST_ITEMS("Most Items"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)")
}

/**
 * Predefined date range presets based on genuine image creation/added timestamps.
 */
enum class DatePreset(val displayName: String) {
    ALL("All Time"),
    LAST_7_DAYS("Last 7 Days"),
    LAST_30_DAYS("Last 30 Days"),
    LAST_90_DAYS("Last 90 Days"),
    CUSTOM("Custom Range")
}

/**
 * Image classification type filters backed by actual database columns.
 */
enum class ImageTypeFilter(val displayName: String) {
    ALL("All Types"),
    SCREENSHOTS("Screenshots Only"),
    PHOTOS("Photos Only"),
    CODE("Code"),
    DOCUMENTS("Documents")
}

/**
 * Filter criteria for Search and Library queries.
 */
data class FilterCriteria(
    val categoryId: String? = null,
    val collectionId: String? = null,
    val onlyFavorites: Boolean = false,
    val contentType: String? = null,
    val sourcePlatform: String? = null,
    val startDate: Long? = null,
    val endDate: Long? = null,
    val datePreset: DatePreset = DatePreset.ALL,
    val imageType: ImageTypeFilter = ImageTypeFilter.ALL,
    val tag: String? = null,
    val isScreenshotOnly: Boolean? = null,
    val analysisStatus: AnalysisStatusFilter = AnalysisStatusFilter.ALL
) {
    val isActive: Boolean
        get() = categoryId != null ||
                collectionId != null ||
                onlyFavorites ||
                contentType != null ||
                sourcePlatform != null ||
                startDate != null ||
                endDate != null ||
                datePreset != DatePreset.ALL ||
                imageType != ImageTypeFilter.ALL ||
                tag != null ||
                isScreenshotOnly != null ||
                analysisStatus != AnalysisStatusFilter.ALL
}

enum class AnalysisStatusFilter(val displayName: String) {
    ALL("All Images"),
    ANALYZED("Analyzed"),
    PENDING("Pending Analysis"),
    NEEDS_REVIEW("Needs Review")
}
