package com.example.photo.engine.ai

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Stage 1 & Stage 5 Core Computer Vision Math Utilities:
 * - 3x3 Laplacian variance sharpness (`calculateSharpness`)
 * - Mean Y luminance brightness (`calculateAverageBrightness`)
 * - Unit-norm L2 normalization & cosine similarity for 512D embeddings
 */
object FaceMathUtils {

    const val MIN_CLUSTERING_SHARPNESS = 100.0
    const val MIN_NEW_CLUSTER_SHARPNESS = 150.0
    const val DIM_LIGHT_BRIGHTNESS_THRESHOLD = 75.0

    /**
     * Converts aligned bitmap to grayscale luminance and runs a 3x3 discrete Laplacian
     * kernel (`4*center - top - bottom - left - right`) returning pixel variance (`sigma^2`).
     */
    fun calculateSharpness(bitmap: Bitmap): Double {
        if (bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8) return 0.0
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return calculateSharpnessFromPixels(pixels, w, h)
    }

    fun calculateSharpnessFromPixels(pixels: IntArray, width: Int, height: Int): Double {
        if (width < 8 || height < 8 || pixels.size < width * height) return 0.0
        val count = width * height
        val lumas = DoubleArray(count)
        for (i in 0 until count) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            lumas[i] = 0.299 * r + 0.587 * g + 0.114 * b
        }

        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val lap = 4.0 * lumas[row + x] -
                    lumas[(y - 1) * width + x] -
                    lumas[(y + 1) * width + x] -
                    lumas[row + x - 1] -
                    lumas[row + x + 1]
                sum += lap
                sumSq += lap * lap
                n++
            }
        }
        if (n <= 0) return 0.0
        val mean = sum / n
        return ((sumSq / n) - (mean * mean)).coerceAtLeast(0.0)
    }

    /**
     * Computes mean Y luminance (`0.0..255.0`) across the crop.
     * Values `< 75.0` indicate dim lighting requiring YUV CLAHE normalization.
     */
    fun calculateAverageBrightness(bitmap: Bitmap): Double {
        if (bitmap.isRecycled || bitmap.width < 1 || bitmap.height < 1) return 0.0
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return calculateAverageBrightnessFromPixels(pixels, w, h)
    }

    fun calculateAverageBrightnessFromPixels(pixels: IntArray, width: Int, height: Int): Double {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return 0.0
        val count = width * height
        var sumY = 0.0
        for (i in 0 until count) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sumY += 0.299 * r + 0.587 * g + 0.114 * b
        }
        return (sumY / count).coerceIn(0.0, 255.0)
    }

    fun computeNormalizedFaceQuality(
        sharpnessVariance: Double,
        faceWidthPx: Float,
        yawAngle: Float
    ): Float {
        val sharpScore = ((sharpnessVariance - 80.0) / 320.0).toFloat().coerceIn(0f, 1f)
        val sizeScore = ((faceWidthPx - 56f) / 140f).coerceIn(0f, 1f)
        val poseScore = (1f - (abs(yawAngle) / 40f)).coerceIn(0f, 1f)
        return (0.50f * sharpScore + 0.30f * sizeScore + 0.20f * poseScore).coerceIn(0f, 1f)
    }

    fun l2Normalize(vector: FloatArray): FloatArray {
        if (vector.isEmpty()) return vector
        var sumSq = 0.0
        for (v in vector) {
            sumSq += (v * v).toDouble()
        }
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-6f) return vector
        return FloatArray(vector.size) { i -> vector[i] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-9) (dot / denom).toFloat().coerceIn(-1f, 1f) else 0f
    }
}
