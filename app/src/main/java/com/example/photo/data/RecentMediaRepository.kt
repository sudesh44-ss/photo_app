package com.example.photo.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class RecentMediaFolderChip(val label: String) {
    ALL_FOLDERS("All Folders"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    CAMERA("Camera"),
    DOWNLOADS("Downloads"),
    SCREENSHOTS("Screenshots")
}

/**
 * Universal all-device media aggregator powering the **`New`** Bento cards (`Recent Images` &
 * `Recent Videos` — `101488.jpg`) on Glimpse's Home Screen.
 *
 * Queries `MediaStore.Images` & `MediaStore.Video` across all storage buckets (`DCIM`, `Pictures`,
 * `Download`, `WhatsApp`, `Movies`, `Screenshots`, Cloud offline imports, etc.), merges Room
 * metadata, excludes `Locked`, `Archive`, and `Recycle Bin` entries, and listens via a debounced
 * (`400ms`) `ContentObserver`.
 */
class RecentMediaRepository(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val mediaBucketRepository = MediaBucketRepository(appContext)

    private val _allDeviceImages = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    private val _allDeviceVideos = MutableStateFlow<List<VideoMediaItem>>(emptyList())

    private val _recentImages = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val recentImages: StateFlow<List<ScreenshotItem>> = _recentImages.asStateFlow()

    private val _recentVideos = MutableStateFlow<List<VideoMediaItem>>(emptyList())
    val recentVideos: StateFlow<List<VideoMediaItem>> = _recentVideos.asStateFlow()

    private var cachedRoomActive: List<ScreenshotItem> = emptyList()
    private var cachedExcludedIds: Set<Long> = emptySet()
    private var cachedExcludedPaths: Set<String> = emptySet()

    private var debounceJob: Job? = null
    private var isObserverRegistered = false

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleDebouncedRefresh()
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleDebouncedRefresh()
        }
    }

    fun startObserving() {
        if (!isObserverRegistered) {
            runCatching {
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaObserver
                )
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaObserver
                )
                isObserverRegistered = true
            }
        }
        refreshNow()
    }

    fun stopObserving() {
        debounceJob?.cancel()
        if (isObserverRegistered) {
            runCatching {
                appContext.contentResolver.unregisterContentObserver(mediaObserver)
            }
            isObserverRegistered = false
        }
    }

    fun updateRoomSnapshot(
        roomActiveImages: List<ScreenshotItem>,
        hiddenItems: List<ScreenshotItem>,
        archivedItems: List<ScreenshotItem>,
        recycledItems: List<ScreenshotItem>,
        recentlyTrashedIds: Set<Long> = emptySet()
    ) {
        cachedRoomActive = roomActiveImages
        cachedExcludedIds = buildSet(hiddenItems.size + archivedItems.size + recycledItems.size + recentlyTrashedIds.size) {
            hiddenItems.forEach { add(it.id) }
            archivedItems.forEach { add(it.id) }
            recycledItems.forEach { add(it.id) }
            addAll(recentlyTrashedIds)
        }
        cachedExcludedPaths = buildSet(hiddenItems.size + archivedItems.size + recycledItems.size) {
            hiddenItems.forEach { if (it.filePath.isNotBlank()) add(it.filePath) }
            archivedItems.forEach { if (it.filePath.isNotBlank()) add(it.filePath) }
            recycledItems.forEach { if (it.filePath.isNotBlank()) add(it.filePath) }
        }
        recomputeOutputs()
    }

    private fun scheduleDebouncedRefresh() {
        debounceJob?.cancel()
        debounceJob = scope.launch(Dispatchers.IO) {
            delay(CONTENT_OBSERVER_DEBOUNCE_MS)
            performLoadFromMediaStore()
        }
    }

    fun refreshNow() {
        debounceJob?.cancel()
        debounceJob = scope.launch(Dispatchers.IO) {
            performLoadFromMediaStore()
        }
    }

    private suspend fun performLoadFromMediaStore() {
        val loadedImages = queryAllDeviceImages()
        val loadedVideos = mediaBucketRepository.loadVideos()
        _allDeviceImages.value = loadedImages
        _allDeviceVideos.value = loadedVideos
        recomputeOutputs()
    }

    private fun recomputeOutputs() {
        _recentImages.value = mergeAndExcludeImages(
            roomActive = cachedRoomActive,
            deviceImages = _allDeviceImages.value,
            excludedIds = cachedExcludedIds
        )
        _recentVideos.value = mergeAndExcludeVideos(
            deviceVideos = _allDeviceVideos.value,
            excludedIds = cachedExcludedIds,
            excludedPaths = cachedExcludedPaths
        )
    }

    private suspend fun queryAllDeviceImages(): List<ScreenshotItem> = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasMediaReadAccess(appContext)) return@withContext emptyList()
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DATA)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.BUCKET_ID)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val result = mutableListOf<ScreenshotItem>()
        val selection = buildString {
            append("${MediaStore.Images.Media.MIME_TYPE} LIKE ?")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
            }
        }
        val selectionArgs = arrayOf("image/%")
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = android.os.Bundle().apply {
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                }
                appContext.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    queryArgs,
                    null
                )
            } else {
                appContext.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )
            }
            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dataCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
                val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val addedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val modCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val bucketIdCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "image_$id"
                    val sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                    val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                    val height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0
                    val rawAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) else 0L
                    val rawMod = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) else 0L
                    val resolvedAdded = if (rawAdded > 0L) rawAdded else rawMod
                    val bucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                    val bucketName = if (bucketNameCol != -1 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else null
                    val relPath = if (relPathCol != -1 && !c.isNull(relPathCol)) c.getString(relPathCol).orEmpty() else ""
                    val isScreenshot = ImageIngestionEngine.classifyIsScreenshot(
                        displayName = filename,
                        relativePath = relPath,
                        filePath = filePath,
                        bucketName = bucketName.orEmpty()
                    )
                    result.add(
                        ScreenshotItem(
                            id = id,
                            uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                            filePath = filePath,
                            filename = filename,
                            dateAdded = resolvedAdded,
                            dateModified = rawMod,
                            width = width,
                            height = height,
                            sizeBytes = sizeBytes,
                            isScreenshot = isScreenshot,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            originalRelativePath = relPath.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        result
    }

    companion object {
        const val CONTENT_OBSERVER_DEBOUNCE_MS: Long = 400L

        fun normalizeTimestampMs(raw: Long): Long {
            if (raw <= 0L) return 0L
            return if (raw in 1L..9_999_999_999L) raw * 1000L else raw
        }

        fun sortTimestampMs(dateAdded: Long, dateModified: Long): Long {
            val addedMs = normalizeTimestampMs(dateAdded)
            val modMs = normalizeTimestampMs(dateModified)
            return if (addedMs > 0L) addedMs else modMs
        }

        fun mergeAndExcludeImages(
            roomActive: List<ScreenshotItem>,
            deviceImages: List<ScreenshotItem>,
            excludedIds: Set<Long>
        ): List<ScreenshotItem> {
            val byId = LinkedHashMap<Long, ScreenshotItem>(roomActive.size + deviceImages.size)
            for (item in deviceImages) {
                if (!item.isVideo && !item.isHidden && !item.isArchived && !item.isRecycled && item.id !in excludedIds) {
                    byId[item.id] = item
                }
            }
            for (item in roomActive) {
                if (!item.isVideo && !item.isHidden && !item.isArchived && !item.isRecycled && item.id !in excludedIds) {
                    byId[item.id] = item
                }
            }
            return byId.values.sortedByDescending { sortTimestampMs(it.dateAdded, it.dateModified) }
        }

        fun mergeAndExcludeVideos(
            deviceVideos: List<VideoMediaItem>,
            excludedIds: Set<Long>,
            excludedPaths: Set<String> = emptySet()
        ): List<VideoMediaItem> {
            return deviceVideos
                .asSequence()
                .filter { it.id !in excludedIds && (it.filePath.isBlank() || it.filePath !in excludedPaths) }
                .distinctBy { it.id }
                .sortedByDescending { normalizeTimestampMs(it.dateAdded) }
                .toList()
        }

        fun filterRecentImages(
            items: List<ScreenshotItem>,
            chip: RecentMediaFolderChip,
            nowMs: Long = System.currentTimeMillis()
        ): List<ScreenshotItem> {
            if (chip == RecentMediaFolderChip.ALL_FOLDERS) return items
            val todayStart = startOfTodayMs(nowMs)
            val weekStart = nowMs - 7L * 24L * 60L * 60L * 1000L
            return items.filter { item ->
                val ts = sortTimestampMs(item.dateAdded, item.dateModified)
                when (chip) {
                    RecentMediaFolderChip.ALL_FOLDERS -> true
                    RecentMediaFolderChip.TODAY -> ts >= todayStart
                    RecentMediaFolderChip.THIS_WEEK -> ts >= weekStart
                    RecentMediaFolderChip.CAMERA -> matchesCamera(item.bucketName, item.filePath, item.originalRelativePath)
                    RecentMediaFolderChip.DOWNLOADS -> matchesDownloads(item.bucketName, item.filePath, item.originalRelativePath)
                    RecentMediaFolderChip.SCREENSHOTS -> item.isScreenshot || matchesScreenshots(item.bucketName, item.filePath, item.filename)
                }
            }
        }

        fun filterRecentVideos(
            items: List<VideoMediaItem>,
            chip: RecentMediaFolderChip,
            nowMs: Long = System.currentTimeMillis()
        ): List<VideoMediaItem> {
            if (chip == RecentMediaFolderChip.ALL_FOLDERS) return items
            val todayStart = startOfTodayMs(nowMs)
            val weekStart = nowMs - 7L * 24L * 60L * 60L * 1000L
            return items.filter { v ->
                val ts = normalizeTimestampMs(v.dateAdded)
                when (chip) {
                    RecentMediaFolderChip.ALL_FOLDERS -> true
                    RecentMediaFolderChip.TODAY -> ts >= todayStart
                    RecentMediaFolderChip.THIS_WEEK -> ts >= weekStart
                    RecentMediaFolderChip.CAMERA -> matchesCamera(v.bucketName, v.filePath, v.relativePath)
                    RecentMediaFolderChip.DOWNLOADS -> matchesDownloads(v.bucketName, v.filePath, v.relativePath)
                    RecentMediaFolderChip.SCREENSHOTS -> matchesScreenshots(v.bucketName, v.filePath, v.filename)
                }
            }
        }

        private fun startOfTodayMs(nowMs: Long): Long {
            return Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        private fun matchesCamera(bucket: String?, path: String, relPath: String?): Boolean {
            return bucket.orEmpty().contains("camera", ignoreCase = true) ||
                path.contains("/DCIM/Camera", ignoreCase = true) ||
                relPath.orEmpty().contains("DCIM/Camera", ignoreCase = true)
        }

        private fun matchesDownloads(bucket: String?, path: String, relPath: String?): Boolean {
            return bucket.orEmpty().contains("download", ignoreCase = true) ||
                path.contains("/Download", ignoreCase = true) ||
                relPath.orEmpty().contains("Download", ignoreCase = true)
        }

        private fun matchesScreenshots(bucket: String?, path: String, filename: String): Boolean {
            return bucket.orEmpty().contains("screenshot", ignoreCase = true) ||
                path.contains("screenshot", ignoreCase = true) ||
                filename.contains("screenshot", ignoreCase = true)
        }
    }
}
