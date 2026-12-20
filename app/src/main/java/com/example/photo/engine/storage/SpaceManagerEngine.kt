package com.example.photo.engine.storage

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.photo.engine.editor.CompressionOutputFormat
import com.example.photo.engine.editor.LosslessImageCompressor
import com.example.photo.engine.ingestion.SimilarityGroupingEngine
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceStorageStatus(
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val imagesBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val largeFilesBytes: Long = 0L,
    val appsAndSystemBytes: Long = 0L
) {
    val imagesFraction: Float
        get() = if (totalBytes > 0L) (imagesBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val videosFraction: Float
        get() = if (totalBytes > 0L) (videosBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val largeFilesFraction: Float
        get() = if (totalBytes > 0L) (largeFilesBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val systemFraction: Float
        get() = if (totalBytes > 0L) (appsAndSystemBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class CleanupMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val relativePath: String,
    val sizeBytes: Long,
    val dateAddedMs: Long,
    val durationMs: Long = 0L,
    val isVideo: Boolean = false,
    val isImage: Boolean = false
)

data class SpaceManagerSnapshot(
    val storageStatus: DeviceStorageStatus = DeviceStorageStatus(),
    val similarCount: Int = 0,
    val similarReclaimableBytes: Long = 0L,
    val largePhotosCount: Int = 0,
    val largePhotosTotalBytes: Long = 0L,
    val largePhotosEstimatedSaveBytes: Long = 0L,
    val oldMediaCount: Int = 0,
    val oldMediaTotalBytes: Long = 0L,
    val duplicatesCount: Int = 0,
    val duplicatesReclaimableBytes: Long = 0L,
    val whatsappItems: List<CleanupMediaItem> = emptyList(),
    val whatsappTotalBytes: Long = 0L,
    val largeVideos: List<CleanupMediaItem> = emptyList(),
    val largeVideosTotalBytes: Long = 0L,
    val apkAndDownloadItems: List<CleanupMediaItem> = emptyList(),
    val apkAndDownloadsTotalBytes: Long = 0L,
    val oldScreenshots: List<ScreenshotItem> = emptyList(),
    val oldScreenshotsTotalBytes: Long = 0L,
    val thumbnailCacheBytes: Long = 0L
) {
    val recommendedReclaimableBytes: Long
        get() = duplicatesReclaimableBytes +
            similarReclaimableBytes +
            largePhotosEstimatedSaveBytes +
            oldScreenshotsTotalBytes +
            thumbnailCacheBytes

    val totalFreeableBytes: Long
        get() = recommendedReclaimableBytes
}

/**
 * Queries real device storage metrics (`StatFs` + `MediaStore` + Room/SQLite media inventory)
 * and provides scoped-storage trash/delete request builders for Space Manager cleanup.
 */
object SpaceManagerEngine {

    const val LARGE_VIDEO_MIN_BYTES = 50L * 1024L * 1024L // 50 MB = 52,428,800 bytes
    const val OLD_SCREENSHOTS_THRESHOLD_MS = 30L * 24L * 60L * 60L * 1000L

    fun computeStorageStatus(
        totalBytes: Long,
        availableBytes: Long,
        imagesBytes: Long,
        videosBytes: Long,
        largeFilesBytes: Long
    ): DeviceStorageStatus {
        val safeTotal = totalBytes.coerceAtLeast(0L)
        val safeAvail = availableBytes.coerceIn(0L, safeTotal)
        val used = (safeTotal - safeAvail).coerceAtLeast(0L)
        val safeImages = imagesBytes.coerceIn(0L, used)
        val safeVideos = videosBytes.coerceIn(0L, (used - safeImages).coerceAtLeast(0L))
        val safeLarge = largeFilesBytes.coerceIn(0L, (used - safeImages - safeVideos).coerceAtLeast(0L))
        val systemAndApps = (used - safeImages - safeVideos - safeLarge).coerceAtLeast(0L)
        return DeviceStorageStatus(
            totalBytes = safeTotal,
            availableBytes = safeAvail,
            usedBytes = used,
            imagesBytes = safeImages,
            videosBytes = safeVideos,
            largeFilesBytes = safeLarge,
            appsAndSystemBytes = systemAndApps
        )
    }

    fun filterOldScreenshots(
        items: List<ScreenshotItem>,
        nowMs: Long = System.currentTimeMillis()
    ): List<ScreenshotItem> {
        val cutoff = (nowMs - OLD_SCREENSHOTS_THRESHOLD_MS).coerceAtLeast(1L)
        return items
            .filter { it.isScreenshot && !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived && it.dateAdded in 1L..cutoff }
            .sortedBy { it.dateAdded }
    }

    fun computeSimilarExtraBytes(similarItems: List<ScreenshotItem>): Long {
        if (similarItems.isEmpty()) return 0L
        return similarItems
            .filter { it.similarGroupId != null }
            .groupBy { it.similarGroupId!! }
            .values
            .sumOf { group ->
                if (group.size < 2) 0L
                else {
                    val bestId = SimilarityGroupingEngine.selectBestShotId(group)
                    group.filter { it.id != bestId }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                }
            }
    }

    suspend fun analyzeDeviceSpace(
        context: Context,
        activeImages: List<ScreenshotItem>,
        duplicateItems: List<ScreenshotItem>,
        similarItems: List<ScreenshotItem>,
        largeImages: List<ScreenshotItem>,
        oldImages: List<ScreenshotItem>,
        thumbnailCacheBytes: Long
    ): SpaceManagerSnapshot = withContext(Dispatchers.IO) {
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalBytes = stat?.totalBytes ?: 0L
        val availableBytes = stat?.availableBytes ?: 0L

        val resolver = context.contentResolver
        var mediaStoreImagesBytes = 0L
        runCatching {
            val cols = arrayOf(MediaStore.Images.Media.SIZE)
            resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols, null, null, null)?.use { c ->
                val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                while (c.moveToNext()) {
                    if (sizeCol != -1 && !c.isNull(sizeCol)) {
                        mediaStoreImagesBytes += c.getLong(sizeCol).coerceAtLeast(0L)
                    }
                }
            }
        }
        if (mediaStoreImagesBytes == 0L) {
            mediaStoreImagesBytes = activeImages.filter { !it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }

        val largeVideosList = mutableListOf<CleanupMediaItem>()
        var mediaStoreVideosBytes = 0L
        runCatching {
            val cols = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.RELATIVE_PATH
            )
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                cols,
                null,
                null,
                "${MediaStore.Video.Media.SIZE} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                val addedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val relCol = c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                while (c.moveToNext()) {
                    val vidId = c.getLong(idCol)
                    val sz = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    mediaStoreVideosBytes += sz
                    if (sz >= LARGE_VIDEO_MIN_BYTES) {
                        val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "VID_$vidId.mp4" else "VID_$vidId.mp4"
                        val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "video/mp4" else "video/mp4"
                        val added = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                        val dur = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol).coerceAtLeast(0L) else 0L
                        val rel = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol).orEmpty() else ""
                        largeVideosList += CleanupMediaItem(
                            id = vidId,
                            uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidId),
                            displayName = name,
                            mimeType = mime,
                            relativePath = rel,
                            sizeBytes = sz,
                            dateAddedMs = added,
                            durationMs = dur,
                            isVideo = true
                        )
                    }
                }
            }
        }

        val whatsappList = mutableListOf<CleanupMediaItem>()
        val apkDownloadsList = mutableListOf<CleanupMediaItem>()
        runCatching {
            val filesUri = MediaStore.Files.getContentUri("external")
            val cols = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_ADDED,
                MediaStore.Files.FileColumns.RELATIVE_PATH,
                MediaStore.Files.FileColumns.MEDIA_TYPE
            )
            val selection =
                "${MediaStore.Files.FileColumns.SIZE} > 0 AND (" +
                    "${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ? OR " +
                    "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR " +
                    "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR " +
                    "${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ?)"
            val args = arrayOf(
                "%WhatsApp%",
                "application/vnd.android.package-archive",
                "%.apk",
                "%Download%"
            )
            resolver.query(
                filesUri,
                cols,
                selection,
                args,
                "${MediaStore.Files.FileColumns.SIZE} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val addedCol = c.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                val relCol = c.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                val typeCol = c.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                while (c.moveToNext()) {
                    val fileId = c.getLong(idCol)
                    val sz = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    if (sz <= 0L) continue
                    val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "FILE_$fileId" else "FILE_$fileId"
                    val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol).orEmpty() else ""
                    val added = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                    val rel = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol).orEmpty() else ""
                    val mediaType = if (typeCol != -1 && !c.isNull(typeCol)) c.getInt(typeCol) else MediaStore.Files.FileColumns.MEDIA_TYPE_NONE

                    val isVid = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO || mime.startsWith("video/", true)
                    val isImg = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE || mime.startsWith("image/", true)
                    val itemUri = when {
                        isImg -> ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, fileId)
                        isVid -> ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, fileId)
                        else -> ContentUris.withAppendedId(filesUri, fileId)
                    }
                    val entry = CleanupMediaItem(
                        id = fileId,
                        uri = itemUri,
                        displayName = name,
                        mimeType = mime,
                        relativePath = rel,
                        sizeBytes = sz,
                        dateAddedMs = added,
                        isVideo = isVid,
                        isImage = isImg
                    )
                    if (rel.contains("WhatsApp", ignoreCase = true)) {
                        whatsappList += entry
                    }
                    val isApk = name.endsWith(".apk", ignoreCase = true) ||
                        mime.equals("application/vnd.android.package-archive", ignoreCase = true)
                    val isDownload = rel.contains("Download", ignoreCase = true)
                    if (isApk || isDownload) {
                        apkDownloadsList += entry
                    }
                }
            }
        }

        val largeFilesTotalBytes = (largeImages.sumOf { it.sizeBytes.coerceAtLeast(0L) }) +
            (apkDownloadsList.filter { !it.isImage && !it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) })

        val status = computeStorageStatus(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            imagesBytes = mediaStoreImagesBytes,
            videosBytes = mediaStoreVideosBytes,
            largeFilesBytes = largeFilesTotalBytes
        )

        val largePhotosTotal = largeImages.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val largePhotosEstAfter = largeImages.sumOf {
            LosslessImageCompressor.estimateCompressedBytes(
                originalBytes = it.sizeBytes,
                mimeType = it.originalMimeType,
                format = CompressionOutputFormat.JPEG
            )
        }
        val largePhotosEstSave = (largePhotosTotal - largePhotosEstAfter).coerceAtLeast(0L)
        val oldScreens = filterOldScreenshots(activeImages)

        SpaceManagerSnapshot(
            storageStatus = status,
            similarCount = similarItems.size,
            similarReclaimableBytes = computeSimilarExtraBytes(similarItems),
            largePhotosCount = largeImages.size,
            largePhotosTotalBytes = largePhotosTotal,
            largePhotosEstimatedSaveBytes = largePhotosEstSave,
            oldMediaCount = oldImages.size,
            oldMediaTotalBytes = oldImages.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            duplicatesCount = duplicateItems.size,
            duplicatesReclaimableBytes = duplicateItems.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            whatsappItems = whatsappList,
            whatsappTotalBytes = whatsappList.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            largeVideos = largeVideosList,
            largeVideosTotalBytes = largeVideosList.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            apkAndDownloadItems = apkDownloadsList,
            apkAndDownloadsTotalBytes = apkDownloadsList.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            oldScreenshots = oldScreens,
            oldScreenshotsTotalBytes = oldScreens.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            thumbnailCacheBytes = thumbnailCacheBytes.coerceAtLeast(0L)
        )
    }

    /**
     * Builds a native Android 11+ `MediaStore.createTrashRequest` (falling back to
     * `createDeleteRequest` if any URI is outside media trashable collections) for user confirmation.
     * On API < 30 deletes directly and returns `null`.
     */
    suspend fun requestTrashOrDeleteUris(
        context: Context,
        uris: List<Uri>
    ): IntentSender? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val allMedia = uris.all {
                val s = it.toString()
                s.contains("/images/") || s.contains("/video/")
            }
            if (allMedia) {
                runCatching {
                    return@withContext MediaStore.createTrashRequest(resolver, uris, true).intentSender
                }
            }
            runCatching {
                return@withContext MediaStore.createDeleteRequest(resolver, uris).intentSender
            }
            null
        } else {
            for (u in uris) {
                runCatching { resolver.delete(u, null, null) }
            }
            null
        }
    }

    fun formatSpaceSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(java.util.Locale.US, "%.1f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }
}
