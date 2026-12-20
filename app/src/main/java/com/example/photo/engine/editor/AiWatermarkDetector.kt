package com.example.photo.engine.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Collections
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin normalized rectangle (`0f..1f` fraction of image width/height)
 * backing [WatermarkMaskSpec] so unit tests and UI overlays stay independent of Android stubs.
 */
data class NormalizedWatermarkBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/**
 * Corner AI Watermark detection output with feathered mask expansion (`6dp–8dp` equivalent pixels).
 */
data class WatermarkMaskSpec(
    val boundingBox: RectF,
    val providerLabel: String,
    val confidence: Float,
    val normalizedBox: NormalizedWatermarkBox,
    val featherRadiusPx: Int = 8,
    val isBottomLeft: Boolean = false
)

internal data class WatermarkDetectionCandidate(
    val pixelLeft: Float,
    val pixelTop: Float,
    val pixelRight: Float,
    val pixelBottom: Float,
    val normalizedBox: NormalizedWatermarkBox,
    val providerLabel: String,
    val confidence: Float,
    val isBottomLeft: Boolean
)

/**
 * Asynchronous on-device corner ROI detector (`18% × 12%` bottom-right & bottom-left)
 * identifying translucent 4-point Gemini sparkle badges (`✦`), Meta AI pill / ring badges,
 * and ChatGPT / DALL·E / Claude corner stamps.
 */
object AiWatermarkDetector {

    const val MIN_CONFIDENCE_THRESHOLD: Float = 0.72f
    const val CORNER_ROI_WIDTH_FRACTION: Float = 0.18f
    const val CORNER_ROI_HEIGHT_FRACTION: Float = 0.12f
    const val TIGHT_MASK_PADDING_PX: Int = 3
    const val TIGHT_FEATHER_RADIUS_PX: Int = 3
    private const val MAX_DETECTION_ANALYSIS_DIM: Int = 1024

    private val cacheLock = Any()
    private val detectionCache: MutableMap<Long, WatermarkMaskSpec?> = Collections.synchronizedMap(
        object : LinkedHashMap<Long, WatermarkMaskSpec?>(48, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, WatermarkMaskSpec?>?): Boolean {
                return size > 48
            }
        }
    )

    fun clearCache() {
        synchronized(cacheLock) { detectionCache.clear() }
    }

    /**
     * Loads and analyzes bottom-right and bottom-left `18% × 12%` corner ROIs on [Dispatchers.Default],
     * scaling the normalized box back cleanly to the image's natural dimensions ([naturalWidth] × [naturalHeight]).
     */
    suspend fun detectForMedia(
        context: Context,
        imageId: Long,
        uri: Uri,
        filePath: String,
        naturalWidth: Int,
        naturalHeight: Int
    ): WatermarkMaskSpec? {
        synchronized(cacheLock) {
            if (detectionCache.containsKey(imageId)) {
                return detectionCache[imageId]
            }
        }
        val detected = withContext(Dispatchers.Default) {
            val bitmap = withContext(Dispatchers.IO) {
                decodeAnalysisBitmap(context, uri, filePath)
            } ?: return@withContext null
            try {
                detectCornerWatermark(
                    bitmap = bitmap,
                    targetWidth = naturalWidth.takeIf { it > 0 } ?: bitmap.width,
                    targetHeight = naturalHeight.takeIf { it > 0 } ?: bitmap.height
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
        synchronized(cacheLock) {
            detectionCache[imageId] = detected
        }
        return detected
    }

    /**
     * Runs corner ROI detection directly on an in-memory [Bitmap].
     */
    fun detectCornerWatermark(
        bitmap: Bitmap,
        targetWidth: Int = bitmap.width,
        targetHeight: Int = bitmap.height
    ): WatermarkMaskSpec? {
        if (bitmap.isRecycled || bitmap.width < 64 || bitmap.height < 64) return null
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val candidate = detectCornerWatermarkPixels(
            pixels = pixels,
            width = w,
            height = h,
            targetWidth = targetWidth,
            targetHeight = targetHeight
        ) ?: return null
        return WatermarkMaskSpec(
            boundingBox = RectF(
                candidate.pixelLeft,
                candidate.pixelTop,
                candidate.pixelRight,
                candidate.pixelBottom
            ),
            providerLabel = candidate.providerLabel,
            confidence = candidate.confidence,
            normalizedBox = candidate.normalizedBox,
            featherRadiusPx = TIGHT_FEATHER_RADIUS_PX,
            isBottomLeft = candidate.isBottomLeft
        )
    }

    /**
     * Pure pixel-array corner ROI analyzer (Bottom-Right & Bottom-Left `18% × 12%`) returning
     * `null` unless [WatermarkDetectionCandidate.confidence] >= [MIN_CONFIDENCE_THRESHOLD].
     * Callable directly from JVM unit tests.
     */
    internal fun detectCornerWatermarkPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        targetWidth: Int = width,
        targetHeight: Int = height
    ): WatermarkDetectionCandidate? {
        if (pixels.size < width * height || width < 64 || height < 64) return null

        val roiW = max(24, (width * CORNER_ROI_WIDTH_FRACTION).roundToInt()).coerceAtMost(width / 2)
        val roiH = max(18, (height * CORNER_ROI_HEIGHT_FRACTION).roundToInt()).coerceAtMost(height / 2)

        val br = analyzeCornerRoi(
            pixels = pixels,
            imgW = width,
            imgH = height,
            roiX0 = width - roiW,
            roiY0 = height - roiH,
            roiW = roiW,
            roiH = roiH,
            isBottomLeft = false
        )
        val bl = analyzeCornerRoi(
            pixels = pixels,
            imgW = width,
            imgH = height,
            roiX0 = 0,
            roiY0 = height - roiH,
            roiW = roiW,
            roiH = roiH,
            isBottomLeft = true
        )

        val best = listOfNotNull(br, bl).maxByOrNull { it.confidence } ?: return null
        if (best.confidence < MIN_CONFIDENCE_THRESHOLD) return null

        // Tight watermark-only masking: at most 3px feather margin around the badge silhouette
        val padPx = TIGHT_MASK_PADDING_PX.toFloat()
        val rawLeft = (best.normalizedBox.left * targetWidth - padPx).coerceIn(0f, (targetWidth - 2).toFloat())
        val rawTop = (best.normalizedBox.top * targetHeight - padPx).coerceIn(0f, (targetHeight - 2).toFloat())
        val rawRight = (best.normalizedBox.right * targetWidth + padPx).coerceIn(rawLeft + 2f, targetWidth.toFloat())
        val rawBottom = (best.normalizedBox.bottom * targetHeight + padPx).coerceIn(rawTop + 2f, targetHeight.toFloat())

        val norm = NormalizedWatermarkBox(
            left = (rawLeft / targetWidth).coerceIn(0f, 1f),
            top = (rawTop / targetHeight).coerceIn(0f, 1f),
            right = (rawRight / targetWidth).coerceIn(0f, 1f),
            bottom = (rawBottom / targetHeight).coerceIn(0f, 1f)
        )
        return best.copy(
            pixelLeft = rawLeft,
            pixelTop = rawTop,
            pixelRight = rawRight,
            pixelBottom = rawBottom,
            normalizedBox = norm
        )
    }

    private fun analyzeCornerRoi(
        pixels: IntArray,
        imgW: Int,
        imgH: Int,
        roiX0: Int,
        roiY0: Int,
        roiW: Int,
        roiH: Int,
        isBottomLeft: Boolean
    ): WatermarkDetectionCandidate? {
        if (roiW < 16 || roiH < 12) return null

        // Estimate background luminance & chroma along the outer quiet margin + upper ROI collar
        val lumSamples = IntArray(roiW * roiH)
        var bgSumR = 0L
        var bgSumG = 0L
        var bgSumB = 0L
        var bgCount = 0
        for (ry in 0 until roiH) {
            val py = roiY0 + ry
            val rowOff = py * imgW
            for (rx in 0 until roiW) {
                val px = roiX0 + rx
                val c = pixels[rowOff + px]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 30 + g * 59 + b * 11) / 100
                lumSamples[ry * roiW + rx] = lum
                val isMargin = ry < 2 || rx < 2 || rx >= roiW - 2
                if (isMargin) {
                    bgSumR += r
                    bgSumG += g
                    bgSumB += b
                    bgCount++
                }
            }
        }
        if (bgCount == 0) return null
        val bgR = (bgSumR / bgCount).toInt()
        val bgG = (bgSumG / bgCount).toInt()
        val bgB = (bgSumB / bgCount).toInt()
        val bgLum = (bgR * 30 + bgG * 59 + bgB * 11) / 100

        // Reject noisy textured corners that fluctuate wildly even on the outer quiet ring
        var bgVar = 0L
        for (rx in 0 until roiW) {
            val d = lumSamples[rx] - bgLum
            bgVar += d * d
        }
        val marginStd = kotlin.math.sqrt(bgVar.toDouble() / max(1, roiW))
        if (marginStd > 26.0) return null

        // Find salient watermark mask pixels inside the ROI interior
        val fgMask = BooleanArray(roiW * roiH)
        var minX = roiW
        var minY = roiH
        var maxX = -1
        var maxY = -1
        var fgCount = 0
        var colorfulFgCount = 0
        var blueVioletFgCount = 0
        var edgeHits = 0

        for (ry in 2 until roiH - 1) {
            val py = roiY0 + ry
            val rowOff = py * imgW
            for (rx in 2 until roiW - 2) {
                val px = roiX0 + rx
                val c = pixels[rowOff + px]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = lumSamples[ry * roiW + rx]
                val diffBg = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                val lumDelta = abs(lum - bgLum)
                val chroma = max(r, max(g, b)) - min(r, min(g, b))

                val isSalient = lumDelta >= 24 || diffBg >= 64
                if (isSalient) {
                    fgMask[ry * roiW + rx] = true
                    fgCount++
                    if (chroma >= 28) colorfulFgCount++
                    if (b >= 130 && (b - r > 20 || (r > 100 && b > 140 && g < b))) {
                        blueVioletFgCount++
                    }
                    if (rx < minX) minX = rx
                    if (rx > maxX) maxX = rx
                    if (ry < minY) minY = ry
                    if (ry > maxY) maxY = ry

                    val rightLum = lumSamples[ry * roiW + (rx + 1)]
                    val downLum = lumSamples[(ry + 1) * roiW + rx]
                    if (abs(lum - rightLum) >= 18 || abs(lum - downLum) >= 18) {
                        edgeHits++
                    }
                }
            }
        }

        // Prune outlier UI text/borders separated from the tightest corner cluster
        if (fgCount < 16 || maxX <= minX || maxY <= minY) return null
        val rowCounts = IntArray(roiH)
        for (ry in minY..maxY) {
            var rc = 0
            val off = ry * roiW
            for (rx in minX..maxX) {
                if (fgMask[off + rx]) rc++
            }
            rowCounts[ry] = rc
        }
        // Walk upward from bottom-most active row; stop if there is a >= 4px blank gap separating distant paragraph text
        var trimmedTop = maxY
        var gapRows = 0
        for (ry in maxY downTo minY) {
            if (rowCounts[ry] > 0) {
                trimmedTop = ry
                gapRows = 0
            } else {
                gapRows++
                if (gapRows >= 4 && trimmedTop < maxY) break
            }
        }
        if (trimmedTop > minY) {
            var newMinX = roiW
            var newMaxX = -1
            var newFg = 0
            var newColor = 0
            var newBlue = 0
            for (ry in minY until trimmedTop) {
                val off = ry * roiW
                for (rx in minX..maxX) fgMask[off + rx] = false
            }
            for (ry in trimmedTop..maxY) {
                val off = ry * roiW
                for (rx in minX..maxX) {
                    if (fgMask[off + rx]) {
                        newFg++
                        if (rx < newMinX) newMinX = rx
                        if (rx > newMaxX) newMaxX = rx
                        val c = pixels[(roiY0 + ry) * imgW + (roiX0 + rx)]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        if (max(r, max(g, b)) - min(r, min(g, b)) >= 28) newColor++
                        if (b >= 130 && (b - r > 20 || (r > 100 && b > 140 && g < b))) newBlue++
                    }
                }
            }
            minY = trimmedTop
            if (newMaxX > newMinX && newFg >= 16) {
                minX = newMinX
                maxX = newMaxX
                fgCount = newFg
                colorfulFgCount = newColor
                blueVioletFgCount = newBlue
            } else {
                return null
            }
        }

        val boxW = (maxX - minX + 1).toFloat()
        val boxH = (maxY - minY + 1).toFloat()
        val boxArea = boxW * boxH
        val roiArea = (roiW * roiH).toFloat()

        // Must be compact badge-sized inside ROI, never touching > 72% of entire ROI
        val areaRatio = boxArea / roiArea
        if (areaRatio < 0.018f || areaRatio > 0.72f) return null
        val fillDensity = fgCount.toFloat() / boxArea
        if (fillDensity < 0.14f || fillDensity > 0.94f) return null

        val aspect = boxW / boxH
        val edgeDensity = edgeHits.toFloat() / max(1f, fgCount.toFloat())
        val colorFraction = colorfulFgCount.toFloat() / max(1f, fgCount.toFloat())
        val blueVioletFraction = blueVioletFgCount.toFloat() / max(1f, fgCount.toFloat())

        // Classify corner provider badge
        var provider = "AI"
        var score = 0.62f

        // 1. Gemini 4-point Sparkle Star (`✦`) — bottom-right, near-square, axial lobes > 45° corners
        if (!isBottomLeft && aspect in 0.62f..1.55f && boxW >= 8f && boxH >= 8f) {
            val starScore = measureFourPointStarScore(
                fgMask = fgMask,
                roiW = roiW,
                minX = minX,
                minY = minY,
                maxX = maxX,
                maxY = maxY
            )
            if (starScore >= 0.42f && edgeDensity >= 0.16f) {
                provider = "Gemini"
                score = (0.64f + starScore * 0.34f).coerceIn(0f, 0.98f)
            }
        }

        // 2. Meta AI (`Imagined with AI` horizontal pill OR glowing blue-violet ring mark)
        if (provider == "AI") {
            val isMetaPill = aspect >= 2.0f && fillDensity in 0.28f..0.90f && edgeDensity >= 0.14f
            val isMetaRing = blueVioletFraction >= 0.25f && aspect in 0.72f..1.45f
            if (isMetaPill || isMetaRing) {
                provider = "Meta AI"
                score = if (isMetaRing) {
                    (0.74f + blueVioletFraction * 0.22f).coerceIn(0f, 0.96f)
                } else {
                    (0.70f + (aspect.coerceAtMost(4.5f) / 16f) + (edgeDensity * 0.18f)).coerceIn(0f, 0.94f)
                }
            }
        }

        // 3. ChatGPT / DALL·E multicolor bar/rosette or Claude / AI corner stamp
        if (provider == "AI" && !isBottomLeft) {
            if (colorFraction >= 0.35f && edgeDensity >= 0.15f) {
                provider = "ChatGPT"
                score = (0.72f + colorFraction * 0.22f).coerceIn(0f, 0.94f)
            } else if (edgeDensity >= 0.20f && fillDensity in 0.18f..0.80f && aspect in 0.7f..4.2f) {
                provider = "Claude"
                score = (0.66f + edgeDensity * 0.30f).coerceIn(0f, 0.90f)
            }
        }

        val norm = NormalizedWatermarkBox(
            left = ((roiX0 + minX).toFloat() / imgW).coerceIn(0f, 1f),
            top = ((roiY0 + minY).toFloat() / imgH).coerceIn(0f, 1f),
            right = ((roiX0 + maxX + 1).toFloat() / imgW).coerceIn(0f, 1f),
            bottom = ((roiY0 + maxY + 1).toFloat() / imgH).coerceIn(0f, 1f)
        )
        return WatermarkDetectionCandidate(
            pixelLeft = (roiX0 + minX).toFloat(),
            pixelTop = (roiY0 + minY).toFloat(),
            pixelRight = (roiX0 + maxX + 1).toFloat(),
            pixelBottom = (roiY0 + maxY + 1).toFloat(),
            normalizedBox = norm,
            providerLabel = provider,
            confidence = score,
            isBottomLeft = isBottomLeft
        )
    }

    /**
     * Measures how strongly foreground mask aligns with a 4-point star (`✦`):
     * high density along the center horizontal + vertical crossbars vs. lower density in outer 45° diagonal quadrants.
     */
    private fun measureFourPointStarScore(
        fgMask: BooleanArray,
        roiW: Int,
        minX: Int,
        minY: Int,
        maxX: Int,
        maxY: Int
    ): Float {
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val cx = minX + bw / 2
        val cy = minY + bh / 2

        var axisHits = 0
        var axisTotal = 0
        for (ry in minY..maxY) {
            for (rx in minX..maxX) {
                val onAxis = abs(rx - cx) <= max(1, bw / 8) || abs(ry - cy) <= max(1, bh / 8)
                val inCornerQuad = abs(rx - cx) >= max(2, bw / 3) && abs(ry - cy) >= max(2, bh / 3)
                val isFg = fgMask[ry * roiW + rx]
                if (onAxis) {
                    axisTotal++
                    if (isFg) axisHits++
                }
                if (inCornerQuad && !isFg) {
                    axisHits++
                    axisTotal++
                } else if (inCornerQuad && isFg) {
                    axisTotal++
                }
            }
        }
        return if (axisTotal > 0) axisHits.toFloat() / axisTotal.toFloat() else 0f
    }

    private fun decodeAnalysisBitmap(
        context: Context,
        uri: Uri,
        filePath: String
    ): Bitmap? {
        return try {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri, filePath)?.use {
                BitmapFactory.decodeStream(it, null, optsBounds)
            }
            val srcW = optsBounds.outWidth
            val srcH = optsBounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null
            var sample = 1
            while ((srcW / sample) > MAX_DETECTION_ANALYSIS_DIM * 2 || (srcH / sample) > MAX_DETECTION_ANALYSIS_DIM * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            openStream(context, uri, filePath)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun openStream(context: Context, uri: Uri, filePath: String): InputStream? {
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            if (f.exists()) return FileInputStream(f)
        }
        return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
    }
}
