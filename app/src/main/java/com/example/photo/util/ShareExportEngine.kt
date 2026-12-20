package com.example.photo.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class SharePrepareOptions(
    val stripExifLocation: Boolean = false,
    val balancedQuality: Boolean = false,
    val shareAsZip: Boolean = false
)

data class PreparedSharePayload(
    val uris: List<Uri>,
    val mimeType: String,
    val primaryFilename: String,
    val preparedFiles: List<File> = emptyList()
)

/**
 * Handles privacy scrubbing (`ExifInterface` & re-encoding), `1080p` messaging compression,
 * `.zip` archive bundling inside `cacheDir/shared_exports/`, clipboard image copying,
 * and clean gallery export without mutating any original files.
 */
object ShareExportEngine {

    const val EXPORT_CACHE_SUBDIR: String = "shared_exports"
    const val BALANCED_MAX_LONG_EDGE_PX: Int = 1920

    fun getExportCacheDir(context: Context): File =
        File(context.cacheDir, EXPORT_CACHE_SUBDIR).apply { mkdirs() }

    fun deduplicateEntryName(candidate: String, usedNames: MutableSet<String>): String {
        val clean = candidate.trim().ifBlank { "media_item" }
        if (usedNames.add(clean)) return clean
        val dot = clean.lastIndexOf('.')
        val stem = if (dot > 0) clean.substring(0, dot) else clean
        val ext = if (dot > 0) clean.substring(dot) else ""
        var counter = 2
        while (true) {
            val next = "${stem}_$counter$ext"
            if (usedNames.add(next)) return next
            counter++
        }
    }

    fun formatTotalBytes(totalBytes: Long): String {
        if (totalBytes <= 0L) return "0 KB"
        val kb = totalBytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    suspend fun prepareItemsForShare(
        context: Context,
        items: List<ScreenshotItem>,
        options: SharePrepareOptions
    ): PreparedSharePayload = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext PreparedSharePayload(emptyList(), "*/*", "")
        }

        val exportDir = getExportCacheDir(context)
        val cleanupCutoff = System.currentTimeMillis() - (6L * 60L * 60L * 1000L)
        exportDir.listFiles()?.forEach { f ->
            if (f.lastModified() < cleanupCutoff) {
                runCatching { f.delete() }
            }
        }

        val processedEntries = mutableListOf<Pair<String, File?>>()
        val preparedUris = mutableListOf<Uri>()
        val preparedFiles = mutableListOf<File>()

        for (item in items) {
            val sourceUri = ShareHelper.getShareableUri(context, item)
            if (!item.isVideo && options.stripExifLocation && !options.balancedQuality) {
                val cleanFile = ShareMetadataSanitizer.sanitizeToCleanShareFile(context, item, sourceUri)
                if (cleanFile != null) {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cleanFile
                    )
                    preparedUris.add(uri)
                    preparedFiles.add(cleanFile)
                    processedEntries.add(cleanFile.name to cleanFile)
                    continue
                }
            }
            val needsImageRewrite = !item.isVideo && (options.stripExifLocation || options.balancedQuality)
            if (needsImageRewrite) {
                val cleanFile = createCleanImageCopy(
                    context = context,
                    item = item,
                    sourceUri = sourceUri,
                    exportDir = exportDir,
                    balancedQuality = options.balancedQuality,
                    stripExifLocation = options.stripExifLocation
                )
                if (cleanFile != null) {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cleanFile
                    )
                    preparedUris.add(uri)
                    preparedFiles.add(cleanFile)
                    processedEntries.add(cleanFile.name to cleanFile)
                    continue
                }
            }

            if (options.shareAsZip) {
                val copied = copySourceToExportFile(context, item, sourceUri, exportDir)
                processedEntries.add((copied?.name ?: item.filename) to copied)
                if (copied != null) preparedFiles.add(copied)
            }
            preparedUris.add(sourceUri)
        }

        if (options.shareAsZip && items.size >= 2) {
            val zipStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val zipFile = File(exportDir, "Glimpse_Share_$zipStamp.zip")
            val usedNames = mutableSetOf<String>()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                items.forEachIndexed { idx, item ->
                    val entryPair = processedEntries.getOrNull(idx)
                    val entryFile = entryPair?.second
                    val rawName = entryPair?.first ?: item.filename
                    val entryName = deduplicateEntryName(rawName, usedNames)
                    zos.putNextEntry(ZipEntry(entryName))
                    openItemInputStream(context, item, entryFile)?.use { input ->
                        input.copyTo(zos, bufferSize = 16_384)
                    }
                    zos.closeEntry()
                }
            }
            val zipUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
            return@withContext PreparedSharePayload(
                uris = listOf(zipUri),
                mimeType = "application/zip",
                primaryFilename = zipFile.name,
                preparedFiles = listOf(zipFile)
            )
        }

        val mimeType = if (preparedUris.size == 1) {
            ShareHelper.resolveMimeType(context, preparedUris.first(), items.first().filename)
        } else {
            ShareHelper.resolveCommonMimeType(context, items)
        }

        PreparedSharePayload(
            uris = preparedUris,
            mimeType = mimeType,
            primaryFilename = items.first().filename,
            preparedFiles = preparedFiles
        )
    }

    suspend fun copyPrimaryItemToClipboard(
        context: Context,
        item: ScreenshotItem,
        stripExifLocation: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val prepared = prepareItemsForShare(
            context = context,
            items = listOf(item),
            options = SharePrepareOptions(stripExifLocation = stripExifLocation)
        )
        val uri = prepared.uris.firstOrNull() ?: return@withContext false
        withContext(Dispatchers.Main) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newUri(context.contentResolver, item.filename, uri))
                true
            }.getOrDefault(false)
        }
    }

    suspend fun exportItemsToDeviceDownloads(
        context: Context,
        items: List<ScreenshotItem>,
        options: SharePrepareOptions
    ): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0
        val prepared = prepareItemsForShare(context, items, options)
        var saved = 0
        prepared.uris.forEachIndexed { idx, uri ->
            val name = prepared.primaryFilename.takeIf { prepared.uris.size == 1 }
                ?: items.getOrNull(idx)?.filename
                ?: "Glimpse_${System.currentTimeMillis()}_$idx"
            val mime = ShareHelper.resolveMimeType(context, uri, name)
            val values = android.content.ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Glimpse")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@forEachIndexed
            val ok = runCatching {
                resolver.openOutputStream(destUri)?.use { out ->
                    resolver.openInputStream(uri)?.use { input ->
                        input.copyTo(out)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                true
            }.getOrDefault(false)
            if (ok) saved++
        }
        saved
    }

    fun buildTargetedShareIntent(
        context: Context,
        payload: PreparedSharePayload,
        packageName: String?,
        activityName: String?,
        shortcutId: String? = null
    ): Intent {
        val intent = if (payload.uris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = payload.mimeType
                payload.uris.firstOrNull()?.let { uri ->
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, payload.primaryFilename, uri)
                }
                putExtra(Intent.EXTRA_TITLE, payload.primaryFilename)
            }
        } else {
            val streamUris = ArrayList(payload.uris)
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = payload.mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, streamUris)
                val first = streamUris.first()
                val clip = ClipData.newUri(context.contentResolver, "Shared media", first)
                for (i in 1 until streamUris.size) {
                    clip.addItem(ClipData.Item(streamUris[i]))
                }
                clipData = clip
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!packageName.isNullOrBlank()) {
            if (!activityName.isNullOrBlank()) {
                intent.setClassName(packageName, activityName)
            } else {
                intent.setPackage(packageName)
            }
        }
        if (!shortcutId.isNullOrBlank()) {
            intent.putExtra(Intent.EXTRA_SHORTCUT_ID, shortcutId)
        }
        return intent
    }

    private fun openItemInputStream(
        context: Context,
        item: ScreenshotItem,
        overrideFile: File?
    ): InputStream? {
        if (overrideFile != null && overrideFile.exists()) {
            return FileInputStream(overrideFile)
        }
        if (item.isHidden && !item.vaultFilePath.isNullOrBlank()) {
            val vaultFile = File(item.vaultFilePath)
            if (vaultFile.exists()) return FileInputStream(vaultFile)
        }
        val pathFile = if (item.filePath.isNotBlank()) File(item.filePath) else null
        if (pathFile != null && pathFile.exists()) {
            return FileInputStream(pathFile)
        }
        return runCatching { context.contentResolver.openInputStream(item.uri) }.getOrNull()
    }

    private fun copySourceToExportFile(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri,
        exportDir: File
    ): File? {
        val safeName = item.filename.ifBlank { "media_${item.id}" }
        val outFile = File(exportDir, "${item.id}_$safeName")
        val copied = runCatching {
            openItemInputStream(context, item, null)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output, 16_384) }
                true
            } ?: run {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output, 16_384) }
                    true
                } ?: false
            }
        }.getOrDefault(false)
        return outFile.takeIf { copied && outFile.exists() }
    }

    private fun createCleanImageCopy(
        context: Context,
        item: ScreenshotItem,
        sourceUri: Uri,
        exportDir: File,
        balancedQuality: Boolean,
        stripExifLocation: Boolean
    ): File? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, item, sourceUri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            if (balancedQuality) {
                var maxDim = maxOf(srcW, srcH)
                while (maxDim / sampleSize > BALANCED_MAX_LONG_EDGE_PX * 2) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = openStream(context, item, sourceUri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val orientation = readExifOrientation(context, item, sourceUri)
            val upright = applyExifOrientation(decoded, orientation)
            if (upright !== decoded && !decoded.isRecycled) decoded.recycle()

            val finalBitmap = if (balancedQuality && maxOf(upright.width, upright.height) > BALANCED_MAX_LONG_EDGE_PX) {
                val scale = BALANCED_MAX_LONG_EDGE_PX.toFloat() / maxOf(upright.width, upright.height).toFloat()
                val dstW = (upright.width * scale).toInt().coerceAtLeast(1)
                val dstH = (upright.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(upright, dstW, dstH, true).also {
                    if (it !== upright && !upright.isRecycled) upright.recycle()
                }
            } else {
                upright
            }

            val base = item.filename.substringBeforeLast('.').ifBlank { "glimpse_${item.id}" }
            val suffix = buildString {
                if (stripExifLocation) append("_clean")
                if (balancedQuality) append("_1080p")
            }
            val outFile = File(exportDir, "${base}${suffix}.jpg")
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, if (balancedQuality) 86 else 94, fos)
            }
            if (!finalBitmap.isRecycled) finalBitmap.recycle()

            // Explicitly ensure no GPS/camera metadata attributes exist
            if (stripExifLocation) {
                ShareMetadataSanitizer.stripMetadataKeepingOrientation(
                    targetFile = outFile,
                    preservedOrientation = ExifInterface.ORIENTATION_NORMAL
                )
            }
            outFile.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Throwable) {
            null
        }
    }

    private fun openStream(context: Context, item: ScreenshotItem, sourceUri: Uri): InputStream? {
        if (item.isHidden && !item.vaultFilePath.isNullOrBlank()) {
            val f = File(item.vaultFilePath)
            if (f.exists()) return FileInputStream(f)
        }
        return runCatching { context.contentResolver.openInputStream(sourceUri) }.getOrNull()
            ?: item.filePath.takeIf { it.isNotBlank() }?.let { File(it).takeIf(File::exists) }?.let { FileInputStream(it) }
    }

    private fun readExifOrientation(context: Context, item: ScreenshotItem, sourceUri: Uri): Int {
        return runCatching {
            openStream(context, item, sourceUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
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

    val STRIPPED_EXIF_TAGS = ShareMetadataSanitizer.SENSITIVE_EXIF_TAGS
}
