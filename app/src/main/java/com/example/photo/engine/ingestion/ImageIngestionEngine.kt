package com.example.photo.engine.ingestion

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.photo.engine.db.dao.ExistingImageMeta
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.ProcessingStage
import com.example.photo.engine.db.dao.QueueAndCheckpointDao
import com.example.photo.engine.db.dao.QueueItem
import com.example.photo.engine.db.dao.QueuePriority
import com.example.photo.engine.db.dao.QueueState
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class DeltaSyncResult(
    val newImages: List<ImageEntity> = emptyList(),
    val modifiedCount: Int = 0,
    val removedCount: Int = 0,
    val trashSyncedCount: Int = 0,
    val thumbnailRefreshedCount: Int = 0
) {
    val hasChanges: Boolean
        get() = newImages.isNotEmpty() || modifiedCount > 0 || removedCount > 0 || trashSyncedCount > 0 || thumbnailRefreshedCount > 0
}

/**
 * Screenshot Ingestion Engine performing incremental discovery, metadata extraction,
 * change detection, content fingerprinting, and queue orchestration.
 */
class ImageIngestionEngine(
    private val context: Context,
    private val imageRecordDao: ImageRecordDao,
    private val queueDao: QueueAndCheckpointDao? = null,
    private val isPausedProvider: () -> Boolean = { false }
) {

    companion object {
        const val CHECKPOINT_KEY = "mediastore_images"
    }

    suspend fun ingestImages(
        incremental: Boolean = true,
        includeNonScreenshots: Boolean = false,
        onProgress: (ScanProgressInfo) -> Unit
    ): List<ImageEntity> = syncDelta(
        includeNonScreenshots = includeNonScreenshots,
        emitProgress = true,
        onProgress = onProgress
    ).newImages

    suspend fun syncDelta(
        includeNonScreenshots: Boolean = false,
        emitProgress: Boolean = false,
        onProgress: (ScanProgressInfo) -> Unit = {}
    ): DeltaSyncResult = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<ImageEntity>()
        val queueItemsToEnqueue = mutableListOf<QueueItem>()
        var duplicatesCount = 0
        var modifiedCount = 0
        var trashSyncedCount = 0
        var thumbnailRefreshedCount = 0
        val thumbManager = ThumbnailCacheManager.getInstance(context)

        val projection = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.SIZE,
                MediaStore.MediaColumns.IS_TRASHED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.SIZE
            )
            else -> arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.SIZE
            )
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val queryArgs = android.os.Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
            }
            try {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    queryArgs,
                    null
                )
            } catch (_: Exception) {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    sortOrder
                )
            }
        } else {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )
        } ?: return@withContext DeltaSyncResult()

        val existingMetadataMap = imageRecordDao.getExistingMetadataMap()
        val activeExistingIds = existingMetadataMap.values
            .filterNot { it.isRecycled || it.isHidden }
            .map { it.id }
            .toSet()
        val mediaStoreIds = mutableSetOf<Long>()

        var latestMaxMod = 0L
        var latestMaxId = 0L

        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val pathCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else -1
            val mimeCol = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val modCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val widthCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val isTrashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
            } else -1

            val total = c.count
            var processed = 0

            // Lazily load existing fingerprints only if we actually encounter a new image
            var existingFingerprints: MutableList<Triple<Long, String?, String?>>? = null

            while (c.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                while (isPausedProvider()) {
                    kotlinx.coroutines.delay(300)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                }

                val id = c.getLong(idCol)
                mediaStoreIds.add(id)
                if (id > latestMaxId) latestMaxId = id

                val isTrashedInMediaStore = if (isTrashedCol != -1 && !c.isNull(isTrashedCol)) {
                    c.getInt(isTrashedCol) == 1
                } else false

                val name = c.getString(nameCol) ?: "IMG_$id"
                val path = if (pathCol != -1) c.getString(pathCol) ?: "" else ""
                val relPath = if (relPathCol != -1 && !c.isNull(relPathCol)) c.getString(relPathCol) ?: "" else ""
                val mime = if (mimeCol != -1) c.getString(mimeCol) else "image/png"
                val added = c.getLong(addedCol) * 1000L
                val mod = c.getLong(modCol) * 1000L
                val width = c.getInt(widthCol)
                val height = c.getInt(heightCol)
                val size = c.getLong(sizeCol)

                if (mod > latestMaxMod) latestMaxMod = mod

                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                val isScreenshot = name.contains("screenshot", ignoreCase = true) ||
                        path.contains("screenshot", ignoreCase = true) ||
                        relPath.contains("screenshot", ignoreCase = true)

                if (isScreenshot || includeNonScreenshots) {
                    val existing = existingMetadataMap[id]

                    if (existing != null) {
                        // 1. Sync trash state
                        if (isTrashedInMediaStore && !existing.isRecycled) {
                            imageRecordDao.moveToRecycleBin(setOf(id))
                            queueDao?.markSkipped(id, "Moved to Recycle Bin")
                            trashSyncedCount++
                        } else if (!isTrashedInMediaStore && existing.isRecycled) {
                            imageRecordDao.restoreFromRecycleBin(setOf(id))
                            trashSyncedCount++
                            // When restored, if analysis is stale/missing, re-enqueue
                            if (existing.analysisTimestamp == null) {
                                queueItemsToEnqueue.add(
                                    QueueItem(
                                        imageId = id,
                                        uriString = uri.toString(),
                                        priority = QueuePriority.HIGH,
                                        state = QueueState.PENDING
                                    )
                                )
                            }
                        }

                        val isFileModified = mod != existing.dateModified || size != existing.sizeBytes
                        val isThumbSignatureMismatch = existing.cachedSourceModified != mod || existing.cachedSourceSize != size
                        val existingThumbFile = thumbManager.getThumbnailFile(id, existing.isHidden)
                        val isThumbValid = ThumbnailCacheManager.isThumbnailValidForSignature(
                            thumbFile = existingThumbFile,
                            cachedSourceModified = existing.cachedSourceModified,
                            cachedSourceSize = existing.cachedSourceSize,
                            currentModified = mod,
                            currentSize = size
                        )

                        // 2. Fast-skip completely unchanged images with valid persistent thumbnails
                        if (!isFileModified && !isThumbSignatureMismatch && isThumbValid) {
                            processed++
                            continue
                        }

                        // 3. Ensure persistent .webp thumbnail exists / refresh if source file was modified
                        val thumbPath = try {
                            thumbManager.ensureThumbnail(
                                id = id,
                                uri = uri,
                                filePath = path,
                                isHidden = existing.isHidden,
                                cachedSourceModified = existing.cachedSourceModified,
                                cachedSourceSize = existing.cachedSourceSize,
                                currentModified = mod,
                                currentSize = size
                            )
                        } catch (_: Exception) {
                            existing.thumbnailPath
                        }
                        if (thumbPath != null && (thumbPath != existing.thumbnailPath || isThumbSignatureMismatch)) {
                            imageRecordDao.updateThumbnailCacheInfo(id, thumbPath, mod, size)
                            thumbnailRefreshedCount++
                        }

                        // 4. Change Detection: Only re-hash & invalidate analysis when file metadata actually changed
                        if (isFileModified) {
                            var newDhash: String? = null
                            try {
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                                    val bmp = BitmapFactory.decodeStream(stream, null, options)
                                    if (bmp != null) {
                                        newDhash = FingerprintEngine.computeDHash(bmp)
                                        bmp.recycle()
                                    }
                                }
                            } catch (_: Exception) {}

                            if (newDhash != null && newDhash != existing.dhash) {
                                // Content actually changed! Update fingerprints and invalidate stale analysis
                                modifiedCount++
                                imageRecordDao.updateFingerprints(id, sha256 = null, dhash = newDhash, phash = null)
                                imageRecordDao.updateMetadata(id, mod, size, width, height)
                                imageRecordDao.invalidateAnalysis(id)
                                queueItemsToEnqueue.add(
                                    QueueItem(
                                        imageId = id,
                                        uriString = uri.toString(),
                                        priority = QueuePriority.HIGH,
                                        state = QueueState.PENDING
                                    )
                                )
                            } else {
                                // Content identical (metadata or touch only)
                                imageRecordDao.updateMetadata(id, mod, size, width, height)
                            }
                        }

                        processed++
                        continue
                    }

                    // Newly discovered image
                    var dhash: String? = null
                    var sha256: String? = null

                    try {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                            val bmp = BitmapFactory.decodeStream(stream, null, options)
                            if (bmp != null) {
                                dhash = FingerprintEngine.computeDHash(bmp)
                                bmp.recycle()
                            }
                        }
                    } catch (_: Exception) {
                    }

                    // Check for duplicate among existing items
                    if (dhash != null) {
                        val fpCache = existingFingerprints ?: imageRecordDao.getExistingFingerprints().toMutableList().also {
                            existingFingerprints = it
                        }
                        val duplicateMatch = fpCache.firstOrNull { (_, _, existingDHash) ->
                            FingerprintEngine.hammingDistance(dhash, existingDHash) <= 4
                        }
                        if (duplicateMatch != null) {
                            duplicatesCount++
                        }
                        fpCache.add(Triple(id, sha256, dhash))
                    }

                    // Generate 360px persistent WebP thumbnail once on background IO
                    val thumbPath = try {
                        thumbManager.ensureThumbnail(
                            id = id,
                            uri = uri,
                            filePath = path,
                            isHidden = false,
                            cachedSourceModified = 0L,
                            cachedSourceSize = 0L,
                            currentModified = mod,
                            currentSize = size
                        )
                    } catch (_: Exception) {
                        null
                    }

                    val entity = ImageEntity(
                        id = id,
                        uriString = uri.toString(),
                        filePath = path,
                        filename = name,
                        mimeType = mime,
                        sizeBytes = size,
                        width = width,
                        height = height,
                        dateAdded = added,
                        dateModified = mod,
                        sha256Hash = sha256,
                        dhash = dhash,
                        isScreenshot = isScreenshot,
                        isFavorite = false,
                        isRecycled = isTrashedInMediaStore,
                        recycledAt = if (isTrashedInMediaStore) System.currentTimeMillis() else null,
                        status = "PENDING",
                        thumbnailPath = thumbPath,
                        cachedSourceModified = if (thumbPath != null) mod else 0L,
                        cachedSourceSize = if (thumbPath != null) size else 0L
                    )
                    discovered.add(entity)

                    if (!isTrashedInMediaStore) {
                        queueItemsToEnqueue.add(
                            QueueItem(
                                imageId = id,
                                uriString = uri.toString(),
                                priority = QueuePriority.HIGH,
                                state = QueueState.PENDING
                            )
                        )
                    }
                }

                processed++
                if (emitProgress && (processed % 15 == 0 || processed == total)) {
                    onProgress(
                        ScanProgressInfo(
                            state = ScanState.RUNNING,
                            phase = com.example.photo.model.ScanPhase.INDEXING,
                            totalDiscovered = total,
                            imagesProcessed = discovered.size,
                            pendingAnalysis = queueItemsToEnqueue.size,
                            duplicateImages = duplicatesCount,
                            currentFileName = name,
                            statusMessage = "Indexing media ($processed of $total scanned)..."
                        )
                    )
                }
            }
        }

        // Batch persist new items to SQLite database
        if (discovered.isNotEmpty()) {
            imageRecordDao.insertBatch(discovered)
        }

        // Persist items to queue
        if (queueItemsToEnqueue.isNotEmpty()) {
            queueDao?.enqueueBatch(queueItemsToEnqueue)
        }

        // Clean up only active non-hidden images that were deleted from MediaStore outside this app.
        // Items in the app's Recycle Bin (is_recycled = 1) or Hidden Vault (is_hidden = 1) must NEVER be pruned here.
        val removedIds = activeExistingIds - mediaStoreIds
        if (removedIds.isNotEmpty()) {
            imageRecordDao.permanentlyDelete(removedIds)
            removedIds.forEach { queueDao?.deleteItem(it) }
            thumbManager.onImagesDeleted(removedIds)
        }

        // Persist scan checkpoint
        val currentGen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL)
            } catch (_: Exception) {
                0L
            }
        } else 0L

        queueDao?.saveCheckpoint(
            key = CHECKPOINT_KEY,
            lastScanTimestamp = latestMaxMod,
            lastMediaId = latestMaxId,
            lastGeneration = currentGen
        )

        if (emitProgress) {
            val totalActiveCount = imageRecordDao.getActiveExistingIds().size
            val finalState = if (totalActiveCount == 0) {
                ScanProgressInfo(
                    state = ScanState.NO_IMAGES_FOUND,
                    totalDiscovered = 0,
                    statusMessage = "No screenshots found in device storage"
                )
            } else {
                ScanProgressInfo(
                    state = ScanState.COMPLETED,
                    totalDiscovered = totalActiveCount,
                    imagesProcessed = totalActiveCount,
                    pendingAnalysis = queueItemsToEnqueue.size,
                    duplicateImages = duplicatesCount,
                    statusMessage = "Ingestion complete (${discovered.size} new, $modifiedCount modified, $duplicatesCount duplicates)"
                )
            }
            onProgress(finalState)
        }

        return@withContext DeltaSyncResult(
            newImages = discovered,
            modifiedCount = modifiedCount,
            removedCount = removedIds.size,
            trashSyncedCount = trashSyncedCount,
            thumbnailRefreshedCount = thumbnailRefreshedCount
        )
    }

    suspend fun scanLibrary(
        incremental: Boolean = true,
        includeNonScreenshots: Boolean = false,
        excludedFolders: Set<String> = emptySet(),
        onProgress: ((ScanProgressInfo) -> Unit)? = null
    ): List<ImageEntity> = ingestImages(incremental = incremental, includeNonScreenshots = includeNonScreenshots) { progress ->
        onProgress?.invoke(progress)
    }
}
