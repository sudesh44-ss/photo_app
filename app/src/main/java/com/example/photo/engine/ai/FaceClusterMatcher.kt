package com.example.photo.engine.ai

import kotlin.math.abs

data class BurstMatchTarget(
    val personId: Long,
    val centroidEmbedding: FloatArray,
    val poseAnchors: List<PoseAnchor> = emptyList(),
    val gender: FaceGender = FaceGender.UNKNOWN,
    val lastSeenTimestampMs: Long = 0L,
    val photoCount: Int = 1
)

data class BurstMatchDecision(
    val matchedPersonId: Long?,
    val similarity: Float,
    val thresholdUsed: Float,
    val burstRelaxed: Boolean
)

/**
 * Pose-Bucketed Face Matcher & Sharpness Quality Gate (100% On-Device).
 *
 * - Enforces anchor promotion sharpness (`laplacianVariance >= 18f` and `width >= 64px`) so
 *   blurry or low-res crops never corrupt a person's stored face bank.
 * - Combines 4 pose buckets (`FRONT`, `LEFT_ANGLE`, `RIGHT_ANGLE`, `ALT_LOOK`), Gender Lock,
 *   Same-Photo Different-Face Mutex, and 10-minute burst co-occurrence threshold relaxation (`-0.04`).
 */
object FaceClusterMatcher {

    const val MIN_ANCHOR_LAPLACIAN_SHARPNESS = 18f
    const val MIN_ANCHOR_FACE_WIDTH_PX = 64f
    const val BURST_COOCCURRENCE_WINDOW_MS = 10L * 60L * 1000L
    const val BURST_THRESHOLD_RELAXATION = 0.04f

    /**
     * Computes 3x3 discrete Laplacian variance on luminance values as an objective focus/sharpness metric.
     */
    fun computeLaplacianVariance(pixels: IntArray, width: Int, height: Int): Float {
        if (width < 8 || height < 8 || pixels.size < width * height) return 0f
        val lumas = FloatArray(width * height) { idx ->
            val px = pixels[idx]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            (0.299f * r + 0.587f * g + 0.114f * b)
        }
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val center = lumas[row + x]
                val lap = (
                    lumas[(y - 1) * width + x] +
                        lumas[(y + 1) * width + x] +
                        lumas[row + x - 1] +
                        lumas[row + x + 1] -
                        4f * center
                    ).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0f
        val mean = sum / count
        return ((sumSq / count) - (mean * mean)).coerceAtLeast(0.0).toFloat()
    }

    /**
     * Anchor Quality Gate:
     * Only crisp (`laplacianVariance >= 18f`) and well-sized (`width >= 64px`) face crops
     * may update or append stored cluster identity anchors.
     */
    fun shouldPromoteClusterAnchor(laplacianVariance: Float, faceWidthPx: Float): Boolean {
        return laplacianVariance >= MIN_ANCHOR_LAPLACIAN_SHARPNESS &&
            faceWidthPx >= MIN_ANCHOR_FACE_WIDTH_PX
    }

    /**
     * Matches one face against existing person clusters using 4 pose buckets + gender lock +
     * same-photo mutex + 10-minute burst co-occurrence threshold relaxation (`-0.04f`).
     */
    fun matchFaceWithBurstBoost(
        faceEmbedding: FloatArray,
        faceWidthPx: Float,
        faceGender: FaceGender,
        facePose: FacePoseBucket,
        capturedAtMs: Long,
        candidateTargets: List<BurstMatchTarget>,
        excludedPersonIds: Set<Long> = emptySet(),
        baseThreshold: Float = HighPrecisionFaceEngine.SAME_POSE_COSINE_THRESHOLD,
        crossAngleThreshold: Float = HighPrecisionFaceEngine.CROSS_ANGLE_COSINE_THRESHOLD,
        minMargin: Float = HighPrecisionFaceEngine.SAME_POSE_MARGIN_GAP
    ): BurstMatchDecision {
        if (faceEmbedding.isEmpty() || candidateTargets.isEmpty()) {
            return BurstMatchDecision(null, 0f, baseThreshold, burstRelaxed = false)
        }

        data class ScoredCandidate(
            val target: BurstMatchTarget,
            val similarity: Float,
            val isCrossAngle: Boolean,
            val thresholdUsed: Float,
            val burstRelaxed: Boolean
        )

        val scored = candidateTargets
            .filter { target ->
                target.personId !in excludedPersonIds &&
                    FaceGenderClassifier.isGenderCompatible(faceGender, target.gender)
            }
            .mapNotNull { target ->
                val anchors = buildList {
                    target.poseAnchors.filter { it.embedding.size == faceEmbedding.size }.forEach { add(it) }
                    if (target.centroidEmbedding.size == faceEmbedding.size) {
                        add(PoseAnchor(target.centroidEmbedding, FacePoseBucket.FRONT))
                    }
                }
                if (anchors.isEmpty()) return@mapNotNull null

                var bestSim = -1f
                var bestBucket = facePose
                for (anchor in anchors) {
                    val sim = HighPrecisionFaceEngine.cosineSimilarity(faceEmbedding, anchor.embedding)
                    if (sim > bestSim) {
                        bestSim = sim
                        bestBucket = anchor.poseBucket
                    }
                }
                val crossAngle = bestBucket != facePose
                var effectiveThreshold = if (crossAngle) crossAngleThreshold else baseThreshold
                if (faceWidthPx < FaceAligner.SMALL_FACE_WIDTH_PX) {
                    effectiveThreshold = (effectiveThreshold - 0.03f).coerceAtLeast(0.60f)
                }
                val isBurst = capturedAtMs > 0L &&
                    target.lastSeenTimestampMs > 0L &&
                    abs(capturedAtMs - target.lastSeenTimestampMs) <= BURST_COOCCURRENCE_WINDOW_MS
                if (isBurst) {
                    effectiveThreshold = (effectiveThreshold - BURST_THRESHOLD_RELAXATION).coerceAtLeast(0.60f)
                }
                ScoredCandidate(target, bestSim, crossAngle, effectiveThreshold, isBurst)
            }
            .sortedByDescending { it.similarity }

        val best = scored.firstOrNull() ?: return BurstMatchDecision(null, 0f, baseThreshold, burstRelaxed = false)
        val runnerUp = scored.getOrNull(1)
        val marginOk = runnerUp == null || (best.similarity - runnerUp.similarity) >= minMargin
        val accepted = best.similarity >= best.thresholdUsed && marginOk
        return BurstMatchDecision(
            matchedPersonId = if (accepted) best.target.personId else null,
            similarity = best.similarity,
            thresholdUsed = best.thresholdUsed,
            burstRelaxed = best.burstRelaxed
        )
    }

    /**
     * Delegates to [FaceConfidenceCalibrator] so every caller shares the exact 4-factor
     * biometric calibration formula.
     */
    fun calibrateConfidencePercent(
        cosineSimilarity: Float,
        secondBestCosineSim: Float = 0f,
        hasRunnerUp: Boolean = secondBestCosineSim > 0f,
        laplacianVariance: Float = FaceConfidenceCalibrator.HIGH_SHARPNESS_LAPLACIAN,
        eyeDistancePx: Float = FaceConfidenceCalibrator.HIGH_RES_EYE_DISTANCE_PX,
        headEulerAngleY: Float = 0f,
        headEulerAngleX: Float = 0f,
        isUserVerified: Boolean = false,
        matchedVerifiedSideAnchor: Boolean = false,
        verifiedAnchorCount: Int = 0
    ): Int = FaceConfidenceCalibrator.calibrate(
        bestCosineSim = cosineSimilarity,
        secondBestCosineSim = secondBestCosineSim,
        hasRunnerUp = hasRunnerUp,
        laplacianVariance = laplacianVariance,
        eyeDistancePx = eyeDistancePx,
        headEulerAngleY = headEulerAngleY,
        headEulerAngleX = headEulerAngleX,
        isUserVerified = isUserVerified,
        matchedVerifiedSideAnchor = matchedVerifiedSideAnchor,
        verifiedAnchorCount = verifiedAnchorCount
    ).confidencePercent
}
