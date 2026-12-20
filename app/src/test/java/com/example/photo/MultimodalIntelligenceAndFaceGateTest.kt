package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.ai.ConceptAnchorBank
import com.example.photo.engine.ai.EventClusterBoostEngine
import com.example.photo.engine.ai.EventVisualSignals
import com.example.photo.engine.ai.FaceAligner
import com.example.photo.engine.ai.FaceClusterMatcher
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.ai.FacePoseBucket
import com.example.photo.engine.ai.HighPrecisionFaceEngine
import com.example.photo.engine.ai.PoseAnchor
import com.example.photo.engine.ai.BurstMatchTarget
import com.example.photo.engine.ai.RealHumanFaceValidator
import com.example.photo.engine.ai.SemanticVisionEngine
import com.example.photo.engine.ai.TemporalEventItem
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.search.HybridRankInput
import com.example.photo.engine.search.HybridSearchRanker
import com.example.photo.engine.search.OcrLayoutBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class MultimodalIntelligenceAndFaceGateTest {

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    /** Natural skin tone (~Cb=105, Cr=148) with rich organic micro-texture for real-human face simulation. */
    private fun buildTexturedHumanFacePixels(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val n = ((x * 37 + y * 53) % 29) - 14
                val pore = if ((x + y) % 3 == 0) 6 else -5
                val r = (205 + n + pore).coerceIn(140, 240)
                val g = (158 + (n * 2 / 3) + pore).coerceIn(100, 200)
                val b = (128 + (n / 2) + pore).coerceIn(80, 175)
                pixels[y * width + x] = argb(r, g, b)
            }
        }
        return pixels
    }

    /** Flat 2-tone cel-shaded anime face with hard black ink edge across inner cheek. */
    private fun buildCelShaded2DAnimePixels(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val px = when {
                    x == width / 2 || x == width / 2 + 1 -> argb(20, 20, 25)
                    x < width / 2 -> argb(215, 172, 146)
                    else -> argb(190, 148, 124)
                }
                pixels[y * width + x] = px
            }
        }
        return pixels
    }

    /** Overly smooth high-res 3D Pixar/CGI plastic skin with wide smooth subsurface shading & zero pore variance. */
    private fun buildSmooth3DCgiPixels(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val r = (145 + (x * 95) / width).coerceIn(130, 242)
                val g = (112 + (x * 70) / width + (y * 12) / height).coerceIn(100, 195)
                val b = (92 + (x * 54) / width).coerceIn(80, 160)
                pixels[y * width + x] = argb(r, g, b)
            }
        }
        return pixels
    }

    /** Grayscale marble statue face with realistic stone roughness. */
    private fun buildMarbleStatuePixels(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val noise = ((x * 31 + y * 17) % 35) - 17
                val v = (175 + noise).coerceIn(90, 240)
                pixels[y * width + x] = argb(v, v, (v + 1).coerceAtMost(255))
            }
        }
        return pixels
    }

    @Test
    fun `FiveLayerFaceGate rejects cel-shaded anime, smooth 3D CGI, giant eyes, and marble statues while passing real humans`() {
        val w = 72
        val h = 72
        val humanPixels = buildTexturedHumanFacePixels(w, h)
        val humanDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
            pixels = humanPixels,
            width = w,
            height = h,
            eyeToFaceOvalAreaRatio = 0.055f,
            hasCameraExif = true
        )
        assertTrue("Real human skin with biological eye ratio should pass", humanDecision.isRealHuman)

        // Gate 2: Flat cel-shaded 2D anime rejection
        val animeDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
            pixels = buildCelShaded2DAnimePixels(w, h),
            width = w,
            height = h,
            eyeToFaceOvalAreaRatio = 0.06f,
            hasCameraExif = true
        )
        assertFalse(animeDecision.isRealHuman)
        assertEquals(2, animeDecision.failedLayer)
        assertEquals("Anime & Characters", animeDecision.suggestedVisualTopic)

        // Gate 2: Smooth 3D Pixar / CGI render rejection
        val cgiDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
            pixels = buildSmooth3DCgiPixels(w, h),
            width = w,
            height = h,
            eyeToFaceOvalAreaRatio = 0.06f,
            hasCameraExif = true
        )
        assertFalse(cgiDecision.isRealHuman)
        assertEquals(2, cgiDecision.failedLayer)
        assertEquals("over_smooth_3d_cgi_skin", cgiDecision.rejectionReason)

        // Gate 3: Stylized giant anime/Pixar eyes > 0.115f rejection
        val giantEyesDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
            pixels = humanPixels,
            width = w,
            height = h,
            eyeToFaceOvalAreaRatio = 0.145f,
            hasCameraExif = true
        )
        assertFalse(giantEyesDecision.isRealHuman)
        assertEquals(3, giantEyesDecision.failedLayer)

        // Gate 4: Grayscale marble statue rejection (HSV saturation < 0.12)
        val statueDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
            pixels = buildMarbleStatuePixels(w, h),
            width = w,
            height = h,
            eyeToFaceOvalAreaRatio = 0.05f,
            hasCameraExif = true
        )
        assertFalse(statueDecision.isRealHuman)
        assertEquals(4, statueDecision.failedLayer)
        assertNull(statueDecision.suggestedVisualTopic)
    }

    @Test
    fun `Gate 1 5-anchor check & Gate 5 EXIF calibration tighten margin when camera metadata is missing`() {
        val realAnchor = SemanticVisionEngine.l2Normalize(FloatArray(512).also { it[0] = 1f })
        val cgiAnchor = SemanticVisionEngine.l2Normalize(FloatArray(512).also { it[1] = 1f })
        // Borderline face slightly favoring real human (+0.03 margin): passes with EXIF, rejected without EXIF (0.045 required)
        val borderlineFace = SemanticVisionEngine.l2Normalize(FloatArray(512).also {
            it[0] = 0.72f
            it[1] = 0.69f
        })

        val withExif = RealHumanFaceValidator.isSemanticRealHumanMultiAnchor(
            faceEmbedding14x = borderlineFace,
            realHumanAnchor = realAnchor,
            nonHumanAnchors = listOf(cgiAnchor),
            hasCameraExif = true
        )
        val withoutExif = RealHumanFaceValidator.isSemanticRealHumanMultiAnchor(
            faceEmbedding14x = borderlineFace,
            realHumanAnchor = realAnchor,
            nonHumanAnchors = listOf(cgiAnchor),
            hasCameraExif = false
        )

        assertTrue(withExif.isRealHuman)
        assertFalse(withoutExif.isRealHuman)
    }

    @Test
    fun `Multi-Crop MobileCLIP pooling weights full, center icon, and header crops to unit L2 vector`() {
        val full = FloatArray(512).also { it[0] = 1f }
        val center = FloatArray(512).also { it[1] = 1f }
        val header = FloatArray(512).also { it[2] = 1f }

        val pooled = SemanticVisionEngine.poolMultiCropEmbeddings(full, center, header)
        assertEquals(512, pooled.size)
        val norm = sqrt(pooled.sumOf { (it * it).toDouble() }.toFloat())
        assertEquals(1.0f, norm, 0.001f)
        assertTrue(pooled[0] > pooled[1])
        assertTrue(pooled[1] > pooled[2])
        // Check header concept icon signal still aligns cleanly
        assertTrue(SemanticVisionEngine.cosineSimilarity(pooled, header) > 0.20f)
    }

    @Test
    fun `ConceptAnchorBank expands visual GitHub concepts and multilingual paise UPI synonyms`() {
        val githubPrompts = ConceptAnchorBank.expandVisualQueryPrompts("GitHub")
        assertTrue(githubPrompts.any { it.contains("octocat", ignoreCase = true) })
        assertTrue(githubPrompts.any { it.contains("contribution", ignoreCase = true) })

        val paiseSyns = ConceptAnchorBank.expandOcrSynonyms("paise")
        assertTrue(paiseSyns.containsAll(listOf("paid", "debited", "gpay", "phonepe", "upi", "₹")))
    }

    @Test
    fun `EventClusterBoostEngine applies smiling night boost and 120-minute temporal window propagation`() {
        val smilePartyBoost = EventClusterBoostEngine.computeImageEventBoost(
            EventVisualSignals(
                realHumanFaceCount = 3,
                avgSmilingProbability = 0.78f,
                isEveningOrNight = true,
                warmColorfulScore = 0.72f
            )
        )
        assertEquals(0.22f, smilePartyBoost, 0.001f)

        val t0 = 1_700_000_000_000L
        val min = 60_000L
        val items = listOf(
            TemporalEventItem(1L, t0, 0.80f),
            TemporalEventItem(2L, t0 + 15 * min, 0.76f),
            TemporalEventItem(3L, t0 + 35 * min, 0.50f), // cake closeup inside 120m window
            TemporalEventItem(4L, t0 + 50 * min, 0.82f),
            TemporalEventItem(5L, t0 + 80 * min, 0.74f),
            TemporalEventItem(6L, t0 + 300 * min, 0.45f) // 5 hours later: outside window
        )

        val propagated = EventClusterBoostEngine.propagateTemporalEventBoost(items)
        assertEquals(0.68f, propagated[3L]!!, 0.001f) // 0.50 + 0.18
        assertEquals(0.45f, propagated[6L]!!, 0.001f) // untouched outside 120m
    }

    @Test
    fun `FaceClusterMatcher enforces 18f sharpness and 64px width anchor gate plus 10-min burst boost`() {
        assertFalse(FaceClusterMatcher.shouldPromoteClusterAnchor(laplacianVariance = 12f, faceWidthPx = 80f))
        assertFalse(FaceClusterMatcher.shouldPromoteClusterAnchor(laplacianVariance = 25f, faceWidthPx = 56f))
        assertTrue(FaceClusterMatcher.shouldPromoteClusterAnchor(laplacianVariance = 24f, faceWidthPx = 64f))

        val personEmb = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[0] = 1f })
        val sideBurstFace = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also {
            it[0] = 0.68f // below 0.70 strict threshold, passes with -0.04 burst relax (>= 0.66)
            it[5] = 0.7332f
        })
        val nowMs = 1_700_000_000_000L
        val targets = listOf(
            BurstMatchTarget(
                personId = 42L,
                centroidEmbedding = personEmb,
                poseAnchors = listOf(PoseAnchor(personEmb, FacePoseBucket.FRONT)),
                gender = FaceGender.MALE,
                lastSeenTimestampMs = nowMs - 4 * 60_000L
            ),
            BurstMatchTarget(
                personId = 99L,
                centroidEmbedding = personEmb, // opposite gender locked out
                gender = FaceGender.FEMALE,
                lastSeenTimestampMs = nowMs - 60_000L
            )
        )

        val matchedBurst = FaceClusterMatcher.matchFaceWithBurstBoost(
            faceEmbedding = sideBurstFace,
            faceWidthPx = 110f,
            faceGender = FaceGender.MALE,
            facePose = FacePoseBucket.FRONT,
            capturedAtMs = nowMs,
            candidateTargets = targets
        )
        assertEquals(42L, matchedBurst.matchedPersonId)
        assertTrue(matchedBurst.burstRelaxed)

        // Same face 2 hours later without burst proximity should remain strictly unmatched
        val unburst = FaceClusterMatcher.matchFaceWithBurstBoost(
            faceEmbedding = sideBurstFace,
            faceWidthPx = 110f,
            faceGender = FaceGender.MALE,
            facePose = FacePoseBucket.FRONT,
            capturedAtMs = nowMs + 120 * 60_000L,
            candidateTargets = targets
        )
        assertNull(unburst.matchedPersonId)
    }

    @Test
    fun `HybridSearchRanker computes 0_50 visual + 0_30 OCR (1_35x header) + 0_20 event score and chips`() {
        val headerScore = HybridSearchRanker.scoreOcrWithLayoutHierarchy(
            queryTokens = listOf("invoice"),
            synonymTokens = listOf("gst", "bill"),
            fullOcrText = "GST Tax Invoice\nTotal amount paid 450",
            rawBlocks = listOf(
                OcrLayoutBlock("GST Tax Invoice", isHeaderOrLargeFont = true),
                OcrLayoutBlock("Total amount paid 450", isHeaderOrLargeFont = false)
            )
        )
        val bodyOnlyScore = HybridSearchRanker.scoreOcrWithLayoutHierarchy(
            queryTokens = listOf("invoice"),
            synonymTokens = listOf("gst", "bill"),
            fullOcrText = "Summary\nYour invoice number is 991",
            rawBlocks = listOf(
                OcrLayoutBlock("Summary", isHeaderOrLargeFont = true),
                OcrLayoutBlock("Your invoice number is 991", isHeaderOrLargeFont = false)
            )
        )
        assertTrue("Header OCR block must outrank body-only match via 1.35x boost", headerScore > bodyOnlyScore)

        val result = HybridSearchRanker.rankHybridMatch(
            HybridRankInput(
                imageId = 10L,
                visualConceptScore = 0.80f,
                ocrLayoutScore = 0.60f,
                faceOrEventScore = 0.90f,
                matchedVisualIcon = true,
                matchedEventWindow = true,
                matchedOcrText = true
            )
        )
        // Expected: 0.50*0.80 + 0.30*0.60 + 0.20*0.90 = 0.40 + 0.18 + 0.18 = 0.76
        assertEquals(0.76f, result.finalScore, 0.001f)
        assertTrue(result.matchReasons.contains("Matched visual icon"))
        assertTrue(result.matchReasons.contains("Matched party event"))
        assertTrue(result.matchReasons.contains("Matched OCR text"))
    }

    @Test
    fun `Non-destructive upgrade guardrail and DevelopmentRegistry v5_7_0 specs are consistent`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        assertEquals(1, prefs.getIntelligenceEngineVersion())
        prefs.setIntelligenceEngineVersion(AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION)
        assertEquals(AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION, prefs.getIntelligenceEngineVersion())
        assertTrue(AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION >= 2)

        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v5.7.0" })
        assertTrue(DevelopmentRegistry.extractionPipelines.any { it.id == "hybrid_multimodal_search" })
        assertTrue(DevelopmentRegistry.aiModels.any { it.id == "multimodal_concept_bank" })
    }
}
