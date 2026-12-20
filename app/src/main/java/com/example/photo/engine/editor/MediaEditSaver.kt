package com.example.photo.engine.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.Keep
import androidx.exifinterface.media.ExifInterface
import com.example.photo.engine.cloud.B2UploadWorker
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.cloud.GoogleAccountTokenVault
import com.example.photo.engine.cloud.TakeoutArchiveImporter
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

@Keep
enum class EditSaveDestination {
    LOCAL_MEDIA_STORE,
    TAKEOUT_VAULT,
    BACKBLAZE_B2
}

@Keep
data class SavedEditedCopyResult(
    val newUri: Uri,
    val displayName: String,
    val filePath: String,
    val destination: EditSaveDestination,
    val newCloudEntity: CloudMediaEntity? = null
)

/**
 * Strictly Non-Destructive Editor Output Manager ("Always Save as New Copy"):
 * - NEVER opens source URIs in write/truncate mode or overwrites original files.
 * - Computes collision-safe names (`<baseName>_edited.<ext>`, `_edited_2.<ext>`, ...).
 * - Contextually routes edited outputs to:
 *   1. Local MediaStore (`RELATIVE_PATH` matching source folder or `Pictures/Glimpse` / `Movies/Glimpse`)
 *   2. Isolated Takeout Vault (`filesDir/google_takeout_vault/<ownerSubId>/` + `.nomedia` + `cloud_media`)
 *   3. Private Backblaze B2 Staging (`filesDir/b2_edit_staging/` + `cloud_media` + [B2UploadWorker])
 * - Preserves `DATE_TAKEN` and normal upright orientation while respecting EXIF/GPS strip preference.
 */
object MediaEditSaver {

    fun buildUniqueEditedFilename(
        originalFilename: String,
        existingNamesLower: Set<String> = emptySet(),
        fallbackExtension: String = "jpg"
    ): String {
        val cleanOriginal = originalFilename
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "Glimpse_${System.currentTimeMillis()}.$fallbackExtension" }

        val dotIdx = cleanOriginal.lastIndexOf('.')
        val rawStem = if (dotIdx > 0) cleanOriginal.substring(0, dotIdx) else cleanOriginal
        val ext = if (dotIdx > 0 && dotIdx < cleanOriginal.length - 1) {
            cleanOriginal.substring(dotIdx + 1).lowercase(Locale.ROOT)
        } else {
            fallbackExtension.lowercase(Locale.ROOT)
        }

        // Strip trailing _edited or _edited_N so editing an edited copy stays clean
        val normalizedStem = rawStem.replace(Regex("_edited(_\\d+)?$"), "")
        val firstCandidate = "${normalizedStem}_edited.$ext"
        if (firstCandidate.lowercase(Locale.ROOT) !in existingNamesLower) {
            return firstCandidate
        }
        var suffix = 2
        while (true) {
            val candidate = "${normalizedStem}_edited_$suffix.$ext"
            if (candidate.lowercase(Locale.ROOT) !in existingNamesLower) {
                return candidate
            }
            suffix++
        }
    }

    fun detectDestination(
        sourceUri: Uri?,
        sourcePath: String = "",
        cloudEntity: CloudMediaEntity? = null
    ): EditSaveDestination {
        if (cloudEntity != null) {
            return when {
                cloudEntity.isBackblazeB2 -> EditSaveDestination.BACKBLAZE_B2
                cloudEntity.isTakeoutVault -> EditSaveDestination.TAKEOUT_VAULT
                else -> EditSaveDestination.LOCAL_MEDIA_STORE
            }
        }
        val uriStr = sourceUri?.toString().orEmpty()
        return when {
            uriStr.startsWith("b2://") -> EditSaveDestination.BACKBLAZE_B2
            sourcePath.contains(TakeoutArchiveImporter.VAULT_ROOT_DIR_NAME) ||
                uriStr.contains(TakeoutArchiveImporter.VAULT_ROOT_DIR_NAME) -> EditSaveDestination.TAKEOUT_VAULT
            else -> EditSaveDestination.LOCAL_MEDIA_STORE
        }
    }

    suspend fun saveEditedBitmapAsNewCopy(
        context: Context,
        renderedBitmap: Bitmap,
        sourceUri: Uri?,
        sourcePath: String = "",
        originalFilename: String,
        mimeType: String = "image/jpeg",
        cloudEntity: CloudMediaEntity? = null,
        stripExifLocation: Boolean = false
    ): SavedEditedCopyResult? = withContext(Dispatchers.IO) {
        val ext = when {
            mimeType.equals("image/png", ignoreCase = true) -> "png"
            mimeType.equals("image/webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        val compressFormat = when (ext) {
            "png" -> Bitmap.CompressFormat.PNG
            "webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.JPEG
        }
        val encoded = ByteArrayOutputStream().use { baos ->
            renderedBitmap.compress(compressFormat, 95, baos)
            baos.toByteArray()
        }
        val dest = detectDestination(sourceUri, sourcePath, cloudEntity)
        val sourceTakenMs = readSourceDateTakenMs(context, sourceUri, sourcePath) ?: System.currentTimeMillis()

        when (dest) {
            EditSaveDestination.TAKEOUT_VAULT -> saveImageIntoTakeoutVault(
                context = context,
                bytes = encoded,
                originalFilename = originalFilename,
                ext = ext,
                mimeType = mimeType,
                cloudEntity = cloudEntity,
                sourcePath = sourcePath,
                captureMs = sourceTakenMs,
                width = renderedBitmap.width,
                height = renderedBitmap.height
            )

            EditSaveDestination.BACKBLAZE_B2 -> saveImageIntoB2Staging(
                context = context,
                bytes = encoded,
                originalFilename = originalFilename,
                ext = ext,
                mimeType = mimeType,
                cloudEntity = cloudEntity,
                captureMs = sourceTakenMs
            )

            EditSaveDestination.LOCAL_MEDIA_STORE -> saveImageIntoLocalMediaStore(
                context = context,
                bytes = encoded,
                sourceUri = sourceUri,
                sourcePath = sourcePath,
                originalFilename = originalFilename,
                ext = ext,
                mimeType = mimeType,
                captureMs = sourceTakenMs,
                stripExifLocation = stripExifLocation
            )
        }
    }

    suspend fun saveEditedVideoAsNewCopy(
        context: Context,
        exportedTempFile: File,
        sourceUri: Uri?,
        sourcePath: String = "",
        originalFilename: String,
        cloudEntity: CloudMediaEntity? = null,
        width: Int = 0,
        height: Int = 0,
        durationMs: Long = 0L
    ): SavedEditedCopyResult? = withContext(Dispatchers.IO) {
        if (!exportedTempFile.exists() || exportedTempFile.length() <= 0L) return@withContext null
        val dest = detectDestination(sourceUri, sourcePath, cloudEntity)
        val now = System.currentTimeMillis()

        when (dest) {
            EditSaveDestination.TAKEOUT_VAULT -> {
                val ownerSubId = cloudEntity?.ownerSubId ?: inferOwnerFromTakeoutPath(sourcePath)
                val albumName = cloudEntity?.albumName ?: "Takeout Library"
                val vaultRoot = TakeoutArchiveImporter.ensureIsolatedVaultRoot(context, ownerSubId)
                val safeAlbum = albumName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim().ifBlank { "Takeout Library" }
                val albumDir = File(vaultRoot, safeAlbum).apply {
                    if (!exists()) mkdirs()
                    val nomedia = File(this, ".nomedia")
                    if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
                }
                val existing = albumDir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
                val newName = buildUniqueEditedFilename(originalFilename, existing, "mp4")
                val outFile = File(albumDir, newName)
                exportedTempFile.inputStream().use { input ->
                    FileOutputStream(outFile).use { out -> input.copyTo(out) }
                }
                val uri = Uri.fromFile(outFile)
                val entity = CloudMediaEntity(
                    ownerSubId = ownerSubId,
                    mediaItemId = "takeout_edit_${UUID.randomUUID()}",
                    sessionId = "takeout_import",
                    mimeType = "video/mp4",
                    filename = newName,
                    createTimeMs = cloudEntity?.createTimeMs ?: now,
                    width = width,
                    height = height,
                    durationMs = durationMs,
                    cachedBaseUrl = uri.toString(),
                    baseUrlFetchedAt = now,
                    albumName = albumName,
                    sourceType = CloudSourceType.TAKEOUT_VAULT,
                    localVaultPath = outFile.absolutePath,
                    sizeBytes = outFile.length()
                )
                runCatching {
                    val db = PhotoDatabaseHelper.getInstance(context).writableDatabase
                    CloudMediaDao(db).upsertMediaItems(listOf(entity))
                }
                SavedEditedCopyResult(uri, newName, outFile.absolutePath, dest, entity)
            }

            EditSaveDestination.BACKBLAZE_B2 -> {
                val db = PhotoDatabaseHelper.getInstance(context).writableDatabase
                val vault = GoogleAccountTokenVault(context)
                val b2Manager = B2VaultManager(db, vault)
                val targetBucketId = cloudEntity?.ownerSubId ?: b2Manager.getActiveBucket()?.bucketId ?: return@withContext null
                val stageDir = File(context.filesDir, "b2_edit_staging/$targetBucketId").apply {
                    if (!exists()) mkdirs()
                    val nomedia = File(this, ".nomedia")
                    if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
                }
                val existing = stageDir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
                val newName = buildUniqueEditedFilename(originalFilename, existing, "mp4")
                val outFile = File(stageDir, newName)
                exportedTempFile.inputStream().use { input ->
                    FileOutputStream(outFile).use { out -> input.copyTo(out) }
                }
                val uri = Uri.fromFile(outFile)
                B2UploadWorker.enqueueUpload(
                    context = context,
                    bucketId = targetBucketId,
                    mediaUris = listOf(uri),
                    wifiOnly = false
                )
                SavedEditedCopyResult(uri, newName, outFile.absolutePath, dest, null)
            }

            EditSaveDestination.LOCAL_MEDIA_STORE -> {
                val resolver = context.contentResolver
                val relPath = "${Environment.DIRECTORY_MOVIES}/Glimpse"
                val existing = queryExistingMediaStoreNames(context, isVideo = true, relPath)
                val newName = buildUniqueEditedFilename(originalFilename, existing, "mp4")
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, newName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.DATE_TAKEN, now)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(destUri)?.use { out ->
                    exportedTempFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.update(destUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                }
                SavedEditedCopyResult(destUri, newName, "", dest, null)
            }
        }
    }

    private fun saveImageIntoLocalMediaStore(
        context: Context,
        bytes: ByteArray,
        sourceUri: Uri?,
        sourcePath: String,
        originalFilename: String,
        ext: String,
        mimeType: String,
        captureMs: Long,
        stripExifLocation: Boolean
    ): SavedEditedCopyResult? {
        val resolver = context.contentResolver
        val relPath = querySourceRelativePath(context, sourceUri)
            ?.takeIf { it.isNotBlank() }
            ?: "${Environment.DIRECTORY_PICTURES}/Glimpse"
        val existing = queryExistingMediaStoreNames(context, isVideo = false, relPath)
        val newName = buildUniqueEditedFilename(originalFilename, existing, ext)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, newName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.DATE_TAKEN, captureMs)
                put(MediaStore.Images.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            val stagedTemp = File.createTempFile("glimpse_edit_stage_", ".$ext", context.cacheDir)
            try {
                FileOutputStream(stagedTemp).use { it.write(bytes) }
                copySafeExifMetadata(context, sourceUri, sourcePath, stagedTemp, captureMs, stripExifLocation)
                resolver.openOutputStream(outUri)?.use { out ->
                    stagedTemp.inputStream().use { input -> input.copyTo(out) }
                } ?: return null
                cv.clear()
                cv.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(outUri, cv, null, null)
                SavedEditedCopyResult(outUri, newName, "", EditSaveDestination.LOCAL_MEDIA_STORE)
            } catch (_: Throwable) {
                runCatching { resolver.delete(outUri, null, null) }
                null
            } finally {
                runCatching { stagedTemp.delete() }
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Glimpse")
            if (!dir.exists()) dir.mkdirs()
            val diskExisting = dir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
            val safeName = buildUniqueEditedFilename(originalFilename, diskExisting, ext)
            val outFile = File(dir, safeName)
            FileOutputStream(outFile).use { it.write(bytes) }
            copySafeExifMetadata(context, sourceUri, sourcePath, outFile, captureMs, stripExifLocation)
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            SavedEditedCopyResult(Uri.fromFile(outFile), safeName, outFile.absolutePath, EditSaveDestination.LOCAL_MEDIA_STORE)
        }
    }

    private fun saveImageIntoTakeoutVault(
        context: Context,
        bytes: ByteArray,
        originalFilename: String,
        ext: String,
        mimeType: String,
        cloudEntity: CloudMediaEntity?,
        sourcePath: String,
        captureMs: Long,
        width: Int,
        height: Int
    ): SavedEditedCopyResult {
        val ownerSubId = cloudEntity?.ownerSubId ?: inferOwnerFromTakeoutPath(sourcePath)
        val albumName = cloudEntity?.albumName ?: "Takeout Library"
        val vaultRoot = TakeoutArchiveImporter.ensureIsolatedVaultRoot(context, ownerSubId)
        val safeAlbum = albumName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim().ifBlank { "Takeout Library" }
        val albumDir = File(vaultRoot, safeAlbum).apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
        val existing = albumDir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
        val newName = buildUniqueEditedFilename(originalFilename, existing, ext)
        val outFile = File(albumDir, newName)
        FileOutputStream(outFile).use { it.write(bytes) }

        val uri = Uri.fromFile(outFile)
        val now = System.currentTimeMillis()
        val entity = CloudMediaEntity(
            ownerSubId = ownerSubId,
            mediaItemId = "takeout_edit_${UUID.randomUUID()}",
            sessionId = "takeout_import",
            mimeType = mimeType,
            filename = newName,
            createTimeMs = captureMs,
            width = width,
            height = height,
            cachedBaseUrl = uri.toString(),
            baseUrlFetchedAt = now,
            albumName = albumName,
            sourceType = CloudSourceType.TAKEOUT_VAULT,
            localVaultPath = outFile.absolutePath,
            sizeBytes = outFile.length()
        )
        runCatching {
            val db = PhotoDatabaseHelper.getInstance(context).writableDatabase
            CloudMediaDao(db).upsertMediaItems(listOf(entity))
        }
        return SavedEditedCopyResult(uri, newName, outFile.absolutePath, EditSaveDestination.TAKEOUT_VAULT, entity)
    }

    private fun saveImageIntoB2Staging(
        context: Context,
        bytes: ByteArray,
        originalFilename: String,
        ext: String,
        mimeType: String,
        cloudEntity: CloudMediaEntity?,
        captureMs: Long
    ): SavedEditedCopyResult? {
        val db = PhotoDatabaseHelper.getInstance(context).writableDatabase
        val vault = GoogleAccountTokenVault(context)
        val b2Manager = B2VaultManager(db, vault)
        val bucketId = cloudEntity?.ownerSubId ?: b2Manager.getActiveBucket()?.bucketId ?: return null

        val stageDir = File(context.filesDir, "b2_edit_staging/$bucketId").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
        val existing = stageDir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
        val newName = buildUniqueEditedFilename(originalFilename, existing, ext)
        val outFile = File(stageDir, newName)
        FileOutputStream(outFile).use { it.write(bytes) }
        outFile.setLastModified(captureMs)

        val uri = Uri.fromFile(outFile)
        B2UploadWorker.enqueueUpload(
            context = context,
            bucketId = bucketId,
            mediaUris = listOf(uri),
            wifiOnly = false
        )
        return SavedEditedCopyResult(uri, newName, outFile.absolutePath, EditSaveDestination.BACKBLAZE_B2)
    }

    private fun readSourceDateTakenMs(context: Context, sourceUri: Uri?, sourcePath: String): Long? {
        if (sourceUri != null && sourceUri.scheme == "content") {
            val queried = runCatching {
                context.contentResolver.query(
                    sourceUri,
                    arrayOf(MediaStore.MediaColumns.DATE_TAKEN),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
                }
            }.getOrNull()
            if (queried != null && queried > 0L) return queried
        }
        if (sourcePath.isNotBlank() && File(sourcePath).exists()) {
            val lm = File(sourcePath).lastModified()
            if (lm > 0L) return lm
        }
        return null
    }

    private fun querySourceRelativePath(context: Context, sourceUri: Uri?): String? {
        if (sourceUri == null || sourceUri.scheme != "content" || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        return runCatching {
            context.contentResolver.query(
                sourceUri,
                arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getString(0)?.trimEnd('/') else null
            }
        }.getOrNull()
    }

    private fun queryExistingMediaStoreNames(context: Context, isVideo: Boolean, relPath: String): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptySet()
        val uri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val out = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf("${relPath.trimEnd('/')}/%"),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.let { out += it.lowercase(Locale.ROOT) }
                }
            }
        }
        return out
    }

    private fun copySafeExifMetadata(
        context: Context,
        sourceUri: Uri?,
        sourcePath: String,
        destFile: File,
        captureMs: Long,
        stripGps: Boolean
    ) {
        runCatching {
            val srcExif = when {
                sourcePath.isNotBlank() && File(sourcePath).exists() -> ExifInterface(sourcePath)
                sourceUri != null -> context.contentResolver.openInputStream(sourceUri)?.use { ExifInterface(it) }
                else -> null
            }
            val targetExif = ExifInterface(destFile.absolutePath)

            if (srcExif != null) {
                val safeTags = buildList {
                    add(ExifInterface.TAG_DATETIME_ORIGINAL)
                    add(ExifInterface.TAG_DATETIME_DIGITIZED)
                    add(ExifInterface.TAG_MAKE)
                    add(ExifInterface.TAG_MODEL)
                    add(ExifInterface.TAG_F_NUMBER)
                    add(ExifInterface.TAG_EXPOSURE_TIME)
                    add(ExifInterface.TAG_ISO_SPEED_RATINGS)
                    if (!stripGps) {
                        add(ExifInterface.TAG_GPS_LATITUDE)
                        add(ExifInterface.TAG_GPS_LATITUDE_REF)
                        add(ExifInterface.TAG_GPS_LONGITUDE)
                        add(ExifInterface.TAG_GPS_LONGITUDE_REF)
                    }
                }
                safeTags.forEach { tag ->
                    srcExif.getAttribute(tag)?.let { targetExif.setAttribute(tag, it) }
                }
            }
            // Rendered bitmap is already decoded & rotated upright
            targetExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            if (targetExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) == null && captureMs > 0L) {
                val formatted = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                    .format(java.util.Date(captureMs))
                targetExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted)
            }
            targetExif.saveAttributes()
        }
    }

    private fun inferOwnerFromTakeoutPath(sourcePath: String): String {
        val marker = "${TakeoutArchiveImporter.VAULT_ROOT_DIR_NAME}/"
        val normalized = sourcePath.replace('\\', '/')
        val idx = normalized.indexOf(marker)
        if (idx == -1) return TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER
        return normalized.substring(idx + marker.length).substringBefore('/').ifBlank {
            TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER
        }
    }
}
