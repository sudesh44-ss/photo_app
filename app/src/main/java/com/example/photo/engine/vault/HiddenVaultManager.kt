package com.example.photo.engine.vault

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

/**
 * Result of a vault operation containing success status and any URIs
 * that require Scoped Storage delete confirmation on Android 11+ (API 30+).
 */
data class VaultOperationResult(
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val urisNeedingDeleteConsent: List<Uri> = emptyList()
)

/**
 * Manages the isolated internal storage vault for hidden photos.
 *
 * Enforces true physical file relocation:
 * 1. Vault Directory: sandboxed inside [context.filesDir]/hidden_vault.
 *    No other application or MediaStore crawler can access this directory.
 * 2. Moving to Vault:
 *    - Captures exact MediaStore metadata (relative path, display name, mime type, date taken).
 *    - Copies full bytes to internal vault file (<UUID>.vault).
 *    - Verifies file integrity (exists & length > 0) BEFORE deleting original.
 *    - Deletes original from MediaStore and filesystem.
 *    - Updates database to point to private vault file with isHidden = true.
 * 3. Restoring from Vault:
 *    - Re-inserts into MediaStore with original relative folder, file name, MIME type, and date taken.
 *    - Streams bytes back into public storage.
 *    - Verifies restored content before deleting vault file.
 *    - Updates database with restored URI and isHidden = false.
 */
class HiddenVaultManager(
    private val context: Context,
    private val imageRecordDao: ImageRecordDao
) {
    companion object {
        private const val TAG = "HiddenVaultManager"
        private const val VAULT_FOLDER_NAME = "hidden_vault"
        private const val DEFAULT_RELATIVE_PATH = "Pictures/Screenshots/"
        private const val DEFAULT_VIDEO_RELATIVE_PATH = "Movies/"
    }

    val vaultDir: File by lazy {
        File(context.filesDir, VAULT_FOLDER_NAME).apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    /**
     * Hides a batch of images by moving them physically into the private isolated vault.
     * If [hiddenByFolderId] is provided, associates the hidden images with that folder/category ID.
     * Returns [VaultOperationResult] containing any MediaStore URIs needing user confirmation for deletion.
     */
    suspend fun hideImages(
        ids: Set<Long>,
        hiddenByFolderId: String? = null
    ): VaultOperationResult = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext VaultOperationResult()

        var successCount = 0
        var failureCount = 0
        val urisNeedingConsent = mutableListOf<Uri>()

        for (id in ids) {
            val entity = imageRecordDao.getImageEntityById(id)
            if (entity == null) {
                failureCount++
                continue
            }

            // If already vaulted and valid file exists, update association if needed
            if (entity.isHidden && !entity.vaultFilePath.isNullOrBlank() && File(entity.vaultFilePath).exists()) {
                if (hiddenByFolderId != null && entity.hiddenByFolderId != hiddenByFolderId) {
                    imageRecordDao.updateHiddenVaultStatus(
                        id = entity.id,
                        isHidden = true,
                        vaultFilePath = entity.vaultFilePath,
                        uriString = entity.uriString,
                        filePath = entity.filePath,
                        originalRelativePath = entity.originalRelativePath,
                        originalDisplayName = entity.originalDisplayName,
                        originalMimeType = entity.originalMimeType,
                        originalDateTaken = entity.originalDateTaken,
                        hiddenByFolderId = hiddenByFolderId
                    )
                }
                successCount++
                continue
            }

            val result = hideSingleImage(entity, hiddenByFolderId)
            if (result.success) {
                successCount++
                ThumbnailCacheManager.getInstance(context).onImagesHidden(setOf(entity.id))
                result.uriNeedingConsent?.let { urisNeedingConsent.add(it) }
            } else {
                failureCount++
            }
        }

        VaultOperationResult(
            successCount = successCount,
            failureCount = failureCount,
            urisNeedingDeleteConsent = urisNeedingConsent
        )
    }

    private data class SingleHideResult(
        val success: Boolean,
        val uriNeedingConsent: Uri? = null
    )

    private fun hideSingleImage(
        entity: ImageEntity,
        hiddenByFolderId: String? = null
    ): SingleHideResult {
        try {
            val origUri = Uri.parse(entity.uriString)
            val isVideoItem = entity.isVideo || entity.mimeType?.startsWith("video/", ignoreCase = true) == true
            var displayName: String = entity.originalDisplayName ?: entity.filename
            var mimeType: String = entity.originalMimeType ?: entity.mimeType ?: if (isVideoItem) "video/mp4" else "image/png"
            var relativePath: String? = entity.originalRelativePath
            var dateTaken: Long? = entity.originalDateTaken

            // Query MediaStore to preserve exact original location & metadata if available
            if (origUri.scheme == "content") {
                try {
                    val projection = mutableListOf(
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.DATE_TAKEN
                    ).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.MediaColumns.RELATIVE_PATH)
                        }
                    }.toTypedArray()

                    context.contentResolver.query(origUri, projection, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                            val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                            val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                            if (nameIdx != -1 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                            if (mimeIdx != -1 && !cursor.isNull(mimeIdx)) mimeType = cursor.getString(mimeIdx)
                            if (dateIdx != -1 && !cursor.isNull(dateIdx)) dateTaken = cursor.getLong(dateIdx)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                                if (relIdx != -1 && !cursor.isNull(relIdx)) relativePath = cursor.getString(relIdx)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not query MediaStore metadata for $origUri: ${e.message}")
                }
            }

            // Fallback: derive relative path from existing absolute filePath if null
            if (relativePath.isNullOrBlank() && entity.filePath.isNotBlank()) {
                val path = entity.filePath
                relativePath = when {
                    path.contains("/DCIM/") -> "DCIM/" + path.substringAfter("/DCIM/").substringBeforeLast('/', "") + "/"
                    path.contains("/Pictures/") -> "Pictures/" + path.substringAfter("/Pictures/").substringBeforeLast('/', "") + "/"
                    path.contains("/Movies/") -> "Movies/" + path.substringAfter("/Movies/").substringBeforeLast('/', "") + "/"
                    path.contains("/Download/") -> "Download/" + path.substringAfter("/Download/").substringBeforeLast('/', "") + "/"
                    else -> if (isVideoItem) DEFAULT_VIDEO_RELATIVE_PATH else DEFAULT_RELATIVE_PATH
                }.replace("//", "/")
            }
            if (relativePath.isNullOrBlank()) {
                relativePath = if (isVideoItem) DEFAULT_VIDEO_RELATIVE_PATH else DEFAULT_RELATIVE_PATH
            }
            if (dateTaken == null || dateTaken == 0L) {
                dateTaken = entity.dateAdded
            }

            // Create target file in private sandbox vault
            val vaultFileName = "${UUID.randomUUID()}.vault"
            val vaultFile = File(vaultDir, vaultFileName)

            // Open stream from original URI or filesystem path
            var readStream = try {
                if (origUri.scheme == "content" || origUri.scheme == "file") {
                    context.contentResolver.openInputStream(origUri)
                } else null
            } catch (_: Exception) { null }

            if (readStream == null && entity.filePath.isNotBlank()) {
                val f = File(entity.filePath)
                if (f.exists() && f.canRead()) {
                    readStream = FileInputStream(f)
                }
            }

            if (readStream == null) {
                Log.e(TAG, "Cannot open input stream for image id: ${entity.id}")
                return SingleHideResult(success = false)
            }

            // Write bytes atomically to private vault
            var writeOk = false
            try {
                readStream.use { input ->
                    FileOutputStream(vaultFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                        try {
                            output.fd.sync()
                        } catch (_: Exception) {}
                        writeOk = true
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error writing to vault file for image ${entity.id}: ${e.message}")
                vaultFile.delete()
                return SingleHideResult(success = false)
            }

            // Strict verification: file must exist and have positive byte size
            if (!writeOk || !vaultFile.exists() || vaultFile.length() <= 0L) {
                Log.e(TAG, "Vault file verification failed for image ${entity.id}")
                vaultFile.delete()
                return SingleHideResult(success = false)
            }

            val vaultUriString = Uri.fromFile(vaultFile).toString()

            // Update database to vault state
            imageRecordDao.updateHiddenVaultStatus(
                id = entity.id,
                isHidden = true,
                vaultFilePath = vaultFile.absolutePath,
                uriString = vaultUriString,
                filePath = vaultFile.absolutePath,
                originalRelativePath = relativePath,
                originalDisplayName = displayName,
                originalMimeType = mimeType,
                originalDateTaken = dateTaken,
                hiddenByFolderId = hiddenByFolderId ?: entity.hiddenByFolderId
            )

            // Safely delete original from public storage:
            // When All Files Access (`MANAGE_EXTERNAL_STORAGE`) is granted, remove directly without
            // ever triggering Android's `Allow Glimpse to delete this photo?` confirmation popup (`103438.jpg`).
            var needsConsentUri: Uri? = null
            val hasAllFiles = com.example.photo.engine.storage.MediaStorageManager.hasAllFilesAccess()
            var directDeleted = false
            if (hasAllFiles && entity.filePath.isNotBlank()) {
                val origFile = File(entity.filePath)
                if (!origFile.exists() || runCatching { origFile.delete() }.getOrDefault(false)) {
                    directDeleted = true
                    com.example.photo.engine.storage.MediaStorageManager.scanPathsAsync(
                        context = context,
                        paths = listOf(entity.filePath)
                    )
                }
            }

            if (origUri.scheme == "content") {
                try {
                    val deletedRows = context.contentResolver.delete(origUri, null, null)
                    Log.d(TAG, "Deleted original MediaStore URI $origUri, rows affected: $deletedRows")
                } catch (e: SecurityException) {
                    if (!hasAllFiles && !directDeleted) {
                        Log.i(TAG, "SecurityException on deleting $origUri (requires user confirmation on API 30+)")
                        needsConsentUri = origUri
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not delete original content URI $origUri: ${e.message}")
                }
            }

            if (!directDeleted && entity.filePath.isNotBlank()) {
                runCatching {
                    val origFile = File(entity.filePath)
                    if (origFile.exists() && origFile.canWrite()) {
                        origFile.delete()
                    }
                }
            }

            return SingleHideResult(success = true, uriNeedingConsent = needsConsentUri)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error hiding image ${entity.id}", e)
            return SingleHideResult(success = false)
        }
    }

    /**
     * Unhides a batch of images by restoring them back to their original gallery locations in MediaStore.
     */
    suspend fun unhideImages(ids: Set<Long>): Boolean = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext true

        var allOk = true
        for (id in ids) {
            val entity = imageRecordDao.getImageEntityById(id)
            if (entity == null) {
                allOk = false
                continue
            }

            val ok = unhideSingleImage(entity)
            if (!ok) allOk = false
        }
        allOk
    }

    private fun unhideSingleImage(entity: ImageEntity): Boolean {
        try {
            val vaultPath = entity.vaultFilePath
            if (vaultPath.isNullOrBlank()) {
                // If no vault file recorded, simply reset the flag
                imageRecordDao.updateHiddenVaultStatus(
                    id = entity.id,
                    isHidden = false,
                    vaultFilePath = null,
                    uriString = entity.uriString,
                    filePath = entity.filePath
                )
                return true
            }

            val vaultFile = File(vaultPath)
            if (!vaultFile.exists() || vaultFile.length() <= 0L) {
                Log.e(TAG, "Vault file missing or empty for image ${entity.id}: $vaultPath")
                // Reset flag so item isn't permanently locked in empty state
                imageRecordDao.updateHiddenVaultStatus(
                    id = entity.id,
                    isHidden = false,
                    vaultFilePath = null,
                    uriString = entity.uriString,
                    filePath = entity.filePath
                )
                return false
            }

            val displayName = entity.originalDisplayName ?: entity.filename
            val isVideoItem = entity.isVideo || (entity.originalMimeType ?: entity.mimeType)?.startsWith("video/", ignoreCase = true) == true
            val mimeType = entity.originalMimeType ?: entity.mimeType ?: if (isVideoItem) "video/mp4" else "image/png"
            val defaultRel = if (isVideoItem) DEFAULT_VIDEO_RELATIVE_PATH else DEFAULT_RELATIVE_PATH
            val relativePath = (entity.originalRelativePath ?: defaultRel).let {
                if (it.endsWith("/")) it else "$it/"
            }

            // 1. Insert into MediaStore (Images or Video collection) with original metadata
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                entity.originalDateTaken?.let {
                    put(MediaStore.MediaColumns.DATE_TAKEN, it)
                }
                put(MediaStore.MediaColumns.DATE_ADDED, System.currentTimeMillis() / 1000)
            }

            val targetCollectionUri = if (isVideoItem) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val restoredUri = try {
                context.contentResolver.insert(targetCollectionUri, contentValues)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert restored entry in MediaStore: ${e.message}")
                null
            }

            if (restoredUri == null) {
                Log.e(TAG, "MediaStore insert returned null for restore of ${entity.id}")
                return false
            }

            // 2. Stream bytes from vault file into restored MediaStore location
            var writeOk = false
            try {
                FileInputStream(vaultFile).use { input ->
                    context.contentResolver.openOutputStream(restoredUri)?.use { output ->
                        input.copyTo(output)
                        output.flush()
                        writeOk = true
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error streaming bytes to restored URI $restoredUri: ${e.message}")
            }

            if (!writeOk) {
                // Cleanup incomplete restored entry
                try {
                    context.contentResolver.delete(restoredUri, null, null)
                } catch (_: Exception) {}
                return false
            }

            // 3. Clear IS_PENDING on Android 10+ so image becomes visible across apps
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val clearPending = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(restoredUri, clearPending, null, null)
            }

            // 4. Resolve absolute restored path if available
            var restoredFilePath = ""
            try {
                context.contentResolver.query(restoredUri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (dataIdx != -1 && !c.isNull(dataIdx)) {
                            restoredFilePath = c.getString(dataIdx)
                        }
                    }
                }
            } catch (_: Exception) {}

            if (restoredFilePath.isBlank()) {
                val externalRoot = Environment.getExternalStorageDirectory()
                restoredFilePath = File(externalRoot, "$relativePath$displayName").absolutePath
            }

            // 5. Delete vault file from private sandbox
            vaultFile.delete()

            // 6. Update database record with restored URI and clear vault path
            imageRecordDao.updateHiddenVaultStatus(
                id = entity.id,
                isHidden = false,
                vaultFilePath = null,
                uriString = restoredUri.toString(),
                filePath = restoredFilePath
            )

            // 7. Request MediaScanner to index restored file
            try {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(restoredFilePath),
                    arrayOf(mimeType),
                    null
                )
            } catch (_: Exception) {}

            ThumbnailCacheManager.getInstance(context).onImagesUnhidden(setOf(entity.id))
            Log.i(TAG, "Successfully restored image ${entity.id} to $restoredUri ($restoredFilePath)")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error unhiding image ${entity.id}", e)
            return false
        }
    }

    /**
     * Attempts to delete original public files after Scoped Storage user consent was granted.
     */
    fun deleteOriginals(uris: List<Uri>) {
        for (uri in uris) {
            try {
                context.contentResolver.delete(uri, null, null)
            } catch (e: Exception) {
                Log.w(TAG, "Failed deferred deletion for $uri: ${e.message}")
            }
        }
    }
}
