package com.example.photo.engine.storage

import android.content.Context
import android.database.ContentObserver
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PermissionManager
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bidirectional System Recycle Bin & Ghost Metadata Reconciler:
 * - Listens to external edits (Vivo Albums / Gallery, Files by Google, OS auto-expiry) via
 *   `ContentObserver(notifyForDescendants = true)` on Images & Video `EXTERNAL_CONTENT_URI` + `ON_RESUME`.
 * - Hard-deletes orphaned SQLite metadata rows & Coil/Thumbnail caches when items are permanently deleted externally.
 * - Automatically restores local rows when trashed items are restored in external gallery apps.
 * - Publishes exact system-wide trashed item list (`IS_TRASHED = 1`, all owners).
 */
class TrashSyncReconciler(
    context: Context,
    private val db: SQLiteDatabase,
    private val imageRecordDao: ImageRecordDao,
    private val onReconciled: suspend (systemTrashItems: List<ScreenshotItem>, dbMutated: Boolean) -> Unit
) {
    private val appContext = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reconcileMutex = Mutex()

    @Volatile
    private var debounceJob: Job? = null

    @Volatile
    private var isObserverRegistered = false

    private val mediaStoreObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleDebouncedReconcile()
        }
    }

    fun startObserving() {
        if (!isObserverRegistered) {
            runCatching {
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaStoreObserver
                )
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaStoreObserver
                )
                isObserverRegistered = true
            }
        }
    }

    fun stopObserving() {
        debounceJob?.cancel()
        if (isObserverRegistered) {
            runCatching { appContext.contentResolver.unregisterContentObserver(mediaStoreObserver) }
            isObserverRegistered = false
        }
    }

    fun scheduleDebouncedReconcile() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(OBSERVER_DEBOUNCE_MS)
            reconcileNow("content_observer")
        }
    }

    suspend fun reconcileNow(reason: String = "manual"): List<ScreenshotItem> = reconcileMutex.withLock {
        if (!PermissionManager.hasMediaReadAccess(appContext) && !PermissionManager.hasVideoReadAccess(appContext)) {
            return@withLock emptyList()
        }

        val liveState = SystemTrashRepository.queryLiveMediaStoreState(appContext)
        var mutated = false

        // Safety guard: never purge DB rows if MediaStore query returned completely empty on transient unmount
        if (liveState.allLiveIds.isNotEmpty()) {
            val allDbMeta = runCatching { imageRecordDao.getExistingMetadataMap() }.getOrDefault(emptyMap())
            val localActiveIds = HashSet<Long>()
            val localRecycledIds = HashSet<Long>()
            val vaultIds = HashSet<Long>()
            allDbMeta.values.forEach { row ->
                when {
                    row.isHidden && row.uriString.startsWith("file://") -> vaultIds += row.id
                    row.isRecycled -> localRecycledIds += row.id
                    else -> localActiveIds += row.id
                }
            }

            val plan = SystemTrashRepository.computeReconciliationPlan(
                localActiveIds = localActiveIds,
                localRecycledIds = localRecycledIds,
                localHiddenOrVaultIds = vaultIds,
                liveAllIds = liveState.allLiveIds,
                liveActiveIds = liveState.activeIds,
                liveTrashedIds = liveState.trashedIds
            )

            if (plan.orphanedIdsToPurge.isNotEmpty()) {
                purgeGhostMetadataAndCaches(appContext, db, imageRecordDao, plan.orphanedIdsToPurge)
                mutated = true
            }
            if (plan.externallyTrashedIds.isNotEmpty()) {
                runCatching { imageRecordDao.moveToRecycleBin(plan.externallyTrashedIds) }
                mutated = true
            }
            if (plan.externallyRestoredIds.isNotEmpty()) {
                runCatching { imageRecordDao.restoreFromRecycleBin(plan.externallyRestoredIds) }
                mutated = true
            }
        }

        val systemTrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            SystemTrashRepository.loadSystemTrashedMedia(appContext)
        } else {
            runCatching { imageRecordDao.getAllRecycledImages() }.getOrDefault(emptyList())
        }

        onReconciled(systemTrash, mutated)
        systemTrash
    }

    companion object {
        private const val OBSERVER_DEBOUNCE_MS = 280L

        /**
         * Hard-deletes permanently removed media IDs from ALL SQLite intelligence, OCR, Face,
         * Places, Category, and Queue tables and evicts thumbnail + Coil caches immediately.
         */
        @OptIn(coil.annotation.ExperimentalCoilApi::class)
        fun purgeGhostMetadataAndCaches(
            context: Context,
            db: SQLiteDatabase?,
            imageRecordDao: ImageRecordDao,
            idsToPurge: Set<Long>
        ) {
            if (idsToPurge.isEmpty()) return
            runCatching { imageRecordDao.permanentlyDelete(idsToPurge) }

            val relatedTablesByImageId = listOf(
                "ocr_data" to "image_id",
                "image_categories" to "image_id",
                "image_collections" to "image_id",
                "analysis_metadata" to "image_id",
                "embeddings" to "image_id",
                "image_semantic_embeddings" to "image_id",
                "image_people" to "image_id",
                "face_review_suggestions" to "image_id",
                "rejected_matches" to "image_id",
                "moment_images" to "image_id",
                "processing_queue" to "image_id",
                "smart_folder_items" to "image_id",
                "media_locations" to "media_id"
            )
            if (db != null) {
                runCatching {
                    db.beginTransaction()
                    try {
                        idsToPurge.chunked(200).forEach { chunk ->
                            val placeholders = chunk.joinToString(",") { "?" }
                            val args = chunk.map { it.toString() }.toTypedArray()
                            relatedTablesByImageId.forEach { (table, col) ->
                                runCatching {
                                    db.delete(table, "$col IN ($placeholders)", args)
                                }
                            }
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
            }

            runCatching {
                ThumbnailCacheManager.getInstance(context).onImagesDeleted(idsToPurge)
            }
            runCatching {
                val loader = AppImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
    }
}
