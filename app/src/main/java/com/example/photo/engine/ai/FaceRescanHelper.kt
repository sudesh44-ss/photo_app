package com.example.photo.engine.ai

import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin geometry helpers for Photo Viewer `Rescan Faces` & Manual Face Tag Mode.
 */
object FaceRescanHelper {

    const val DUPLICATE_FACE_IOU_THRESHOLD = 0.5f
    const val RESCAN_MAX_DIM_PX = 1280
    const val RESCAN_MIN_FACE_SIZE = 0.04f

    /**
     * Maps a tap inside a `ContentScale.Fit` viewport back into normalized `[0f..1f]`
     * image coordinates, accounting for horizontal or vertical letterboxing.
     */
    fun mapViewTapToImageNormalized(
        tapX: Float,
        tapY: Float,
        viewWidth: Float,
        viewHeight: Float,
        imageWidth: Int,
        imageHeight: Int
    ): Pair<Float, Float>? {
        if (viewWidth <= 0f || viewHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) return null
        val imgAspect = imageWidth.toFloat() / imageHeight.toFloat()
        val viewAspect = viewWidth / viewHeight

        val renderW: Float
        val renderH: Float
        val offsetX: Float
        val offsetY: Float
        if (imgAspect > viewAspect) {
            renderW = viewWidth
            renderH = viewWidth / imgAspect
            offsetX = 0f
            offsetY = (viewHeight - renderH) * 0.5f
        } else {
            renderH = viewHeight
            renderW = viewHeight * imgAspect
            offsetX = (viewWidth - renderW) * 0.5f
            offsetY = 0f
        }

        val normX = ((tapX - offsetX) / renderW).coerceIn(0f, 1f)
        val normY = ((tapY - offsetY) / renderH).coerceIn(0f, 1f)
        return normX to normY
    }

    /**
     * Computes axis-aligned Intersection-over-Union between two normalized `[left, top, right, bottom]` boxes.
     */
    fun computeNormalizedIoU(a: NormalizedFaceBounds, b: NormalizedFaceBounds): Float {
        val ix1 = max(a.left, b.left)
        val iy1 = max(a.top, b.top)
        val ix2 = min(a.right, b.right)
        val iy2 = min(a.bottom, b.bottom)
        val interW = (ix2 - ix1).coerceAtLeast(0f)
        val interH = (iy2 - iy1).coerceAtLeast(0f)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f

        val areaA = (a.right - a.left).coerceAtLeast(0f) * (a.bottom - a.top).coerceAtLeast(0f)
        val areaB = (b.right - b.left).coerceAtLeast(0f) * (b.bottom - b.top).coerceAtLeast(0f)
        val union = areaA + areaB - interArea
        return if (union <= 1e-6f) 0f else (interArea / union).coerceIn(0f, 1f)
    }

    /**
     * Filters out candidates that strongly overlap already-saved face bounds (`IoU > 0.5f`).
     */
    fun filterNonOverlappingNewBounds(
        detected: List<NormalizedFaceBounds>,
        existing: List<NormalizedFaceBounds>,
        iouThreshold: Float = DUPLICATE_FACE_IOU_THRESHOLD
    ): List<NormalizedFaceBounds> {
        if (existing.isEmpty()) return detected
        return detected.filter { cand ->
            existing.none { saved -> computeNormalizedIoU(cand, saved) > iouThreshold }
        }
    }

    /**
     * Builds a clamped normalized square face box centered at `(centerX, centerY)`.
     */
    fun buildClampedManualBounds(
        centerX: Float,
        centerY: Float,
        halfSizeX: Float = 0.14f,
        halfSizeY: Float = 0.14f
    ): NormalizedFaceBounds {
        val hx = halfSizeX.coerceIn(0.05f, 0.45f)
        val hy = halfSizeY.coerceIn(0.05f, 0.45f)
        val cx = centerX.coerceIn(hx, 1f - hx)
        val cy = centerY.coerceIn(hy, 1f - hy)
        return NormalizedFaceBounds(
            left = (cx - hx).coerceIn(0f, 1f),
            top = (cy - hy).coerceIn(0f, 1f),
            right = (cx + hx).coerceIn(0f, 1f),
            bottom = (cy + hy).coerceIn(0f, 1f)
        )
    }
}
