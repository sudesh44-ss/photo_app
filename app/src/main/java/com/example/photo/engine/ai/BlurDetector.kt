package com.example.photo.engine.ai

import android.graphics.Bitmap
import kotlin.math.sqrt

data class BlurEvaluationResult(
    val sharpnessScore: Float?,
    val isBlurry: Boolean,
    val skippedReason: String? = null
)

/**
 * Zero-overhead, on-device Blur Detector reusing [FaceClusterMatcher.computeLaplacianVariance].
 *
 * - Evaluates the **center 60% crop** (ignoring outer borders).
 * - Guards against false positives: skips screenshots (`isScreenshot == true`),
 *   tiny thumbnails (`width < 256` or `height < 256`), and pure solid-color graphics.
 * - Single tuned constant [BLUR_SHARPNESS_THRESHOLD] for easy calibration.
 */
object BlurDetector {

    const val BLUR_SHARPNESS_THRESHOLD = 95f
    const val MIN_EVAL_DIMENSION = 256
    private const val CENTER_CROP_FRACTION = 0.60f
    private const val MIN_LUMA_STD_DEV = 3.5f

    /**
     * Pure-Kotlin evaluation on ARGB pixel array (unit-testable on JVM without Android stubs).
     */
    fun evaluatePixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        isScreenshot: Boolean,
        threshold: Float = BLUR_SHARPNESS_THRESHOLD
    ): BlurEvaluationResult {
        if (isScreenshot) {
            return BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "SCREENSHOT")
        }
        if (width < MIN_EVAL_DIMENSION || height < MIN_EVAL_DIMENSION || pixels.size < width * height) {
            return BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "TOO_SMALL")
        }

        val cropW = (width * CENTER_CROP_FRACTION).toInt().coerceAtLeast(16)
        val cropH = (height * CENTER_CROP_FRACTION).toInt().coerceAtLeast(16)
        val startX = (width - cropW) / 2
        val startY = (height - cropH) / 2

        val centerPixels = IntArray(cropW * cropH)
        var sumLuma = 0.0
        var sumLumaSq = 0.0
        var outIdx = 0
        for (y in startY until startY + cropH) {
            val rowOffset = y * width
            for (x in startX until startX + cropW) {
                val px = pixels[rowOffset + x]
                centerPixels[outIdx++] = px
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sumLuma += luma
                sumLumaSq += luma * luma
            }
        }

        val count = centerPixels.size.toDouble()
        val mean = sumLuma / count
        val variance = ((sumLumaSq / count) - (mean * mean)).coerceAtLeast(0.0)
        val stdDev = sqrt(variance).toFloat()
        if (stdDev < MIN_LUMA_STD_DEV) {
            // Pure solid-color graphic / blank frame — avoid false positive
            return BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "SOLID_COLOR")
        }

        val sharpness = FaceClusterMatcher.computeLaplacianVariance(centerPixels, cropW, cropH)
        return BlurEvaluationResult(
            sharpnessScore = sharpness,
            isBlurry = sharpness < threshold,
            skippedReason = null
        )
    }

    /**
     * Convenience wrapper for already-decoded Android [Bitmap]s during the single-decode scan pass.
     */
    fun evaluateBitmap(
        bitmap: Bitmap,
        isScreenshot: Boolean,
        threshold: Float = BLUR_SHARPNESS_THRESHOLD
    ): BlurEvaluationResult {
        if (isScreenshot) {
            return BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "SCREENSHOT")
        }
        if (bitmap.isRecycled || bitmap.width < MIN_EVAL_DIMENSION || bitmap.height < MIN_EVAL_DIMENSION) {
            return BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "TOO_SMALL")
        }
        return try {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            evaluatePixels(pixels, w, h, isScreenshot = false, threshold = threshold)
        } catch (_: Throwable) {
            BlurEvaluationResult(sharpnessScore = null, isBlurry = false, skippedReason = "ERROR")
        }
    }
}
