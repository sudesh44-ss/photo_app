package com.example.photo.engine.ai

import android.graphics.Bitmap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Zero-OpenCV Stage-4 YUV CLAHE Dim-Light Face Enhancer.
 *
 * Converts RGB -> YUV, applies 4x4 tile-grid Contrast Limited Adaptive Histogram Equalization
 * (`clipLimit = 2.5f`) with bilinear interpolation EXCLUSIVELY on luminance Y, and reconstructs
 * RGB preserving original U and V chrominance channels to recover facial contours without
 * shifting skin tone or amplifying color noise.
 */
object FaceLightingEnhancer {

    const val CLAHE_GRID_SIZE = 4
    const val CLAHE_CLIP_LIMIT = 2.5f

    /**
     * Applies 4x4 YUV CLAHE ONLY when [avgBrightness] is below [FaceMathUtils.DIM_LIGHT_BRIGHTNESS_THRESHOLD] (`75.0`).
     * Returns [alignedBitmap] unchanged when lighting is already adequate.
     */
    fun enhanceIfDimLight(
        alignedBitmap: Bitmap,
        avgBrightness: Double = FaceMathUtils.calculateAverageBrightness(alignedBitmap)
    ): Bitmap {
        if (alignedBitmap.isRecycled || alignedBitmap.width < 16 || alignedBitmap.height < 16) {
            return alignedBitmap
        }
        if (avgBrightness >= FaceMathUtils.DIM_LIGHT_BRIGHTNESS_THRESHOLD) {
            return alignedBitmap
        }

        val w = alignedBitmap.width
        val h = alignedBitmap.height
        val pixels = IntArray(w * h)
        alignedBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val enhancedPixels = enhanceYuvClahePixels(
            pixels = pixels,
            width = w,
            height = h,
            gridSize = CLAHE_GRID_SIZE,
            clipLimit = CLAHE_CLIP_LIMIT
        )
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(enhancedPixels, 0, w, 0, 0, w, h)
        }
    }

    fun enhanceYuvClahePixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        gridSize: Int = CLAHE_GRID_SIZE,
        clipLimit: Float = CLAHE_CLIP_LIMIT
    ): IntArray {
        if (width < 8 || height < 8 || pixels.size < width * height) return pixels

        val count = width * height
        val yVals = IntArray(count)
        val uVals = DoubleArray(count)
        val vVals = DoubleArray(count)

        // 1. RGB -> YUV (BT.601 full-range)
        for (i in 0 until count) {
            val px = pixels[i]
            val r = ((px shr 16) and 0xFF).toDouble()
            val g = ((px shr 8) and 0xFF).toDouble()
            val b = (px and 0xFF).toDouble()

            val y = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt().coerceIn(0, 255)
            val u = -0.168736 * r - 0.331264 * g + 0.5 * b
            val v = 0.5 * r - 0.418688 * g - 0.081312 * b
            yVals[i] = y
            uVals[i] = u
            vVals[i] = v
        }

        // 2. Build clipped CDF lookup tables on 4x4 grid tiles exclusively over Y
        val grid = gridSize.coerceIn(2, 8)
        val tileW = width.toFloat() / grid.toFloat()
        val tileH = height.toFloat() / grid.toFloat()
        val cdfs = Array(grid) { Array(grid) { FloatArray(256) } }

        for (ty in 0 until grid) {
            val yStart = (ty * tileH).roundToInt().coerceIn(0, height - 1)
            val yEnd = ((ty + 1) * tileH).roundToInt().coerceIn(yStart + 1, height)
            for (tx in 0 until grid) {
                val xStart = (tx * tileW).roundToInt().coerceIn(0, width - 1)
                val xEnd = ((tx + 1) * tileW).roundToInt().coerceIn(xStart + 1, width)

                val hist = IntArray(256)
                var tilePixels = 0
                for (yy in yStart until yEnd) {
                    val row = yy * width
                    for (xx in xStart until xEnd) {
                        hist[yVals[row + xx]]++
                        tilePixels++
                    }
                }
                if (tilePixels <= 0) {
                    for (bin in 0..255) cdfs[ty][tx][bin] = bin.toFloat()
                    continue
                }

                // Clip histogram & redistribute excess uniformly
                val clipCount = max(1, ((tilePixels / 256.0f) * clipLimit).roundToInt())
                var excess = 0
                for (bin in 0..255) {
                    if (hist[bin] > clipCount) {
                        excess += hist[bin] - clipCount
                        hist[bin] = clipCount
                    }
                }
                val bonusEach = excess / 256
                val remainder = excess % 256
                for (bin in 0..255) {
                    hist[bin] += bonusEach + if (bin < remainder) 1 else 0
                }

                var cdf = 0
                var firstNonZero = -1
                val scale = 255.0f / tilePixels.toFloat()
                for (bin in 0..255) {
                    cdf += hist[bin]
                    if (hist[bin] > 0 && firstNonZero == -1) firstNonZero = cdf
                    cdfs[ty][tx][bin] = if (firstNonZero == -1 || tilePixels <= firstNonZero) {
                        (cdf * scale).coerceIn(0f, 255f)
                    } else {
                        (((cdf - firstNonZero).toFloat() / (tilePixels - firstNonZero).toFloat()) * 255f).coerceIn(0f, 255f)
                    }
                }
            }
        }

        // 3. Bilinear interpolation of Y across tile centers & reconstruct RGB with untouched U/V
        val out = IntArray(count)
        for (py in 0 until height) {
            val fy = (py + 0.5f) / tileH - 0.5f
            val ty0 = floor(fy).toInt().coerceIn(0, grid - 1)
            val ty1 = min(grid - 1, ty0 + 1)
            val wy = (fy - ty0).coerceIn(0f, 1f)

            val row = py * width
            for (px in 0 until width) {
                val idx = row + px
                val yBin = yVals[idx]
                val fx = (px + 0.5f) / tileW - 0.5f
                val tx0 = floor(fx).toInt().coerceIn(0, grid - 1)
                val tx1 = min(grid - 1, tx0 + 1)
                val wx = (fx - tx0).coerceIn(0f, 1f)

                val c00 = cdfs[ty0][tx0][yBin]
                val c10 = cdfs[ty0][tx1][yBin]
                val c01 = cdfs[ty1][tx0][yBin]
                val c11 = cdfs[ty1][tx1][yBin]

                val top = c00 + wx * (c10 - c00)
                val bottom = c01 + wx * (c11 - c01)
                val newY = (top + wy * (bottom - top)).toDouble()

                val u = uVals[idx]
                val v = vVals[idx]
                val r = (newY + 1.402 * v).roundToInt().coerceIn(0, 255)
                val g = (newY - 0.344136 * u - 0.714136 * v).roundToInt().coerceIn(0, 255)
                val b = (newY + 1.772 * u).roundToInt().coerceIn(0, 255)
                val alpha = pixels[idx] and -0x1000000
                out[idx] = alpha or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}
