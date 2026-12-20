package com.example.photo.engine.editor

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class CompressionOutputFormat(
    val label: String,
    val defaultQuality: Int,
    val extension: String,
    val mimeType: String
) {
    JPEG(label = "Balanced JPEG", defaultQuality = 86, extension = "jpg", mimeType = "image/jpeg"),
    WEBP(label = "High-Efficiency WebP", defaultQuality = 88, extension = "webp", mimeType = "image/webp")
}

data class CompressionPreviewData(
    val itemId: Long,
    val originalBytes: Long,
    val compressedBytes: Long,
    val width: Int,
    val height: Int,
    val previewFilePath: String,
    val format: CompressionOutputFormat,
    val qualityUsed: Int,
    val savedWorthwhile: Boolean
) {
    val bytesSaved: Long
        get() = (originalBytes - compressedBytes).coerceAtLeast(0L)
    val savingsPercent: Int
        get() = if (originalBytes > 0L) ((bytesSaved * 100L) / originalBytes).toInt().coerceIn(0, 99) else 0
}

sealed class CompressionExecutionResult {
    data class Success(
        val processedCount: Int,
        val skippedCount: Int,
        val totalBytesSaved: Long,
        val replacedIdsToNewSizes: Map<Long, Long>
    ) : CompressionExecutionResult()

    data class RequiresWritePermission(
        val intentSender: IntentSender
    ) : CompressionExecutionResult()

    data class Error(val message: String) : CompressionExecutionResult()
}

data class BatchCompressionProgress(
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val savedBytesSoFar: Long = 0L,
    val currentFilename: String = "",
    val isCompleted: Boolean = false,
    val completedCount: Int = 0,
    val skippedCount: Int = 0,
    val errorMessage: String? = null
)

/**
 * Visually lossless on-device image compression engine preserving 100% original resolution
 * (`width x height`) and all key EXIF tags (`DateTime`, `GPS`, `Camera Make/Model`, upright orientation).
 */
object LosslessImageCompressor {

    const val LARGE_IMAGE_MIN_BYTES = 3L * 1024L * 1024L // 3 MB = 3,145,728 bytes
    private const val MAX_ACCEPTABLE_SIZE_RATIO = 0.85f

    private val PRESERVED_EXIF_TAGS = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP
    )

    fun filterLargeImages(
        items: List<ScreenshotItem>,
        minBytes: Long = LARGE_IMAGE_MIN_BYTES
    ): List<ScreenshotItem> = items
        .filter { !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived && it.sizeBytes >= minBytes }
        .sortedByDescending { it.sizeBytes }

    fun estimateCompressedBytes(
        originalBytes: Long,
        mimeType: String? = null,
        format: CompressionOutputFormat = CompressionOutputFormat.JPEG
    ): Long {
        if (originalBytes <= 0L) return 0L
        val ratio = when {
            mimeType?.contains("png", ignoreCase = true) == true -> 0.24
            format == CompressionOutputFormat.WEBP -> 0.26
            else -> 0.30
        }
        return (originalBytes.toDouble() * ratio).toLong().coerceAtLeast(1L)
    }

    fun isWorthCompressing(originalBytes: Long, compressedBytes: Long): Boolean =
        originalBytes > 0L && compressedBytes > 0L && compressedBytes < (originalBytes.toFloat() * MAX_ACCEPTABLE_SIZE_RATIO)

    suspend fun generatePreview(
        context: Context,
        item: ScreenshotItem,
        format: CompressionOutputFormat = CompressionOutputFormat.JPEG
    ): CompressionPreviewData? = withContext(Dispatchers.IO) {
        val encoded = encodeWithFullResolutionAndExif(context, item, format) ?: return@withContext null
        val previewDir = File(context.cacheDir, "compress_preview").apply { if (!exists()) mkdirs() }
        val outFile = File(previewDir, "preview_${item.id}_${format.name.lowercase()}.${format.extension}")
        FileOutputStream(outFile, false).use { it.write(encoded.bytes) }
        CompressionPreviewData(
            itemId = item.id,
            originalBytes = item.sizeBytes,
            compressedBytes = encoded.bytes.size.toLong(),
            width = encoded.width,
            height = encoded.height,
            previewFilePath = outFile.absolutePath,
            format = format,
            qualityUsed = encoded.qualityUsed,
            savedWorthwhile = isWorthCompressing(item.sizeBytes, encoded.bytes.size.toLong())
        )
    }

    fun buildBatchWriteRequestIntentSender(
        context: Context,
        items: List<ScreenshotItem>
    ): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || items.isEmpty()) return null
        val contentUris = items
            .map { it.uri }
            .filter { it.scheme == "content" }
        if (contentUris.isEmpty()) return null
        return runCatching {
            MediaStore.createWriteRequest(context.contentResolver, contentUris).intentSender
        }.getOrNull()
    }

    suspend fun executeBatchCompression(
        context: Context,
        items: List<ScreenshotItem>,
        replaceOriginals: Boolean,
        format: CompressionOutputFormat = CompressionOutputFormat.JPEG,
        onProgress: (index: Int, total: Int, savedSoFar: Long, filename: String) -> Unit = { _, _, _, _ -> }
    ): CompressionExecutionResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext CompressionExecutionResult.Success(0, 0, 0L, emptyMap())
        }

        val resolver = context.contentResolver
        var processed = 0
        var skipped = 0
        var savedTotal = 0L
        val updatedSizes = LinkedHashMap<Long, Long>()

        for ((index, item) in items.withIndex()) {
            onProgress(index + 1, items.size, savedTotal, item.filename)

            val encoded = encodeWithFullResolutionAndExif(context, item, format)
            if (encoded == null || !isWorthCompressing(item.sizeBytes, encoded.bytes.size.toLong())) {
                skipped++
                continue
            }

            if (replaceOriginals) {
                try {
                    val overwritten = overwriteItemInPlace(context, item, encoded.bytes, format)
                    if (overwritten) {
                        val newSize = encoded.bytes.size.toLong()
                        savedTotal += (item.sizeBytes - newSize).coerceAtLeast(0L)
                        updatedSizes[item.id] = newSize
                        processed++
                    } else {
                        skipped++
                    }
                } catch (sec: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val uris = items.drop(index).map { it.uri }.filter { it.scheme == "content" }
                        if (uris.isNotEmpty()) {
                            val pi = MediaStore.createWriteRequest(resolver, uris)
                            return@withContext CompressionExecutionResult.RequiresWritePermission(pi.intentSender)
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                        return@withContext CompressionExecutionResult.RequiresWritePermission(
                            sec.userAction.actionIntent.intentSender
                        )
                    }
                    return@withContext CompressionExecutionResult.Error("Write permission denied while replacing ${item.filename}")
                }
            } else {
                val copied = saveCompressedCopy(context, item, encoded.bytes, format)
                if (copied) {
                    savedTotal += (item.sizeBytes - encoded.bytes.size.toLong()).coerceAtLeast(0L)
                    processed++
                } else {
                    skipped++
                }
            }
        }

        CompressionExecutionResult.Success(
            processedCount = processed,
            skippedCount = skipped,
            totalBytesSaved = savedTotal,
            replacedIdsToNewSizes = updatedSizes
        )
    }

    private data class EncodedImagePayload(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val qualityUsed: Int
    )

    private fun encodeWithFullResolutionAndExif(
        context: Context,
        item: ScreenshotItem,
        format: CompressionOutputFormat
    ): EncodedImagePayload? {
        val resolver = context.contentResolver
        val exifAttributes = LinkedHashMap<String, String>()
        var orientation = ExifInterface.ORIENTATION_NORMAL

        runCatching {
            val exif = resolver.openInputStream(item.uri)?.use { stream ->
                ExifInterface(stream)
            } ?: if (item.filePath.isNotBlank() && File(item.filePath).exists()) {
                ExifInterface(item.filePath)
            } else null

            if (exif != null) {
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                for (tag in PRESERVED_EXIF_TAGS) {
                    val value = exif.getAttribute(tag)
                    if (!value.isNullOrBlank()) {
                        exifAttributes[tag] = value
                    }
                }
            }
        }

        val rawBitmap = try {
            resolver.openInputStream(item.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: if (item.filePath.isNotBlank() && File(item.filePath).exists()) {
                BitmapFactory.decodeFile(item.filePath)
            } else null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        } ?: return null

        val uprightBitmap = applyExifOrientation(rawBitmap, orientation)
        if (uprightBitmap !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }

        val width = uprightBitmap.width
        val height = uprightBitmap.height
        val compressFmt = resolveBitmapCompressFormat(format)

        var chosenQuality = format.defaultQuality
        var encodedBytes = ByteArrayOutputStream().use { out ->
            uprightBitmap.compress(compressFmt, chosenQuality, out)
            out.toByteArray()
        }

        // Balanced perceptual fallback (still visually lossless 82%) if file remained >= 85% original size
        if (!isWorthCompressing(item.sizeBytes, encodedBytes.size.toLong()) && chosenQuality > 82) {
            chosenQuality = 82
            encodedBytes = ByteArrayOutputStream().use { out ->
                uprightBitmap.compress(compressFmt, chosenQuality, out)
                out.toByteArray()
            }
        }

        if (!uprightBitmap.isRecycled) {
            uprightBitmap.recycle()
        }

        val finalizedBytes = writeExifTagsViaTempFile(
            context = context,
            encodedBytes = encodedBytes,
            extension = format.extension,
            exifTags = exifAttributes,
            width = width,
            height = height
        )

        return EncodedImagePayload(
            bytes = finalizedBytes,
            width = width,
            height = height,
            qualityUsed = chosenQuality
        )
    }

    private fun resolveBitmapCompressFormat(format: CompressionOutputFormat): Bitmap.CompressFormat {
        return when (format) {
            CompressionOutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            CompressionOutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
    }

    private fun writeExifTagsViaTempFile(
        context: Context,
        encodedBytes: ByteArray,
        extension: String,
        exifTags: Map<String, String>,
        width: Int,
        height: Int
    ): ByteArray {
        if (exifTags.isEmpty()) return encodedBytes
        val tempFile = File.createTempFile("glimpse_exif_", ".$extension", context.cacheDir)
        return try {
            FileOutputStream(tempFile, false).use { it.write(encodedBytes) }
            runCatching {
                val exif = ExifInterface(tempFile.absolutePath)
                for ((tag, value) in exifTags) {
                    exif.setAttribute(tag, value)
                }
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                if (width > 0) exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
                if (height > 0) exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
                exif.saveAttributes()
            }
            tempFile.readBytes()
        } catch (_: Throwable) {
            encodedBytes
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun overwriteItemInPlace(
        context: Context,
        item: ScreenshotItem,
        bytes: ByteArray,
        format: CompressionOutputFormat
    ): Boolean {
        if (item.uri.scheme == "file" && item.filePath.isNotBlank()) {
            val target = File(item.filePath)
            FileOutputStream(target, false).use { it.write(bytes) }
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            return true
        }
        val resolver = context.contentResolver
        val out = runCatching { resolver.openOutputStream(item.uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(item.uri, "w")
            ?: return false
        out.use { it.write(bytes) }
        runCatching {
            val nowSec = System.currentTimeMillis() / 1000L
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                put(MediaStore.Images.Media.SIZE, bytes.size)
                if (format == CompressionOutputFormat.JPEG && item.filename.endsWith(".png", ignoreCase = true)) {
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                }
            }
            resolver.update(item.uri, cv, null, null)
        }
        return true
    }

    private fun saveCompressedCopy(
        context: Context,
        item: ScreenshotItem,
        bytes: ByteArray,
        format: CompressionOutputFormat
    ): Boolean {
        val resolver = context.contentResolver
        val baseName = item.filename.substringBeforeLast('.').ifBlank { "IMG_${item.id}" }
        val copyName = "${baseName}_compressed_${System.currentTimeMillis() % 100000}.${format.extension}"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, copyName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse_Compressed")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val targetUri = resolver.insert(collection, cv) ?: return false
        return try {
            resolver.openOutputStream(targetUri)?.use { it.write(bytes) }
                ?: run {
                    resolver.delete(targetUri, null, null)
                    return false
                }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                    put(MediaStore.Images.Media.SIZE, bytes.size)
                }
                resolver.update(targetUri, done, null, null)
            }
            true
        } catch (_: Throwable) {
            runCatching { resolver.delete(targetUri, null, null) }
            false
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
