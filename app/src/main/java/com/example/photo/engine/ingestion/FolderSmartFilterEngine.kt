package com.example.photo.engine.ingestion

import com.example.photo.data.PersonCluster
import com.example.photo.model.ScreenshotItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Folder-scoped Frosted Liquid Glass filter pills (100211.jpg layout).
 * Visibility is strictly dynamic per folder: pills with 0 matching items are never shown.
 */
enum class DeviceFolderFilterPill(val id: String, val label: String) {
    ALL("all", "All"),
    PEOPLE("people", "People"),
    SELFIES("selfies", "Selfies"),
    CAMERA("camera", "Camera"),
    SCREENSHOTS("screenshots", "Screenshots"),
    DOCS("docs", "Docs"),
    NOTES("notes", "Notes"),
    VIDEOS("videos", "Videos"),
    RECENT("recent", "Recent"),
    DATE("date", "Date")
}

data class DeviceFolderFilterPillItem(
    val pill: DeviceFolderFilterPill,
    val count: Int,
    val isSelected: Boolean
)

data class FolderPersonMatch(
    val cluster: PersonCluster,
    val folderPhotoCount: Int
)

data class DeviceFolderDateSection(
    val headerLabel: String,
    val dayEpoch: Long,
    val items: List<ScreenshotItem>
)

object FolderSmartFilterEngine {

    private const val RECENT_WINDOW_MS = 7L * 86_400_000L

    private val DOC_CONTENT_TYPES = setOf(
        "document scan",
        "receipt",
        "id / card",
        "form",
        "bill",
        "ticket",
        "invoice"
    )

    private val DOC_CATEGORY_IDS = setOf(
        "receipts",
        "upi",
        "payments",
        "documents",
        "docs",
        "bills",
        "invoices",
        "tickets",
        "ids",
        "id_cards"
    )

    private val DOC_OCR_REGEX = Regex(
        """\b(invoice|gst|gstin|receipt|total\s+amount|utr|transaction\s+id|pnr|aadhaar|pan\s+card|boarding\s+pass|due\s+date)\b|@\w+|₹\s*\d+""",
        RegexOption.IGNORE_CASE
    )

    private val NOTES_KEYWORDS = listOf(
        "study notes",
        "notebook",
        "handwritten",
        "lecture note",
        "study note",
        "whiteboard",
        "handwriting"
    )

    private val DATE_HEADER_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun effectiveTimestampMs(item: ScreenshotItem): Long =
        item.originalDateTaken?.takeIf { it > 0L }
            ?: item.dateAdded.takeIf { it > 0L }
            ?: item.dateModified.takeIf { it > 0L }
            ?: 0L

    fun isPeopleItem(item: ScreenshotItem, peopleImageIds: Set<Long>): Boolean =
        item.id in peopleImageIds

    fun isSelfieItem(item: ScreenshotItem): Boolean =
        !item.isVideo && !item.isScreenshot && item.isSelfie

    fun isCameraItem(item: ScreenshotItem): Boolean =
        !item.isVideo && !item.isScreenshot && item.hasCameraExif

    fun isScreenshotItem(item: ScreenshotItem): Boolean =
        !item.isVideo && item.isScreenshot

    fun isVideoItem(item: ScreenshotItem): Boolean = item.isVideo

    fun isRecentItem(item: ScreenshotItem, nowMillis: Long): Boolean {
        val ts = effectiveTimestampMs(item)
        return ts > 0L && ts >= (nowMillis - RECENT_WINDOW_MS)
    }

    fun isDocItem(item: ScreenshotItem): Boolean {
        if (item.isVideo) return false
        val type = item.contentType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (type in DOC_CONTENT_TYPES || type.contains("receipt") || type.contains("document")) {
            return true
        }
        val cat = item.categoryId?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cat in DOC_CATEGORY_IDS || item.additionalCategoryIds.any { it.lowercase(Locale.ROOT) in DOC_CATEGORY_IDS }) {
            return true
        }
        val topic = item.topic?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (topic == "documents" || topic == "receipts & upi" || topic == "ids & cards" ||
            topic == "bills & invoices" || topic == "tickets & passes"
        ) {
            return true
        }
        val ocr = item.ocrText.orEmpty()
        return ocr.length >= 60 && DOC_OCR_REGEX.containsMatchIn(ocr)
    }

    fun isNotesItem(item: ScreenshotItem): Boolean {
        if (item.isVideo) return false
        val cat = item.categoryId?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cat == "notes" || cat == "study_notes") return true
        val type = item.contentType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (type == "study notes" || type == "notes") return true
        val topic = item.topic?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (topic == "notes" || topic == "notes & text" || topic == "study notes") return true
        val subtopic = item.subtopic?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val combined = listOf(
            topic,
            subtopic,
            type,
            item.aiTitle.orEmpty(),
            item.relatedConcepts.joinToString(" ")
        ).joinToString(" ").lowercase(Locale.ROOT)
        return NOTES_KEYWORDS.any { combined.contains(it) }
    }

    fun matchesFilter(
        item: ScreenshotItem,
        filter: DeviceFolderFilterPill,
        peopleImageIds: Set<Long>,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = when (filter) {
        DeviceFolderFilterPill.ALL,
        DeviceFolderFilterPill.DATE -> true
        DeviceFolderFilterPill.PEOPLE -> isPeopleItem(item, peopleImageIds)
        DeviceFolderFilterPill.SELFIES -> isSelfieItem(item)
        DeviceFolderFilterPill.CAMERA -> isCameraItem(item)
        DeviceFolderFilterPill.SCREENSHOTS -> isScreenshotItem(item)
        DeviceFolderFilterPill.DOCS -> isDocItem(item)
        DeviceFolderFilterPill.NOTES -> isNotesItem(item)
        DeviceFolderFilterPill.VIDEOS -> isVideoItem(item)
        DeviceFolderFilterPill.RECENT -> isRecentItem(item, nowMillis)
    }

    /**
     * Builds the dynamic pill list for a folder, omitting every category that has 0 items.
     */
    fun buildAvailableFolderFilterPills(
        items: List<ScreenshotItem>,
        peopleImageIds: Set<Long>,
        selectedFilter: DeviceFolderFilterPill,
        isDateMode: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DeviceFolderFilterPillItem> {
        if (items.isEmpty()) return emptyList()

        val counts = linkedMapOf<DeviceFolderFilterPill, Int>()
        counts[DeviceFolderFilterPill.ALL] = items.size

        var peopleCount = 0
        var selfiesCount = 0
        var cameraCount = 0
        var screenshotsCount = 0
        var docsCount = 0
        var notesCount = 0
        var videosCount = 0
        var recentCount = 0

        for (item in items) {
            if (isPeopleItem(item, peopleImageIds)) peopleCount++
            if (isSelfieItem(item)) selfiesCount++
            if (isCameraItem(item)) cameraCount++
            if (isScreenshotItem(item)) screenshotsCount++
            if (isDocItem(item)) docsCount++
            if (isNotesItem(item)) notesCount++
            if (isVideoItem(item)) videosCount++
            if (isRecentItem(item, nowMillis)) recentCount++
        }

        if (peopleCount > 0) counts[DeviceFolderFilterPill.PEOPLE] = peopleCount
        if (selfiesCount > 0) counts[DeviceFolderFilterPill.SELFIES] = selfiesCount
        if (cameraCount > 0) counts[DeviceFolderFilterPill.CAMERA] = cameraCount
        if (screenshotsCount > 0) counts[DeviceFolderFilterPill.SCREENSHOTS] = screenshotsCount
        if (docsCount > 0) counts[DeviceFolderFilterPill.DOCS] = docsCount
        if (notesCount > 0) counts[DeviceFolderFilterPill.NOTES] = notesCount
        if (videosCount > 0) counts[DeviceFolderFilterPill.VIDEOS] = videosCount
        if (recentCount > 0) counts[DeviceFolderFilterPill.RECENT] = recentCount
        counts[DeviceFolderFilterPill.DATE] = items.size

        val effectiveFilter = if (selectedFilter == DeviceFolderFilterPill.DATE || (counts[selectedFilter] ?: 0) <= 0) {
            DeviceFolderFilterPill.ALL
        } else {
            selectedFilter
        }

        return counts.map { (pill, count) ->
            DeviceFolderFilterPillItem(
                pill = pill,
                count = count,
                isSelected = if (pill == DeviceFolderFilterPill.DATE) {
                    isDateMode
                } else {
                    pill == effectiveFilter
                }
            )
        }
    }

    fun extractPeopleInFolder(
        folderItems: List<ScreenshotItem>,
        allPeopleClusters: List<PersonCluster>
    ): List<FolderPersonMatch> {
        if (folderItems.isEmpty() || allPeopleClusters.isEmpty()) return emptyList()
        val folderIds = folderItems.asSequence().map { it.id }.toHashSet()
        return allPeopleClusters.mapNotNull { cluster ->
            val overlapCount = cluster.items.count { it.id in folderIds }
            if (overlapCount > 0) {
                FolderPersonMatch(cluster = cluster, folderPhotoCount = overlapCount)
            } else {
                null
            }
        }.sortedWith(
            compareByDescending<FolderPersonMatch> { it.folderPhotoCount }
                .thenBy { !it.cluster.isNamed }
                .thenBy { it.cluster.displayName.lowercase(Locale.ROOT) }
        )
    }

    fun filterFolderItems(
        items: List<ScreenshotItem>,
        selectedFilter: DeviceFolderFilterPill,
        selectedPersonId: Long?,
        peopleImageIds: Set<Long>,
        allPeopleClusters: List<PersonCluster>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScreenshotItem> {
        val step1 = if (selectedFilter == DeviceFolderFilterPill.ALL || selectedFilter == DeviceFolderFilterPill.DATE) {
            items
        } else {
            items.filter { matchesFilter(it, selectedFilter, peopleImageIds, nowMillis) }
        }
        if (selectedFilter != DeviceFolderFilterPill.PEOPLE || selectedPersonId == null) {
            return step1
        }
        val personIds = allPeopleClusters.firstOrNull { it.personId == selectedPersonId }
            ?.items
            ?.map { it.id }
            ?.toHashSet()
            ?: return emptyList()
        return step1.filter { it.id in personIds }
    }

    fun groupFolderItemsByDateHeader(
        items: List<ScreenshotItem>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<DeviceFolderDateSection> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { effectiveTimestampMs(it) }
        val sections = LinkedHashMap<Long, Pair<String, MutableList<ScreenshotItem>>>()

        for (item in sorted) {
            val ts = effectiveTimestampMs(item)
            val localDate = Instant.ofEpochMilli(ts.coerceAtLeast(0L)).atZone(zoneId).toLocalDate()
            val dayEpoch = localDate.toEpochDay()
            val label = if (ts <= 0L) "Unknown Date" else localDate.format(DATE_HEADER_FORMATTER)
            val bucket = sections.getOrPut(dayEpoch) { label to mutableListOf() }
            bucket.second.add(item)
        }

        return sections.entries
            .sortedByDescending { it.key }
            .map { (dayEpoch, pair) ->
                DeviceFolderDateSection(
                    headerLabel = pair.first,
                    dayEpoch = dayEpoch,
                    items = pair.second
                )
            }
    }
}
