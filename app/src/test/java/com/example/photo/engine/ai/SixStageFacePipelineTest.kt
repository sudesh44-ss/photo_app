package com.example.photo.engine.ai

import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SixStageFacePipelineTest {

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    @Test
    fun faceMathUtils_separatesSharpFromBlurryAndMeasuresDimBrightness() {
        val w = 32
        val h = 32
        val crispPixels = IntArray(w * h)
        val blurryPixels = IntArray(w * h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                // High-frequency crisp facial feature gradient
                val edge = if ((x + y) % 2 == 0) 210 else 120
                crispPixels[y * w + x] = argb(edge, (edge * 0.8f).toInt(), (edge * 0.65f).toInt())
                // Smooth blurry uniform region
                val smooth = (140 + (x / 8) * 2).coerceIn(0, 255)
                blurryPixels[y * w + x] = argb(smooth, smooth, smooth)
            }
        }

        val crispSharpness = FaceMathUtils.calculateSharpnessFromPixels(crispPixels, w, h)
        val blurrySharpness = FaceMathUtils.calculateSharpnessFromPixels(blurryPixels, w, h)
        assertTrue("Crisp face must pass >= 150.0 sharpness", crispSharpness >= FaceMathUtils.MIN_NEW_CLUSTER_SHARPNESS)
        assertTrue("Blurry crop must be rejected < 100.0 sharpness", blurrySharpness < FaceMathUtils.MIN_CLUSTERING_SHARPNESS)

        val dimPixels = IntArray(w * h) { argb(42, 34, 28) }
        val avgDim = FaceMathUtils.calculateAverageBrightnessFromPixels(dimPixels, w, h)
        assertTrue("Dark room luminance must be < 75.0", avgDim < FaceMathUtils.DIM_LIGHT_BRIGHTNESS_THRESHOLD)

        val norm = FaceMathUtils.l2Normalize(floatArrayOf(3f, 4f, 0f))
        val vecLen = sqrt(norm.sumOf { (it * it).toDouble() }.toFloat())
        assertEquals(1.0f, vecLen, 0.0001f)
        assertEquals(1.0f, FaceMathUtils.cosineSimilarity(norm, norm), 0.0001f)
    }

    @Test
    fun faceLightingEnhancer_brightensDimLuminanceWhilePreservingChroma() {
        val w = 32
        val h = 32
        val darkPixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                // Dim skin tones (Y in ~18..48)
                val base = 24 + ((x * 3 + y * 5) % 24)
                darkPixels[y * w + x] = argb(base + 14, base + 4, base)
            }
        }

        val beforeLuma = FaceMathUtils.calculateAverageBrightnessFromPixels(darkPixels, w, h)
        val enhanced = FaceLightingEnhancer.enhanceYuvClahePixels(darkPixels, w, h, gridSize = 4, clipLimit = 2.5f)
        val afterLuma = FaceMathUtils.calculateAverageBrightnessFromPixels(enhanced, w, h)

        assertTrue("Dim input ($beforeLuma) must gain contrast after YUV CLAHE ($afterLuma)", afterLuma > beforeLuma * 1.4)
        // Ensure warm skin tint (R > G > B) is preserved without channel scrambling
        val sample = enhanced[(h / 2) * w + (w / 2)]
        val r = (sample shr 16) and 0xFF
        val g = (sample shr 8) and 0xFF
        val b = sample and 0xFF
        assertTrue("Natural warm skin channel ordering R >= G >= B must hold ($r,$g,$b)", r >= g && g >= b)
    }

    @Test
    fun faceAligner_stage2GateEnforces5LandmarksAspectPoseAndScreenshotRules() {
        val validHuman = DetectedFaceCandidate(
            box = PixelBox(100f, 100f, 220f, 240f),
            leftEyeX = 140f, leftEyeY = 145f,
            rightEyeX = 185f, rightEyeY = 145f,
            noseX = 162f, noseY = 175f,
            mouthLeftX = 145f, mouthLeftY = 205f,
            mouthRightX = 180f, mouthRightY = 205f,
            headEulerAngleY = 8f,
            headEulerAngleZ = 4f
        )
        assertTrue(FaceAligner.passesStage2LandmarkAndScreenshotGate(validHuman, isScreenshotOrNoExif = true))

        // Missing nose landmark -> rejected
        val missingNose = validHuman.copy(noseX = null, noseY = null)
        assertFalse(FaceAligner.passesStage2LandmarkAndScreenshotGate(missingNose, isScreenshotOrNoExif = false))

        // Extreme yaw (> 35 deg) -> rejected
        val extremeYaw = validHuman.copy(headEulerAngleY = 42f)
        assertFalse(FaceAligner.passesStage2LandmarkAndScreenshotGate(extremeYaw, isScreenshotOrNoExif = false))

        // Unnatural aspect ratio (width/height = 2.0 > 1.5) -> rejected
        val stretchedBox = validHuman.copy(box = PixelBox(0f, 0f, 200f, 100f))
        assertFalse(FaceAligner.passesStage2LandmarkAndScreenshotGate(stretchedBox, isScreenshotOrNoExif = false))

        // Overlapping OCR text -> rejected
        assertFalse(
            FaceAligner.passesStage2LandmarkAndScreenshotGate(
                validHuman,
                isScreenshotOrNoExif = true,
                ocrMetrics = OcrBoxMetrics(overlapAreaRatio = 0.25f, overlappingWordCount = 3)
            )
        )
    }

    @Test
    fun highPrecisionEngine_multiAnchorEventBoostAndClusterCreationAndAnchorDiversity() {
        fun axis(idx: Int, idx2: Int = -1, w2: Float = 0f): FloatArray {
            val v = FloatArray(512)
            v[idx] = 1f
            if (idx2 >= 0) v[idx2] = w2
            return FaceMathUtils.l2Normalize(v)
        }

        val anchor1 = PoseAnchor(axis(0), FacePoseBucket.FRONT, yawDeg = 0f, qualityScore = 0.90f)
        val anchor2 = PoseAnchor(axis(0, 1, 0.30f), FacePoseBucket.LEFT_ANGLE, yawDeg = -14f, qualityScore = 0.85f)
        val anchor3 = PoseAnchor(axis(0, 2, 0.30f), FacePoseBucket.RIGHT_ANGLE, yawDeg = 14f, qualityScore = 0.88f)
        val person = MultiAnchorPersonTarget(
            personId = 1L,
            centroidEmbedding = axis(0),
            exemplarEmbeddings = listOf(anchor1.embedding, anchor2.embedding, anchor3.embedding),
            photoCount = 3,
            avatarScore = 100f,
            poseAnchors = listOf(anchor1, anchor2, anchor3)
        )

        // Probe near 0.65 base similarity
        val borderlineSamePerson = axis(0, 5, 1.15f)
        val baseScore = HighPrecisionFaceEngine.computeSixStageEnsembleScore(
            borderlineSamePerson,
            person,
            isInEventWindow = false
        )
        val boostedScore = HighPrecisionFaceEngine.computeSixStageEnsembleScore(
            borderlineSamePerson,
            person,
            isInEventWindow = true
        )
        assertTrue(baseScore >= HighPrecisionFaceEngine.EVENT_WINDOW_MIN_BASE_SCORE)
        assertEquals((baseScore + HighPrecisionFaceEngine.EVENT_WINDOW_CONTEXT_BOOST).coerceAtMost(1f), boostedScore, 0.001f)

        // Anchor diversity guard: sharp quality >= 0.75 & yaw difference >= 10 deg allowed; low quality rejected
        assertTrue(
            HighPrecisionFaceEngine.shouldUpdateAnchorsIfBetter(
                qualityScore = 0.84f,
                yawAngle = 26f,
                existingAnchors = listOf(anchor1, anchor2, anchor3)
            )
        )
        assertFalse(
            HighPrecisionFaceEngine.shouldUpdateAnchorsIfBetter(
                qualityScore = 0.60f,
                yawAngle = 26f,
                existingAnchors = listOf(anchor1)
            )
        )

        // New cluster gate: crisp frontal low-match passes, blurry/turned profile blocked
        assertTrue(
            HighPrecisionFaceEngine.shouldCreateSixStageCluster(
                bestScore = 0.42f,
                sharpnessVariance = 185.0,
                normalizedQualityScore = 0.80f,
                yawAngle = 10f
            )
        )
        assertFalse(
            HighPrecisionFaceEngine.shouldCreateSixStageCluster(
                bestScore = 0.42f,
                sharpnessVariance = 120.0,
                normalizedQualityScore = 0.80f,
                yawAngle = 10f
            )
        )
        assertFalse(
            HighPrecisionFaceEngine.shouldCreateSixStageCluster(
                bestScore = 0.42f,
                sharpnessVariance = 220.0,
                normalizedQualityScore = 0.80f,
                yawAngle = 28f
            )
        )
    }

    @Test
    fun dbVersionIs48AndRegistryIncludesSixStagePipeline() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 48)
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }
        assertTrue("v7.9.0" in versions)
    }
}
