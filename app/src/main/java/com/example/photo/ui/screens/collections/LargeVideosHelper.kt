package com.example.photo.ui.screens.collections

import java.util.Locale

enum class LargeVideoSizeFilter(val label: String, val minBytes: Long) {
    ALL("All", 0L),
    MB_100("100 MB+", 100L * 1024L * 1024L),
    MB_250("250 MB+", 250L * 1024L * 1024L),
    MB_500("500 MB+", 500L * 1024L * 1024L),
    GB_1("1 GB+", 1024L * 1024L * 1024L),
    GB_2("2 GB+", 2L * 1024L * 1024L * 1024L)
}

enum class LargeVideoSortOrder(val label: String) {
    SIZE_DESC("Size: Largest to Smallest"),
    SIZE_ASC("Size: Smallest to Largest"),
    DATE_ADDED_DESC("Date Added: Newest to Oldest"),
    DATE_ADDED_ASC("Date Added: Oldest to Newest"),
    NAME_ASC("Name: A to Z"),
    NAME_DESC("Name: Z to A"),
    DATE_MODIFIED_DESC("Date Modified: Newest to Oldest"),
    DATE_MODIFIED_ASC("Date Modified: Oldest to Newest");

    companion object {
        fun fromRaw(raw: String?): LargeVideoSortOrder =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SIZE_DESC
    }
}

enum class LargeVideoViewMode {
    GRID,
    DETAIL;

    companion object {
        fun fromRaw(raw: String?): LargeVideoViewMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: GRID
    }
}

/**
 * Pure-Kotlin snapshot of video metadata for fast in-memory filtering, sorting, and JVM unit tests.
 */
data class LargeVideoEntry(
    val id: Long,
    val filename: String,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long
)

object LargeVideosHelper {

    const val DEFAULT_CARD_THRESHOLD_BYTES = 500L * 1024L * 1024L

    fun filterAndSort(
        entries: List<LargeVideoEntry>,
        sizeFilter: LargeVideoSizeFilter,
        sortOrder: LargeVideoSortOrder
    ): List<LargeVideoEntry> {
        val filtered = if (sizeFilter == LargeVideoSizeFilter.ALL) {
            entries
        } else {
            entries.filter { it.sizeBytes >= sizeFilter.minBytes }
        }
        return when (sortOrder) {
            LargeVideoSortOrder.SIZE_DESC -> filtered.sortedWith(compareByDescending<LargeVideoEntry> { it.sizeBytes }.thenBy { it.filename.lowercase(Locale.ROOT) })
            LargeVideoSortOrder.SIZE_ASC -> filtered.sortedWith(compareBy<LargeVideoEntry> { it.sizeBytes }.thenBy { it.filename.lowercase(Locale.ROOT) })
            LargeVideoSortOrder.DATE_ADDED_DESC -> filtered.sortedWith(compareByDescending<LargeVideoEntry> { it.dateAdded }.thenByDescending { it.sizeBytes })
            LargeVideoSortOrder.DATE_ADDED_ASC -> filtered.sortedWith(compareBy<LargeVideoEntry> { it.dateAdded }.thenByDescending { it.sizeBytes })
            LargeVideoSortOrder.NAME_ASC -> filtered.sortedWith(compareBy<LargeVideoEntry> { it.filename.lowercase(Locale.ROOT) }.thenByDescending { it.sizeBytes })
            LargeVideoSortOrder.NAME_DESC -> filtered.sortedWith(compareByDescending<LargeVideoEntry> { it.filename.lowercase(Locale.ROOT) }.thenByDescending { it.sizeBytes })
            LargeVideoSortOrder.DATE_MODIFIED_DESC -> filtered.sortedWith(compareByDescending<LargeVideoEntry> { it.dateModified }.thenByDescending { it.sizeBytes })
            LargeVideoSortOrder.DATE_MODIFIED_ASC -> filtered.sortedWith(compareBy<LargeVideoEntry> { it.dateModified }.thenByDescending { it.sizeBytes })
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val gb = 1024.0 * 1024.0 * 1024.0
        val mb = 1024.0 * 1024.0
        return when {
            safe >= gb -> String.format(Locale.US, "%.2f GB", safe / gb)
            safe >= mb -> String.format(Locale.US, "%.1f MB", safe / mb)
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun cardSubtitle(totalOverThresholdBytes: Long): String =
        if (totalOverThresholdBytes > 0L) {
            "Over 500 MB • ${formatBytes(totalOverThresholdBytes)}"
        } else {
            "Over 500 MB • Manage space"
        }
}
