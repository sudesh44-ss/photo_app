package com.example.photo.engine.ai

import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deterministic biometric evidence breakdown explaining why an AI face match received
 * a given `0..100%` accuracy score.
 */
data class FaceCalibrationBreakdown(
    val rawCosine: Float,
    val margin: Float,
    val sharpness: Float,
    val yawAngle: Float,
    val pitchAngle: Float = 0f,
    val eyeDistancePx: Float = 0f,
    val usedVerifiedAnchor: Boolean = false
) {
    val sharpnessLabel: String
        get() = when {
            sharpness >= FaceConfidenceCalibrator.HIGH_SHARPNESS_LAPLACIAN -> "High"
            sharpness >= FaceConfidenceCalibrator.LOW_SHARPNESS_LAPLACIAN -> "Medium"
            else -> "Low"
        }

    fun toReadableSummary(): String {
        val cosStr = String.format(Locale.US, "%.2f", rawCosine.coerceIn(-1f, 1f))
        val marginStr = String.format(Locale.US, "%.2f", margin.coerceAtLeast(0f))
        return "Cosine: $cosStr • Margin: +$marginStr • Sharpness: $sharpnessLabel"
    }

    fun toJson(): String = JSONObject().apply {
        put("rawCosine", rawCosine.toDouble())
        put("margin", margin.toDouble())
        put("sharpness", sharpness.toDouble())
        put("yawAngle", yawAngle.toDouble())
        put("pitchAngle", pitchAngle.toDouble())
        put("eyeDistancePx", eyeDistancePx.toDouble())
        put("usedVerifiedAnchor", usedVerifiedAnchor)
    }.toString()

    companion object {
        fun fromJson(raw: String?): FaceCalibrationBreakdown? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val cos = obj.optDouble("rawCosine", Double.NaN).toFloat()
                if (cos.isNaN()) return null
                FaceCalibrationBreakdown(
                    rawCosine = cos,
                    margin = obj.optDouble("margin", 0.0).toFloat(),
                    sharpness = obj.optDouble("sharpness", 0.0).toFloat(),
                    yawAngle = obj.optDouble("yawAngle", 0.0).toFloat(),
                    pitchAngle = obj.optDouble("pitchAngle", 0.0).toFloat(),
                    eyeDistancePx = obj.optDouble("eyeDistancePx", 0.0).toFloat(),
                    usedVerifiedAnchor = obj.optBoolean("usedVerifiedAnchor", false)
                )
            }.getOrNull()
        }
    }
}

data class FaceCalibrationResult(
    val confidencePercent: Int,
    val breakdown: FaceCalibrationBreakdown
)

/**
 * Deterministic 4-Factor Biometric Confidence Calibrator (`100%` grounded in real metrics).
 *
 * Combines:
 * - Factor A: Empirical piecewise `GhostFaceNetV2` cosine similarity curve (`0.30..0.80+`)
 * - Factor B: Top-1 vs. Top-2 candidate ambiguity margin penalty (up to `-22` points when `< 0.08`)
 * - Factor C: Image Laplacian cheek/crop sharpness & inter-ocular resolution (`0.75f..1.00f`)
 * - Factor D: Head yaw/pitch pose penalty (`0.82f..1.00f`), bypassed on verified side-angle anchors
 */
object FaceConfidenceCalibrator {

    const val COSINE_NOISE_FLOOR = 0.30f
    const val COSINE_WEAK_UPPER = 0.45f
    const val COSINE_MODERATE_UPPER = 0.62f
    const val COSINE_STRONG_UPPER = 0.80f

    const val AMBIGUITY_MARGIN_THRESHOLD = 0.08f
    const val MAX_AMBIGUITY_PENALTY_POINTS = 22f

    const val HIGH_SHARPNESS_LAPLACIAN = 25f
    const val LOW_SHARPNESS_LAPLACIAN = 10f
    const val HIGH_RES_EYE_DISTANCE_PX = 32f
    const val LOW_RES_EYE_DISTANCE_PX = 16f

    const val MIN_MULTI_VERIFIED_PROMOTE_ANCHORS = 3
    const val MIN_MULTI_VERIFIED_PROMOTE_COSINE = 0.78f

    /**
     * Factor A — Piecewise calibrated cosine similarity score (`0.00f..1.00f`).
     */
    fun calibrateCosineToUnit(bestCosineSim: Float): Float {
        if (!bestCosineSim.isFinite() || bestCosineSim <= COSINE_NOISE_FLOOR) return 0f
        return when {
            bestCosineSim <= COSINE_WEAK_UPPER -> {
                ((bestCosineSim - COSINE_NOISE_FLOOR) / (COSINE_WEAK_UPPER - COSINE_NOISE_FLOOR)) * 0.35f
            }
            bestCosineSim <= COSINE_MODERATE_UPPER -> {
                0.35f + ((bestCosineSim - COSINE_WEAK_UPPER) / (COSINE_MODERATE_UPPER - COSINE_WEAK_UPPER)) * 0.43f
            }
            bestCosineSim < COSINE_STRONG_UPPER -> {
                0.78f + ((bestCosineSim - COSINE_MODERATE_UPPER) / (COSINE_STRONG_UPPER - COSINE_MODERATE_UPPER)) * 0.22f
            }
            else -> 1.0f
        }.coerceIn(0f, 1f)
    }

    /**
     * Factor B — Top-1 vs. Top-2 ambiguity penalty (`0f..22f` points).
     */
    fun computeAmbiguityPenaltyPoints(
        margin: Float,
        hasRunnerUp: Boolean
    ): Float {
        if (!hasRunnerUp) return 0f
        val safeMargin = if (margin.isFinite()) margin.coerceAtLeast(0f) else 0f
        if (safeMargin >= AMBIGUITY_MARGIN_THRESHOLD) return 0f
        return (((AMBIGUITY_MARGIN_THRESHOLD - safeMargin) / AMBIGUITY_MARGIN_THRESHOLD) * MAX_AMBIGUITY_PENALTY_POINTS)
            .coerceIn(0f, MAX_AMBIGUITY_PENALTY_POINTS)
    }

    /**
     * Factor C — Image sharpness & inter-ocular crop resolution factor (`0.75f..1.00f`).
     */
    fun computeQualityFactor(
        laplacianVariance: Float,
        eyeDistancePx: Float
    ): Float {
        val safeLap = if (laplacianVariance.isFinite()) laplacianVariance.coerceAtLeast(0f) else HIGH_SHARPNESS_LAPLACIAN
        val sharpFactor = when {
            safeLap >= HIGH_SHARPNESS_LAPLACIAN -> 1.00f
            safeLap >= LOW_SHARPNESS_LAPLACIAN -> {
                0.85f + ((safeLap - LOW_SHARPNESS_LAPLACIAN) / (HIGH_SHARPNESS_LAPLACIAN - LOW_SHARPNESS_LAPLACIAN)) * 0.15f
            }
            else -> {
                0.75f + (safeLap / LOW_SHARPNESS_LAPLACIAN) * 0.10f
            }
        }

        val safeEyeDist = if (eyeDistancePx.isFinite()) eyeDistancePx else 0f
        val resFactor = when {
            safeEyeDist <= 0f -> 1.00f
            safeEyeDist >= HIGH_RES_EYE_DISTANCE_PX -> 1.00f
            safeEyeDist >= LOW_RES_EYE_DISTANCE_PX -> {
                0.85f + ((safeEyeDist - LOW_RES_EYE_DISTANCE_PX) / (HIGH_RES_EYE_DISTANCE_PX - LOW_RES_EYE_DISTANCE_PX)) * 0.15f
            }
            else -> {
                0.75f + (safeEyeDist.coerceAtLeast(0f) / LOW_RES_EYE_DISTANCE_PX) * 0.10f
            }
        }

        return min(sharpFactor, resFactor).coerceIn(0.75f, 1.00f)
    }

    /**
     * Factor D — Head yaw/pitch pose penalty (`0.82f..1.00f`), bypassed if directly matched
     * against a user-verified side-angle anchor.
     */
    fun computePoseFactor(
        headEulerAngleY: Float,
        headEulerAngleX: Float = 0f,
        matchedVerifiedSideAnchor: Boolean = false
    ): Float {
        if (matchedVerifiedSideAnchor) return 1.00f
        val absYaw = if (headEulerAngleY.isFinite()) abs(headEulerAngleY) else 0f
        val absPitch = if (headEulerAngleX.isFinite()) abs(headEulerAngleX) else 0f
        val effectiveAngle = max(absYaw, absPitch * 1.4f)
        return when {
            effectiveAngle <= 15f -> 1.00f
            effectiveAngle <= 35f -> {
                1.00f - ((effectiveAngle - 15f) / 20f) * 0.15f
            }
            else -> {
                0.85f - (((effectiveAngle - 35f) / 25f).coerceIn(0f, 1f) * 0.03f)
            }
        }.coerceIn(0.82f, 1.00f)
    }

    /**
     * Extracts exact inter-ocular pixel distance from eye landmarks when available, falling
     * back proportionally to face box width.
     */
    fun computeEyeDistancePx(candidate: DetectedFaceCandidate): Float {
        if (candidate.hasEyeLandmarks) {
            return hypot(
                (candidate.rightEyeX!! - candidate.leftEyeX!!),
                (candidate.rightEyeY!! - candidate.leftEyeY!!)
            )
        }
        return candidate.box.width * 0.42f
    }

    /**
     * Runs the complete 4-Factor Biometric Confidence Calibration formula and produces both
     * the calibrated `0..100` integer score and its inspectable breakdown.
     */
    fun calibrate(
        bestCosineSim: Float,
        secondBestCosineSim: Float = 0f,
        hasRunnerUp: Boolean = secondBestCosineSim > 0f,
        laplacianVariance: Float = HIGH_SHARPNESS_LAPLACIAN,
        eyeDistancePx: Float = HIGH_RES_EYE_DISTANCE_PX,
        headEulerAngleY: Float = 0f,
        headEulerAngleX: Float = 0f,
        isUserVerified: Boolean = false,
        matchedVerifiedSideAnchor: Boolean = false,
        verifiedAnchorCount: Int = 0
    ): FaceCalibrationResult {
        val safeCos = if (bestCosineSim.isFinite()) bestCosineSim.coerceIn(-1f, 1f) else 0f
        val safeSecond = if (secondBestCosineSim.isFinite()) secondBestCosineSim.coerceIn(-1f, 1f) else 0f
        val margin = if (hasRunnerUp) (safeCos - safeSecond).coerceAtLeast(0f) else safeCos.coerceAtLeast(0f)

        val simScore = calibrateCosineToUnit(safeCos)
        val ambiguityPenalty = computeAmbiguityPenaltyPoints(margin = margin, hasRunnerUp = hasRunnerUp)
        val qualityFactor = computeQualityFactor(laplacianVariance = laplacianVariance, eyeDistancePx = eyeDistancePx)
        val poseFactor = computePoseFactor(
            headEulerAngleY = headEulerAngleY,
            headEulerAngleX = headEulerAngleX,
            matchedVerifiedSideAnchor = matchedVerifiedSideAnchor
        )

        val autoPromotedVerified = verifiedAnchorCount >= MIN_MULTI_VERIFIED_PROMOTE_ANCHORS &&
            safeCos >= MIN_MULTI_VERIFIED_PROMOTE_COSINE &&
            (!hasRunnerUp || margin >= 0.12f)

        val finalPercent = when {
            isUserVerified || autoPromotedVerified -> 100
            else -> ((simScore * 100f * qualityFactor * poseFactor) - ambiguityPenalty)
                .roundToInt()
                .coerceIn(0, 99)
        }

        return FaceCalibrationResult(
            confidencePercent = finalPercent,
            breakdown = FaceCalibrationBreakdown(
                rawCosine = safeCos,
                margin = margin,
                sharpness = laplacianVariance,
                yawAngle = headEulerAngleY,
                pitchAngle = headEulerAngleX,
                eyeDistancePx = eyeDistancePx,
                usedVerifiedAnchor = isUserVerified || matchedVerifiedSideAnchor || autoPromotedVerified
            )
        )
    }

    /**
     * Calibrates an alternative Slot 2 ("Could this be?") candidate similarity onto the exact
     * same empirical curve (capped at `99%` because it is an unverified suggestion).
     */
    fun calibrateSuggestedCandidatePercent(
        cosineSimilarity: Float,
        laplacianVariance: Float = HIGH_SHARPNESS_LAPLACIAN,
        eyeDistancePx: Float = HIGH_RES_EYE_DISTANCE_PX
    ): Int {
        val simScore = calibrateCosineToUnit(cosineSimilarity)
        val qualityFactor = computeQualityFactor(laplacianVariance = laplacianVariance, eyeDistancePx = eyeDistancePx)
        return (simScore * 100f * qualityFactor).roundToInt().coerceIn(0, 99)
    }
}
