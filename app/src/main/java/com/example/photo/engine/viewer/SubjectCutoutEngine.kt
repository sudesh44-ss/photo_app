package com.example.photo.engine.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SubjectCutoutResult(
    val cutoutBitmap: Bitmap,
    val contentUri: Uri,
    val subjectNormBounds: CutoutNormBounds,
    val foregroundFraction: Float
)

data class CutoutNormBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class MaskPixelBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/**
 * 1-Tap Smart Subject Cutout & Sticker Maker Engine:
 * 1. Runs on-device ML Kit `SelfieSegmentation` (`SINGLE_IMAGE_MODE`, raw size mask).
 * 2. When no human figure dominates (e.g., pets, sneakers, cars, food, products),
 *    falls back to tap-seeded foreground color/edge saliency extraction around `(tapNormX, tapNormY)`.
 * 3. Tight-crops onto an `ARGB_8888` transparent PNG, writes to `cacheDir/shared_exports/`,
 *    and exposes Clipboard URI Copy, `Pictures/Glimpse_Stickers/` PNG Save, and Android Share.
 */
object SubjectCutoutEngine {

    private const val STICKERS_SUBFOLDER = "Glimpse_Stickers"

    suspend fun extractSubjectCutout(
        context: Context,
        imageUri: Uri,
        filePath: String,
        imageId: Long,
        tapNormX: Float = 0.5f,
        tapNormY: Float = 0.5f
    ): SubjectCutoutResult? = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext ?: context
        val sourceBitmap = ImageEditorPipeline.decodeBoundedBitmap(
            context = appContext,
            uri = imageUri,
            filePath = filePath,
            maxDimension = 1440,
            imageId = imageId
        ) ?: return@withContext null

        val width = sourceBitmap.width
        val height = sourceBitmap.height
        if (width < 16 || height < 16) return@withContext null

        val selfieMask = runSelfieSegmentationMask(sourceBitmap, width, height)
        val selfieCoverage = selfieMask?.let { computeForegroundFraction(it) } ?: 0f

        val finalMask = if (selfieMask != null && selfieCoverage in 0.03f..0.95f) {
            selfieMask
        } else {
            val pixels = IntArray(width * height)
            sourceBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            computeTapSaliencyMask(
                pixels = pixels,
                width = width,
                height = height,
                tapNormX = tapNormX.coerceIn(0.15f, 0.85f),
                tapNormY = tapNormY.coerceIn(0.15f, 0.85f)
            )
        }

        val coverage = computeForegroundFraction(finalMask)
        if (coverage < 0.015f) {
            if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
            return@withContext null
        }

        val cropBounds = computeMaskBoundingRect(finalMask, width, height, paddingPx = 14)
        val cutout = renderTransparentCutout(sourceBitmap, finalMask, width, height, cropBounds)
        if (!sourceBitmap.isRecycled) sourceBitmap.recycle()

        val shareUri = withContext(Dispatchers.IO) {
            writeCutoutCachePng(appContext, cutout, "sticker_${System.currentTimeMillis()}.png")
        } ?: return@withContext null

        SubjectCutoutResult(
            cutoutBitmap = cutout,
            contentUri = shareUri,
            subjectNormBounds = CutoutNormBounds(
                left = cropBounds.left.toFloat() / width.toFloat(),
                top = cropBounds.top.toFloat() / height.toFloat(),
                right = cropBounds.right.toFloat() / width.toFloat(),
                bottom = cropBounds.bottom.toFloat() / height.toFloat()
            ),
            foregroundFraction = coverage
        )
    }

    private suspend fun runSelfieSegmentationMask(
        bitmap: Bitmap,
        targetW: Int,
        targetH: Int
    ): FloatArray? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        return try {
            val segMask = suspendCancellableCoroutine<SegmentationMask?> { cont ->
                segmenter.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { mask -> if (cont.isActive) cont.resume(mask) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } ?: return null

            val maskW = segMask.width
            val maskH = segMask.height
            val buffer = segMask.buffer
            buffer.rewind()
            val raw = FloatArray(maskW * maskH)
            for (i in raw.indices) {
                raw[i] = if (buffer.hasRemaining()) buffer.float else 0f
            }
            if (maskW == targetW && maskH == targetH) {
                raw
            } else {
                bilinearUpscaleMask(raw, maskW, maskH, targetW, targetH)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    internal fun bilinearUpscaleMask(
        src: FloatArray,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int
    ): FloatArray {
        val out = FloatArray(dstW * dstH)
        if (srcW <= 1 || srcH <= 1) return out
        val scaleX = (srcW - 1).toFloat() / max(1, dstW - 1).toFloat()
        val scaleY = (srcH - 1).toFloat() / max(1, dstH - 1).toFloat()
        for (y in 0 until dstH) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, srcH - 2)
            val wy = fy - y0
            val row0 = y0 * srcW
            val row1 = (y0 + 1) * srcW
            val outRow = y * dstW
            for (x in 0 until dstW) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, srcW - 2)
                val wx = fx - x0
                val c00 = src[row0 + x0]
                val c10 = src[row0 + x0 + 1]
                val c01 = src[row1 + x0]
                val c11 = src[row1 + x0 + 1]
                val top = c00 + (c10 - c00) * wx
                val bot = c01 + (c11 - c01) * wx
                out[outRow + x] = (top + (bot - top) * wy).coerceIn(0f, 1f)
            }
        }
        return out
    }

    /**
     * Pure Kotlin foreground saliency extractor for pets/objects when human selfie mask isn't present.
     * Samples the border distribution as background prior and radial distance + color contrast
     * from `(tapNormX, tapNormY)`.
     */
    internal fun computeTapSaliencyMask(
        pixels: IntArray,
        width: Int,
        height: Int,
        tapNormX: Float = 0.5f,
        tapNormY: Float = 0.5f
    ): FloatArray {
        val out = FloatArray(width * height)
        if (width <= 2 || height <= 2 || pixels.size < width * height) return out

        var bgR = 0f
        var bgG = 0f
        var bgB = 0f
        var bgCount = 0
        val step = max(1, min(width, height) / 48)
        for (x in 0 until width step step) {
            for (y in listOf(0, 2, height - 3, height - 1)) {
                val py = y.coerceIn(0, height - 1)
                val c = pixels[py * width + x]
                bgR += (c shr 16) and 0xFF
                bgG += (c shr 8) and 0xFF
                bgB += c and 0xFF
                bgCount++
            }
        }
        for (y in 0 until height step step) {
            for (x in listOf(0, 2, width - 3, width - 1)) {
                val px = x.coerceIn(0, width - 1)
                val c = pixels[y * width + px]
                bgR += (c shr 16) and 0xFF
                bgG += (c shr 8) and 0xFF
                bgB += c and 0xFF
                bgCount++
            }
        }
        if (bgCount > 0) {
            bgR /= bgCount
            bgG /= bgCount
            bgB /= bgCount
        }

        val cx = (tapNormX * width).roundToInt().coerceIn(0, width - 1)
        val cy = (tapNormY * height).roundToInt().coerceIn(0, height - 1)
        var fgR = 0f
        var fgG = 0f
        var fgB = 0f
        var fgCount = 0
        val patchR = max(4, min(width, height) / 24)
        for (dy in -patchR..patchR) {
            val py = (cy + dy).coerceIn(0, height - 1)
            for (dx in -patchR..patchR) {
                val px = (cx + dx).coerceIn(0, width - 1)
                val c = pixels[py * width + px]
                fgR += (c shr 16) and 0xFF
                fgG += (c shr 8) and 0xFF
                fgB += c and 0xFF
                fgCount++
            }
        }
        if (fgCount > 0) {
            fgR /= fgCount
            fgG /= fgCount
            fgB /= fgCount
        }

        val normRadius = max(width, height) * 0.45f
        for (y in 0 until height) {
            val row = y * width
            val dy = (y - cy).toFloat()
            for (x in 0 until width) {
                val c = pixels[row + x]
                val r = ((c shr 16) and 0xFF).toFloat()
                val g = ((c shr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()

                val dBg = hypot(hypot(r - bgR, g - bgG), b - bgB)
                val dFg = hypot(hypot(r - fgR, g - fgG), b - fgB)
                val dist = hypot((x - cx).toFloat(), dy) / normRadius

                val colorLikelihood = ((dBg - 0.55f * dFg) / 95f)
                val spatialPrior = exp(-(dist * dist) * 1.15f)
                val rawProb = (0.55f + colorLikelihood) * 0.65f + spatialPrior * 0.45f - 0.30f
                val alpha = ((rawProb - 0.38f) / 0.24f).coerceIn(0f, 1f)
                out[row + x] = alpha
            }
        }
        return out
    }

    internal fun computeForegroundFraction(mask: FloatArray, threshold: Float = 0.45f): Float {
        if (mask.isEmpty()) return 0f
        var count = 0
        for (v in mask) {
            if (v >= threshold) count++
        }
        return count.toFloat() / mask.size.toFloat()
    }

    internal fun computeMaskPixelBounds(
        mask: FloatArray,
        width: Int,
        height: Int,
        paddingPx: Int = 12,
        threshold: Float = 0.40f
    ): MaskPixelBounds {
        var minX = width
        var minY = height
        var maxX = 0
        var maxY = 0
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (mask[row + x] >= threshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) {
            return MaskPixelBounds(0, 0, width, height)
        }
        return MaskPixelBounds(
            left = (minX - paddingPx).coerceIn(0, width - 1),
            top = (minY - paddingPx).coerceIn(0, height - 1),
            right = (maxX + paddingPx + 1).coerceIn(1, width),
            bottom = (maxY + paddingPx + 1).coerceIn(1, height)
        )
    }

    internal fun computeMaskBoundingRect(
        mask: FloatArray,
        width: Int,
        height: Int,
        paddingPx: Int = 12,
        threshold: Float = 0.40f
    ): Rect {
        val b = computeMaskPixelBounds(mask, width, height, paddingPx, threshold)
        return Rect(b.left, b.top, b.right, b.bottom)
    }

    private fun renderTransparentCutout(
        source: Bitmap,
        mask: FloatArray,
        width: Int,
        height: Int,
        bounds: Rect
    ): Bitmap {
        val outW = bounds.width().coerceAtLeast(1)
        val outH = bounds.height().coerceAtLeast(1)
        val srcPixels = IntArray(width * height)
        source.getPixels(srcPixels, 0, width, 0, 0, width, height)
        val outPixels = IntArray(outW * outH)

        for (y in 0 until outH) {
            val sy = bounds.top + y
            val srcRow = sy * width
            val outRow = y * outW
            for (x in 0 until outW) {
                val sx = bounds.left + x
                val prob = mask[srcRow + sx]
                // Smooth soft edge matte between 0.35 and 0.65
                val alphaFloat = ((prob - 0.35f) / 0.30f).coerceIn(0f, 1f)
                val alpha = (alphaFloat * 255f).roundToInt().coerceIn(0, 255)
                val rgb = srcPixels[srcRow + sx] and 0x00FFFFFF
                outPixels[outRow + x] = (alpha shl 24) or rgb
            }
        }

        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also {
            it.setPixels(outPixels, 0, outW, 0, 0, outW, outH)
        }
    }

    private fun writeCutoutCachePng(context: Context, bitmap: Bitmap, fileName: String): Uri? {
        return try {
            val dir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } catch (_: Throwable) {
            null
        }
    }

    fun copyStickerToClipboard(context: Context, result: SubjectCutoutResult): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            val clip = ClipData.newUri(context.contentResolver, "Glimpse Sticker", result.contentUri)
            clipboard.setPrimaryClip(clip)
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun saveStickerPngToPictures(
        context: Context,
        cutoutBitmap: Bitmap,
        baseName: String = "Glimpse_Sticker"
    ): Uri? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val safeName = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse_Sticker" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.png"
        val savedUri = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$STICKERS_SUBFOLDER")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    cutoutBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                cv.clear()
                cv.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    STICKERS_SUBFOLDER
                ).apply { mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { cutoutBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), arrayOf("image/png"), null)
                Uri.fromFile(file)
            }
        } catch (_: Throwable) {
            null
        }
        if (savedUri != null) {
            InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = false, isResumeSweep = false)
        }
        savedUri
    }

    fun launchShareStickerIntent(context: Context, stickerUri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, stickerUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Sticker").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
