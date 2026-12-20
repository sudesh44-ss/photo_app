package com.example.photo.engine.ai

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class FaceGender {
    MALE,
    FEMALE,
    UNKNOWN;

    fun conflictsWith(other: FaceGender): Boolean =
        (this == MALE && other == FEMALE) || (this == FEMALE && other == MALE)

    companion object {
        fun fromRaw(raw: String?): FaceGender {
            if (raw.isNullOrBlank()) return UNKNOWN
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: UNKNOWN
        }
    }
}

data class GenderClassificationResult(
    val gender: FaceGender = FaceGender.UNKNOWN,
    val maleConfidence: Float = 0f,
    val femaleConfidence: Float = 0f,
    val geometryBias: Float = 0f
)

data class ClusterGenderVoteState(
    val gender: FaceGender = FaceGender.UNKNOWN,
    val maleVotes: Int = 0,
    val femaleVotes: Int = 0,
    val isManualOverride: Boolean = false
)

/**
 * Dual-Signal On-Device Male vs. Female Facial Attribute Classifier:
 * 1. MobileCLIP Zero-Shot comparison on the upright `112x112` aligned human face crop.
 * 2. Craniofacial 5-point landmark proportions + lower-face jawline/beard gradient refinement.
 * 3. Cluster-level majority voting & hard cross-gender merge barrier.
 */
object FaceGenderClassifier {

    val MALE_PROMPTS = listOf(
        "a real photo of a man's male face",
        "portrait of a boy or man"
    )
    val FEMALE_PROMPTS = listOf(
        "a real photo of a woman's female face",
        "portrait of a girl or woman"
    )

    const val GENDER_MARGIN_THRESHOLD = 0.04f

    fun isGenderCompatible(faceGender: FaceGender, clusterGender: FaceGender): Boolean =
        !faceGender.conflictsWith(clusterGender)

    fun resolveClusterMajorityVote(
        current: ClusterGenderVoteState,
        newFaceGender: FaceGender
    ): ClusterGenderVoteState {
        val nextMaleVotes = current.maleVotes + if (newFaceGender == FaceGender.MALE) 1 else 0
        val nextFemaleVotes = current.femaleVotes + if (newFaceGender == FaceGender.FEMALE) 1 else 0
        if (current.isManualOverride) {
            return current.copy(
                maleVotes = nextMaleVotes,
                femaleVotes = nextFemaleVotes
            )
        }
        val nextGender = when {
            nextMaleVotes > nextFemaleVotes -> FaceGender.MALE
            nextFemaleVotes > nextMaleVotes -> FaceGender.FEMALE
            newFaceGender != FaceGender.UNKNOWN && current.gender == FaceGender.UNKNOWN -> newFaceGender
            else -> current.gender
        }
        return ClusterGenderVoteState(
            gender = nextGender,
            maleVotes = nextMaleVotes,
            femaleVotes = nextFemaleVotes,
            isManualOverride = false
        )
    }

    /**
     * Combines 5-point craniofacial landmark ratios (jaw-to-interpupillary width proxy & brow-mouth ratio)
     * with lower-face vs upper-brow micro-texture contrast cues into a bounded refinement bias `[-0.028f..+0.028f]`.
     */
    fun computeGeometryAndLowerFaceBias(
        candidate: DetectedFaceCandidate,
        cropPixels: IntArray? = null,
        cropWidth: Int = 0,
        cropHeight: Int = 0
    ): Float {
        var bias = 0f

        val leX = candidate.leftEyeX
        val leY = candidate.leftEyeY
        val reX = candidate.rightEyeX
        val reY = candidate.rightEyeY
        val mlX = candidate.mouthLeftX
        val mrX = candidate.mouthRightX
        val mlY = candidate.mouthLeftY
        val mrY = candidate.mouthRightY

        if (leX != null && leY != null && reX != null && reY != null) {
            val eyeSpan = abs(reX - leX).coerceAtLeast(1f)
            val boxWidth = candidate.box.width.coerceAtLeast(eyeSpan)
            // Wider outer jaw/cheekbone width relative to interpupillary span gently suggests male structure
            val cheekToEyeRatio = boxWidth / eyeSpan
            bias += when {
                cheekToEyeRatio >= 2.45f -> 0.010f
                cheekToEyeRatio <= 2.00f -> -0.008f
                else -> 0f
            }
            if (mlX != null && mrX != null && mlY != null && mrY != null) {
                val eyeMidY = (leY + reY) * 0.5f
                val mouthMidY = (mlY + mrY) * 0.5f
                val lowerFaceSpan = abs(candidate.box.bottom - mouthMidY)
                val upperSpan = abs(mouthMidY - eyeMidY).coerceAtLeast(1f)
                val jawDepthRatio = lowerFaceSpan / upperSpan
                bias += when {
                    jawDepthRatio >= 0.92f -> 0.006f
                    jawDepthRatio <= 0.68f -> -0.006f
                    else -> 0f
                }
            }
        }

        if (cropPixels != null && cropWidth >= 16 && cropHeight >= 16 && cropPixels.size >= cropWidth * cropHeight) {
            val minX = (cropWidth * 0.22f).roundToInt().coerceIn(1, cropWidth - 2)
            val maxX = (cropWidth * 0.78f).roundToInt().coerceIn(minX + 1, cropWidth - 1)
            val browMinY = (cropHeight * 0.20f).roundToInt().coerceIn(1, cropHeight - 3)
            val browMaxY = (cropHeight * 0.36f).roundToInt().coerceIn(browMinY + 1, cropHeight - 2)
            val jawMinY = (cropHeight * 0.66f).roundToInt().coerceIn(browMaxY + 1, cropHeight - 2)
            val jawMaxY = (cropHeight * 0.94f).roundToInt().coerceIn(jawMinY + 1, cropHeight - 1)

            fun regionTextureGradient(y0: Int, y1: Int): Pair<Float, Float> {
                var gradSum = 0.0
                var lumaSum = 0.0
                var count = 0
                for (y in y0 until y1) {
                    val row = y * cropWidth
                    for (x in minX until maxX) {
                        val px = cropPixels[row + x]
                        val pxR = cropPixels[row + x + 1]
                        val pxD = cropPixels[row + cropWidth + x]
                        val yC = ((299 * ((px shr 16) and 0xFF) + 587 * ((px shr 8) and 0xFF) + 114 * (px and 0xFF)) / 1000)
                        val yR = ((299 * ((pxR shr 16) and 0xFF) + 587 * ((pxR shr 8) and 0xFF) + 114 * (pxR and 0xFF)) / 1000)
                        val yD = ((299 * ((pxD shr 16) and 0xFF) + 587 * ((pxD shr 8) and 0xFF) + 114 * (pxD and 0xFF)) / 1000)
                        gradSum += (abs(yC - yR) + abs(yC - yD)) * 0.5
                        lumaSum += yC
                        count++
                    }
                }
                if (count == 0) return 0f to 128f
                return (gradSum / count).toFloat() to (lumaSum / count).toFloat()
            }

            val (browGrad, browLuma) = regionTextureGradient(browMinY, browMaxY)
            val (jawGrad, jawLuma) = regionTextureGradient(jawMinY, jawMaxY)
            // Darker & higher-frequency texture in the lower jaw relative to brow indicates facial hair/stubble
            val coarseLowerFaceTexture = jawGrad - browGrad * 0.65f
            val darkerJawCue = browLuma - jawLuma
            if (coarseLowerFaceTexture > 14f && darkerJawCue > 8f) {
                bias += 0.014f
            } else if (jawGrad < 7f && abs(darkerJawCue) < 6f) {
                bias -= 0.008f
            }
        }

        return bias.coerceIn(-0.028f, 0.028f)
    }

    fun classifyFromEmbeddingsAndCues(
        clipEmbedding: FloatArray,
        malePrototypes: List<FloatArray>,
        femalePrototypes: List<FloatArray>,
        candidate: DetectedFaceCandidate,
        cropPixels: IntArray? = null,
        cropWidth: Int = 0,
        cropHeight: Int = 0
    ): GenderClassificationResult {
        if (clipEmbedding.isEmpty() || malePrototypes.isEmpty() || femalePrototypes.isEmpty()) {
            return GenderClassificationResult(
                gender = FaceGender.UNKNOWN,
                maleConfidence = 0f,
                femaleConfidence = 0f,
                geometryBias = 0f
            )
        }

        val validMale = malePrototypes.filter { it.size == clipEmbedding.size }
        val validFemale = femalePrototypes.filter { it.size == clipEmbedding.size }
        if (validMale.isEmpty() || validFemale.isEmpty()) {
            return GenderClassificationResult()
        }

        val clipMale = validMale.map { SemanticVisionEngine.cosineSimilarity(clipEmbedding, it) }.average().toFloat()
        val clipFemale = validFemale.map { SemanticVisionEngine.cosineSimilarity(clipEmbedding, it) }.average().toFloat()
        val bias = computeGeometryAndLowerFaceBias(
            candidate = candidate,
            cropPixels = cropPixels,
            cropWidth = cropWidth,
            cropHeight = cropHeight
        )

        val maleConfidence = clipMale + max(0f, bias)
        val femaleConfidence = clipFemale + max(0f, -bias)
        val delta = maleConfidence - femaleConfidence

        val gender = when {
            delta >= GENDER_MARGIN_THRESHOLD -> FaceGender.MALE
            -delta >= GENDER_MARGIN_THRESHOLD -> FaceGender.FEMALE
            else -> FaceGender.UNKNOWN
        }

        return GenderClassificationResult(
            gender = gender,
            maleConfidence = maleConfidence,
            femaleConfidence = femaleConfidence,
            geometryBias = bias
        )
    }

    suspend fun classifyFace(
        alignedFaceBitmap112: Bitmap,
        candidate: DetectedFaceCandidate,
        semanticVisionEngine: SemanticVisionEngine
    ): GenderClassificationResult {
        if (alignedFaceBitmap112.isRecycled || alignedFaceBitmap112.width < 16 || alignedFaceBitmap112.height < 16) {
            return GenderClassificationResult()
        }
        val prototypes = semanticVisionEngine.getGenderAttributePrototypes() ?: return GenderClassificationResult()
        val clipEmbedding = runCatching {
            semanticVisionEngine.encodeImage(alignedFaceBitmap112)
        }.getOrNull() ?: return GenderClassificationResult()
        if (clipEmbedding.isEmpty()) return GenderClassificationResult()

        val w = alignedFaceBitmap112.width
        val h = alignedFaceBitmap112.height
        val pixels = IntArray(w * h)
        alignedFaceBitmap112.getPixels(pixels, 0, w, 0, 0, w, h)

        return classifyFromEmbeddingsAndCues(
            clipEmbedding = clipEmbedding,
            malePrototypes = prototypes.first,
            femalePrototypes = prototypes.second,
            candidate = candidate,
            cropPixels = pixels,
            cropWidth = w,
            cropHeight = h
        )
    }
}
