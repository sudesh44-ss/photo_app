package com.example.photo.engine.storage

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.Keep
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Keep
data class LiveMediaStoreTrashState(
    val allLiveIds: Set<Long>,
    val activeIds: Set<Long>,
    val trashedIds: Set<Long>
)

@Keep
data class TrashReconciliationPlan(
    val orphanedIdsToPurge: Set<Long>,
    val externallyTrashedIds: Set<Long>,
    val externallyRestoredIds: Set<Long>
) {
    val hasChanges: Boolean
        get() = orphanedIdsToPurge.isNotEmpty() ||
            externallyTrashedIds.isNotEmpty() ||
            externallyRestoredIds.isNotEmpty()
}

/**
 * Queries system-wide `MediaStore` trashed items across ALL apps (OEM Vivo Gallery,
 * Files by Google, Glimpse, Camera) using `QUERY_ARG_MATCH_TRASHED = MATCH_ONLY` without
 * `OWNER_PACKAGE_NAME` filtering, including `DATE_EXPIRES` countdown metadata.
 */
object SystemTrashRepository {

    const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
    const val DEFAULT_TRASH_RETENTION_DAYS = 30

    /**
     * Queries all trashed images and videos visible in system `MediaStore` (`IS_TRASHED = 1`).
     */
    suspend fun loadSystemTrashedMedia(context: Context): List<ScreenshotItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext emptyList()
        val appContext = context.applicationContext ?: context
        val hasImages = PermissionManager.hasMediaReadAccess(appContext)
        val hasVideos = PermissionManager.hasVideoReadAccess(appContext)
        if (!hasImages && !hasVideos) return@withContext emptyList()

        val result = mutableListOf<ScreenshotItem>()
        if (hasImages) {
            result.addAll(
                querySystemTrashBucket(
                    context = appContext,
                    contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    isVideo = false
                )
            )
        }
        if (hasVideos) {
            result.addAll(
                querySystemTrashBucket(
                    context = appContext,
                    contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    isVideo = true
                )
            )
        }
        result.distinctBy { it.id }.sortedByDescending { it.recycledAt ?: it.dateModified }
    }

    /**
     * Queries BOTH active (`IS_TRASHED = 0`) and trashed (`IS_TRASHED = 1`) IDs in `MediaStore`
     * (`MATCH_INCLUDE`) so [TrashSyncReconciler] detects external deletes & external restores.
     */
    suspend fun queryLiveMediaStoreState(context: Context): LiveMediaStoreTrashState = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val hasImages = PermissionManager.hasMediaReadAccess(appContext)
        val hasVideos = PermissionManager.hasVideoReadAccess(appContext)
        val allLiveIds = HashSet<Long>(512)
        val activeIds = HashSet<Long>(512)
        val trashedIds = HashSet<Long>(128)

        fun scanUri(uri: Uri) {
            val cols = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.IS_TRASHED)
            } else {
                arrayOf(MediaStore.MediaColumns._ID)
            }
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bundle = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                }
                runCatching { appContext.contentResolver.query(uri, cols, bundle, null) }.getOrNull()
            } else {
                runCatching { appContext.contentResolver.query(uri, cols, null, null, null) }.getOrNull()
            }
            cursor?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.MediaColumns._ID)
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else -1
                while (c.moveToNext()) {
                    if (idCol == -1 || c.isNull(idCol)) continue
                    val id = c.getLong(idCol)
                    allLiveIds += id
                    val isTrashed = trashedCol != -1 && !c.isNull(trashedCol) && c.getInt(trashedCol) == 1
                    if (isTrashed) {
                        trashedIds += id
                    } else {
                        activeIds += id
                    }
                }
            }
        }

        if (hasImages) scanUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        if (hasVideos) scanUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)

        LiveMediaStoreTrashState(
            allLiveIds = allLiveIds,
            activeIds = activeIds,
            trashedIds = trashedIds
        )
    }

    private fun querySystemTrashBucket(
        context: Context,
        contentUri: Uri,
        isVideo: Boolean
    ): List<ScreenshotItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_EXPIRES)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (isVideo) add(MediaStore.Video.Media.DURATION)
        }.toTypedArray()

        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val queryArgs = Bundle().apply {
            // Query strictly system-wide trashed items with NO OWNER_PACKAGE_NAME filter
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
        }

        val items = mutableListOf<ScreenshotItem>()
        val nowMs = System.currentTimeMillis()
        try {
            context.contentResolver.query(contentUri, projection, queryArgs, null)?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val wCol = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val hCol = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val addedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val modCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val takenCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val expiresCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                val bucketIdCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durCol = if (isVideo) c.getColumnIndex(MediaStore.Video.Media.DURATION) else -1

                while (c.moveToNext()) {
                    if (idCol == -1 || c.isNull(idCol)) continue
                    val id = c.getLong(idCol)
                    val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol) ?: "media_$id" else "media_$id"
                    val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) else null
                    val size = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                    val width = if (wCol != -1 && !c.isNull(wCol)) c.getInt(wCol) else 0
                    val height = if (hCol != -1 && !c.isNull(hCol)) c.getInt(hCol) else 0
                    val addedMs = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else nowMs
                    val modMs = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else addedMs
                    val takenMs = if (takenCol != -1 && !c.isNull(takenCol)) c.getLong(takenCol) else addedMs
                    val expiresSec = if (expiresCol != -1 && !c.isNull(expiresCol)) c.getLong(expiresCol) else 0L
                    val expiresMs = if (expiresSec > 0L) expiresSec * 1000L else null
                    val bucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null
                    val bucketName = if (bucketNameCol != -1 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else null
                    val durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L

                    val derivedRecycledAt = if (expiresMs != null) {
                        (expiresMs - DEFAULT_TRASH_RETENTION_DAYS * ONE_DAY_MS).coerceAtLeast(1L)
                    } else {
                        modMs
                    }

                    val itemUri = ContentUris.withAppendedId(contentUri, id)
                    val isScreenshot = !isVideo && ImageIngestionEngine.classifyIsScreenshot(
                        displayName = filename,
                        relativePath = "",
                        filePath = filePath,
                        bucketName = bucketName.orEmpty()
                    )

                    items += ScreenshotItem(
                        id = id,
                        uri = itemUri,
                        filePath = filePath,
                        filename = filename,
                        dateAdded = addedMs,
                        dateModified = modMs,
                        width = width,
                        height = height,
                        sizeBytes = size,
                        isScreenshot = isScreenshot,
                        isRecycled = true,
                        recycledAt = derivedRecycledAt,
                        originalMimeType = mime,
                        originalDateTaken = takenMs,
                        isVideo = isVideo,
                        durationMs = durationMs,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        expiresAtTimestampMs = expiresMs
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: Throwable) {
        }
        return items
    }

    /**
     * Computes exact remaining days in Recycle Bin using OS `DATE_EXPIRES` when present,
     * otherwise falling back to 30 days since [recycledAtMs].
     */
    fun computeDaysRemaining(
        expiresAtMs: Long?,
        recycledAtMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (expiresAtMs != null && expiresAtMs > 0L) {
            val remainingMs = (expiresAtMs - nowMs).coerceAtLeast(0L)
            return kotlin.math.ceil(remainingMs.toDouble() / ONE_DAY_MS.toDouble()).toInt().coerceIn(0, DEFAULT_TRASH_RETENTION_DAYS)
        }
        if (recycledAtMs == null || recycledAtMs <= 0L) return DEFAULT_TRASH_RETENTION_DAYS
        val elapsedDays = ((nowMs - recycledAtMs).coerceAtLeast(0L) / ONE_DAY_MS).toInt()
        return (DEFAULT_TRASH_RETENTION_DAYS - elapsedDays).coerceIn(0, DEFAULT_TRASH_RETENTION_DAYS)
    }

    /**
     * Pure-Kotlin two-way reconciliation planner comparing local DB active/recycled IDs
     * against live system `MediaStore` (`MATCH_INCLUDE`) IDs.
     */
    fun computeReconciliationPlan(
        localActiveIds: Set<Long>,
        localRecycledIds: Set<Long>,
        localHiddenOrVaultIds: Set<Long>,
        liveAllIds: Set<Long>,
        liveActiveIds: Set<Long>,
        liveTrashedIds: Set<Long>
    ): TrashReconciliationPlan {
        // Hidden vault files moved into private app storage may legitimately be removed from MediaStore;
        // every other missing DB row is ghost metadata left over from external permanent deletion.
        val allNonVaultLocalIds = (localActiveIds + localRecycledIds) - localHiddenOrVaultIds
        val orphaned = allNonVaultLocalIds - liveAllIds
        val externallyTrashed = localActiveIds.intersect(liveTrashedIds)
        val externallyRestored = localRecycledIds.intersect(liveActiveIds)
        return TrashReconciliationPlan(
            orphanedIdsToPurge = orphaned,
            externallyTrashedIds = externallyTrashed,
            externallyRestoredIds = externallyRestored
        )
    }
}
