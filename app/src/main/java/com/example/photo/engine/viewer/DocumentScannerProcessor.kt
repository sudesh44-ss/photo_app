package com.example.photo.engine.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormPointF(val x: Float, val y: Float)

data class DocumentCornersNorm(
    val topLeft: NormPointF = NormPointF(0.08f, 0.08f),
    val topRight: NormPointF = NormPointF(0.92f, 0.08f),
    val bottomRight: NormPointF = NormPointF(0.92f, 0.92f),
    val bottomLeft: NormPointF = NormPointF(0.08f, 0.92f)
) {
    fun asList(): List<NormPointF> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun withCornerUpdated(index: Int, point: NormPointF): DocumentCornersNorm {
        val clamped = NormPointF(point.x.coerceIn(0.01f, 0.99f), point.y.coerceIn(0.01f, 0.99f))
        return when (index) {
            0 -> copy(topLeft = clamped)
            1 -> copy(topRight = clamped)
            2 -> copy(bottomRight = clamped)
            3 -> copy(bottomLeft = clamped)
            else -> this
        }
    }
}

enum class DocumentScanEnhancementMode(val label: String) {
    CLEAN_COLOR("Clean Color"),
    CRISP_BW("Crisp B&W"),
    ORIGINAL_WARPED("Original")
}

/**
 * Feature 7: Auto-Perspective Document Scanner & Shadow Remover.
 *
 * - Detects document/receipt/whiteboard/book page candidates.
 * - Estimates 4 document corners via contrast-gradient edge profiling.
 * - Warps arbitrary perspective quads upright via Android `Matrix.setPolyToPoly`.
 * - Normalizes uneven hand/desk shadow & glare using local background luminance estimation.
 * - Saves clean JPEG to `Pictures/Glimpse` or exports an A4 PDF via `DocumentAndSlidesExportEngine`.
 */
object DocumentScannerProcessor {

    private val DOC_KEYWORDS = setOf(
        "receipt", "invoice", "bill", "tax", "gst", "aadhaar", "pan card", "passport",
        "license", "document", "whiteboard", "notes", "ticket", "pass", "statement",
        "subtotal", "total", "rupees", "upi", "utr", "account", "page", "form"
    )

    private val DOC_CATEGORIES = setOf(
        "receipts", "receipts_upi", "ids", "ids_cards", "bills", "bills_invoices",
        "notes", "notes_text", "documents", "tickets", "tickets_passes", "finance"
    )

    fun isDocumentCandidate(item: ScreenshotItem): Boolean {
        if (item.isVideo) return false
        val cat = item.categoryId?.lowercase().orEmpty()
        if (cat in DOC_CATEGORIES || item.additionalCategoryIds.any { it.lowercase() in DOC_CATEGORIES }) {
            return true
        }
        val ct = item.contentType?.lowercase().orEmpty()
        if (ct.contains("document") || ct.contains("receipt") || ct.contains("whiteboard") ||
            ct.contains("invoice") || ct.contains("bill") || ct.contains("note")
        ) {
            return true
        }
        val ocr = item.ocrText?.trim().orEmpty()
        if (ocr.length >= 48) return true
        val combined = "${ocr.lowercase()} ${item.aiTitle?.lowercase().orEmpty()} ${item.topic?.lowercase().orEmpty()}"
        return DOC_KEYWORDS.any { combined.contains(it) }
    }

    fun computeWarpOutputDimensions(
        corners: DocumentCornersNorm,
        srcWidth: Int,
        srcHeight: Int
    ): Pair<Int, Int> {
        val w = srcWidth.coerceAtLeast(1).toFloat()
        val h = srcHeight.coerceAtLeast(1).toFloat()
        val topW = hypot((corners.topRight.x - corners.topLeft.x) * w, (corners.topRight.y - corners.topLeft.y) * h)
        val botW = hypot((corners.bottomRight.x - corners.bottomLeft.x) * w, (corners.bottomRight.y - corners.bottomLeft.y) * h)
        val leftH = hypot((corners.bottomLeft.x - corners.topLeft.x) * w, (corners.bottomLeft.y - corners.topLeft.y) * h)
        val rightH = hypot((corners.bottomRight.x - corners.topRight.x) * w, (corners.bottomRight.y - corners.topRight.y) * h)

        val outW = max(topW, botW).roundToInt().coerceIn(64, 2800)
        val outH = max(leftH, rightH).roundToInt().coerceIn(64, 2800)
        return outW to outH
    }

    /**
     * Pure pixel illumination normalizer removing desk/hand shadows and glare spikes while keeping
     * crisp ink strokes and color highlights.
     */
    internal fun normalizeIlluminationPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        mode: DocumentScanEnhancementMode
    ): IntArray {
        if (mode == DocumentScanEnhancementMode.ORIGINAL_WARPED || width <= 0 || height <= 0) {
            return pixels.copyOf()
        }

        val gridCols = 10
        val gridRows = 12
        val cellBg = FloatArray(gridCols * gridRows) { 235f }
        val hist = IntArray(64)

        for (gy in 0 until gridRows) {
            val yStart = (gy * height) / gridRows
            val yEnd = ((gy + 1) * height) / gridRows
            for (gx in 0 until gridCols) {
                val xStart = (gx * width) / gridCols
                val xEnd = ((gx + 1) * width) / gridCols
                hist.fill(0)
                var total = 0
                val stepY = max(1, (yEnd - yStart) / 16)
                val stepX = max(1, (xEnd - xStart) / 16)
                var y = yStart
                while (y < yEnd) {
                    val row = y * width
                    var x = xStart
                    while (x < xEnd) {
                        val c = pixels[row + x]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        val luma = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
                        hist[luma shr 2]++
                        total++
                        x += stepX
                    }
                    y += stepY
                }
                if (total > 0) {
                    val targetCount = (total * 0.85f).roundToInt()
                    var acc = 0
                    var p85 = 220f
                    for (bin in 0 until 64) {
                        acc += hist[bin]
                        if (acc >= targetCount) {
                            p85 = (bin * 4 + 2).toFloat().coerceIn(72f, 255f)
                            break
                        }
                    }
                    cellBg[gy * gridCols + gx] = p85
                }
            }
        }

        val out = IntArray(width * height)
        for (y in 0 until height) {
            val fy = ((y.toFloat() / height.toFloat()) * (gridRows - 1)).coerceIn(0f, (gridRows - 1).toFloat())
            val gy0 = fy.toInt().coerceIn(0, gridRows - 2)
            val wy = fy - gy0
            val row = y * width
            for (x in 0 until width) {
                val fx = ((x.toFloat() / width.toFloat()) * (gridCols - 1)).coerceIn(0f, (gridCols - 1).toFloat())
                val gx0 = fx.toInt().coerceIn(0, gridCols - 2)
                val wx = fx - gx0

                val b00 = cellBg[gy0 * gridCols + gx0]
                val b10 = cellBg[gy0 * gridCols + gx0 + 1]
                val b01 = cellBg[(gy0 + 1) * gridCols + gx0]
                val b11 = cellBg[(gy0 + 1) * gridCols + gx0 + 1]
                val localPaper = (b00 + (b10 - b00) * wx) * (1f - wy) +
                    (b01 + (b11 - b01) * wx) * wy
                val gain = (248f / localPaper.coerceAtLeast(65f)).coerceIn(0.85f, 2.6f)

                val c = pixels[row + x]
                var r = (((c shr 16) and 0xFF) * gain)
                var g = (((c shr 8) and 0xFF) * gain)
                var b = ((c and 0xFF) * gain)

                val luma = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 255f)
                if (mode == DocumentScanEnhancementMode.CRISP_BW) {
                    // Clean adaptive threshold-like S-curve for black ink on white paper
                    val norm = luma / 255f
                    val crisp = when {
                        norm > 0.74f -> 253f
                        norm < 0.36f -> norm * 110f
                        else -> ((norm - 0.36f) / 0.38f) * 213f + 40f
                    }.roundToInt().coerceIn(0, 255)
                    out[row + x] = (0xFF shl 24) or (crisp shl 16) or (crisp shl 8) or crisp
                } else {
                    if (luma > 205f) {
                        val push = ((luma - 205f) / 50f).coerceIn(0f, 1f) * 0.55f
                        r += (252f - r) * push
                        g += (252f - g) * push
                        b += (252f - b) * push
                    } else if (luma < 130f) {
                        val boost = 0.88f
                        r *= boost
                        g *= boost
                        b *= boost
                    }
                    out[row + x] = (0xFF shl 24) or
                        (r.roundToInt().coerceIn(0, 255) shl 16) or
                        (g.roundToInt().coerceIn(0, 255) shl 8) or
                        b.roundToInt().coerceIn(0, 255)
                }
            }
        }
        return out
    }

    /**
     * Estimates clean paper boundaries from luminance transition gradients along each inset strip.
     */
    fun detectInitialCorners(bitmap: Bitmap): DocumentCornersNorm {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 32 || h < 32) return DocumentCornersNorm()

        val scaledW = 160
        val scaledH = ((h.toFloat() / w.toFloat()) * scaledW).roundToInt().coerceIn(48, 220)
        val small = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
        val px = IntArray(scaledW * scaledH)
        small.getPixels(px, 0, scaledW, 0, 0, scaledW, scaledH)
        if (small !== bitmap && !small.isRecycled) small.recycle()

        fun lumaAt(x: Int, y: Int): Int {
            val c = px[y * scaledW + x]
            return (299 * ((c shr 16) and 0xFF) + 587 * ((c shr 8) and 0xFF) + 114 * (c and 0xFF)) / 1000
        }

        // Probe outer edge strips looking for significant gradient jump
        var leftEdge = 0.06f
        var rightEdge = 0.94f
        var topEdge = 0.06f
        var bottomEdge = 0.94f

        val midY = scaledH / 2
        var bestLeftGrad = 18
        for (x in 3 until scaledW / 3) {
            val g = abs(lumaAt(x + 2, midY) - lumaAt(x - 2, midY))
            if (g > bestLeftGrad) {
                bestLeftGrad = g
                leftEdge = x.toFloat() / scaledW.toFloat()
            }
        }
        var bestRightGrad = 18
        for (x in (scaledW - 4) downTo (scaledW * 2) / 3) {
            val g = abs(lumaAt(x - 2, midY) - lumaAt(x + 2, midY))
            if (g > bestRightGrad) {
                bestRightGrad = g
                rightEdge = x.toFloat() / scaledW.toFloat()
            }
        }

        val midX = scaledW / 2
        var bestTopGrad = 18
        for (y in 3 until scaledH / 3) {
            val g = abs(lumaAt(midX, y + 2) - lumaAt(midX, y - 2))
            if (g > bestTopGrad) {
                bestTopGrad = g
                topEdge = y.toFloat() / scaledH.toFloat()
            }
        }
        var bestBotGrad = 18
        for (y in (scaledH - 4) downTo (scaledH * 2) / 3) {
            val g = abs(lumaAt(midX, y - 2) - lumaAt(midX, y + 2))
            if (g > bestBotGrad) {
                bestBotGrad = g
                bottomEdge = y.toFloat() / scaledH.toFloat()
            }
        }

        leftEdge = leftEdge.coerceIn(0.03f, 0.25f)
        rightEdge = rightEdge.coerceIn(0.75f, 0.97f)
        topEdge = topEdge.coerceIn(0.03f, 0.25f)
        bottomEdge = bottomEdge.coerceIn(0.75f, 0.97f)

        return DocumentCornersNorm(
            topLeft = NormPointF(leftEdge, topEdge),
            topRight = NormPointF(rightEdge, topEdge),
            bottomRight = NormPointF(rightEdge, bottomEdge),
            bottomLeft = NormPointF(leftEdge, bottomEdge)
        )
    }

    fun warpAndEnhanceDocument(
        source: Bitmap,
        corners: DocumentCornersNorm,
        mode: DocumentScanEnhancementMode
    ): Bitmap {
        val (outW, outH) = computeWarpOutputDimensions(corners, source.width, source.height)
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()
        val srcPts = floatArrayOf(
            corners.topLeft.x * srcW, corners.topLeft.y * srcH,
            corners.topRight.x * srcW, corners.topRight.y * srcH,
            corners.bottomRight.x * srcW, corners.bottomRight.y * srcH,
            corners.bottomLeft.x * srcW, corners.bottomLeft.y * srcH
        )
        val dstPts = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )
        val matrix = Matrix().apply {
            setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        }
        val warped = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(warped)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)

        if (mode == DocumentScanEnhancementMode.ORIGINAL_WARPED) {
            return warped
        }
        val pixels = IntArray(outW * outH)
        warped.getPixels(pixels, 0, outW, 0, 0, outW, outH)
        val enhanced = normalizeIlluminationPixels(pixels, outW, outH, mode)
        warped.setPixels(enhanced, 0, outW, 0, 0, outW, outH)
        return warped
    }

    suspend fun loadSourceBitmap(
        context: Context,
        item: ScreenshotItem,
        maxDim: Int = 2048
    ): Bitmap? = withContext(Dispatchers.Default) {
        ImageEditorPipeline.decodeBoundedBitmap(
            context = context.applicationContext ?: context,
            uri = item.uri,
            filePath = item.filePath,
            maxDimension = maxDim,
            imageId = item.id
        )
    }

    suspend fun exportEnhancedImage(
        context: Context,
        scannedBitmap: Bitmap,
        baseTitle: String
    ): ViewerExportResult? = withContext(Dispatchers.IO) {
        val safeBase = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse_Doc" }
        val fileName = "${safeBase}_scanned_${System.currentTimeMillis()}.jpg"
        val bytes = ByteArrayOutputStream().use { bos ->
            scannedBitmap.compress(Bitmap.CompressFormat.JPEG, 95, bos)
            bos.toByteArray()
        }
        val uri = DocumentAndSlidesExportEngine.writeBytesToPicturesGlimpse(
            context = context,
            displayName = fileName,
            bytes = bytes
        ) ?: return@withContext null

        InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = false, isResumeSweep = false)
        ViewerExportResult(
            uri = uri,
            displayName = fileName,
            mimeType = "image/jpeg",
            folderDisplay = "Pictures/Glimpse"
        )
    }

    suspend fun exportScannedPdf(
        context: Context,
        scannedBitmap: Bitmap,
        baseTitle: String
    ): ViewerExportResult? = withContext(Dispatchers.IO) {
        val safeBase = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse_Doc" }
        val fileName = "${safeBase}_${System.currentTimeMillis()}.pdf"
        val pdfBytes = DocumentAndSlidesExportEngine.buildA4PdfBytes(scannedBitmap)
        val uri = DocumentAndSlidesExportEngine.writeBytesToDocumentsExports(
            context = context,
            displayName = fileName,
            mimeType = "application/pdf",
            bytes = pdfBytes
        ) ?: return@withContext null

        ViewerExportResult(
            uri = uri,
            displayName = fileName,
            mimeType = "application/pdf",
            folderDisplay = "Documents/Glimpse_Exports"
        )
    }
}
