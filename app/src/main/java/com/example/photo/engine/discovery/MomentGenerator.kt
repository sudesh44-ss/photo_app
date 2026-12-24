package com.example.photo.engine.discovery

import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.engine.db.dao.MomentDao
import com.example.photo.engine.db.dao.MomentEntity
import com.example.photo.engine.db.dao.MomentLayoutStyle
import com.example.photo.model.ScreenshotItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MemoryImageEligibility(
    val isAllowed: Boolean,
    val boostWeight: Float
)

data class CuratedMoment(
    val momentId: Long,
    val clusterKey: String,
    val customTitle: String?,
    val dateLabel: String,
    val timestamp: Long,
    val isSuggested: Boolean,
    val items: List<ScreenshotItem>,
    val subtitleDateRange: String = dateLabel,
    val layoutStyle: MomentLayoutStyle = MomentLayoutStyle.HERO_COLLAGE,
    val isShared: Boolean = false,
    val shareToken: String? = null,
    val autoAddClusterIds: Set<Long> = emptySet(),
    val notifyNewActivity: Boolean = true,
    val dismissedActivityBanner: Boolean = false,
    val members: List<String> = listOf("You")
) {
    val displayTitle: String
        get() = customTitle?.takeIf { it.isNotBlank() } ?: "Add a title"

    val shareLinkUrl: String
        get() = com.example.photo.engine.share.MomentShareProtocol.buildAppLinkUrl(
            sessionId = momentId.toString(),
            token = shareToken?.takeIf { it.isNotBlank() } ?: momentId.toString()
        )
}

data class CandidateDayCluster(
    val clusterKey: String,
    val dateLabel: String,
    val timestamp: Long,
    val imageIds: List<Long>,
    val isSuggested: Boolean
)

/**
 * Pure on-device chronological clustering engine for Glimpse Moments.
 * Groups active media by calendar day (`>= 3` items in main feed or top highlight days;
 * remaining clusters queued into `"Add to your Moments?"`) without touching disk files.
 */
object MomentGenerator {

    fun normalizeEpochMillis(raw: Long): Long =
        if (raw in 1L..9_999_999_999L) raw * 1000L else raw

    fun formatDateLabel(epochMillis: Long, locale: Locale = Locale.getDefault()): String {
        return SimpleDateFormat("MMM d", locale).format(Date(normalizeEpochMillis(epochMillis)))
    }

    fun formatDateRange(items: List<ScreenshotItem>, fallbackLabel: String, locale: Locale = Locale.getDefault()): String {
        if (items.isEmpty()) return fallbackLabel
        val minTs = items.minOf { normalizeEpochMillis(it.dateAdded.takeIf { ts -> ts > 0L } ?: it.dateModified) }
        val maxTs = items.maxOf { normalizeEpochMillis(it.dateAdded.takeIf { ts -> ts > 0L } ?: it.dateModified) }
        val startStr = formatDateLabel(minTs, locale)
        val endStr = formatDateLabel(maxTs, locale)
        return if (startStr == endStr) startStr else "$startStr – $endStr"
    }

    fun formatMonthYearHeader(epochMillis: Long, locale: Locale = Locale.US): String {
        return SimpleDateFormat("MMM yyyy", locale).format(Date(normalizeEpochMillis(epochMillis))).uppercase(locale)
    }

    fun formatDayKey(epochMillis: Long, locale: Locale = Locale.US): String {
        return SimpleDateFormat("yyyy-MM-dd", locale).format(Date(normalizeEpochMillis(epochMillis)))
    }

    /**
     * Evaluates a single media item against the 3-tier People-in-Memories policy:
     * - BLOCKED: strictly excluded from all memories (including group photos).
     * - SHOW_LESS: suppressed for solo/all-show-less photos; allowed in group photos with at least
     *   one non-suppressed (`DEFAULT` or `SHOW_MORE`) person.
     * - SHOW_MORE: prioritized with `+2.0x` ranking weight (`boostWeight = 2.0f`).
     */
    fun evaluateImageForMemories(preferencesInImage: List<MemoryPreference>): MemoryImageEligibility {
        if (preferencesInImage.isEmpty()) {
            return MemoryImageEligibility(isAllowed = true, boostWeight = 1.0f)
        }
        if (MemoryPreference.BLOCKED in preferencesInImage) {
            return MemoryImageEligibility(isAllowed = false, boostWeight = 0f)
        }
        val hasShowLess = MemoryPreference.SHOW_LESS in preferencesInImage
        val hasStandardOrBoostedOther = preferencesInImage.any {
            it == MemoryPreference.DEFAULT || it == MemoryPreference.SHOW_MORE
        }
        if (hasShowLess) {
            val isGroupWithOthers = preferencesInImage.size >= 2 && hasStandardOrBoostedOther
            if (!isGroupWithOthers) {
                return MemoryImageEligibility(isAllowed = false, boostWeight = 0f)
            }
        }
        val boost = if (MemoryPreference.SHOW_MORE in preferencesInImage) 2.0f else 1.0f
        return MemoryImageEligibility(isAllowed = true, boostWeight = boost)
    }

    fun filterAndRankForMemories(
        items: List<ScreenshotItem>,
        imagePreferences: Map<Long, List<MemoryPreference>>
    ): List<ScreenshotItem> {
        if (items.isEmpty()) return emptyList()
        if (imagePreferences.isEmpty()) return items
        return items.mapNotNull { item ->
            val eval = evaluateImageForMemories(imagePreferences[item.id].orEmpty())
            if (eval.isAllowed) item to eval.boostWeight else null
        }.sortedWith(
            compareByDescending<Pair<ScreenshotItem, Float>> { it.second }
                .thenByDescending { normalizeEpochMillis(it.first.dateAdded) }
        ).map { it.first }
    }

    fun generateDayClusters(
        items: List<ScreenshotItem>,
        minActiveClusterSize: Int = 3,
        imagePreferences: Map<Long, List<MemoryPreference>> = emptyMap()
    ): List<CandidateDayCluster> {
        val eligibleWithWeight = items
            .filter { !it.isHidden && !it.isRecycled && !it.isArchived }
            .mapNotNull { item ->
                val eval = evaluateImageForMemories(imagePreferences[item.id].orEmpty())
                if (eval.isAllowed) item to eval.boostWeight else null
            }
            .sortedWith(
                compareByDescending<Pair<ScreenshotItem, Float>> { it.second }
                    .thenByDescending { normalizeEpochMillis(it.first.dateAdded) }
            )
        if (eligibleWithWeight.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, MutableList<Pair<ScreenshotItem, Float>>>()
        for (pair in eligibleWithWeight) {
            val key = formatDayKey(pair.first.dateAdded)
            grouped.getOrPut(key) { mutableListOf() }.add(pair)
        }

        val dayEntries = grouped.entries.map { (dayKey, dayPairs) ->
            val newestTs = dayPairs.maxOf { normalizeEpochMillis(it.first.dateAdded) }
            val totalWeight = dayPairs.sumOf { it.second.toDouble() }.toFloat()
            val sortedItems = dayPairs.map { it.first }
            Triple(dayKey, newestTs, totalWeight to sortedItems)
        }.sortedWith(
            compareByDescending<Triple<String, Long, Pair<Float, List<ScreenshotItem>>>> { it.third.first }
                .thenByDescending { it.second }
        )

        val strongDays = dayEntries.filter { it.third.second.size >= minActiveClusterSize }
        val activeKeys = if (strongDays.isNotEmpty()) {
            strongDays.take(4).map { it.first }.toSet()
        } else {
            dayEntries.take(2).map { it.first }.toSet()
        }

        return dayEntries.mapIndexed { idx, (dayKey, newestTs, pair) ->
            val dayItems = pair.second
            val shouldSuggest = dayKey !in activeKeys && idx < 12
            // Only keep auto clusters in the database when >= minActiveClusterSize OR part of the initial top days
            CandidateDayCluster(
                clusterKey = "day_$dayKey",
                dateLabel = formatDateLabel(newestTs),
                timestamp = newestTs,
                imageIds = dayItems.map { it.id },
                isSuggested = shouldSuggest
            )
        }.filterIndexed { idx, cluster ->
            !cluster.isSuggested || cluster.imageIds.size >= 2 || idx < 8
        }
    }

    fun syncAndLoadCuratedMoments(
        dao: MomentDao,
        activeItems: List<ScreenshotItem>,
        imagePreferences: Map<Long, List<MemoryPreference>> = emptyMap(),
        personImageIdsProvider: ((Long) -> List<Long>)? = null
    ): List<CuratedMoment> {
        val candidates = generateDayClusters(activeItems, imagePreferences = imagePreferences)
        for (c in candidates) {
            dao.upsertAutoCluster(
                entity = MomentEntity(
                    clusterKey = c.clusterKey,
                    customTitle = null,
                    dateLabel = c.dateLabel,
                    timestamp = c.timestamp,
                    isSuggested = c.isSuggested,
                    isHidden = false
                ),
                imageIds = c.imageIds
            )
        }

        // Sync Auto-Add face rules on existing Moments before building UI state
        val rawRows = dao.getAllMomentsWithImages(includeHidden = false)
        if (personImageIdsProvider != null) {
            for (row in rawRows) {
                val clusterIds = row.moment.autoAddClusterIds
                    .split(",")
                    .mapNotNull { it.trim().toLongOrNull() }
                if (clusterIds.isNotEmpty()) {
                    val existingSet = row.imageIds.toHashSet()
                    val toAppend = clusterIds.flatMap { pid -> personImageIdsProvider(pid) }
                        .filter { it !in existingSet }
                        .distinct()
                    if (toAppend.isNotEmpty()) {
                        dao.appendMomentImages(row.moment.momentId, toAppend)
                    }
                }
            }
        }

        val allowedById = activeItems
            .filter { !it.isHidden && !it.isRecycled }
            .mapNotNull { item ->
                val eval = evaluateImageForMemories(imagePreferences[item.id].orEmpty())
                if (eval.isAllowed) item.id to (item to eval.boostWeight) else null
            }
            .toMap()

        val finalRows = if (personImageIdsProvider != null) dao.getAllMomentsWithImages(includeHidden = false) else rawRows
        return finalRows.mapNotNull { row ->
            val resolvedPairs = row.imageIds.mapNotNull { allowedById[it] }
            if (resolvedPairs.isEmpty()) return@mapNotNull null
            val boostedScore = resolvedPairs.sumOf { it.second.toDouble() }.toFloat()
            val sortedItems = resolvedPairs.sortedByDescending { it.second }.map { it.first }
            val autoIds = row.moment.autoAddClusterIds
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .toSet()
            val members = row.moment.membersCsv
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf("You") }
            val dateRange = row.moment.subtitleDateRange?.takeIf { it.isNotBlank() }
                ?: formatDateRange(sortedItems, row.moment.dateLabel)
            boostedScore to CuratedMoment(
                momentId = row.moment.momentId,
                clusterKey = row.moment.clusterKey,
                customTitle = row.moment.customTitle,
                dateLabel = row.moment.dateLabel,
                timestamp = row.moment.timestamp,
                isSuggested = row.moment.isSuggested,
                items = sortedItems,
                subtitleDateRange = dateRange,
                layoutStyle = row.moment.layoutStyle,
                isShared = row.moment.isShared,
                shareToken = row.moment.shareToken,
                autoAddClusterIds = autoIds,
                notifyNewActivity = row.moment.notifyNewActivity,
                dismissedActivityBanner = row.moment.dismissedActivityBanner,
                members = members
            )
        }.sortedWith(
            compareBy<Pair<Float, CuratedMoment>> { it.second.isSuggested }
                .thenByDescending { it.first }
                .thenByDescending { it.second.timestamp }
        ).map { it.second }
    }
}
