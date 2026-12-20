package com.example.photo.data

import android.content.ContentUris
import android.content.Context
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.model.CategoryItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class DeviceFolderBucket(
    val bucketId: String,
    val name: String,
    val relativePath: String?,
    val coverUri: Uri,
    val coverId: Long,
    val coverFilePath: String,
    val itemCount: Int,
    val latestDateAdded: Long,
    val coverIsVideo: Boolean = false
)

data class VideoMediaItem(
    val id: Long,
    val uri: Uri,
    val filePath: String,
    val filename: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val bucketName: String?,
    val bucketId: String = "",
    val relativePath: String? = null
) {
    val formattedDuration: String
        get() = formatDuration(durationMs)

    val resolutionBadge: String?
        get() {
            val longEdge = maxOf(width, height)
            return when {
                longEdge >= 3840 -> "4K"
                longEdge >= 1920 -> "FHD"
                longEdge >= 1280 -> "HD"
                else -> null
            }
        }

    companion object {
        fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}

data class VideoFolderBucket(
    val bucketId: String,
    val folderName: String,
    val videoCount: Int,
    val latestVideo: VideoMediaItem,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val latestDateAdded: Long,
    val videos: List<VideoMediaItem>
) {
    val formattedTotalDuration: String
        get() = VideoMediaItem.formatDuration(totalDurationMs)
}

data class PlaceCluster(
    val id: String,
    val name: String,
    val items: List<ScreenshotItem>,
    val coverItem: ScreenshotItem,
    val subtitle: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val count: Int get() = items.size
}

data class DocumentGroup(
    val id: String,
    val title: String,
    val subtitle: String,
    val items: List<ScreenshotItem>,
    val isSystemFolder: Boolean = true,
    val iconKey: String = "document",
    val accentKey: String = "mint",
    val isAutoDetectEnabled: Boolean = true,
    val matchLabels: List<String> = emptyList(),
    val sortOrder: Int = 0,
    val updatedAt: Long = 0L
)

data class MomentHighlight(
    val id: String,
    val title: String,
    val subtitle: String,
    val items: List<ScreenshotItem>
)

/**
 * Repository querying MediaStore buckets, videos, EXIF places, smart document groups,
 * and curated moments on Dispatchers.IO without blocking the UI thread.
 */
class MediaBucketRepository(private val context: Context) {

    private val appContext = context.applicationContext ?: context
    private val exifLocationCache = ConcurrentHashMap<Long, String>()
    private val exifCheckedIds = ConcurrentHashMap.newKeySet<Long>()
    private val geocodeCoordCache = ConcurrentHashMap<String, String>()

    fun clearLocationScanCache() {
        exifCheckedIds.clear()
        exifLocationCache.clear()
    }

    suspend fun loadDeviceFolders(): List<DeviceFolderBucket> = withContext(Dispatchers.IO) {
        val hasImages = PermissionManager.hasMediaReadAccess(appContext)
        val hasVideos = PermissionManager.hasVideoReadAccess(appContext)
        if (!hasImages && !hasVideos) return@withContext emptyList()

        val map = linkedMapOf<String, MutableBucketAccumulator>()

        fun mergeBucketCursor(
            contentUri: Uri,
            isVideoSource: Boolean,
            mimeSelection: String?,
            mimeArgs: Array<String>?
        ) {
            val projectionList = mutableListOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.BUCKET_ID,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DATE_ADDED
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                projectionList.add(MediaStore.MediaColumns.RELATIVE_PATH)
                projectionList.add(MediaStore.MediaColumns.IS_PENDING)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                projectionList.add(MediaStore.MediaColumns.IS_TRASHED)
            }
            val selection = buildString {
                if (!mimeSelection.isNullOrBlank()) append(mimeSelection)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (isNotEmpty()) append(" AND ")
                    append("${MediaStore.MediaColumns.IS_PENDING} = 0")
                }
            }.takeIf { it.isNotBlank() }

            val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            try {
                val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val queryArgs = android.os.Bundle().apply {
                        if (!selection.isNullOrBlank()) {
                            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                            if (mimeArgs != null) {
                                putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, mimeArgs)
                            }
                        }
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    }
                    appContext.contentResolver.query(contentUri, projectionList.toTypedArray(), queryArgs, null)
                } else {
                    appContext.contentResolver.query(
                        contentUri,
                        projectionList.toTypedArray(),
                        selection,
                        mimeArgs,
                        sortOrder
                    )
                }
                cursor?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val bucketIdCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                    val bucketNameCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val addedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    } else -1
                    val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    } else -1
                    val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                    } else -1

                    while (c.moveToNext()) {
                        if (pendingCol != -1 && !c.isNull(pendingCol) && c.getInt(pendingCol) != 0) continue
                        if (trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1) continue

                        val id = c.getLong(idCol)
                        val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                        val rawName = if (bucketNameCol != -1 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else null
                        val folderName = rawName?.takeIf { it.isNotBlank() }
                            ?: File(filePath).parentFile?.name
                            ?: if (isVideoSource) "Videos" else "Internal Storage"
                        val rawBucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                        val bucketId = rawBucketId?.takeIf { it.isNotBlank() } ?: folderName.lowercase(Locale.ROOT)
                        val relPath = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol) else null
                        val dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                        val itemUri = ContentUris.withAppendedId(contentUri, id)

                        val existing = map[bucketId]
                        if (existing == null) {
                            map[bucketId] = MutableBucketAccumulator(
                                bucketId = bucketId,
                                name = folderName,
                                relativePath = relPath,
                                coverUri = itemUri,
                                coverId = id,
                                coverFilePath = filePath,
                                itemCount = 1,
                                latestDateAdded = dateAdded,
                                coverIsVideo = isVideoSource
                            )
                        } else {
                            existing.itemCount++
                            if (dateAdded > existing.latestDateAdded) {
                                existing.latestDateAdded = dateAdded
                                existing.coverUri = itemUri
                                existing.coverId = id
                                existing.coverFilePath = filePath
                                existing.coverIsVideo = isVideoSource
                            }
                        }
                    }
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        if (hasImages) {
            mergeBucketCursor(
                contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isVideoSource = false,
                mimeSelection = "${MediaStore.Images.Media.MIME_TYPE} LIKE ?",
                mimeArgs = arrayOf("image/%")
            )
        }
        if (hasVideos) {
            mergeBucketCursor(
                contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isVideoSource = true,
                mimeSelection = null,
                mimeArgs = null
            )
        }

        map.values.map {
            DeviceFolderBucket(
                bucketId = it.bucketId,
                name = it.name,
                relativePath = it.relativePath,
                coverUri = it.coverUri,
                coverId = it.coverId,
                coverFilePath = it.coverFilePath,
                itemCount = it.itemCount,
                latestDateAdded = it.latestDateAdded,
                coverIsVideo = it.coverIsVideo
            )
        }.sortedWith(compareByDescending<DeviceFolderBucket> { it.itemCount }.thenByDescending { it.latestDateAdded })
    }

    suspend fun loadBucketImages(bucketId: String): List<ScreenshotItem> = withContext(Dispatchers.IO) {
        val hasImages = PermissionManager.hasMediaReadAccess(appContext)
        val hasVideos = PermissionManager.hasVideoReadAccess(appContext)
        if (!hasImages && !hasVideos) return@withContext emptyList()

        val result = mutableListOf<ScreenshotItem>()

        if (hasImages) {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.BUCKET_ID,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            )
            try {
                val cursor = appContext.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Images.Media.BUCKET_ID} = ? AND ${MediaStore.Images.Media.MIME_TYPE} LIKE ?",
                    arrayOf(bucketId, "image/%"),
                    "${MediaStore.Images.Media.DATE_ADDED} DESC"
                )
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

                    while (c.moveToNext()) {
                        val id = c.getLong(idCol)
                        val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                        val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "image_$id"
                        val resolvedBucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else bucketId
                        val resolvedBucketName = if (bucketNameCol != -1 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else null
                        val isScreenshotFlag = ImageIngestionEngine.classifyIsScreenshot(
                            displayName = filename,
                            relativePath = "",
                            filePath = filePath,
                            bucketName = resolvedBucketName.orEmpty()
                        )
                        result.add(
                            ScreenshotItem(
                                id = id,
                                uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                                filePath = filePath,
                                filename = filename,
                                dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L,
                                dateModified = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else 0L,
                                width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                                height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                                sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                                isScreenshot = isScreenshotFlag,
                                bucketId = resolvedBucketId,
                                bucketName = resolvedBucketName
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        if (hasVideos) {
            val videoProjection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.BUCKET_ID,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME
            )
            try {
                val vCursor = appContext.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    videoProjection,
                    "${MediaStore.Video.Media.BUCKET_ID} = ?",
                    arrayOf(bucketId),
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )
                vCursor?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val dataCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
                    val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                    val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                    val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                    val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                    val addedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                    val modCol = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                    val bNameCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)

                    while (c.moveToNext()) {
                        val id = c.getLong(idCol)
                        val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                        val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "video_$id"
                        result.add(
                            ScreenshotItem(
                                id = id,
                                uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                                filePath = filePath,
                                filename = filename,
                                dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L,
                                dateModified = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else 0L,
                                width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                                height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                                sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                                isScreenshot = false,
                                isVideo = true,
                                durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L,
                                bucketId = bucketId,
                                bucketName = if (bNameCol != -1 && !c.isNull(bNameCol)) c.getString(bNameCol) else null
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        result.sortedByDescending { it.dateAdded }
    }

    suspend fun loadVideos(): List<VideoMediaItem> = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasVideoReadAccess(appContext)) return@withContext emptyList()
        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
            projectionList.add(MediaStore.MediaColumns.IS_PENDING)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.MediaColumns.IS_TRASHED)
        }
        val videoSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else null

        val videos = mutableListOf<VideoMediaItem>()
        val seenIds = HashSet<Long>()
        val seenPaths = HashSet<String>()
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = android.os.Bundle().apply {
                    if (!videoSelection.isNullOrBlank()) {
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, videoSelection)
                    }
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                }
                appContext.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projectionList.toTypedArray(),
                    queryArgs,
                    null
                )
            } else {
                appContext.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projectionList.toTypedArray(),
                    videoSelection,
                    null,
                    sortOrder
                )
            }
            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val addedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val bucketIdCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val bucketCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                } else -1
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else -1

                while (c.moveToNext()) {
                    if (pendingCol != -1 && !c.isNull(pendingCol) && c.getInt(pendingCol) != 0) continue
                    if (trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1) continue

                    val id = c.getLong(idCol)
                    val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "video_$id"
                    val rawBucketName = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) else null
                    val resolvedFolder = rawBucketName?.takeIf { it.isNotBlank() }
                        ?: File(filePath).parentFile?.name
                        ?: "Videos"
                    val rawBucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                    val resolvedBucketId = rawBucketId?.takeIf { it.isNotBlank() } ?: resolvedFolder.lowercase(Locale.ROOT)
                    val relPath = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol) else null
                    seenIds.add(id)
                    if (filePath.isNotBlank()) seenPaths.add(filePath)
                    videos.add(
                        VideoMediaItem(
                            id = id,
                            uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                            filePath = filePath,
                            filename = filename,
                            durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L,
                            sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                            width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                            height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                            dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L,
                            bucketName = resolvedFolder,
                            bucketId = resolvedBucketId,
                            relativePath = relPath
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
        }

        // Secondary query isolated so any OEM restriction on MediaStore.Files never wipes out primary videos
        try {
            val filesUri = MediaStore.Files.getContentUri("external")
            val fileProjection = buildList {
                add(MediaStore.Files.FileColumns._ID)
                add(MediaStore.Files.FileColumns.DISPLAY_NAME)
                add(MediaStore.Files.FileColumns.DATA)
                add(MediaStore.Files.FileColumns.MIME_TYPE)
                add(MediaStore.Files.FileColumns.SIZE)
                add(MediaStore.Files.FileColumns.DATE_ADDED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Files.FileColumns.RELATIVE_PATH)
                    add(MediaStore.MediaColumns.IS_PENDING)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    add(MediaStore.MediaColumns.IS_TRASHED)
                }
            }.toTypedArray()
            val filesSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.IS_PENDING} = 0"
            } else null
            appContext.contentResolver.query(
                filesUri,
                fileProjection,
                filesSelection,
                null,
                "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
            )?.use { fc ->
                val fIdCol = fc.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val fNameCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val fDataCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val fMimeCol = fc.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val fSizeCol = fc.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val fAddedCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                val fRelCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    fc.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1
                val fPendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    fc.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                } else -1
                val fTrashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fc.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else -1

                var extraChecked = 0
                while (fc.moveToNext() && extraChecked < 4000) {
                    extraChecked++
                    if (fPendingCol != -1 && !fc.isNull(fPendingCol) && fc.getInt(fPendingCol) != 0) continue
                    if (fTrashedCol != -1 && !fc.isNull(fTrashedCol) && fc.getInt(fTrashedCol) == 1) continue

                    val fName = if (fNameCol != -1 && !fc.isNull(fNameCol)) fc.getString(fNameCol).orEmpty() else ""
                    val fMime = if (fMimeCol != -1 && !fc.isNull(fMimeCol)) fc.getString(fMimeCol) else null
                    if (!UniversalPlayerFactory.isSupportedVideoFilename(fName, fMime)) continue

                    val fId = fc.getLong(fIdCol)
                    val fPath = if (fDataCol != -1 && !fc.isNull(fDataCol)) fc.getString(fDataCol).orEmpty() else ""
                    if (fId in seenIds || (fPath.isNotBlank() && fPath in seenPaths)) continue

                    seenIds.add(fId)
                    if (fPath.isNotBlank()) seenPaths.add(fPath)
                    val parentFolder = fPath.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.name } ?: "Videos"
                    val fRel = if (fRelCol != -1 && !fc.isNull(fRelCol)) fc.getString(fRelCol) else null
                    videos.add(
                        VideoMediaItem(
                            id = fId,
                            uri = ContentUris.withAppendedId(filesUri, fId),
                            filePath = fPath,
                            filename = fName.ifBlank { "video_$fId" },
                            durationMs = 0L,
                            sizeBytes = if (fSizeCol != -1 && !fc.isNull(fSizeCol)) fc.getLong(fSizeCol) else 0L,
                            width = 0,
                            height = 0,
                            dateAdded = if (fAddedCol != -1 && !fc.isNull(fAddedCol)) fc.getLong(fAddedCol) * 1000L else 0L,
                            bucketName = parentFolder,
                            bucketId = parentFolder.lowercase(Locale.ROOT),
                            relativePath = fRel
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        videos.sortedByDescending { it.dateAdded }
    }

    suspend fun loadVideoFolders(): List<VideoFolderBucket> = withContext(Dispatchers.IO) {
        groupVideosByFolder(loadVideos())
    }

    suspend fun extractPlaceClusters(
        items: List<ScreenshotItem>,
        scanLimit: Int = 1200,
        geocoderRepo: com.example.photo.engine.location.PlaceGeocoderRepository? = null
    ): List<PlaceCluster> =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext emptyList()
            val hasMediaLocationPermission = PermissionManager.hasMediaLocationAccess(appContext)
            val grouped = linkedMapOf<String, MutableList<ScreenshotItem>>()
            val subtitleByTitle = hashMapOf<String, String>()
            val coordsByTitle = hashMapOf<String, Pair<Double, Double>>()

            // 1. Hydrate from already-persisted media_locations first (zero EXIF I/O)
            val cachedById = geocoderRepo?.placeCacheDao
                ?.getAllGeotaggedMedia("IMAGE")
                ?.associateBy { it.mediaId }
                .orEmpty()
            val geocoder = if (Geocoder.isPresent()) Geocoder(appContext, Locale.getDefault()) else null

            for (item in items.take(scanLimit)) {
                val manualPlace = item.locationName?.trim()?.takeIf { it.isNotEmpty() }
                if (manualPlace != null) {
                    grouped.getOrPut(manualPlace) { mutableListOf() }.add(item)
                    continue
                }

                val persisted = cachedById[item.id]
                if (persisted != null) {
                    val title = persisted.placeName?.takeIf { it.isNotBlank() }
                        ?: com.example.photo.engine.location.PlaceGeocoderRepository.formatCoordinateClusterLabel(
                            persisted.latitude,
                            persisted.longitude
                        )
                    grouped.getOrPut(title) { mutableListOf() }.add(item)
                    val subtitle = persisted.placeSubtitle?.takeIf { it.isNotBlank() }
                        ?: "Offline coordinates"
                    subtitleByTitle[title] = subtitle
                    coordsByTitle.putIfAbsent(title, persisted.latitude to persisted.longitude)
                    continue
                }

                val cached = exifLocationCache[item.id]
                val locationName = if (cached != null) {
                    cached
                } else {
                    val shouldScan = if (hasMediaLocationPermission) exifCheckedIds.add(item.id) else true
                    if (shouldScan) {
                        resolveExifPlaceName(item, geocoder, geocoderRepo)?.also { name ->
                            exifLocationCache[item.id] = name
                        }
                    } else {
                        null
                    }
                }
                if (!locationName.isNullOrBlank()) {
                    grouped.getOrPut(locationName) { mutableListOf() }.add(item)
                }
            }

            grouped.entries
                .map { (name, clusterItems) ->
                    val coords = coordsByTitle[name]
                    PlaceCluster(
                        id = "place_${name.lowercase(Locale.ROOT).replace(" ", "_")}",
                        name = name,
                        items = clusterItems,
                        coverItem = clusterItems.first(),
                        subtitle = subtitleByTitle[name].orEmpty(),
                        latitude = coords?.first,
                        longitude = coords?.second
                    )
                }
                .sortedByDescending { it.count }
        }

    private suspend fun resolveExifPlaceName(
        item: ScreenshotItem,
        geocoder: Geocoder?,
        geocoderRepo: com.example.photo.engine.location.PlaceGeocoderRepository?
    ): String? {
        return try {
            val exifMeta = com.example.photo.engine.location.ExifLocationExtractor.extractImageExif(
                context = appContext,
                uri = item.uri,
                filePath = item.filePath
            )
            val lat = exifMeta.latitude ?: return null
            val lon = exifMeta.longitude ?: return null

            if (geocoderRepo != null) {
                val resolved = geocoderRepo.resolveOrQueueCoordinate(item.id, "IMAGE", lat, lon)
                return resolved.placeName?.takeIf { it.isNotBlank() }
                    ?: com.example.photo.engine.location.PlaceGeocoderRepository.formatCoordinateClusterLabel(lat, lon)
            }

            val key = com.example.photo.engine.location.PlaceGeocoderRepository.formatCoordinateClusterLabel(lat, lon)
            geocodeCoordCache[key]?.let { return it }

            var resolved: String? = null
            if (geocoder != null) {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(lat, lon, 1)
                    val addr = addresses?.firstOrNull()
                    resolved = addr?.subLocality
                        ?: addr?.locality
                        ?: addr?.subAdminArea
                        ?: addr?.adminArea
                        ?: addr?.countryName
                } catch (_: Exception) {}
            }
            val finalName = resolved?.takeIf { it.isNotBlank() } ?: key
            geocodeCoordCache[key] = finalName
            finalName
        } catch (_: Exception) {
            null
        }
    }

    private class MutableBucketAccumulator(
        val bucketId: String,
        val name: String,
        val relativePath: String?,
        var coverUri: Uri,
        var coverId: Long,
        var coverFilePath: String,
        var itemCount: Int,
        var latestDateAdded: Long,
        var coverIsVideo: Boolean = false
    )

    companion object {
        fun groupVideosByFolder(videos: List<VideoMediaItem>): List<VideoFolderBucket> {
            if (videos.isEmpty()) return emptyList()
            val grouped = linkedMapOf<String, MutableList<VideoMediaItem>>()
            for (v in videos) {
                val folderName = v.bucketName?.takeIf { it.isNotBlank() } ?: "Videos"
                val key = v.bucketId.ifBlank { folderName.lowercase(Locale.ROOT) }
                grouped.getOrPut(key) { mutableListOf() }.add(v)
            }
            return grouped.entries.map { (bucketId, list) ->
                val sorted = list.sortedByDescending { it.dateAdded }
                val latest = sorted.first()
                VideoFolderBucket(
                    bucketId = bucketId,
                    folderName = latest.bucketName?.takeIf { it.isNotBlank() } ?: "Videos",
                    videoCount = sorted.size,
                    latestVideo = latest,
                    totalDurationMs = sorted.sumOf { it.durationMs.coerceAtLeast(0L) },
                    totalSizeBytes = sorted.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                    latestDateAdded = latest.dateAdded,
                    videos = sorted
                )
            }.sortedByDescending { it.latestDateAdded }
        }

        fun buildDocumentGroups(items: List<ScreenshotItem>): List<DocumentGroup> =
            com.example.photo.engine.intelligence.DocumentClassifier.classifyBuiltInGroups(items)

        fun buildMoments(
            items: List<ScreenshotItem>,
            categories: List<CategoryItem>,
            nowMillis: Long = System.currentTimeMillis(),
            imagePreferences: Map<Long, List<com.example.photo.engine.db.dao.MemoryPreference>> = emptyMap()
        ): List<MomentHighlight> {
            val rankedEligible = com.example.photo.engine.discovery.MomentGenerator
                .filterAndRankForMemories(items, imagePreferences)
            if (rankedEligible.isEmpty()) return emptyList()
            val weekCutoff = nowMillis - 7L * 24 * 60 * 60 * 1000L
            val recent = rankedEligible.filter { normalizeEpochMillis(it.dateAdded) >= weekCutoff }

            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val thisYear = cal.get(Calendar.YEAR)
            val thisMonth = cal.get(Calendar.MONTH)
            cal.add(Calendar.MONTH, -1)
            val lastMonthYear = cal.get(Calendar.YEAR)
            val lastMonth = cal.get(Calendar.MONTH)

            val thisMonthItems = mutableListOf<ScreenshotItem>()
            val lastMonthItems = mutableListOf<ScreenshotItem>()
            val itemCal = Calendar.getInstance()
            for (item in rankedEligible) {
                itemCal.timeInMillis = normalizeEpochMillis(item.dateAdded)
                val y = itemCal.get(Calendar.YEAR)
                val m = itemCal.get(Calendar.MONTH)
                if (y == thisYear && m == thisMonth) {
                    thisMonthItems.add(item)
                } else if (y == lastMonthYear && m == lastMonth) {
                    lastMonthItems.add(item)
                }
            }

            val result = mutableListOf<MomentHighlight>()
            if (recent.isNotEmpty()) {
                result.add(MomentHighlight("moment_recent", "Recent Highlights", "Last 7 days", recent))
            }
            if (thisMonthItems.isNotEmpty()) {
                result.add(MomentHighlight("moment_this_month", "This Month", "${thisMonthItems.size} moments", thisMonthItems))
            }
            if (lastMonthItems.isNotEmpty()) {
                result.add(MomentHighlight("moment_last_month", "Last Month", "${lastMonthItems.size} moments", lastMonthItems))
            }

            val topCategory = categories
                .filter { !it.isHidden }
                .mapNotNull { cat ->
                    val catItems = rankedEligible.filter { it.categoryId == cat.id || cat.id in it.additionalCategoryIds }
                    if (catItems.isNotEmpty()) cat to catItems else null
                }
                .maxByOrNull { it.second.size }
            if (topCategory != null) {
                result.add(
                    MomentHighlight(
                        id = "moment_top_${topCategory.first.id}",
                        title = "Top ${topCategory.first.name}",
                        subtitle = "${topCategory.second.size} curated items",
                        items = topCategory.second
                    )
                )
            }
            return result
        }

        private fun normalizeEpochMillis(raw: Long): Long {
            return if (raw in 1L..9_999_999_999L) raw * 1000L else raw
        }

        /**
         * Curates visual subject collections (`Wardrobe / Outfits`, `Food`, `Tech & Setup`, `Travel`)
         * from offline topics, subtopics, tags, and OCR metadata.
         */
        fun buildVisualThemes(items: List<ScreenshotItem>): List<DocumentGroup> {
            val wardrobe = mutableListOf<ScreenshotItem>()
            val food = mutableListOf<ScreenshotItem>()
            val tech = mutableListOf<ScreenshotItem>()
            val travel = mutableListOf<ScreenshotItem>()

            for (item in items) {
                val blob = buildString {
                    append(item.aiTitle.orEmpty()).append(' ')
                    append(item.aiDescription.orEmpty()).append(' ')
                    append(item.topic.orEmpty()).append(' ')
                    append(item.subtopic.orEmpty()).append(' ')
                    append(item.tags.joinToString(" ")).append(' ')
                    append(item.relatedConcepts.joinToString(" ")).append(' ')
                    append(item.ocrText.orEmpty().take(180))
                }.lowercase(Locale.ROOT)

                when {
                    blob.contains("outfit") || blob.contains("wardrobe") || blob.contains("fashion") ||
                        blob.contains("shirt") || blob.contains("dress") || blob.contains("jacket") ||
                        blob.contains("shoe") || blob.contains("apparel") || blob.contains("clothing") -> wardrobe.add(item)
                    blob.contains("food") || blob.contains("recipe") || blob.contains("restaurant") ||
                        blob.contains("cafe") || blob.contains("coffee") || blob.contains("menu") ||
                        blob.contains("dinner") || blob.contains("lunch") -> food.add(item)
                    blob.contains("tech") || blob.contains("code") || blob.contains("setup") ||
                        blob.contains("laptop") || blob.contains("hardware") || blob.contains("developer") ||
                        blob.contains("terminal") || blob.contains("github") -> tech.add(item)
                    blob.contains("travel") || blob.contains("trip") || blob.contains("vacation") ||
                        blob.contains("mountain") || blob.contains("beach") || blob.contains("flight") ||
                        blob.contains("hotel") || !item.locationName.isNullOrBlank() -> travel.add(item)
                }
            }

            return listOf(
                DocumentGroup("theme_wardrobe", "Wardrobe & Outfits", "Apparel & fashion", wardrobe),
                DocumentGroup("theme_food", "Food", "Dining & recipes", food),
                DocumentGroup("theme_tech", "Tech & Setup", "Code, hardware & gear", tech),
                DocumentGroup("theme_travel", "Travel", "Trips & outdoors", travel)
            )
        }
    }
}
