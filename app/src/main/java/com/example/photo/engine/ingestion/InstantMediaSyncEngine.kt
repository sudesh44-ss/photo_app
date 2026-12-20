package com.example.photo.engine.ingestion

import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.data.MediaRepository
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.QueueItem
import com.example.photo.engine.db.dao.QueuePriority
import com.example.photo.engine.db.dao.QueueState
import com.example.photo.engine.performance.AutoIndexWorker
import com.example.photo.util.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class FastPathSyncEvent(
    val syncGeneration: Long,
    val upsertedCount: Int = 0,
    val modifiedCount: Int = 0,
    val refreshFolders: Boolean = true,
    val refreshVideos: Boolean = false,
    val isResumeSweep: Boolean = false,
    val needsBackgroundReconcile: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class FastPathBucketDelta(
    val bucketId: String,
    val bucketName: String,
    val relativePath: String?,
    val addedId: Long,
    val addedUri: Uri,
    val addedFilePath: String,
    val addedDateMs: Long
)

/**
 * Pure scheduling/emission policy guards for app-resume sync sweeps so returning from Recents or
 * other apps preserves active UI state & scroll positions when zero MediaStore items changed.
 */
object InstantMediaSyncPolicy {
    const val RESUME_SWEEP_COOLDOWN_MS = 60_000L

    fun shouldRunResumeSweep(
        nowMs: Long,
        lastSweepMs: Long,
        cooldownMs: Long = RESUME_SWEEP_COOLDOWN_MS
    ): Boolean {
        if (lastSweepMs <= 0L) return true
        return (nowMs - lastSweepMs) >= cooldownMs
    }

    fun shouldEmitSyncEvent(
        upsertedCount: Int,
        modifiedCount: Int,
        syncVideosRequested: Boolean,
        isResumeSweep: Boolean
    ): Boolean {
        if (upsertedCount > 0 || modifiedCount > 0) return true
        // Resume sweeps with 0 changed files must NOT broadcast a reload event to screens.
        if (isResumeSweep) return false
        return syncVideosRequested
    }
}

/**
 * Application-scoped dual-trigger MediaStore observer (`Images` + `Video`) and `ProcessLifecycleOwner`
 * `ON_RESUME` delta ingestion engine.
 *
 * Designed for `< 150ms` UI freshness without thermal/CPU overhead:
 * 1. Coalesces Android `IS_PENDING` (`1 -> 0`) write bursts with a trailing [TRAILING_MICRO_DEBOUNCE_MS] (120ms) window.
 * 2. Performs a lightweight indexed query (`DATE_ADDED >= lookback` OR `DATE_MODIFIED >= lookback`) skipping
 *    unfinalized `IS_PENDING = 1` files.
 * 3. Immediately upserts lightweight metadata into SQLite and emits [syncEvents] + reloads active flows
 *    BEFORE dispatching heavy background OCR / Face / CLIP indexing via [AutoIndexWorker].
 */
object InstantMediaSyncEngine : DefaultLifecycleObserver {

    const val TRAILING_MICRO_DEBOUNCE_MS = 120L
    const val RESUME_LOOKBACK_SLACK_SECONDS = 5L
    private const val COLD_START_FALLBACK_WINDOW_SECONDS = 300L

    private val attached = AtomicBoolean(false)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val scheduleLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var debounceJob: Job? = null

    @Volatile
    private var pendingImageSync = false

    @Volatile
    private var pendingVideoSync = false

    @Volatile
    private var pendingResumeSweep = false

    private val highWaterMarkSeconds = AtomicLong(0L)
    private val syncGeneration = AtomicLong(0L)
    private val lastResumeSweepAtMs = AtomicLong(0L)

    @Volatile
    private var lastObservedMediaStoreImageCount: Int = -1

    private val _syncVersion = MutableStateFlow(0L)
    val syncVersion: StateFlow<Long> = _syncVersion.asStateFlow()

    private val _syncEvents = MutableSharedFlow<FastPathSyncEvent>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val syncEvents: SharedFlow<FastPathSyncEvent> = _syncEvents.asSharedFlow()

    private var imageObserver: ContentObserver? = null
    private var videoObserver: ContentObserver? = null

    fun attach(application: Application) {
        if (!attached.compareAndSet(false, true)) return
        val ctx = application.applicationContext ?: application
        appContext = ctx

        try {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        } catch (_: Throwable) {
            // Safe no-op in isolated JVM test environments without main looper
        }

        try {
            val resolver = ctx.contentResolver
            val imgObs = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    requestSync(
                        debounceMs = TRAILING_MICRO_DEBOUNCE_MS,
                        isVideo = false,
                        isResumeSweep = false
                    )
                }
            }
            val vidObs = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    requestSync(
                        debounceMs = TRAILING_MICRO_DEBOUNCE_MS,
                        isVideo = true,
                        isResumeSweep = false
                    )
                }
            }
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                imgObs
            )
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                vidObs
            )
            imageObserver = imgObs
            videoObserver = vidObs
        } catch (_: Throwable) {
            // Safe no-op if resolver unavailable during unit tests
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        requestResumeSweepIfDue()
    }

    fun requestResumeSweepIfDue(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (appContext == null) return false
        val previous = lastResumeSweepAtMs.get()
        if (!InstantMediaSyncPolicy.shouldRunResumeSweep(nowMs, previous)) {
            return false
        }
        if (!lastResumeSweepAtMs.compareAndSet(previous, nowMs)) {
            return false
        }
        requestSync(
            debounceMs = 0L,
            isVideo = true,
            isResumeSweep = true
        )
        return true
    }

    fun requestSync(
        debounceMs: Long = TRAILING_MICRO_DEBOUNCE_MS,
        isVideo: Boolean = false,
        isResumeSweep: Boolean = false
    ) {
        if (appContext == null) return
        synchronized(scheduleLock) {
            if (isVideo) {
                pendingVideoSync = true
            } else {
                pendingImageSync = true
            }
            if (isResumeSweep) {
                pendingImageSync = true
                pendingVideoSync = true
                pendingResumeSweep = true
            }

            debounceJob?.cancel()
            debounceJob = syncScope.launch {
                if (debounceMs > 0L) {
                    delay(debounceMs)
                }
                val runImages: Boolean
                val runVideos: Boolean
                val resumeSweep: Boolean
                synchronized(scheduleLock) {
                    runImages = pendingImageSync
                    runVideos = pendingVideoSync
                    resumeSweep = pendingResumeSweep
                    pendingImageSync = false
                    pendingVideoSync = false
                    pendingResumeSweep = false
                }
                executeFastPathSync(
                    syncImages = runImages,
                    syncVideos = runVideos,
                    isResumeSweep = resumeSweep
                )
            }
        }
    }

    private suspend fun executeFastPathSync(
        syncImages: Boolean,
        syncVideos: Boolean,
        isResumeSweep: Boolean
    ) {
        val ctx = appContext ?: return
        val hasImages = PermissionManager.hasMediaReadAccess(ctx)
        val hasVideos = PermissionManager.hasVideoReadAccess(ctx)
        if (!hasImages && !hasVideos) return

        syncMutex.withLock {
            val repo = runCatching { MediaRepository.getInstance(ctx) }.getOrNull() ?: return@withLock
            var upsertedCount = 0
            var modifiedCount = 0
            var needsBackgroundReconcile = false

            if (syncImages && hasImages) {
                try {
                    if (highWaterMarkSeconds.get() == 0L) {
                        val seededMaxMs = repo.items.value.maxOfOrNull { maxOf(it.dateAdded, it.dateModified) } ?: 0L
                        if (seededMaxMs > 0L) {
                            highWaterMarkSeconds.set(seededMaxMs / 1000L)
                        }
                    }

                    val existingMeta = repo.imageRecordDao.getExistingMetadataMap()
                    val lookbackSec = computeDeltaLookbackEpochSeconds(
                        highWaterMarkSeconds = highWaterMarkSeconds.get(),
                        fallbackNowMs = System.currentTimeMillis()
                    )

                    val queryColumns = buildList {
                        add(MediaStore.Images.Media._ID)
                        add(MediaStore.Images.Media.DISPLAY_NAME)
                        add(MediaStore.Images.Media.DATA)
                        add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                        add(MediaStore.Images.Media.MIME_TYPE)
                        add(MediaStore.Images.Media.DATE_ADDED)
                        add(MediaStore.Images.Media.DATE_MODIFIED)
                        add(MediaStore.Images.Media.WIDTH)
                        add(MediaStore.Images.Media.HEIGHT)
                        add(MediaStore.Images.Media.SIZE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.Images.Media.RELATIVE_PATH)
                            add(MediaStore.MediaColumns.IS_PENDING)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            add(MediaStore.MediaColumns.IS_TRASHED)
                        }
                    }.toTypedArray()

                    val selection = buildString {
                        append("(${MediaStore.Images.Media.DATE_ADDED} >= ? OR ${MediaStore.Images.Media.DATE_MODIFIED} >= ?)")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
                        }
                    }
                    val selectionArgs = arrayOf(lookbackSec.toString(), lookbackSec.toString())
                    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

                    val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val args = Bundle().apply {
                            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                            putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                        }
                        runCatching {
                            ctx.contentResolver.query(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                queryColumns,
                                args,
                                null
                            )
                        }.getOrNull() ?: ctx.contentResolver.query(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            queryColumns,
                            selection,
                            selectionArgs,
                            sortOrder
                        )
                    } else {
                        ctx.contentResolver.query(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            queryColumns,
                            selection,
                            selectionArgs,
                            sortOrder
                        )
                    }

                    val newEntities = mutableListOf<ImageEntity>()
                    val queueItems = mutableListOf<QueueItem>()
                    var maxObservedSec = highWaterMarkSeconds.get()

                    cursor?.use { c ->
                        val idCol = c.getColumnIndex(MediaStore.Images.Media._ID)
                        val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                        val pathCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
                        val bucketCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                        val mimeCol = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                        val addedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                        val modCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                        val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                        val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                        val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                        val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                        } else -1
                        val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                        } else -1
                        val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                        } else -1

                        while (idCol != -1 && c.moveToNext()) {
                            if (pendingCol != -1 && !c.isNull(pendingCol)) {
                                if (shouldSkipPendingRow(c.getInt(pendingCol))) continue
                            }

                            val id = if (!c.isNull(idCol)) c.getLong(idCol) else continue
                            val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "image/jpeg" else "image/jpeg"
                            if (mime.startsWith("video/", ignoreCase = true)) continue

                            val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "IMG_$id" else "IMG_$id"
                            val path = if (pathCol != -1 && !c.isNull(pathCol)) c.getString(pathCol) ?: "" else ""
                            val relPath = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol) ?: "" else ""
                            val sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                            val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                            if (!ImageIngestionEngine.isSupportedMediaAsset(mime, name, path) || (sizeBytes <= 0L && width <= 0)) {
                                continue
                            }
                            val bucketName = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) ?: "" else ""
                            val addedSec = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) else 0L
                            val modSec = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) else addedSec
                            if (addedSec > maxObservedSec) maxObservedSec = addedSec
                            if (modSec > maxObservedSec) maxObservedSec = modSec

                            val isTrashed = trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1
                            val existing = existingMeta[id]
                            if (existing == null && (isTrashed || ImageIngestionEngine.isExcludedSystemCachePath(path, relPath, name))) {
                                continue
                            }

                            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            val isScreenshot = ImageIngestionEngine.classifyIsScreenshot(
                                displayName = name,
                                relativePath = relPath,
                                filePath = path,
                                bucketName = bucketName
                            )
                            val height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0

                            if (existing == null) {
                                newEntities.add(
                                    ImageEntity(
                                        id = id,
                                        uriString = uri.toString(),
                                        filePath = path,
                                        filename = name,
                                        mimeType = mime,
                                        sizeBytes = sizeBytes,
                                        width = width,
                                        height = height,
                                        dateAdded = addedSec * 1000L,
                                        dateModified = modSec * 1000L,
                                        sha256Hash = null,
                                        dhash = null,
                                        isScreenshot = isScreenshot,
                                        isFavorite = false,
                                        isRecycled = false,
                                        isDuplicate = false,
                                        status = "PENDING",
                                        originalRelativePath = relPath.ifBlank { null },
                                        originalDisplayName = name,
                                        originalMimeType = mime,
                                        thumbnailPath = null,
                                        cachedSourceModified = 0L,
                                        cachedSourceSize = 0L
                                    )
                                )
                                queueItems.add(
                                    QueueItem(
                                        imageId = id,
                                        uriString = uri.toString(),
                                        priority = QueuePriority.HIGH,
                                        state = QueueState.PENDING
                                    )
                                )
                            } else {
                                if (existing.isScreenshot != isScreenshot) {
                                    repo.imageRecordDao.updateIsScreenshotFlag(id, isScreenshot)
                                    modifiedCount++
                                }
                                if (isTrashed && !existing.isRecycled) {
                                    repo.imageRecordDao.moveToRecycleBin(setOf(id))
                                    repo.queueDao.markSkipped(id, "Moved to Recycle Bin")
                                    modifiedCount++
                                } else if (!isTrashed && existing.isRecycled) {
                                    repo.imageRecordDao.restoreFromRecycleBin(setOf(id))
                                    modifiedCount++
                                }
                            }
                        }
                    }

                    if (newEntities.isNotEmpty()) {
                        repo.imageRecordDao.insertBatch(newEntities)
                        repo.queueDao.enqueueBatch(queueItems)
                        upsertedCount += newEntities.size
                    }
                    if (maxObservedSec > highWaterMarkSeconds.get()) {
                        highWaterMarkSeconds.set(maxObservedSec)
                    }

                    val currentStoreCount = queryCurrentMediaStoreImageCount(ctx)
                    val prevStoreCount = lastObservedMediaStoreImageCount
                    if (currentStoreCount >= 0) {
                        lastObservedMediaStoreImageCount = currentStoreCount
                        if (prevStoreCount in (currentStoreCount + 1)..Int.MAX_VALUE) {
                            modifiedCount++
                            needsBackgroundReconcile = true
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            if (syncVideos && hasVideos) {
                try {
                    val existingMeta = repo.imageRecordDao.getExistingMetadataMap()
                    val lookbackSec = computeDeltaLookbackEpochSeconds(
                        highWaterMarkSeconds = highWaterMarkSeconds.get(),
                        fallbackNowMs = System.currentTimeMillis()
                    )
                    val videoColumns = buildList {
                        add(MediaStore.Video.Media._ID)
                        add(MediaStore.Video.Media.DISPLAY_NAME)
                        add(MediaStore.Video.Media.DATA)
                        add(MediaStore.Video.Media.BUCKET_ID)
                        add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                        add(MediaStore.Video.Media.MIME_TYPE)
                        add(MediaStore.Video.Media.DATE_ADDED)
                        add(MediaStore.Video.Media.DATE_MODIFIED)
                        add(MediaStore.Video.Media.WIDTH)
                        add(MediaStore.Video.Media.HEIGHT)
                        add(MediaStore.Video.Media.SIZE)
                        add(MediaStore.Video.Media.DURATION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.Video.Media.RELATIVE_PATH)
                            add(MediaStore.MediaColumns.IS_PENDING)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            add(MediaStore.MediaColumns.IS_TRASHED)
                        }
                    }.toTypedArray()

                    val selection = buildString {
                        append("(${MediaStore.Video.Media.DATE_ADDED} >= ? OR ${MediaStore.Video.Media.DATE_MODIFIED} >= ?)")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
                        }
                    }
                    val selectionArgs = arrayOf(lookbackSec.toString(), lookbackSec.toString())
                    val vCursor = ctx.contentResolver.query(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        videoColumns,
                        selection,
                        selectionArgs,
                        "${MediaStore.Video.Media.DATE_ADDED} DESC"
                    )
                    val newVideoEntities = mutableListOf<ImageEntity>()
                    var maxObservedSec = highWaterMarkSeconds.get()
                    vCursor?.use { c ->
                        val idCol = c.getColumnIndex(MediaStore.Video.Media._ID)
                        val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                        val pathCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
                        val bucketIdCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                        val bucketCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                        val mimeCol = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                        val addedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                        val modCol = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                        val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                        val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                        val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                        val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                        val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                        } else -1
                        val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                        } else -1
                        val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                        } else -1

                        while (idCol != -1 && c.moveToNext()) {
                            if (pendingCol != -1 && !c.isNull(pendingCol) && shouldSkipPendingRow(c.getInt(pendingCol))) {
                                continue
                            }
                            val id = if (!c.isNull(idCol)) c.getLong(idCol) else continue
                            val isTrashed = trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1
                            val existing = existingMeta[id]
                            if (existing != null) {
                                if (isTrashed && !existing.isRecycled) {
                                    repo.imageRecordDao.moveToRecycleBin(setOf(id))
                                    modifiedCount++
                                } else if (!isTrashed && existing.isRecycled) {
                                    repo.imageRecordDao.restoreFromRecycleBin(setOf(id))
                                    modifiedCount++
                                }
                                continue
                            }

                            val name = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "VID_$id" else "VID_$id"
                            val path = if (pathCol != -1 && !c.isNull(pathCol)) c.getString(pathCol) ?: "" else ""
                            val relPath = if (relCol != -1 && !c.isNull(relCol)) c.getString(relCol) ?: "" else ""
                            if (isTrashed || ImageIngestionEngine.isExcludedSystemCachePath(path, relPath, name)) {
                                continue
                            }

                            val bucketName = if (bucketCol != -1 && !c.isNull(bucketCol)) c.getString(bucketCol) ?: "" else ""
                            val resolvedBucketName = bucketName.ifBlank { java.io.File(path).parentFile?.name ?: "Videos" }
                            val rawBucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                            val resolvedBucketId = rawBucketId?.takeIf { it.isNotBlank() } ?: resolvedBucketName.lowercase(Locale.ROOT)
                            val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "video/mp4" else "video/mp4"
                            val addedSec = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) else 0L
                            val modSec = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) else addedSec
                            if (addedSec > maxObservedSec) maxObservedSec = addedSec
                            if (modSec > maxObservedSec) maxObservedSec = modSec
                            val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                            val height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0
                            val sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                            val durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L
                            val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                            newVideoEntities.add(
                                ImageEntity(
                                    id = id,
                                    uriString = uri.toString(),
                                    filePath = path,
                                    filename = name,
                                    mimeType = mime,
                                    sizeBytes = sizeBytes,
                                    width = width,
                                    height = height,
                                    dateAdded = addedSec * 1000L,
                                    dateModified = modSec * 1000L,
                                    isScreenshot = false,
                                    isVideo = true,
                                    durationMs = durationMs,
                                    bucketId = resolvedBucketId,
                                    bucketName = resolvedBucketName,
                                    status = "ANALYZED",
                                    originalRelativePath = relPath.ifBlank { null },
                                    originalDisplayName = name,
                                    originalMimeType = mime
                                )
                            )
                        }
                    }
                    if (newVideoEntities.isNotEmpty()) {
                        repo.imageRecordDao.insertBatch(newVideoEntities)
                        upsertedCount += newVideoEntities.size
                        MediaDownloadObserver.enqueuePrefetchForNewVideos(ctx, newVideoEntities)
                    }
                    if (maxObservedSec > highWaterMarkSeconds.get()) {
                        highWaterMarkSeconds.set(maxObservedSec)
                    }
                } catch (_: Throwable) {
                }
            }

            if (upsertedCount > 0 || modifiedCount > 0) {
                repo.reloadItemsAndRecycleBin()
            }

            if (InstantMediaSyncPolicy.shouldEmitSyncEvent(
                    upsertedCount = upsertedCount,
                    modifiedCount = modifiedCount,
                    syncVideosRequested = syncVideos,
                    isResumeSweep = isResumeSweep
                )
            ) {
                val gen = syncGeneration.incrementAndGet()
                _syncVersion.value = gen
                _syncEvents.tryEmit(
                    FastPathSyncEvent(
                        syncGeneration = gen,
                        upsertedCount = upsertedCount,
                        modifiedCount = modifiedCount,
                        refreshFolders = syncImages || syncVideos || isResumeSweep,
                        refreshVideos = syncVideos || isResumeSweep,
                        isResumeSweep = isResumeSweep,
                        needsBackgroundReconcile = needsBackgroundReconcile
                    )
                )
            }

            if (upsertedCount > 0) {
                runCatching {
                    AutoIndexWorker.scheduleContentTrigger(
                        context = ctx,
                        policy = androidx.work.ExistingWorkPolicy.REPLACE
                    )
                }
            }
        }
    }

    private fun queryCurrentMediaStoreImageCount(context: Context): Int {
        return try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                null,
                null,
                null
            )?.use { it.count } ?: -1
        } catch (_: Throwable) {
            -1
        }
    }

    /**
     * Pure helper: calculates the MediaStore delta query lower bound in epoch seconds, applying a
     * 5-second lookback slack so late-flushed `IS_PENDING = 0` or `DATE_MODIFIED` bumps are never missed.
     */
    fun computeDeltaLookbackEpochSeconds(
        highWaterMarkSeconds: Long,
        fallbackNowMs: Long
    ): Long {
        return if (highWaterMarkSeconds > 0L) {
            (highWaterMarkSeconds - RESUME_LOOKBACK_SLACK_SECONDS).coerceAtLeast(0L)
        } else {
            ((fallbackNowMs / 1000L) - COLD_START_FALLBACK_WINDOW_SECONDS).coerceAtLeast(0L)
        }
    }

    /**
     * Pure helper: Android Camera & Downloader apps write `IS_PENDING = 1` first, then finalize to `0`.
     * Skipping `IS_PENDING != 0` avoids indexing half-written files while letting the trailing `120ms`
     * debounce window pick up the `1 -> 0` finalization commit cleanly.
     */
    fun shouldSkipPendingRow(isPendingValue: Int): Boolean = isPendingValue != 0

    /**
     * Pure helper: optimistically merges newly captured/downloaded folder deltas into an existing
     * `DeviceFolderBucket` list (bumping item count & promoting latest cover thumbnail) and re-sorts
     * cleanly before full MediaStore bucket verification completes.
     */
    fun applyFastPathFolderDeltas(
        current: List<DeviceFolderBucket>,
        deltas: List<FastPathBucketDelta>
    ): List<DeviceFolderBucket> {
        if (deltas.isEmpty()) return current
        val byKey = LinkedHashMap<String, DeviceFolderBucket>(current.size + deltas.size)
        for (bucket in current) {
            byKey[bucket.bucketId] = bucket
        }

        for (delta in deltas) {
            val normalizedKey = delta.bucketId.ifBlank { delta.bucketName.lowercase(Locale.ROOT) }
            val existing = byKey[normalizedKey]
                ?: byKey.values.firstOrNull { it.name.equals(delta.bucketName, ignoreCase = true) }

            if (existing == null) {
                byKey[normalizedKey] = DeviceFolderBucket(
                    bucketId = normalizedKey,
                    name = delta.bucketName,
                    relativePath = delta.relativePath,
                    coverUri = delta.addedUri,
                    coverId = delta.addedId,
                    coverFilePath = delta.addedFilePath,
                    itemCount = 1,
                    latestDateAdded = delta.addedDateMs
                )
            } else if (existing.coverId != delta.addedId) {
                val promoteCover = delta.addedDateMs >= existing.latestDateAdded
                byKey[existing.bucketId] = existing.copy(
                    itemCount = existing.itemCount + 1,
                    latestDateAdded = maxOf(existing.latestDateAdded, delta.addedDateMs),
                    coverUri = if (promoteCover) delta.addedUri else existing.coverUri,
                    coverId = if (promoteCover) delta.addedId else existing.coverId,
                    coverFilePath = if (promoteCover) delta.addedFilePath else existing.coverFilePath
                )
            }
        }

        return byKey.values.sortedWith(
            compareByDescending<DeviceFolderBucket> { it.itemCount }
                .thenByDescending { it.latestDateAdded }
        )
    }
}
