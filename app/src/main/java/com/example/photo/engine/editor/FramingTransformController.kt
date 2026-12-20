package com.example.photo.engine.editor

import android.graphics.Matrix
import kotlin.math.abs
import kotlin.math.min

/**
 * Deterministic geometry & viewport fitting controller shared by Photo Editor's
 * live Compose preview and `ImageEditorPipeline.applyGeometry(...)` full-res export.
 *
 * Transformation order (`Rotate` -> `Straighten` -> `Mirror` -> `Crop`):
 * 1. Discrete `rotationQuarterTurns * 90f` around source center (swapping bounds for 90°/270°)
 * 2. Fine `straightenDeg` + inscribed scale around center
 * 3. Center-pivot `mirrorHorizontal` / `mirrorVertical` in the rotated viewport space
 * 4. Normalized `[cropRect]` extraction
 */
object FramingTransformController {

    fun normalizeQuarterTurns(turns: Int): Int = ((turns % 4) + 4) % 4

    fun quarterTurnsAngleDegrees(turns: Int): Int = normalizeQuarterTurns(turns) * 90

    fun computeRotatedDimensions(
        baseWidth: Int,
        baseHeight: Int,
        quarterTurns: Int
    ): Pair<Int, Int> {
        val norm = normalizeQuarterTurns(quarterTurns)
        return if (norm % 2 != 0) {
            baseHeight.coerceAtLeast(1) to baseWidth.coerceAtLeast(1)
        } else {
            baseWidth.coerceAtLeast(1) to baseHeight.coerceAtLeast(1)
        }
    }

    /**
     * Computes exact `ContentScale.Fit` viewport `(widthPx, heightPx)` inside `[containerW, containerH]`
     * taking swapped `90° / 270°` rotation and active crop bounds into account so rotated images
     * stay 100% centered with zero clipping or off-center gaps.
     */
    fun computeFittedViewportSize(
        sourceWidth: Int,
        sourceHeight: Int,
        quarterTurns: Int,
        cropRect: CropRectNorm,
        applyCropBounds: Boolean,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Pair<Float, Float> {
        val (rotW, rotH) = computeRotatedDimensions(sourceWidth, sourceHeight, quarterTurns)
        val clamped = cropRect.clamped()
        val effW = if (applyCropBounds && !cropRect.isFull) rotW * clamped.width else rotW.toFloat()
        val effH = if (applyCropBounds && !cropRect.isFull) rotH * clamped.height else rotH.toFloat()
        val safeContainerW = containerWidthPx.coerceAtLeast(1f)
        val safeContainerH = containerHeightPx.coerceAtLeast(1f)
        val scale = min(safeContainerW / effW.coerceAtLeast(1f), safeContainerH / effH.coerceAtLeast(1f))
        return (effW * scale).coerceAtLeast(1f) to (effH * scale).coerceAtLeast(1f)
    }

    /**
     * Builds the Android graphics [Matrix] executing `Rotate -> Straighten -> Mirror` strictly around
     * the center pivot `(outWidth / 2f, outHeight / 2f)`.
     */
    fun buildFramingBitmapMatrix(
        srcWidth: Int,
        srcHeight: Int,
        outWidth: Int,
        outHeight: Int,
        quarterTurns: Int,
        straightenDeg: Float,
        mirrorHorizontal: Boolean,
        mirrorVertical: Boolean
    ): Matrix {
        val normTurns = normalizeQuarterTurns(quarterTurns)
        val m = Matrix()
        m.postTranslate(-srcWidth * 0.5f, -srcHeight * 0.5f)
        if (normTurns != 0) {
            m.postRotate(normTurns * 90f)
        }
        if (abs(straightenDeg) > 0.05f) {
            val zoomCover = HorizonAndPerspectiveEngine.computeInscribedRotationScale(
                width = outWidth,
                height = outHeight,
                degrees = straightenDeg
            )
            m.postRotate(straightenDeg)
            m.postScale(zoomCover, zoomCover)
        }
        if (mirrorHorizontal || mirrorVertical) {
            m.postScale(if (mirrorHorizontal) -1f else 1f, if (mirrorVertical) -1f else 1f)
        }
        m.postTranslate(outWidth * 0.5f, outHeight * 0.5f)
        return m
    }

    fun rotateCropRectClockwise(crop: CropRectNorm): CropRectNorm {
        val c = crop.clamped()
        return CropRectNorm(
            left = 1f - c.bottom,
            top = c.left,
            right = 1f - c.top,
            bottom = c.right
        ).clamped()
    }

    fun rotateCropRectCounterClockwise(crop: CropRectNorm): CropRectNorm {
        val c = crop.clamped()
        return CropRectNorm(
            left = c.top,
            top = 1f - c.right,
            right = c.bottom,
            bottom = 1f - c.left
        ).clamped()
    }

    fun mirrorCropRectHorizontal(crop: CropRectNorm): CropRectNorm {
        val c = crop.clamped()
        return CropRectNorm(
            left = 1f - c.right,
            top = c.top,
            right = 1f - c.left,
            bottom = c.bottom
        ).clamped()
    }

    fun mirrorCropRectVertical(crop: CropRectNorm): CropRectNorm {
        val c = crop.clamped()
        return CropRectNorm(
            left = c.left,
            top = 1f - c.bottom,
            right = c.right,
            bottom = 1f - c.top
        ).clamped()
    }
}
