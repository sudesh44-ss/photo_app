package com.example.photo.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Fast, non-destructive on-device EXIF & GPS location privacy sanitizer for outgoing image shares.
 *
 * Strategy:
 * 1. Reads [ExifInterface.TAG_ORIENTATION] from the source image first so portrait-rotated photos
 *    never appear sideways after stripping.
 * 2. Streams the original image into `context.cacheDir/shared_clean/` without touching the gallery file,
 *    auto-pruning stale cached share copies older than [CACHE_RETENTION_MS] (24 hours).
 * 3. Clears all GPS coordinates, device/lens/serial identifiers, notes, and capture timestamps via
 *    [ExifInterface.saveAttributes] while preserving [ExifInterface.TAG_ORIENTATION], falling back
 *    to an orientation-baked re-encode without EXIF if a container rejects in-place attribute edits.
 * 4. Exposes the sanitized temp copy through [FileProvider] (`content://`) with read grants.
 */
object ShareMetadataSanitizer {

    const val CLEAN_SHARE_CACHE_SUBDIR: String = "shared_clean"
    const val CACHE_RETENTION_MS: Long = 24L * 60L * 60L * 1000L

    /**
     * Exhaustive sensitive metadata tags stripped before sharing (GPS, camera/lens/serial,
     * owner/comments/XMP notes, and capture timestamps + timezone offsets).
     * Canonical EXIF tag strings are used alongside API-24 constants for full minSdk compatibility.
     */
    val SENSITIVE_EXIF_TAGS: List<String> = listOf(
        // GPS & Location
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        "GPSAreaInformation",
        "GPSSatellites",
        "GPSStatus",
        "GPSMeasureMode",
        "GPSDOP",
        "GPSSpeed",
        "GPSSpeedRef",
        "GPSTrack",
        "GPSTrackRef",
        "GPSImgDirection",
        "GPSImgDirectionRef",
        "GPSMapDatum",
        "GPSDestLatitude",
        "GPSDestLatitudeRef",
        "GPSDestLongitude",
        "GPSDestLongitudeRef",
        "GPSDestBearing",
        "GPSDestBearingRef",
        "GPSDestDistance",
        "GPSDestDistanceRef",
        "GPSDifferential",
        "GPSHPositioningError",
        "GPSVersionID",

        // Device, Camera, Lens & Identifiers
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        "LensMake",
        "LensModel",
        "BodySerialNumber",
        "LensSerialNumber",
        "CameraOwnerName",
        "Artist",
        "Copyright",
        ExifInterface.TAG_SOFTWARE,
        "UserComment",
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        "MakerNote",
        "Xmp",

        // Capture Timestamps & Subsecond / Timezone Offsets
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        "SubSecTimeOriginal",
        "SubSecTimeDigitized",
        "OffsetTime",
        "OffsetTimeOriginal",
        "OffsetTimeDigitized"
    )

    fun getCleanShareCacheDir(context: Context): File =
        File(context.cacheDir, CLEAN_SHARE_CACHE_SUBDIR).apply { mkdirs() }

    /**
     * Deletes cached clean share files older than [retentionMs] (default 24 hours).
     */
    fun pruneExpiredCacheFiles(
        cleanDir: File,
        nowMs: Long = System.currentTimeMillis(),
        retentionMs: Long = CACHE_RETENTION_MS
    ): Int {
        if (!cleanDir.exists() || !cleanDir.isDirectory) return 0
        val cutoff = nowMs - retentionMs
        var deleted = 0
        cleanDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        return deleted
    }

    /**
     * Strips all [SENSITIVE_EXIF_TAGS] on [targetFile] via [ExifInterface] while re-applying
     * [preservedOrientation] so rotated portrait captures remain upright.
     */
    fun stripMetadataKeepingOrientation(
        targetFile: File,
        preservedOrientation: Int
    ): Boolean {
        if (!targetFile.exists() || !targetFile.isFile) return false
        return try {
            val exif = ExifInterface(targetFile.absolutePath)
            stripAttributesOn(exif, preservedOrientation)
            exif.saveAttributes()
            true
        } catch (_: Throwable) {
            false
        }
    }

    internal fun stripAttributesOn(
        exif: ExifInterface,
        preservedOrientation: Int
    ) {
        for (tag in SENSITIVE_EXIF_TAGS) {
            runCatching { exif.setAttribute(tag, null) }
        }
        if (preservedOrientation != ExifInterface.ORIENTATION_UNDEFINED) {
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, preservedOrientation.toString())
        }
    }

    /**
     * Resolves a shareable URI on [Dispatchers.IO]:
     * - When [stripMetadata] is `true` for an image, creates a clean copy in `cacheDir/shared_clean/`
     *   with sensitive GPS/device/timestamp EXIF stripped and returns its `FileProvider` `content://` URI.
     * - When [stripMetadata] is `false` (or for videos), returns the original shareable URI untouched.
     */
    suspend fun prepareShareUri(
        context: Context,
        item: ScreenshotItem,
        stripMetadata: Boolean
    ): Uri = withContext(Dispatchers.IO) {
        val originalUri = ShareHelper.getShareableUri(context, item)
        if (!stripMetadata || item.isVideo) {
            return@withContext originalUri
        }
        val cleanFile = sanitizeToCleanShareFile(context, item, originalUri)
            ?: return@withContext originalUri
        runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cleanFile
            )
        }.getOrElse { originalUri }
    }

    /**
     * Produces a sanitized image copy inside `cacheDir/shared_clean/` while leaving the original
     * gallery file completely untouched.
     */
    fun sanitizeToCleanShareFile(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri = ShareHelper.getShareableUri(context, item)
    ): File? {
        val cleanDir = getCleanShareCacheDir(context)
        pruneExpiredCacheFiles(cleanDir)

        val orientation = readExifOrientation(context, item, sourceUri)
        val outFile = File(cleanDir, buildCleanFilename(item))

        // Fast lossless byte copy + in-place EXIF attribute purge preserving TAG_ORIENTATION
        val copied = runCatching {
            openSourceStream(context, item, sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 16_384)
                }
                true
            } ?: false
        }.getOrDefault(false)

        if (copied && outFile.exists() && outFile.length() > 0L) {
            if (stripMetadataKeepingOrientation(outFile, orientation)) {
                return outFile
            }
        }

        // Format fallback (e.g., PNG/HEIC/WebP containers where ExifInterface.saveAttributes fails):
        // decode once, bake upright orientation into pixels, and write a clean JPEG without metadata.
        val cleanFallback = reencodeCleanUprightFallback(
            context = context,
            item = item,
            sourceUri = sourceUri,
            orientation = orientation,
            cleanDir = cleanDir
        )
        if (cleanFallback != null && cleanFallback.exists() && cleanFallback.length() > 0L) {
            if (outFile.exists() && outFile != cleanFallback) {
                runCatching { outFile.delete() }
            }
            return cleanFallback
        }
        if (outFile.exists()) {
            runCatching { outFile.delete() }
        }
        return null
    }

    internal fun buildCleanFilename(
        item: ScreenshotItem,
        timestampMs: Long = System.currentTimeMillis()
    ): String = buildCleanFilename(item.filename, item.id, timestampMs)

    internal fun buildCleanFilename(
        filename: String,
        itemId: Long,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val raw = filename.trim().ifBlank { "glimpse_${itemId}.jpg" }
        val dot = raw.lastIndexOf('.')
        val stem = (if (dot > 0) raw.substring(0, dot) else raw)
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(48)
            .ifBlank { "glimpse_${itemId}" }
        val ext = if (dot > 0 && dot < raw.length - 1) {
            raw.substring(dot + 1).lowercase().take(6)
        } else {
            "jpg"
        }
        return "${stem}_clean_${timestampMs}.$ext"
    }

    private fun openSourceStream(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri
    ): InputStream? {
        if (item.isHidden && !item.vaultFilePath.isNullOrBlank()) {
            val vaultFile = File(item.vaultFilePath)
            if (vaultFile.exists()) return FileInputStream(vaultFile)
        }
        val pathFile = item.filePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf(File::exists)
        if (pathFile != null) {
            return FileInputStream(pathFile)
        }
        return runCatching { context.contentResolver.openInputStream(sourceUri) }.getOrNull()
    }

    private fun readExifOrientation(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri
    ): Int {
        return runCatching {
            openSourceStream(context, item, sourceUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun reencodeCleanUprightFallback(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri,
        orientation: Int,
        cleanDir: File
    ): File? {
        return try {
            val decoded = openSourceStream(context, item, sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            val upright = applyOrientationTransform(decoded, orientation)
            if (upright !== decoded && !decoded.isRecycled) decoded.recycle()

            val stem = item.filename.substringBeforeLast('.').ifBlank { "glimpse_${item.id}" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(48)
            val fallbackFile = File(cleanDir, "${stem}_clean_${System.currentTimeMillis()}.jpg")
            FileOutputStream(fallbackFile).use { fos ->
                upright.compress(Bitmap.CompressFormat.JPEG, 96, fos)
            }
            if (!upright.isRecycled) upright.recycle()
            stripMetadataKeepingOrientation(fallbackFile, ExifInterface.ORIENTATION_NORMAL)
            fallbackFile
        } catch (_: Throwable) {
            null
        }
    }

    private fun applyOrientationTransform(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }
}
