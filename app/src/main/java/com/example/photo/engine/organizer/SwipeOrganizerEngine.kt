package com.example.photo.engine.organizer

import android.os.Environment
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.engine.viewer.SystemFolderNode
import com.example.photo.model.ScreenshotItem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.random.Random

enum class SwipeBatchFilter(val label: String) {
    ALL_PHOTOS("All Photos"),
    SCREENSHOTS("Screenshots"),
    CAMERA_AND_OTHER("Photos & Other")
}

enum class SwipeMediaTypeFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos")
}

enum class SwipeFolderFilter(val label: String) {
    ALL("All"),
    SCREENSHOTS("Screenshots")
}

enum class SwipeDirection {
    LEFT_DELETE,
    UP_LIKE,
    RIGHT_KEEP,
    DOWN_MOVE_FOLDER
}

data class SwipeUndoEntry(
    val item: ScreenshotItem,
    val direction: SwipeDirection,
    val previousFavorite: Boolean,
    val movedToRelativeFolder: String? = null,
    val previousRelativeFolder: String? = null
)

data class SwipeSystemFolderTarget(
    val id: String,
    val displayName: String,
    val relativeDestFolder: String,
    val itemCount: Int
)

data class SwipeFilterSpec(
    val mediaType: SwipeMediaTypeFilter = SwipeMediaTypeFilter.ALL,
    val folderFilter: SwipeFolderFilter = SwipeFolderFilter.ALL,
    val monthKey: String? = null,
    val dayKey: String? = null,
    val lastYearTodayOnly: Boolean = false
) {
    val hasActiveDateOrFolder: Boolean
        get() = monthKey != null ||
            dayKey != null ||
            lastYearTodayOnly ||
            folderFilter != SwipeFolderFilter.ALL ||
            mediaType != SwipeMediaTypeFilter.IMAGES

    fun summaryChipLabel(): String = when {
        lastYearTodayOnly -> "Last Year Today"
        dayKey != null -> dayKey
        monthKey != null -> monthKey
        folderFilter == SwipeFolderFilter.SCREENSHOTS -> "Screenshots"
        mediaType == SwipeMediaTypeFilter.VIDEOS -> "Videos"
        mediaType == SwipeMediaTypeFilter.ALL -> "All Media"
        else -> "All Photos"
    }
}

data class SwipeFolderPreviewGroup(
    val folderFilter: SwipeFolderFilter,
    val title: String,
    val matchedCount: Int,
    val totalCount: Int,
    val previewItems: List<ScreenshotItem>
)

data class SwipeBatchResult(
    val items: List<ScreenshotItem>,
    val totalCandidateCount: Int,
    val batchCapacity: Int = DEFAULT_BATCH_SIZE
)

const val DEFAULT_BATCH_SIZE: Int = 25

/**
 * Pure Kotlin state, rich media filtering (`Filter Media`), and 4-way swipe threshold engine
 * for `Quick Sort` (`SwipeOrganizerScreen`).
 */
object SwipeOrganizerEngine {

    const val DEFAULT_BATCH_SIZE: Int = com.example.photo.engine.organizer.DEFAULT_BATCH_SIZE
    const val COMMIT_THRESHOLD_DP: Float = 120f
    const val MAX_CARD_ROTATION_DEG: Float = 18f

    fun normalizeTimestampMillis(raw: Long): Long {
        if (raw <= 0L) return 0L
        return if (raw in 1L..9_999_999_999L) raw * 1000L else raw
    }

    fun formatIsoDayKey(
        dateAdded: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val ms = normalizeTimestampMillis(dateAdded)
        if (ms <= 0L) return "Unknown"
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(ms))
    }

    fun formatIsoMonthKey(
        dateAdded: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val ms = normalizeTimestampMillis(dateAdded)
        if (ms <= 0L) return "Unknown"
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(ms))
    }

    fun formatCardStampDate(
        dateAdded: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val ms = normalizeTimestampMillis(dateAdded)
        if (ms <= 0L) return ""
        val fmt = SimpleDateFormat("yyyy.MM.dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(ms))
    }

    fun isScreenshotCandidate(item: ScreenshotItem): Boolean {
        return item.isScreenshot ||
            item.filename.contains("screenshot", ignoreCase = true) ||
            item.filePath.contains("screenshot", ignoreCase = true)
    }

    fun filterEligiblePhotos(
        allItems: List<ScreenshotItem>,
        filter: SwipeBatchFilter
    ): List<ScreenshotItem> {
        return allItems
            .asSequence()
            .filter { !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived }
            .filter { item ->
                when (filter) {
                    SwipeBatchFilter.ALL_PHOTOS -> true
                    SwipeBatchFilter.SCREENSHOTS -> isScreenshotCandidate(item)
                    SwipeBatchFilter.CAMERA_AND_OTHER -> !isScreenshotCandidate(item)
                }
            }
            .sortedByDescending { normalizeTimestampMillis(it.dateAdded) }
            .toList()
    }

    fun filterMediaBySpec(
        allItems: List<ScreenshotItem>,
        spec: SwipeFilterSpec,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScreenshotItem> {
        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val targetMonth = nowCal.get(Calendar.MONTH)
        val targetDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val currentYear = nowCal.get(Calendar.YEAR)

        val itemCal = Calendar.getInstance(timeZone)
        return allItems
            .asSequence()
            .filter { !it.isRecycled && !it.isHidden && !it.isArchived }
            .filter { item ->
                when (spec.mediaType) {
                    SwipeMediaTypeFilter.ALL -> true
                    SwipeMediaTypeFilter.IMAGES -> !item.isVideo
                    SwipeMediaTypeFilter.VIDEOS -> item.isVideo
                }
            }
            .filter { item ->
                when (spec.folderFilter) {
                    SwipeFolderFilter.ALL -> true
                    SwipeFolderFilter.SCREENSHOTS -> isScreenshotCandidate(item)
                }
            }
            .filter { item ->
                val ms = normalizeTimestampMillis(item.dateAdded)
                if (spec.lastYearTodayOnly) {
                    if (ms <= 0L) return@filter false
                    itemCal.timeInMillis = ms
                    val ok = itemCal.get(Calendar.MONTH) == targetMonth &&
                        itemCal.get(Calendar.DAY_OF_MONTH) == targetDay &&
                        itemCal.get(Calendar.YEAR) < currentYear
                    if (!ok) return@filter false
                }
                if (spec.monthKey != null && formatIsoMonthKey(item.dateAdded, timeZone) != spec.monthKey) {
                    return@filter false
                }
                if (spec.dayKey != null && formatIsoDayKey(item.dateAdded, timeZone) != spec.dayKey) {
                    return@filter false
                }
                true
            }
            .sortedByDescending { normalizeTimestampMillis(it.dateAdded) }
            .toList()
    }

    fun computeLastYearTodayItems(
        allItems: List<ScreenshotItem>,
        mediaType: SwipeMediaTypeFilter = SwipeMediaTypeFilter.ALL,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScreenshotItem> {
        return filterMediaBySpec(
            allItems = allItems,
            spec = SwipeFilterSpec(mediaType = mediaType, lastYearTodayOnly = true),
            timeZone = timeZone,
            nowMillis = nowMillis
        )
    }

    fun availableMonthCounts(
        allItems: List<ScreenshotItem>,
        mediaType: SwipeMediaTypeFilter = SwipeMediaTypeFilter.ALL,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, Int>> {
        val eligible = filterMediaBySpec(allItems, SwipeFilterSpec(mediaType = mediaType), timeZone)
        val counts = LinkedHashMap<String, Int>()
        for (item in eligible) {
            val key = formatIsoMonthKey(item.dateAdded, timeZone)
            if (key != "Unknown") {
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts.entries.map { it.key to it.value }
    }

    fun availableDayCounts(
        allItems: List<ScreenshotItem>,
        filter: SwipeBatchFilter,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, Int>> {
        val eligible = filterEligiblePhotos(allItems, filter)
        if (eligible.isEmpty()) return emptyList()
        val counts = LinkedHashMap<String, Int>()
        for (item in eligible) {
            val key = formatIsoDayKey(item.dateAdded, timeZone)
            if (key != "Unknown") {
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts.entries.map { it.key to it.value }
    }

    fun availableDayCounts(
        allItems: List<ScreenshotItem>,
        mediaType: SwipeMediaTypeFilter,
        monthKey: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, Int>> {
        val eligible = filterMediaBySpec(
            allItems = allItems,
            spec = SwipeFilterSpec(mediaType = mediaType, monthKey = monthKey),
            timeZone = timeZone
        )
        val counts = LinkedHashMap<String, Int>()
        for (item in eligible) {
            val key = formatIsoDayKey(item.dateAdded, timeZone)
            if (key != "Unknown") {
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts.entries.map { it.key to it.value }
    }

    fun pickRandomDay(
        allItems: List<ScreenshotItem>,
        mediaType: SwipeMediaTypeFilter = SwipeMediaTypeFilter.ALL,
        timeZone: TimeZone = TimeZone.getDefault(),
        random: Random = Random.Default
    ): Pair<String, Int>? {
        val days = availableDayCounts(allItems, mediaType = mediaType, monthKey = null, timeZone = timeZone)
        if (days.isEmpty()) return null
        return days[random.nextInt(days.size)]
    }

    fun buildFolderPreviewGroups(
        allItems: List<ScreenshotItem>,
        spec: SwipeFilterSpec,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<SwipeFolderPreviewGroup> {
        val allTypePool = filterMediaBySpec(
            allItems = allItems,
            spec = SwipeFilterSpec(mediaType = spec.mediaType, folderFilter = SwipeFolderFilter.ALL),
            timeZone = timeZone,
            nowMillis = nowMillis
        )
        val allMatched = filterMediaBySpec(
            allItems = allItems,
            spec = spec.copy(folderFilter = SwipeFolderFilter.ALL),
            timeZone = timeZone,
            nowMillis = nowMillis
        )
        val screenshotsPool = allTypePool.filter(::isScreenshotCandidate)
        val screenshotsMatched = allMatched.filter(::isScreenshotCandidate)

        return listOf(
            SwipeFolderPreviewGroup(
                folderFilter = SwipeFolderFilter.ALL,
                title = "All",
                matchedCount = allMatched.size,
                totalCount = allTypePool.size,
                previewItems = allMatched.take(6)
            ),
            SwipeFolderPreviewGroup(
                folderFilter = SwipeFolderFilter.SCREENSHOTS,
                title = "Screenshots",
                matchedCount = screenshotsMatched.size,
                totalCount = screenshotsPool.size,
                previewItems = screenshotsMatched.take(6)
            )
        )
    }

    fun buildBatchQueue(
        allItems: List<ScreenshotItem>,
        filter: SwipeBatchFilter,
        dayKey: String? = null,
        excludedIds: Set<Long> = emptySet(),
        batchSize: Int = DEFAULT_BATCH_SIZE,
        timeZone: TimeZone = TimeZone.getDefault()
    ): SwipeBatchResult {
        val pool = filterEligiblePhotos(allItems, filter)
            .filter { item ->
                item.id !in excludedIds &&
                    (dayKey == null || formatIsoDayKey(item.dateAdded, timeZone) == dayKey)
            }
        val cappedSize = batchSize.coerceAtLeast(1)
        val batch = pool.take(cappedSize)
        return SwipeBatchResult(
            items = batch,
            totalCandidateCount = pool.size,
            batchCapacity = cappedSize
        )
    }

    fun buildBatchQueue(
        allItems: List<ScreenshotItem>,
        spec: SwipeFilterSpec,
        excludedIds: Set<Long> = emptySet(),
        batchSize: Int = DEFAULT_BATCH_SIZE,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): SwipeBatchResult {
        val pool = filterMediaBySpec(allItems, spec, timeZone, nowMillis)
            .filter { it.id !in excludedIds }
        val cappedSize = batchSize.coerceAtLeast(1)
        return SwipeBatchResult(
            items = pool.take(cappedSize),
            totalCandidateCount = pool.size,
            batchCapacity = cappedSize
        )
    }

    fun computeCardRotationDegrees(offsetX: Float): Float {
        return (offsetX / 25f).coerceIn(-MAX_CARD_ROTATION_DEG, MAX_CARD_ROTATION_DEG)
    }

    fun resolveDragDirection(
        offsetX: Float,
        offsetY: Float,
        thresholdPx: Float
    ): SwipeDirection? {
        val absX = abs(offsetX)
        val absY = abs(offsetY)
        if (absX < thresholdPx && absY < thresholdPx) return null
        return if (absX >= absY) {
            if (offsetX > 0f) SwipeDirection.RIGHT_KEEP else SwipeDirection.LEFT_DELETE
        } else {
            if (offsetY < 0f) SwipeDirection.UP_LIKE else SwipeDirection.DOWN_MOVE_FOLDER
        }
    }

    fun resolveActivePreviewDirection(
        offsetX: Float,
        offsetY: Float,
        activationPx: Float
    ): SwipeDirection? {
        return resolveDragDirection(offsetX, offsetY, activationPx)
    }

    fun computeGlowFraction(
        offsetX: Float,
        offsetY: Float,
        direction: SwipeDirection?,
        thresholdPx: Float
    ): Float {
        if (direction == null || thresholdPx <= 0f) return 0f
        val magnitude = when (direction) {
            SwipeDirection.RIGHT_KEEP -> offsetX.coerceAtLeast(0f)
            SwipeDirection.LEFT_DELETE -> (-offsetX).coerceAtLeast(0f)
            SwipeDirection.UP_LIKE -> (-offsetY).coerceAtLeast(0f)
            SwipeDirection.DOWN_MOVE_FOLDER -> offsetY.coerceAtLeast(0f)
        }
        return (magnitude / thresholdPx).coerceIn(0f, 1f)
    }

    /**
     * Extracts clean internal-storage relative path (e.g. `"Pictures/Screenshots"`, `"DCIM/Camera"`)
     * from a full device file path, returning `null` for private vault or unrecognized paths.
     */
    @Suppress("DEPRECATION")
    fun extractRelativeFolderPath(filePath: String?): String? {
        if (filePath.isNullOrBlank()) return null
        val normalized = filePath.replace('\\', '/')
        val externalRoot = runCatching {
            Environment.getExternalStorageDirectory().absolutePath.replace('\\', '/').trimEnd('/')
        }.getOrNull() ?: "/storage/emulated/0"
        val relFull = when {
            normalized.startsWith("$externalRoot/") -> normalized.removePrefix("$externalRoot/")
            normalized.startsWith("/storage/emulated/0/") -> normalized.removePrefix("/storage/emulated/0/")
            else -> return null
        }
        val parent = relFull.substringBeforeLast('/', "").trim('/')
        return parent.ifBlank { null }
    }

    /**
     * Builds the horizontal **System Folders Only** dock list (`103453.jpg`):
     * merges live device [DeviceFolderBucket] counts and discovered [SystemFolderNode] directories
     * while strictly excluding app Collections and AI Smart Categories.
     */
    fun buildSystemFolderDockTargets(
        deviceFolders: List<DeviceFolderBucket>,
        discoveredNodes: List<SystemFolderNode>
    ): List<SwipeSystemFolderTarget> {
        val byRelLower = LinkedHashMap<String, SwipeSystemFolderTarget>()

        fun addTarget(displayName: String, relPath: String, count: Int) {
            val cleanRel = relPath.trim('/').replace('\\', '/')
            if (cleanRel.isBlank()) return
            val key = cleanRel.lowercase(Locale.US)
            val existing = byRelLower[key]
            if (existing == null || count > existing.itemCount) {
                byRelLower[key] = SwipeSystemFolderTarget(
                    id = "sys_$key",
                    displayName = displayName.ifBlank { cleanRel.substringAfterLast('/') },
                    relativeDestFolder = cleanRel,
                    itemCount = maxOf(count, existing?.itemCount ?: 0)
                )
            }
        }

        deviceFolders.forEach { bucket ->
            val relFromBucket = bucket.relativePath?.trim('/')?.ifBlank { null }
                ?: extractRelativeFolderPath(bucket.coverFilePath)
                ?: "Pictures/${bucket.name}"
            addTarget(bucket.name, relFromBucket, bucket.itemCount)
        }

        discoveredNodes.forEach { node ->
            addTarget(node.name, node.relativePath, 0)
        }

        // Prioritize familiar top system folders alongside real item counts
        return byRelLower.values.sortedWith(
            compareByDescending<SwipeSystemFolderTarget> { it.itemCount }
                .thenBy { it.displayName.lowercase(Locale.US) }
        )
    }
}
