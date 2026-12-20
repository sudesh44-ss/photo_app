package com.example.photo.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Three (+ multi-year) pinch-to-zoom calendar timeline tiers (`591014ba...jpg`, `100520.jpg`, `100519.jpg`).
 */
enum class TimelineZoomLevel(
    val columns: Int,
    val tileAspectRatio: Float,
    val label: String
) {
    COMFORTABLE_DAY(columns = 2, tileAspectRatio = 1.28f, label = "Comfortable Day"),
    COMPACT_DAY(columns = 3, tileAspectRatio = 1.0f, label = "Day View"),
    MONTH_OVERVIEW(columns = 5, tileAspectRatio = 1.0f, label = "Month View"),
    YEAR_OVERVIEW(columns = 6, tileAspectRatio = 1.0f, label = "Year View");

    fun zoomIn(): TimelineZoomLevel = when (this) {
        COMFORTABLE_DAY -> COMFORTABLE_DAY
        COMPACT_DAY -> COMFORTABLE_DAY
        MONTH_OVERVIEW -> COMPACT_DAY
        YEAR_OVERVIEW -> MONTH_OVERVIEW
    }

    fun zoomOut(hasMultipleYears: Boolean): TimelineZoomLevel = when (this) {
        COMFORTABLE_DAY -> COMPACT_DAY
        COMPACT_DAY -> MONTH_OVERVIEW
        MONTH_OVERVIEW -> if (hasMultipleYears) YEAR_OVERVIEW else MONTH_OVERVIEW
        YEAR_OVERVIEW -> YEAR_OVERVIEW
    }

    companion object {
        fun fromColumnPreference(columns: Int): TimelineZoomLevel = when {
            columns <= 2 -> COMFORTABLE_DAY
            columns >= 5 -> MONTH_OVERVIEW
            else -> COMPACT_DAY
        }
    }
}

sealed class TimelineGridEntry(val stableKey: String) {
    data class Header(
        val key: String,
        val title: String,
        val fastScrollLabel: String,
        val itemIds: Set<Long>,
        val timestampMs: Long
    ) : TimelineGridEntry("hdr_$key")

    data class Media(
        val item: ScreenshotItem,
        val timestampMs: Long,
        val fastScrollLabel: String
    ) : TimelineGridEntry("med_${item.id}")
}

data class TimelineBuildResult(
    val entries: List<TimelineGridEntry>,
    val slotMediaIds: List<Long?>,
    val indexToFastScrollLabel: List<String>,
    val hasMultipleYears: Boolean
)

/**
 * Pure calendar grouping helper turning ordered media items into Day / Month / Year sections
 * with anchor-preservation index lookup across zoom transitions.
 */
object TimelineGrouper {

    fun normalizeEpochMs(rawTimestamp: Long): Long {
        if (rawTimestamp <= 0L) return 0L
        return if (rawTimestamp < 10_000_000_000L) rawTimestamp * 1000L else rawTimestamp
    }

    fun effectiveTimestampMs(item: ScreenshotItem): Long {
        val raw = item.originalDateTaken?.takeIf { it > 0L }
            ?: item.dateAdded.takeIf { it > 0L }
            ?: item.dateModified
        return normalizeEpochMs(raw)
    }

    fun hasMultipleYears(timestampsMs: List<Long>): Boolean {
        if (timestampsMs.size < 2) return false
        val cal = Calendar.getInstance()
        var firstYear = -1
        for (ts in timestampsMs) {
            if (ts <= 0L) continue
            cal.timeInMillis = ts
            val y = cal.get(Calendar.YEAR)
            if (firstYear == -1) {
                firstYear = y
            } else if (y != firstYear) {
                return true
            }
        }
        return false
    }

    fun formatVideoDurationClock(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    }

    fun buildTimelineEntries(
        items: List<ScreenshotItem>,
        zoomLevel: TimelineZoomLevel,
        nowMs: Long = System.currentTimeMillis()
    ): TimelineBuildResult {
        if (items.isEmpty()) {
            return TimelineBuildResult(emptyList(), emptyList(), emptyList(), false)
        }

        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        val nowYear = cal.get(Calendar.YEAR)
        val nowDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        cal.timeInMillis = nowMs - 86_400_000L
        val yestYear = cal.get(Calendar.YEAR)
        val yestDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        val dayFmtThisYear = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val dayFmtOtherYear = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
        val monthOnlyFmt = SimpleDateFormat("MMMM", Locale.getDefault())
        val monthYearFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        val fastMonthFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        val fastDayFmt = SimpleDateFormat("MMM d", Locale.getDefault())
        val keyDayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val keyMonthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val keyYearFmt = SimpleDateFormat("yyyy", Locale.US)

        val normalizedTimes = items.map { effectiveTimestampMs(it) }
        val multiYear = hasMultipleYears(normalizedTimes)

        // Group contiguous or matching buckets while preserving overall timeline order
        val entries = ArrayList<TimelineGridEntry>(items.size + 24)
        var currentKey: String? = null
        var currentTitle = ""
        var currentFastLabel = ""
        var currentHeaderTs = 0L
        var currentIds = LinkedHashSet<Long>()
        val pendingMedia = ArrayList<Pair<ScreenshotItem, Long>>()

        fun flushGroup() {
            if (currentKey == null || pendingMedia.isEmpty()) return
            entries.add(
                TimelineGridEntry.Header(
                    key = "${zoomLevel.name}_${currentKey}_${entries.size}",
                    title = currentTitle,
                    fastScrollLabel = currentFastLabel,
                    itemIds = currentIds.toSet(),
                    timestampMs = currentHeaderTs
                )
            )
            pendingMedia.forEach { (item, ts) ->
                entries.add(TimelineGridEntry.Media(item, ts, currentFastLabel))
            }
            pendingMedia.clear()
            currentIds = LinkedHashSet()
        }

        items.forEachIndexed { idx, item ->
            val ts = normalizedTimes[idx].takeIf { it > 0L } ?: nowMs
            val date = Date(ts)
            cal.timeInMillis = ts
            val itemYear = cal.get(Calendar.YEAR)
            val itemDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

            val bucketKey: String
            val title: String
            val fastLabel: String

            when (zoomLevel) {
                TimelineZoomLevel.COMFORTABLE_DAY, TimelineZoomLevel.COMPACT_DAY -> {
                    bucketKey = keyDayFmt.format(date)
                    title = when {
                        itemYear == nowYear && itemDayOfYear == nowDayOfYear -> "Today"
                        itemYear == yestYear && itemDayOfYear == yestDayOfYear -> "Yesterday"
                        itemYear == nowYear -> dayFmtThisYear.format(date)
                        else -> dayFmtOtherYear.format(date)
                    }
                    fastLabel = fastDayFmt.format(date)
                }
                TimelineZoomLevel.MONTH_OVERVIEW -> {
                    bucketKey = keyMonthFmt.format(date)
                    title = if (itemYear == nowYear || !multiYear) {
                        monthOnlyFmt.format(date)
                    } else {
                        monthYearFmt.format(date)
                    }
                    fastLabel = fastMonthFmt.format(date)
                }
                TimelineZoomLevel.YEAR_OVERVIEW -> {
                    bucketKey = keyYearFmt.format(date)
                    title = bucketKey
                    fastLabel = bucketKey
                }
            }

            if (bucketKey != currentKey) {
                flushGroup()
                currentKey = bucketKey
                currentTitle = title
                currentFastLabel = fastLabel
                currentHeaderTs = ts
            }
            currentIds.add(item.id)
            pendingMedia.add(item to ts)
        }
        flushGroup()

        val slotMediaIds = entries.map { entry ->
            (entry as? TimelineGridEntry.Media)?.item?.id
        }
        val labels = entries.map { entry ->
            when (entry) {
                is TimelineGridEntry.Header -> entry.fastScrollLabel
                is TimelineGridEntry.Media -> entry.fastScrollLabel
            }
        }
        return TimelineBuildResult(
            entries = entries,
            slotMediaIds = slotMediaIds,
            indexToFastScrollLabel = labels,
            hasMultipleYears = multiYear
        )
    }

    /**
     * Preserves scroll position after zoom-level change by finding the closest entry slot
     * matching [anchorTimestampMs].
     */
    fun findAnchorSlotIndex(entries: List<TimelineGridEntry>, anchorTimestampMs: Long): Int {
        if (entries.isEmpty() || anchorTimestampMs <= 0L) return 0
        var bestIdx = 0
        var bestDiff = Long.MAX_VALUE
        entries.forEachIndexed { idx, entry ->
            val ts = when (entry) {
                is TimelineGridEntry.Header -> entry.timestampMs
                is TimelineGridEntry.Media -> entry.timestampMs
            }
            val diff = kotlin.math.abs(ts - anchorTimestampMs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
