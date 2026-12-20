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
import com.example.photo.engine.db.dao.SemanticEmbeddingDao
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.util.PermissionManager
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
    private val isPausedProvider: () -> Boolean = { false },
    private val semanticEmbeddingDao: SemanticEmbeddingDao? = null
) {

    companion object {
        const val CHECKPOINT_KEY = "mediastore_images"

        private val DOT_SEGMENT_REGEX = Regex("/\\.[^/]+/")

        private val BLOCKED_NON_MEDIA_EXTENSIONS = setOf(
            "cpt", "txt", "log", "json", "xml", "nomedia", "tmp", "part", "bak", "db", "sqlite", "apk", "zip", "pdf"
        )

        private val ALLOWED_IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "avif", "dng", "raw", "arw", "cr2", "nef"
        )

        /**
         * Strictly filters out non-media artifacts such as WhatsApp encrypted backups (`Main.txt.cpt`),
         * `.txt`, `.nomedia`, `.db`, or container files masquerading inside MediaStore image queries.
         */
        fun isSupportedMediaAsset(
            mimeType: String?,
            displayName: String?,
            filePath: String? = null
        ): Boolean {
            val cleanMime = mimeType.orEmpty().trim().lowercase()
            if (cleanMime.startsWith("video/")) return false
            val targetName = displayName?.trim().takeIf { !it.isNullOrEmpty() }
                ?: filePath?.substringAfterLast('/')?.trim().orEmpty()
            val lowerName = targetName.lowercase()
            val lowerPath = filePath.orEmpty().trim().lowercase()
            val ext = lowerName.substringAfterLast('.', "")
            if (ext.startsWith("crypt") || ext in BLOCKED_NON_MEDIA_EXTENSIONS) return false
            val pathExt = lowerPath.substringAfterLast('/', "").substringAfterLast('.', "")
            if (pathExt.startsWith("crypt") || pathExt in BLOCKED_NON_MEDIA_EXTENSIONS) return false
            if (ext.isNotEmpty() && ext !in ALLOWED_IMAGE_EXTENSIONS) {
                return false
            }
            if (cleanMime.isNotEmpty() && !cleanMime.startsWith("image/")) {
                return false
            }
            return true
        }

        /**
         * Deterministic screenshot classification at MediaStore ingestion time:
         * `true` iff located inside a Screenshots directory/bucket or named `Screenshot*`.
         * Camera, WhatsApp, Instagram, Downloads, Pins, etc. always return `false`.
         */
        fun classifyIsScreenshot(
            displayName: String,
            relativePath: String,
            filePath: String,
            bucketName: String
        ): Boolean {
            val cleanRel = relativePath.trim()
            val cleanBucket = bucketName.trim()
            val normalizedPath = filePath.trim().replace('\\', '/')
            val cleanName = displayName.trim()
            return cleanRel.contains("Screenshots", ignoreCase = true) ||
                cleanBucket.equals("Screenshots", ignoreCase = true) ||
                normalizedPath.contains("/Screenshots/", ignoreCase = true) ||
                cleanName.startsWith("Screenshot", ignoreCase = true)
        }

        /**
         * Excludes OS/app internal `.thumbnails`, `.cache`, `Android/data`, `Android/obb`,
         * and hidden `.nomedia`/dot-folders from full-device media indexing.
         */
        fun isExcludedSystemCachePath(
            filePath: String,
            relativePath: String,
            displayName: String
        ): Boolean {
            val normPath = filePath.replace('\\', '/').lowercase()
            val normRel = relativePath.replace('\\', '/').lowercase()
            val lowerName = displayName.trim().lowercase()
            if (lowerName.startsWith(".trashed")) return true
            if (normPath.contains("/.thumbnails/") || normRel.contains(".thumbnails")) return true
            if (normPath.contains("/android/data/") || normPath.contains("/android/obb/")) return true
            if (normPath.contains("/.cache/") || normRel.contains("/.cache")) return true
            if (DOT_SEGMENT_REGEX.containsMatchIn(normPath) || DOT_SEGMENT_REGEX.containsMatchIn("/$normRel")) {
                return true
            }
            return false
        }
    }

    suspend fun ingestImages(
        incremental: Boolean = true,
        includeNonScreenshots: Boolean = true,
        onProgress: (ScanProgressInfo) -> Unit
    ): List<ImageEntity> = syncDelta(
        includeNonScreenshots = includeNonScreenshots,
        emitProgress = true,
        onProgress = onProgress
    ).newImages

    private fun resolveMediaByteSize(
        cursorSize: Long,
        filePath: String,
        uri: android.net.Uri
    ): Long {
        if (cursorSize > 0L) return cursorSize
        val fromFile = if (filePath.isNotBlank()) {
            runCatching { java.io.File(filePath).takeIf { it.isFile }?.length() ?: 0L }.getOrDefault(0L)
        } else 0L
        if (fromFile > 0L) return fromFile
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    suspend fun syncDelta(
        includeNonScreenshots: Boolean = true,
        emitProgress: Boolean = false,
        emitCompletionState: Boolean = true,
        elapsedMillisProvider: () -> Long = { 0L },
        onProgress: (ScanProgressInfo) -> Unit = {}
    ): DeltaSyncResult = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<ImageEntity>()
        val pendingBlurUpdates = mutableListOf<Triple<Long, Float, Boolean>>()
        val queueItemsToEnqueue = mutableListOf<QueueItem>()
        var duplicatesCount = runCatching { imageRecordDao.getDuplicateCount() }.getOrDefault(0)
        var duplicatesBytes = runCatching { imageRecordDao.getDuplicateTotalBytes() }.getOrDefault(0L)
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
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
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
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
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
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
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
        val hasVideoAccess = PermissionManager.hasVideoReadAccess(context)
        val activeExistingIds = existingMetadataMap.values
            .filterNot { it.isRecycled || it.isHidden || (!hasVideoAccess && it.isVideo) }
            .map { it.id }
            .toSet()
        val mediaStoreIds = mutableSetOf<Long>()

        var latestMaxMod = 0L
        var latestMaxId = 0L
        var screenshotsInScan = 0
        var nonScreenshotsInScan = 0

        cursor.use { c ->
            if (c.count == 0) {
                return@withContext DeltaSyncResult()
            }
            val idCol = c.getColumnIndex(MediaStore.Images.Media._ID)
            if (idCol == -1) {
                android.util.Log.e("DeviceScan", "MediaStore cursor missing _ID column")
                return@withContext DeltaSyncResult()
            }
            val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val pathCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else -1
            val bucketCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val addedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val modCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
            val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
            val isTrashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
            } else -1

            val total = c.count
            // Lightweight metadata-only pre-pass to determine the exact eligible active count up-front
            // so totalDiscovered matches across UI and Notification from item #1.
            var preCountEligible = 0
            val screenshotPositions = ArrayList<Int>()
            val nonScreenshotPositions = ArrayList<Int>()
            while (c.moveToNext()) {
                val pMime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "image/png" else "image/png"
                if (pMime.startsWith("video/", ignoreCase = true)) continue
                val pId = if (!c.isNull(idCol)) c.getLong(idCol) else continue
                val pExisting = existingMetadataMap[pId]
                val pTrashed = if (isTrashedCol != -1 && !c.isNull(isTrashedCol)) c.getInt(isTrashedCol) == 1 else false
                val pName = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "IMG_$pId" else "IMG_$pId"
                val pPath = if (pathCol != -1 && !c.isNull(pathCol)) c.getString(pathCol) ?: "" else ""
                val pRel = if (relPathCol != -1 && !c.isNull(relPathCol)) c.getString(relPathCol) ?: "" else ""
                val pBucket = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) ?: "" else ""
                if (!isSupportedMediaAsset(pMime, pName, pPath)) continue
                if (pExisting == null && (pTrashed || isExcludedSystemCachePath(pPath, pRel, pName))) continue
                val pIsSc = classifyIsScreenshot(pName, pRel, pPath, pBucket)
                val pIsManaged = pPath.contains("/glimpse", ignoreCase = true) || pRel.contains("glimpse", ignoreCase = true)
                if ((pIsSc || pIsManaged || includeNonScreenshots) && !pTrashed && pExisting?.isRecycled != true) {
                    preCountEligible++
                    if (pIsSc) {
                        screenshotPositions.add(c.position)
                    } else {
                        nonScreenshotPositions.add(c.position)
                    }
                }
            }
            val orderedPositions = ArrayList<Int>(screenshotPositions.size + nonScreenshotPositions.size).apply {
                addAll(screenshotPositions)
                addAll(nonScreenshotPositions)
            }
            val rewindOk = c.moveToPosition(-1)
            if (!rewindOk) {
                android.util.Log.w("DeviceScan", "Cursor rewind failed; using total=$total as fallback")
                preCountEligible = total
            }
            val expectedDiscoveryTotal = maxOf(preCountEligible, 1)

            var processed = 0
            var cursorRowIndex = 0
            var discoveredInScan = 0
            var analyzedInScan = 0
            val scanStartMs = System.currentTimeMillis()
            var lastUiEmitMs = 0L
            val recordAndMaybeEmit: (String, String, String, String, Boolean, Boolean, Boolean, Boolean) -> Unit = { currentName, currentPath, currentRel, currentBucket, isScreenshotItem, countAsActive, isAlreadyAnalyzed, force ->
                processed++
                if (countAsActive) {
                    discoveredInScan++
                    if (isScreenshotItem) {
                        screenshotsInScan++
                    } else {
                        nonScreenshotsInScan++
                    }
                    if (isAlreadyAnalyzed) {
                        analyzedInScan++
                    }
                }
                if (emitProgress) {
                    val nowMs = System.currentTimeMillis()
                    if (force || (nowMs - lastUiEmitMs) >= 85L || cursorRowIndex >= maxOf(orderedPositions.size, 1)) {
                        lastUiEmitMs = nowMs
                        val folderLabel = com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                            filePath = currentPath,
                            relativePath = currentRel,
                            bucketName = currentBucket
                        )
                        val externalElapsed = elapsedMillisProvider()
                        val elapsedNow = if (externalElapsed > 0L) externalElapsed else (nowMs - scanStartMs).coerceAtLeast(0L)
                        val stableTotal = maxOf(expectedDiscoveryTotal, discoveredInScan)
                        val scannedSoFar = discoveredInScan.coerceIn(0, stableTotal)
                        val (speed, etaSec) = com.example.photo.model.ScanTelemetryFormatter.computeSpeedAndEta(
                            processedCount = scannedSoFar.coerceAtLeast(processed),
                            totalCount = maxOf(stableTotal, total),
                            elapsedMs = (nowMs - scanStartMs).coerceAtLeast(1L)
                        )
                        val pendingClamped = (stableTotal - scannedSoFar).coerceAtLeast(0)
                        val unanalyzedPending = (discoveredInScan - analyzedInScan).coerceAtLeast(0)
                        val discoveryFrac = if (stableTotal > 0) {
                            (scannedSoFar.toFloat() / stableTotal.toFloat()).coerceIn(0f, 1f)
                        } else {
                            (cursorRowIndex.coerceIn(0, total).toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        }
                        val scanPhase = if (isScreenshotItem) {
                            com.example.photo.model.ScanPhase.SCANNING_SCREENSHOTS
                        } else {
                            com.example.photo.model.ScanPhase.SCANNING_NON_SCREENSHOTS
                        }
                        onProgress(
                            ScanProgressInfo(
                                state = ScanState.DISCOVERING,
                                phase = scanPhase,
                                totalDiscovered = stableTotal,
                                imagesProcessed = scannedSoFar,
                                pendingAnalysis = pendingClamped,
                                duplicateImages = duplicatesCount,
                                duplicateBytes = duplicatesBytes,
                                screenshotsCount = screenshotsInScan,
                                nonScreenshotsCount = nonScreenshotsInScan,
                                currentFileName = currentName,
                                currentFolderLabel = folderLabel,
                                discoveryFraction = discoveryFrac,
                                elapsedMillis = elapsedNow,
                                scanningSpeedImgPerSec = speed,
                                timeRemainingSeconds = etaSec,
                                pendingHashCount = pendingClamped,
                                pendingOcrCount = unanalyzedPending,
                                pendingCategoryCount = maxOf(unanalyzedPending / 3, if (discoveredInScan > 0) maxOf(discoveredInScan / 10, 1) else 0),
                                statusMessage = "$folderLabel • $currentName"
                            )
                        )
                    }
                }
            }

            // Lazily load existing fingerprints only if we actually encounter a new image
            var existingFingerprints: MutableList<Triple<Long, String?, String?>>? = null

            val useOrderedPositions = rewindOk && orderedPositions.isNotEmpty()
            var orderedIdx = 0
            while (if (useOrderedPositions) orderedIdx < orderedPositions.size else c.moveToNext()) {
                if (useOrderedPositions) {
                    if (!c.moveToPosition(orderedPositions[orderedIdx++])) continue
                }
                cursorRowIndex++
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                while (isPausedProvider()) {
                    kotlinx.coroutines.delay(300)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                }

                val id = if (!c.isNull(idCol)) c.getLong(idCol) else continue
                mediaStoreIds.add(id)
                if (id > latestMaxId) latestMaxId = id

                val isTrashedInMediaStore = if (isTrashedCol != -1 && !c.isNull(isTrashedCol)) {
                    c.getInt(isTrashedCol) == 1
                } else false

                val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "IMG_$id" else "IMG_$id"
                val path = if (pathCol != -1 && !c.isNull(pathCol)) c.getString(pathCol) ?: "" else ""
                val relPath = if (relPathCol != -1 && !c.isNull(relPathCol)) c.getString(relPathCol) ?: "" else ""
                val bucketName = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) ?: "" else ""
                val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "image/png" else "image/png"
                if (mime.startsWith("video/", ignoreCase = true) || !isSupportedMediaAsset(mime, name, path)) continue
                val existing = existingMetadataMap[id]
                if (existing == null && (isTrashedInMediaStore || isExcludedSystemCachePath(path, relPath, name))) {
                    continue
                }
                val added = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                val mod = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else added
                val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                val height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                val cursorSize = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                val size = if (cursorSize > 0L) cursorSize else resolveMediaByteSize(0L, path, uri)

                if (mod > latestMaxMod) latestMaxMod = mod

                val isScreenshot = classifyIsScreenshot(
                    displayName = name,
                    relativePath = relPath,
                    filePath = path,
                    bucketName = bucketName
                )
                val isGlimpseManaged = path.contains("/glimpse", ignoreCase = true) ||
                        relPath.contains("glimpse", ignoreCase = true)

                if (isScreenshot || isGlimpseManaged || includeNonScreenshots) {
                    if (existing != null) {
                        var queuedThisItem = false
                        if (existing.isScreenshot != isScreenshot) {
                            imageRecordDao.updateIsScreenshotFlag(id, isScreenshot)
                            modifiedCount++
                        }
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
                                queuedThisItem = true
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

                        val isFileModified = mod != existing.dateModified || (size > 0L && size != existing.sizeBytes)
                        val isThumbSignatureMismatch = existing.cachedSourceModified != mod || (size > 0L && existing.cachedSourceSize != size)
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
                            recordAndMaybeEmit(
                                name, path, relPath, bucketName, isScreenshot,
                                !isTrashedInMediaStore && !existing.isRecycled,
                                existing.analysisTimestamp != null && !queuedThisItem,
                                false
                            )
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
                                        if (!isScreenshot) {
                                            val blurRes = com.example.photo.engine.ai.BlurDetector.evaluateBitmap(bmp, isScreenshot = false)
                                            if (blurRes.sharpnessScore != null) {
                                                imageRecordDao.updateBlurScore(id, blurRes.sharpnessScore, blurRes.isBlurry)
                                            }
                                        }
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
                                queuedThisItem = true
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

                        recordAndMaybeEmit(
                            name, path, relPath, bucketName, isScreenshot,
                            !isTrashedInMediaStore && !existing.isRecycled,
                            existing.analysisTimestamp != null && !queuedThisItem,
                            false
                        )
                        continue
                    }

                    // Newly discovered image
                    var dhash: String? = null
                    var sha256: String? = null
                    var isDuplicate = false

                    try {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                            val bmp = BitmapFactory.decodeStream(stream, null, options)
                            if (bmp != null) {
                                dhash = FingerprintEngine.computeDHash(bmp)
                                if (!isScreenshot) {
                                    val blurRes = com.example.photo.engine.ai.BlurDetector.evaluateBitmap(bmp, isScreenshot = false)
                                    if (blurRes.sharpnessScore != null) {
                                        pendingBlurUpdates.add(Triple(id, blurRes.sharpnessScore, blurRes.isBlurry))
                                    }
                                }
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
                            isDuplicate = true
                            duplicatesCount++
                            duplicatesBytes += size.coerceAtLeast(0L)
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
                        isDuplicate = isDuplicate,
                        recycledAt = if (isTrashedInMediaStore) System.currentTimeMillis() else null,
                        status = "PENDING",
                        originalRelativePath = relPath.ifBlank { null },
                        originalDisplayName = name,
                        originalMimeType = mime,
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
                    recordAndMaybeEmit(name, path, relPath, bucketName, isScreenshot, !isTrashedInMediaStore, false, false)
                } else {
                    recordAndMaybeEmit(name, path, relPath, bucketName, isScreenshot, false, false, false)
                }
            }
        }

        // Full-device MediaStore.Video ingestion alongside Images (isVideo = true, isScreenshot = false)
        if (hasVideoAccess) {
            ingestMediaStoreVideosForDelta(
                existingMetadataMap = existingMetadataMap,
                mediaStoreIds = mediaStoreIds,
                discovered = discovered,
                queueDao = queueDao,
                onModified = { modifiedCount++ },
                onTrashSynced = { trashSyncedCount++ },
                onLatestMod = { mod -> if (mod > latestMaxMod) latestMaxMod = mod },
                onLatestId = { vidId -> if (vidId > latestMaxId) latestMaxId = vidId }
            )
        }

        // Batch persist new items to SQLite database
        if (discovered.isNotEmpty()) {
            imageRecordDao.insertBatch(discovered)
        }
        if (pendingBlurUpdates.isNotEmpty()) {
            for ((imgId, score, blurry) in pendingBlurUpdates) {
                imageRecordDao.updateBlurScore(imgId, score, blurry)
            }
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

        // Reconcile duplicate flags & visually similar clusters across active library whenever inventory changed
        if (emitProgress) {
            val activeTotalNow = maxOf(imageRecordDao.getActiveExistingIds().size, discovered.size)
            onProgress(
                ScanProgressInfo(
                    state = ScanState.DISCOVERING,
                    phase = com.example.photo.model.ScanPhase.INDEXING,
                    totalDiscovered = activeTotalNow,
                    imagesProcessed = activeTotalNow,
                    pendingAnalysis = 0,
                    duplicateImages = duplicatesCount,
                    duplicateBytes = duplicatesBytes,
                    discoveryFraction = 1.0f,
                    elapsedMillis = elapsedMillisProvider(),
                    statusMessage = "Checking duplicates & library integrity..."
                )
            )
        }
        val reconciledDuplicatesCount = if (discovered.isNotEmpty() || modifiedCount > 0 || removedIds.isNotEmpty() || trashSyncedCount > 0) {
            val dupCount = imageRecordDao.reconcileDuplicateFlags()
            try {
                SimilarityGroupingEngine.reconcile(imageRecordDao, semanticEmbeddingDao)
            } catch (_: Throwable) {}
            dupCount
        } else {
            imageRecordDao.getDuplicateCount()
        }
        duplicatesCount = maxOf(duplicatesCount, reconciledDuplicatesCount)
        duplicatesBytes = maxOf(
            duplicatesBytes,
            runCatching { imageRecordDao.getDuplicateTotalBytes() }.getOrDefault(0L)
        )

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
            if (totalActiveCount == 0) {
                onProgress(
                    ScanProgressInfo(
                        state = ScanState.NO_IMAGES_FOUND,
                        totalDiscovered = 0,
                        elapsedMillis = elapsedMillisProvider(),
                        statusMessage = "No images found in device storage"
                    )
                )
            } else if (emitCompletionState) {
                val pending = maxOf(
                    queueItemsToEnqueue.size,
                    queueDao?.getQueueCounts()?.activeCount ?: 0
                ).coerceIn(0, totalActiveCount)
                onProgress(
                    ScanProgressInfo(
                        state = ScanState.COMPLETED,
                        totalDiscovered = totalActiveCount,
                        imagesProcessed = (totalActiveCount - pending).coerceIn(0, totalActiveCount),
                        pendingAnalysis = pending,
                        duplicateImages = duplicatesCount,
                        duplicateBytes = duplicatesBytes,
                        elapsedMillis = elapsedMillisProvider(),
                        statusMessage = "Ingestion complete (${discovered.size} new, $modifiedCount modified, $duplicatesCount duplicates)",
                        lastCompletedTimestampMs = System.currentTimeMillis()
                    )
                )
            } else {
                val pending = maxOf(
                    queueItemsToEnqueue.size,
                    queueDao?.getQueueCounts()?.activeCount ?: 0
                ).coerceIn(0, totalActiveCount)
                onProgress(
                    ScanProgressInfo(
                        state = ScanState.DISCOVERING,
                        phase = com.example.photo.model.ScanPhase.INDEXING,
                        totalDiscovered = totalActiveCount,
                        imagesProcessed = (totalActiveCount - pending).coerceIn(0, totalActiveCount),
                        pendingAnalysis = pending,
                        duplicateImages = duplicatesCount,
                        duplicateBytes = duplicatesBytes,
                        screenshotsCount = screenshotsInScan,
                        nonScreenshotsCount = nonScreenshotsInScan,
                        discoveryFraction = 1.0f,
                        elapsedMillis = elapsedMillisProvider(),
                        statusMessage = "Discovery complete ($totalActiveCount items) • Preparing AI analysis..."
                    )
                )
            }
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
        includeNonScreenshots: Boolean = true,
        excludedFolders: Set<String> = emptySet(),
        onProgress: ((ScanProgressInfo) -> Unit)? = null
    ): List<ImageEntity> = ingestImages(incremental = incremental, includeNonScreenshots = includeNonScreenshots) { progress ->
        onProgress?.invoke(progress)
    }

    private fun ingestMediaStoreVideosForDelta(
        existingMetadataMap: Map<Long, ExistingImageMeta>,
        mediaStoreIds: MutableSet<Long>,
        discovered: MutableList<ImageEntity>,
        queueDao: QueueAndCheckpointDao?,
        onModified: () -> Unit,
        onTrashSynced: () -> Unit,
        onLatestMod: (Long) -> Unit,
        onLatestId: (Long) -> Unit
    ) {
        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
            projectionList.add(MediaStore.MediaColumns.IS_PENDING)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.MediaColumns.IS_TRASHED)
        }
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else null
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = android.os.Bundle().apply {
                    if (selection != null) {
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    }
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                }
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projectionList.toTypedArray(),
                    queryArgs,
                    null
                )
            } else {
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projectionList.toTypedArray(),
                    selection,
                    null,
                    sortOrder
                )
            }
        } catch (_: Exception) {
            null
        } ?: return

        cursor.use { c ->
            val idCol = c.getColumnIndex(MediaStore.Video.Media._ID)
            if (idCol == -1) return
            val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val pathCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
            val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1
            val bucketIdCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val addedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val modCol = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            } else -1
            val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
            } else -1

            while (c.moveToNext()) {
                if (pendingCol != -1 && !c.isNull(pendingCol) && c.getInt(pendingCol) != 0) continue
                val id = if (!c.isNull(idCol)) c.getLong(idCol) else continue
                mediaStoreIds.add(id)
                onLatestId(id)

                val isTrashed = trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1
                val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "VID_$id" else "VID_$id"
                val path = if (pathCol != -1 && !c.isNull(pathCol)) c.getString(pathCol) ?: "" else ""
                val relPath = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol) ?: "" else ""
                val bucketName = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) ?: "" else ""
                val bucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "video/mp4" else "video/mp4"
                val added = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                val mod = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else added
                val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                val height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val rawVidSize = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                val size = if (rawVidSize > 0L) rawVidSize else resolveMediaByteSize(0L, path, uri)
                val durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L
                onLatestMod(mod)

                val existing = existingMetadataMap[id]
                if (existing == null && (isTrashed || isExcludedSystemCachePath(path, relPath, name))) {
                    continue
                }

                if (existing != null) {
                    if (existing.isScreenshot) {
                        imageRecordDao.updateIsScreenshotFlag(id, false)
                        onModified()
                    }
                    if (isTrashed && !existing.isRecycled) {
                        imageRecordDao.moveToRecycleBin(setOf(id))
                        queueDao?.markSkipped(id, "Moved to Recycle Bin")
                        onTrashSynced()
                    } else if (!isTrashed && existing.isRecycled) {
                        imageRecordDao.restoreFromRecycleBin(setOf(id))
                        onTrashSynced()
                    }
                    if (mod != existing.dateModified || size != existing.sizeBytes) {
                        imageRecordDao.updateMetadata(id, mod, size, width, height)
                        onModified()
                    }
                    continue
                }

                val resolvedBucketName = bucketName.ifBlank {
                    java.io.File(path).parentFile?.name ?: "Videos"
                }
                val resolvedBucketId = bucketId?.takeIf { it.isNotBlank() }
                    ?: resolvedBucketName.lowercase(java.util.Locale.ROOT)
                discovered.add(
                    ImageEntity(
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
                        sha256Hash = null,
                        dhash = null,
                        isScreenshot = false,
                        isFavorite = false,
                        isRecycled = isTrashed,
                        isDuplicate = false,
                        recycledAt = if (isTrashed) System.currentTimeMillis() else null,
                        status = "ANALYZED",
                        originalRelativePath = relPath.ifBlank { null },
                        originalDisplayName = name,
                        originalMimeType = mime,
                        isVideo = true,
                        durationMs = durationMs,
                        bucketId = resolvedBucketId,
                        bucketName = resolvedBucketName
                    )
                )
            }
        }
    }
}
