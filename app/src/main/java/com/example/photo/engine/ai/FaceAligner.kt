package com.example.photo.engine.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceLandmark
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure pixel-space bounding box helper (independent of Android RectF stubs for JVM unit testing).
 */
data class PixelBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = max(0f, right - left)
    val height: Float get() = max(0f, bottom - top)
    val area: Float get() = width * height
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * Overlapping quadrant crop window in decoded bitmap pixel coordinates.
 */
data class TileWindow(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Normalized 0f..1f face bounds stored in SQLite and rendered in ViewerScreen.
 */
data class NormalizedFaceBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun toJsonString(): String = JSONObject().apply {
        put("left", left.toDouble())
        put("top", top.toDouble())
        put("right", right.toDouble())
        put("bottom", bottom.toDouble())
    }.toString()

    companion object {
        fun fromPixelBox(box: PixelBox, imageWidth: Int, imageHeight: Int): NormalizedFaceBounds {
            val w = max(1, imageWidth).toFloat()
            val h = max(1, imageHeight).toFloat()
            val l = (box.left / w).coerceIn(0f, 1f)
            val t = (box.top / h).coerceIn(0f, 1f)
            val r = (box.right / w).coerceIn(l, 1f)
            val b = (box.bottom / h).coerceIn(t, 1f)
            return NormalizedFaceBounds(l, t, r, b)
        }

        fun parseJson(raw: String): NormalizedFaceBounds? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val l = obj.optDouble("left", Double.NaN).toFloat()
                val t = obj.optDouble("top", Double.NaN).toFloat()
                val r = obj.optDouble("right", Double.NaN).toFloat()
                val b = obj.optDouble("bottom", Double.NaN).toFloat()
                if (l.isNaN() || t.isNaN() || r.isNaN() || b.isNaN()) return null
                NormalizedFaceBounds(
                    left = l.coerceIn(0f, 1f),
                    top = t.coerceIn(0f, 1f),
                    right = r.coerceIn(0f, 1f),
                    bottom = b.coerceIn(0f, 1f)
                )
            }.getOrNull()
        }
    }
}

/**
 * Unified face candidate mapped back into full-image decoded bitmap coordinates.
 */
data class DetectedFaceCandidate(
    val box: PixelBox,
    val leftEyeX: Float? = null,
    val leftEyeY: Float? = null,
    val rightEyeX: Float? = null,
    val rightEyeY: Float? = null,
    val noseX: Float? = null,
    val noseY: Float? = null,
    val mouthLeftX: Float? = null,
    val mouthLeftY: Float? = null,
    val mouthRightX: Float? = null,
    val mouthRightY: Float? = null,
    val headEulerAngleX: Float = 0f,
    val headEulerAngleY: Float = 0f,
    val headEulerAngleZ: Float = 0f,
    val trackingId: Int? = null,
    val fromTile: Boolean = false,
    val smilingProbability: Float? = null,
    val eyeToFaceOvalAreaRatio: Float? = null
) {
    val hasEyeLandmarks: Boolean
        get() = leftEyeX != null && leftEyeY != null && rightEyeX != null && rightEyeY != null
}

data class AlignedFaceCrops(
    val modelBitmap: Bitmap,
    val avatarBitmap: Bitmap
)

data class FaceMatchInput(
    val index: Int,
    val embedding: FloatArray,
    val faceWidthPx: Float,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
    val headEulerAngleY: Float = 0f
)

data class PersonMatchTarget(
    val personId: Long,
    val centroidEmbedding: FloatArray,
    val photoCount: Int,
    val avatarScore: Float,
    val gender: FaceGender = FaceGender.UNKNOWN
)

data class FaceMatchAssignment(
    val faceIndex: Int,
    val matchedPersonId: Long?,
    val similarity: Float,
    val thresholdUsed: Float
)

/**
 * Multi-scale tiling, IoU NMS deduplication, eye-landmark alignment, dual cropping,
 * and greedy one-to-one multi-face assignment helpers.
 */
object FaceAligner {
    const val DEFAULT_TILE_COVERAGE_RATIO = 0.55f
    const val DEFAULT_NMS_IOU_THRESHOLD = 0.45f
    const val MODEL_CROP_SIZE_PX = 112
    const val AVATAR_CROP_SIZE_PX = 160
    const val MODEL_CROP_PADDING_RATIO = 0.08f
    const val AVATAR_CROP_PADDING_RATIO = 0.24f
    const val STANDARD_SIMILARITY_THRESHOLD = 0.72f
    const val SMALL_FACE_SIMILARITY_THRESHOLD = 0.68f
    const val MIN_RIVAL_MARGIN_GAP = 0.08f
    const val SMALL_FACE_WIDTH_PX = 80f
    const val FRONTAL_YAW_LIMIT_DEG = 18f
    const val MAX_EYE_TILT_ALIGNMENT_DEG = 45f
    const val MIN_CROP_MEAN_LUMA = 24f
    const val MAX_CROP_MEAN_LUMA = 246f
    const val MIN_CROP_CONTRAST_STD = 14f

    /**
     * Splits an image into 4 overlapping quadrants (`55%` width x `55%` height each, `10%` center overlap).
     */
    fun computeQuadrantTiles(
        imageWidth: Int,
        imageHeight: Int,
        coverageRatio: Float = DEFAULT_TILE_COVERAGE_RATIO
    ): List<TileWindow> {
        if (imageWidth < 160 || imageHeight < 160) return emptyList()
        val tileW = (imageWidth * coverageRatio).roundToInt().coerceIn(1, imageWidth)
        val tileH = (imageHeight * coverageRatio).roundToInt().coerceIn(1, imageHeight)
        val maxX = max(0, imageWidth - tileW)
        val maxY = max(0, imageHeight - tileH)
        return listOf(
            TileWindow(0, 0, tileW, tileH),
            TileWindow(maxX, 0, tileW, tileH),
            TileWindow(0, maxY, tileW, tileH),
            TileWindow(maxX, maxY, tileW, tileH)
        )
    }

    fun fromMlKitFace(face: Face, tileOffsetX: Int = 0, tileOffsetY: Int = 0, fromTile: Boolean = false): DetectedFaceCandidate {
        val bounds = face.boundingBox
        val ox = tileOffsetX.toFloat()
        val oy = tileOffsetY.toFloat()
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        return DetectedFaceCandidate(
            box = PixelBox(
                left = bounds.left.toFloat() + ox,
                top = bounds.top.toFloat() + oy,
                right = bounds.right.toFloat() + ox,
                bottom = bounds.bottom.toFloat() + oy
            ),
            leftEyeX = leftEye?.let { it.x + ox },
            leftEyeY = leftEye?.let { it.y + oy },
            rightEyeX = rightEye?.let { it.x + ox },
            rightEyeY = rightEye?.let { it.y + oy },
            noseX = nose?.let { it.x + ox },
            noseY = nose?.let { it.y + oy },
            mouthLeftX = mouthLeft?.let { it.x + ox },
            mouthLeftY = mouthLeft?.let { it.y + oy },
            mouthRightX = mouthRight?.let { it.x + ox },
            mouthRightY = mouthRight?.let { it.y + oy },
            headEulerAngleX = face.headEulerAngleX,
            headEulerAngleY = face.headEulerAngleY,
            headEulerAngleZ = face.headEulerAngleZ,
            trackingId = face.trackingId,
            fromTile = fromTile,
            smilingProbability = face.smilingProbability?.takeIf { it in 0f..1f },
            eyeToFaceOvalAreaRatio = computeEyeToFaceOvalRatio(face)
        )
    }

    fun computeEyeToFaceOvalRatio(face: Face): Float? {
        val facePts = face.getContour(FaceContour.FACE)?.points?.map { it.x to it.y } ?: return null
        val leftPts = face.getContour(FaceContour.LEFT_EYE)?.points?.map { it.x to it.y } ?: return null
        val rightPts = face.getContour(FaceContour.RIGHT_EYE)?.points?.map { it.x to it.y } ?: return null
        val faceArea = computePolygonArea(facePts)
        if (faceArea <= 1f) return null
        val eyesArea = computePolygonArea(leftPts) + computePolygonArea(rightPts)
        return (eyesArea / faceArea).coerceIn(0f, 1f)
    }

    /**
     * Shoelace polygon area formula (pure JVM for biological eye-to-face proportion testing).
     */
    fun computePolygonArea(points: List<Pair<Float, Float>>): Float {
        if (points.size < 3) return 0f
        var sum = 0f
        for (i in points.indices) {
            val (x1, y1) = points[i]
            val (x2, y2) = points[(i + 1) % points.size]
            sum += (x1 * y2) - (x2 * y1)
        }
        return abs(sum) * 0.5f
    }

    fun mapBoxToFullImage(boxInTile: PixelBox, tile: TileWindow): PixelBox = PixelBox(
        left = boxInTile.left + tile.left,
        top = boxInTile.top + tile.top,
        right = boxInTile.right + tile.left,
        bottom = boxInTile.bottom + tile.top
    )

    fun computeIoU(a: PixelBox, b: PixelBox): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interW = max(0f, interRight - interLeft)
        val interH = max(0f, interBottom - interTop)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f
        val unionArea = a.area + b.area - interArea
        return if (unionArea <= 0f) 0f else (interArea / unionArea)
    }

    fun computeOverlapOverMinArea(a: PixelBox, b: PixelBox): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interW = max(0f, interRight - interLeft)
        val interH = max(0f, interBottom - interTop)
        val interArea = interW * interH
        val minArea = min(a.area, b.area)
        return if (interArea <= 0f || minArea <= 0f) 0f else (interArea / minArea)
    }

    /**
     * Merges full-pass and tiled face detections using IoU & tile-edge containment NMS.
     * Prefers candidates with eye landmarks and larger bounding boxes.
     */
    fun deduplicateFacesNms(
        candidates: List<DetectedFaceCandidate>,
        iouThreshold: Float = DEFAULT_NMS_IOU_THRESHOLD
    ): List<DetectedFaceCandidate> {
        if (candidates.size <= 1) return candidates
        val sorted = candidates.sortedWith(
            compareByDescending<DetectedFaceCandidate> { it.hasEyeLandmarks }
                .thenByDescending { it.box.area }
                .thenBy { it.fromTile }
        )
        val kept = mutableListOf<DetectedFaceCandidate>()
        for (candidate in sorted) {
            if (candidate.box.width <= 1f || candidate.box.height <= 1f) continue
            val isDuplicate = kept.any { existing ->
                computeIoU(existing.box, candidate.box) > iouThreshold ||
                    computeOverlapOverMinArea(existing.box, candidate.box) > 0.78f
            }
            if (!isDuplicate) {
                kept += candidate
            }
        }
        return kept
    }

    /**
     * Deterministically folds a high-dimensional vision embedding (e.g. 1024-d MobileNetV3) into [targetDim]
     * with alternating sign projection so all channels preserve cosine structure instead of truncating tails.
     */
    fun foldEmbeddingToDim(rawEmbedding: FloatArray, targetDim: Int): FloatArray {
        if (targetDim <= 0) return FloatArray(0)
        val folded = FloatArray(targetDim)
        if (rawEmbedding.isEmpty()) return folded
        for (i in rawEmbedding.indices) {
            val bucket = i % targetDim
            val sign = if (((i / targetDim) and 1) == 0) 1f else -1f
            folded[bucket] += rawEmbedding[i] * sign
        }
        return folded
    }

    /**
     * Maps Android ExifInterface orientation constants (1..8) into upright (rotationDeg, mirrorHorizontal).
     */
    fun resolveExifTransform(exifOrientation: Int): Pair<Float, Boolean> = when (exifOrientation) {
        2 -> 0f to true
        3 -> 180f to false
        4 -> 180f to true
        5 -> 90f to true
        6 -> 90f to false
        7 -> 270f to true
        8 -> 270f to false
        else -> 0f to false
    }

    /**
     * Computes rotation angle in degrees between ML Kit RIGHT_EYE (viewer left) and LEFT_EYE (viewer right).
     * Positive output means eyes tilt downward left-to-right, so rotating by `-angleDeg` levels the face.
     */
    fun computeEyeTiltDegrees(
        leftEyeX: Float,
        leftEyeY: Float,
        rightEyeX: Float,
        rightEyeY: Float
    ): Float {
        // Canonicalize eye ordering so horizontally mirrored selfies or swapped eye landmarks
        // never yield dx < 0 and trigger a +-180 degree upside-down crop rotation.
        val rightSideX: Float
        val rightSideY: Float
        val leftSideX: Float
        val leftSideY: Float
        if (leftEyeX >= rightEyeX) {
            rightSideX = leftEyeX
            rightSideY = leftEyeY
            leftSideX = rightEyeX
            leftSideY = rightEyeY
        } else {
            rightSideX = rightEyeX
            rightSideY = rightEyeY
            leftSideX = leftEyeX
            leftSideY = leftEyeY
        }
        val dx = rightSideX - leftSideX
        val dy = rightSideY - leftSideY
        if (abs(dx) < 1e-3f && abs(dy) < 1e-3f) return 0f
        val rawDeg = atan2(dy, dx) * (180f / PI.toFloat())
        return normalizeAngleDeg(rawDeg).coerceIn(-MAX_EYE_TILT_ALIGNMENT_DEG, MAX_EYE_TILT_ALIGNMENT_DEG)
    }

    fun resolveTiltDegrees(candidate: DetectedFaceCandidate): Float {
        if (candidate.hasEyeLandmarks) {
            return computeEyeTiltDegrees(
                leftEyeX = candidate.leftEyeX!!,
                leftEyeY = candidate.leftEyeY!!,
                rightEyeX = candidate.rightEyeX!!,
                rightEyeY = candidate.rightEyeY!!
            )
        }
        return normalizeAngleDeg(-candidate.headEulerAngleZ)
            .coerceIn(-MAX_EYE_TILT_ALIGNMENT_DEG, MAX_EYE_TILT_ALIGNMENT_DEG)
    }

    fun hasReasonableLuminanceAndContrast(lumaSamples: FloatArray): Boolean {
        if (lumaSamples.isEmpty()) return false
        var sum = 0.0
        for (v in lumaSamples) sum += v
        val mean = (sum / lumaSamples.size).toFloat()
        if (mean < MIN_CROP_MEAN_LUMA || mean > MAX_CROP_MEAN_LUMA) return false

        var sqDiffSum = 0.0
        for (v in lumaSamples) {
            val d = v - mean
            sqDiffSum += d * d
        }
        val stdDev = kotlin.math.sqrt((sqDiffSum / lumaSamples.size)).toFloat()
        return stdDev >= MIN_CROP_CONTRAST_STD
    }

    fun isValidAlignedFaceCrop(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return false
        val w = bitmap.width
        val h = bitmap.height
        val startX = (w * 0.15f).toInt()
        val endX = (w * 0.85f).toInt().coerceAtLeast(startX + 1)
        val startY = (h * 0.15f).toInt()
        val endY = (h * 0.85f).toInt().coerceAtLeast(startY + 1)
        val step = max(1, min(endX - startX, endY - startY) / 14)
        val samples = ArrayList<Float>(256)
        var y = startY
        while (y < endY) {
            var x = startX
            while (x < endX) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                samples.add(luma)
                x += step
            }
            y += step
        }
        return hasReasonableLuminanceAndContrast(samples.toFloatArray())
    }

    private fun normalizeAngleDeg(deg: Float): Float {
        var wrapped = deg % 360f
        if (wrapped > 180f) wrapped -= 360f
        if (wrapped < -180f) wrapped += 360f
        return wrapped
    }

    /**
     * Rotates the local face region around the eye midpoint (or box center) to level the eyes,
     * then produces:
     * - a tight `112x112` crop (`+8%` padding) for embedding extraction
     * - a wider `160x160` crop (`+24%` padding) for circular People avatars
     */
    fun alignAndCropDual(
        source: Bitmap,
        candidate: DetectedFaceCandidate,
        modelSizePx: Int = MODEL_CROP_SIZE_PX,
        avatarSizePx: Int = AVATAR_CROP_SIZE_PX
    ): AlignedFaceCrops {
        val tiltDeg = resolveTiltDegrees(candidate)
        val pivotX: Float
        val pivotY: Float
        if (candidate.hasEyeLandmarks) {
            pivotX = (candidate.leftEyeX!! + candidate.rightEyeX!!) * 0.5f
            pivotY = (candidate.leftEyeY!! + candidate.rightEyeY!!) * 0.5f
        } else {
            pivotX = candidate.box.centerX
            pivotY = candidate.box.centerY
        }

        val box = candidate.box
        val baseSide = max(box.width, box.height).coerceAtLeast(16f)
        val modelBitmap = renderAlignedCrop(
            source = source,
            centerX = box.centerX,
            centerY = box.centerY,
            pivotX = pivotX,
            pivotY = pivotY,
            tiltDeg = tiltDeg,
            cropSide = baseSide * (1f + MODEL_CROP_PADDING_RATIO * 2f),
            outputSizePx = modelSizePx
        )
        val avatarBitmap = renderAlignedCrop(
            source = source,
            centerX = box.centerX,
            centerY = box.centerY,
            pivotX = pivotX,
            pivotY = pivotY,
            tiltDeg = tiltDeg,
            cropSide = baseSide * (1f + AVATAR_CROP_PADDING_RATIO * 2f),
            outputSizePx = avatarSizePx
        )
        return AlignedFaceCrops(modelBitmap = modelBitmap, avatarBitmap = avatarBitmap)
    }

    /**
     * Exact 2D Affine Alignment (`Matrix.setPolyToPoly`) mapping the 4 canonical facial anchor
     * landmarks (`leftEye`, `rightEye`, `mouthLeft`, `mouthRight`) onto the standard `112x112`
     * ArcFace / MobileFaceNet template (`[38.29, 51.70]`, `[73.53, 51.50]`, `[41.55, 92.37]`,
     * `[70.73, 92.20]`) with `FILTER_BITMAP_FLAG` and `ANTI_ALIAS_FLAG`.
     */
    fun alignFace(
        source: Bitmap,
        candidate: DetectedFaceCandidate,
        outputSizePx: Int = MODEL_CROP_SIZE_PX
    ): Bitmap? {
        val leX = candidate.leftEyeX ?: return null
        val leY = candidate.leftEyeY ?: return null
        val reX = candidate.rightEyeX ?: return null
        val reY = candidate.rightEyeY ?: return null
        val mlX = candidate.mouthLeftX ?: return null
        val mlY = candidate.mouthLeftY ?: return null
        val mrX = candidate.mouthRightX ?: return null
        val mrY = candidate.mouthRightY ?: return null

        // Canonicalize viewer-left vs viewer-right landmarks even for horizontally mirrored selfies
        val vLeftEyeX: Float
        val vLeftEyeY: Float
        val vRightEyeX: Float
        val vRightEyeY: Float
        if (leX <= reX) {
            vLeftEyeX = leX; vLeftEyeY = leY; vRightEyeX = reX; vRightEyeY = reY
        } else {
            vLeftEyeX = reX; vLeftEyeY = reY; vRightEyeX = leX; vRightEyeY = leY
        }

        val vLeftMouthX: Float
        val vLeftMouthY: Float
        val vRightMouthX: Float
        val vRightMouthY: Float
        if (mlX <= mrX) {
            vLeftMouthX = mlX; vLeftMouthY = mlY; vRightMouthX = mrX; vRightMouthY = mrY
        } else {
            vLeftMouthX = mrX; vLeftMouthY = mrY; vRightMouthX = mlX; vRightMouthY = mlY
        }

        val srcPts = floatArrayOf(
            vLeftEyeX, vLeftEyeY,
            vRightEyeX, vRightEyeY,
            vLeftMouthX, vLeftMouthY,
            vRightMouthX, vRightMouthY
        )
        val scale = outputSizePx.toFloat() / 112f
        val dstPts = floatArrayOf(
            38.29f * scale, 51.70f * scale,
            73.53f * scale, 51.50f * scale,
            41.55f * scale, 92.37f * scale,
            70.73f * scale, 92.20f * scale
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) return null

        val out = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    /**
     * Stage 2 Gate: enforces 5 core landmarks (`LEFT_EYE`, `RIGHT_EYE`, `NOSE_BASE`,
     * `MOUTH_LEFT`, `MOUTH_RIGHT`), pose limits (`|yaw| <= 35 deg`, `|roll| <= 30 deg`),
     * natural bounding-box aspect ratio (`0.7..1.5`), and stricter detection confidence (`>= 0.85`)
     * for screenshots / images lacking camera EXIF.
     */
    fun passesStage2LandmarkAndScreenshotGate(
        candidate: DetectedFaceCandidate,
        isScreenshotOrNoExif: Boolean,
        ocrMetrics: OcrBoxMetrics = OcrBoxMetrics()
    ): Boolean {
        val box = candidate.box
        if (box.width < 48f || box.height < 48f) return false
        val aspect = box.width / box.height
        if (aspect < 0.7f || aspect > 1.5f) return false
        if (abs(candidate.headEulerAngleY) > 35f || abs(candidate.headEulerAngleZ) > 30f) return false

        val hasAll5Landmarks = candidate.leftEyeX != null && candidate.leftEyeY != null &&
            candidate.rightEyeX != null && candidate.rightEyeY != null &&
            candidate.noseX != null && candidate.noseY != null &&
            candidate.mouthLeftX != null && candidate.mouthLeftY != null &&
            candidate.mouthRightX != null && candidate.mouthRightY != null
        if (!hasAll5Landmarks) return false

        if (ocrMetrics.overlappingWordCount >= 2 || ocrMetrics.overlapAreaRatio > 0.15f) return false

        val confidence = computeLandmarkGeometryConfidence(candidate)
        val minRequired = if (isScreenshotOrNoExif) 0.85f else 0.70f
        return confidence >= minRequired
    }

    fun computeLandmarkGeometryConfidence(candidate: DetectedFaceCandidate): Float {
        var score = 0.78f
        if (candidate.hasEyeLandmarks && candidate.noseX != null &&
            candidate.mouthLeftX != null && candidate.mouthRightX != null
        ) {
            score += 0.10f
            val eyeDist = kotlin.math.hypot(
                candidate.rightEyeX!! - candidate.leftEyeX!!,
                candidate.rightEyeY!! - candidate.leftEyeY!!
            )
            if (eyeDist >= candidate.box.width * 0.22f) {
                score += 0.06f
            }
            val eyeMidY = (candidate.leftEyeY!! + candidate.rightEyeY!!) * 0.5f
            val mouthMidY = (candidate.mouthLeftY!! + candidate.mouthRightY!!) * 0.5f
            val noseY = candidate.noseY!!
            // Canonical vertical facial hierarchy: eyes < nose < mouth
            if (eyeMidY < noseY && noseY < mouthMidY) {
                score += 0.06f
            }
        }
        return score.coerceIn(0f, 1f)
    }

    private fun renderAlignedCrop(
        source: Bitmap,
        centerX: Float,
        centerY: Float,
        pivotX: Float,
        pivotY: Float,
        tiltDeg: Float,
        cropSide: Float,
        outputSizePx: Int
    ): Bitmap {
        val output = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Transform the face center after eye-midpoint rotation to know where it lands.
        val rotationOnly = Matrix().apply {
            setRotate(-tiltDeg, pivotX, pivotY)
        }
        val pts = floatArrayOf(centerX, centerY)
        rotationOnly.mapPoints(pts)
        val rotatedCenterX = pts[0]
        val rotatedCenterY = pts[1]

        val scale = outputSizePx.toFloat() / cropSide.coerceAtLeast(1f)
        val matrix = Matrix().apply {
            setRotate(-tiltDeg, pivotX, pivotY)
            postTranslate(
                (outputSizePx * 0.5f) - rotatedCenterX,
                (outputSizePx * 0.5f) - rotatedCenterY
            )
            postScale(scale, scale, outputSizePx * 0.5f, outputSizePx * 0.5f)
        }
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Scores a detected face for avatar quality: higher for larger, sharper, frontal faces.
     */
    fun computeAvatarQualityScore(
        faceWidthPx: Float,
        faceHeightPx: Float,
        headEulerAngleY: Float
    ): Float {
        val area = max(1f, faceWidthPx * faceHeightPx)
        val absYaw = abs(headEulerAngleY)
        val frontalMultiplier = if (absYaw < FRONTAL_YAW_LIMIT_DEG) {
            1.6f - (absYaw / FRONTAL_YAW_LIMIT_DEG) * 0.35f
        } else {
            (1f - ((absYaw - FRONTAL_YAW_LIMIT_DEG) / 45f)).coerceIn(0.25f, 0.9f)
        }
        return area * frontalMultiplier
    }

    fun adaptiveSimilarityThreshold(faceWidthPx: Float): Float {
        return if (faceWidthPx < SMALL_FACE_WIDTH_PX) {
            SMALL_FACE_SIMILARITY_THRESHOLD
        } else {
            STANDARD_SIMILARITY_THRESHOLD
        }
    }

    /**
     * Performs greedy one-to-one assignment between all faces in one photo and existing People centroids,
     * guaranteeing two faces in the same photo are never assigned to the same PersonEntity.
     */
    fun assignFacesGreedyOneToOne(
        faces: List<FaceMatchInput>,
        existingPeople: List<PersonMatchTarget>,
        similarityFn: (FloatArray, FloatArray) -> Float
    ): List<FaceMatchAssignment> {
        if (faces.isEmpty()) return emptyList()
        if (existingPeople.isEmpty()) {
            return faces.map { face ->
                FaceMatchAssignment(
                    faceIndex = face.index,
                    matchedPersonId = null,
                    similarity = 0f,
                    thresholdUsed = adaptiveSimilarityThreshold(face.faceWidthPx)
                )
            }
        }

        data class CandidatePair(
            val face: FaceMatchInput,
            val personId: Long,
            val similarity: Float,
            val threshold: Float
        )

        val validPairs = mutableListOf<CandidatePair>()
        for (face in faces) {
            val threshold = adaptiveSimilarityThreshold(face.faceWidthPx)
            val ranked = existingPeople
                .filter {
                    it.centroidEmbedding.size == face.embedding.size &&
                        FaceGenderClassifier.isGenderCompatible(face.gender, it.gender)
                }
                .map { person -> person.personId to similarityFn(face.embedding, person.centroidEmbedding) }
                .sortedByDescending { it.second }
            val best = ranked.firstOrNull() ?: continue
            val runnerUp = ranked.getOrNull(1)
            val passesMargin = runnerUp == null || (best.second - runnerUp.second) >= MIN_RIVAL_MARGIN_GAP
            if (best.second >= threshold && passesMargin) {
                validPairs += CandidatePair(face, best.first, best.second, threshold)
            }
        }

        validPairs.sortByDescending { it.similarity }
        val assignedFaces = HashSet<Int>()
        val assignedPeople = HashSet<Long>()
        val resultByFaceIndex = HashMap<Int, FaceMatchAssignment>()

        for (pair in validPairs) {
            if (pair.face.index in assignedFaces || pair.personId in assignedPeople) continue
            assignedFaces += pair.face.index
            assignedPeople += pair.personId
            resultByFaceIndex[pair.face.index] = FaceMatchAssignment(
                faceIndex = pair.face.index,
                matchedPersonId = pair.personId,
                similarity = pair.similarity,
                thresholdUsed = pair.threshold
            )
        }

        return faces.map { face ->
            resultByFaceIndex[face.index] ?: FaceMatchAssignment(
                faceIndex = face.index,
                matchedPersonId = null,
                similarity = 0f,
                thresholdUsed = adaptiveSimilarityThreshold(face.faceWidthPx)
            )
        }
    }
}
