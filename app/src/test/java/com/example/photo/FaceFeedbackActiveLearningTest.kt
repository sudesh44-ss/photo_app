package com.example.photo

import androidx.compose.ui.graphics.Color
import com.example.photo.engine.ai.FaceBatchHelper
import com.example.photo.engine.ai.FaceCalibrationBreakdown
import com.example.photo.engine.ai.FaceClusterMatcher
import com.example.photo.engine.ai.FaceConfidenceCalibrator
import com.example.photo.engine.ai.FaceFeedbackRanker
import com.example.photo.engine.ai.HighPrecisionFaceEngine
import com.example.photo.engine.ai.StagedFaceDecision
import com.example.photo.engine.ai.StagedFaceDecisionType
import com.example.photo.engine.db.dao.LowConfidenceFaceNudge
import com.example.photo.engine.db.dao.PersonWithCount
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.navigation.Screen
import com.example.photo.ui.screens.viewer.LowConfidenceDwellLogic
import com.example.photo.ui.screens.viewer.accuracyColorForPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FaceFeedbackActiveLearningTest {

    @Test
    fun `FaceFeedbackRanker returns top runner-up cluster excluding current assignment`() {
        val faceVec = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[0] = 0.85f; it[1] = 0.5268f })
        val wrongAssigned = PersonWithCount(
            personId = 10L,
            name = "Wrong Match",
            avatarPath = "",
            photoCount = 3,
            isHidden = false,
            updatedAt = 0L,
            embedding = faceVec
        )
        val rahul = PersonWithCount(
            personId = 20L,
            name = "Rahul",
            avatarPath = "/tmp/rahul.webp",
            photoCount = 12,
            isHidden = false,
            updatedAt = 0L,
            embedding = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[0] = 0.82f; it[1] = 0.5724f })
        )
        val stranger = PersonWithCount(
            personId = 30L,
            name = "Stranger",
            avatarPath = "/tmp/stranger.webp",
            photoCount = 2,
            isHidden = false,
            updatedAt = 0L,
            embedding = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[9] = 1f })
        )

        val suggestion = FaceFeedbackRanker.findTopSuggestedMatch(
            faceEmbedding = faceVec,
            currentPersonId = 10L,
            candidates = listOf(wrongAssigned, rahul, stranger)
        )

        assertNotNull(suggestion)
        assertEquals(20L, suggestion!!.personId)
        assertEquals("Rahul", suggestion.name)
        assertTrue(suggestion.similarityScore > 0.95f)
    }

    @Test
    fun `Active-learning blend shifts centroid toward user-verified face and keeps unit norm`() {
        val existing = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[0] = 1f })
        val verifiedAngle = HighPrecisionFaceEngine.l2Normalize(FloatArray(512).also { it[0] = 0.6f; it[2] = 0.8f })

        val updated = FaceFeedbackRanker.blendVerifiedCentroid(existing, verifiedAngle)
        val norm = sqrt(updated.sumOf { (it * it).toDouble() }.toFloat())
        assertEquals(1.0f, norm, 0.001f)
        assertTrue(
            "Updated centroid must be closer to verified angle",
            HighPrecisionFaceEngine.cosineSimilarity(updated, verifiedAngle) >
                HighPrecisionFaceEngine.cosineSimilarity(existing, verifiedAngle)
        )
        assertEquals(10_000f, FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY, 0.01f)
    }

    @Test
    fun `Navigation route and DevelopmentRegistry include Identify & Fix`() {
        val route = Screen.FaceFeedback(imageId = 555L)
        assertEquals(555L, route.imageId)
        assertNotNull(DevelopmentRegistry.extractionPipelines.firstOrNull { it.id == "identify_fix_active_learning" })
    }

    @Test
    fun `4-Factor biometric calibrator maps cosine, margin, sharpness, pose, and verification`() {
        // <= 0.30 cosine noise floor -> 0%
        assertEquals(0, FaceClusterMatcher.calibrateConfidencePercent(0.25f))
        assertEquals(0, FaceClusterMatcher.calibrateConfidencePercent(0.30f))

        // Weak match (0.45 -> ~35%, Orange range 26..50)
        val weakMatch = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.45f)
        assertEquals(35, weakMatch.confidencePercent)
        assertTrue("Expected Orange range 26..50 for 0.45 sim", weakMatch.confidencePercent in 26..50)

        // Moderate-to-good match with clear margin (0.62 -> ~78%, Yellow range 51..90)
        val moderateGood = FaceConfidenceCalibrator.calibrate(
            bestCosineSim = 0.62f,
            secondBestCosineSim = 0.25f,
            hasRunnerUp = true
        )
        assertEquals(78, moderateGood.confidencePercent)

        // Ambiguity margin penalty: 0.58 vs 0.55 runner-up (margin = 0.03 < 0.08) drops confidence substantially
        val clearMargin = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.58f, secondBestCosineSim = 0.20f, hasRunnerUp = true)
        val confusedMargin = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.58f, secondBestCosineSim = 0.55f, hasRunnerUp = true)
        assertTrue(
            "Expected margin penalty for 0.58 vs 0.55 (${confusedMargin.confidencePercent}) < clear (${clearMargin.confidencePercent})",
            confusedMargin.confidencePercent <= clearMargin.confidencePercent - 12
        )

        // Unverified AI match caps at 99% even at >= 0.80 cosine; 100% requires user verification or >=3 verified anchors
        val exactUnverified = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.85f, isUserVerified = false)
        assertEquals(99, exactUnverified.confidencePercent)

        val userVerified = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.35f, isUserVerified = true)
        assertEquals(100, userVerified.confidencePercent)

        val multiAnchorVerified = FaceConfidenceCalibrator.calibrate(
            bestCosineSim = 0.80f,
            verifiedAnchorCount = 3,
            isUserVerified = false
        )
        assertEquals(100, multiAnchorVerified.confidencePercent)

        // Quality (blur / tiny face) and extreme side-yaw reduce confidence realistically
        val blurryTiny = FaceConfidenceCalibrator.calibrate(
            bestCosineSim = 0.72f,
            laplacianVariance = 8f,
            eyeDistancePx = 14f
        )
        val crispFrontal = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.72f)
        assertTrue("Expected blurry/tiny score (${blurryTiny.confidencePercent}) < crisp (${crispFrontal.confidencePercent})", blurryTiny.confidencePercent < crispFrontal.confidencePercent)

        val sideAngle = FaceConfidenceCalibrator.calibrate(bestCosineSim = 0.72f, headEulerAngleY = 40f)
        val verifiedSideAngle = FaceConfidenceCalibrator.calibrate(
            bestCosineSim = 0.72f,
            headEulerAngleY = 40f,
            matchedVerifiedSideAnchor = true
        )
        assertTrue("Expected unverified side-angle (${sideAngle.confidencePercent}) < verified side anchor (${verifiedSideAngle.confidencePercent})", sideAngle.confidencePercent < verifiedSideAngle.confidencePercent)

        // Breakdown formatting & JSON roundtrip
        val summary = moderateGood.breakdown.toReadableSummary()
        assertEquals("Cosine: 0.62 • Margin: +0.37 • Sharpness: High", summary)
        val restored = FaceCalibrationBreakdown.fromJson(moderateGood.breakdown.toJson())
        assertNotNull(restored)
        assertEquals(0.62f, restored!!.rawCosine, 0.001f)
        assertEquals(0.37f, restored.margin, 0.001f)
    }

    @Test
    fun `Accuracy color thresholds map 0-25 Red, 26-50 Orange, 51-90 Yellow, 91-100 Green`() {
        // AMOLED Dark
        assertEquals(Color(0xFFEF4444), accuracyColorForPercent(0, isDark = true))
        assertEquals(Color(0xFFEF4444), accuracyColorForPercent(25, isDark = true))
        assertEquals(Color(0xFFF97316), accuracyColorForPercent(26, isDark = true))
        assertEquals(Color(0xFFF97316), accuracyColorForPercent(50, isDark = true))
        assertEquals(Color(0xFFEAB308), accuracyColorForPercent(51, isDark = true))
        assertEquals(Color(0xFFEAB308), accuracyColorForPercent(90, isDark = true))
        assertEquals(Color(0xFF22C55E), accuracyColorForPercent(91, isDark = true))
        assertEquals(Color(0xFF22C55E), accuracyColorForPercent(100, isDark = true))

        // Light Mode
        assertEquals(Color(0xFFDC2626), accuracyColorForPercent(10, isDark = false))
        assertEquals(Color(0xFFEA580C), accuracyColorForPercent(35, isDark = false))
        assertEquals(Color(0xFFCA8A04), accuracyColorForPercent(75, isDark = false))
        assertEquals(Color(0xFF16A34A), accuracyColorForPercent(95, isDark = false))
    }

    @Test
    fun `FaceBatchHelper groups multi-photo staged decisions into ordered atomic batch commits`() {
        val emb = FloatArray(512).also { it[0] = 1f }
        val decisions = listOf(
            StagedFaceDecision(
                imageId = 101L,
                slotIndex = 1,
                oldPersonId = 5L,
                decisionType = StagedFaceDecisionType.REASSIGNED,
                targetPersonId = 9L,
                targetPersonName = "Rahul",
                normalizedBoundsJson = "{}",
                faceEmbedding = emb
            ),
            StagedFaceDecision(
                imageId = 101L,
                slotIndex = 0,
                oldPersonId = 3L,
                decisionType = StagedFaceDecisionType.CONFIRMED,
                targetPersonId = 3L,
                targetPersonName = "Sudesh",
                normalizedBoundsJson = "{}",
                faceEmbedding = emb
            ),
            StagedFaceDecision(
                imageId = 202L,
                slotIndex = 0,
                oldPersonId = 7L,
                decisionType = StagedFaceDecisionType.IGNORED,
                normalizedBoundsJson = "{}",
                faceEmbedding = emb
            ),
            StagedFaceDecision(
                imageId = 303L,
                slotIndex = 0,
                oldPersonId = null,
                decisionType = StagedFaceDecisionType.NEW_PERSON,
                createNewName = "Ananya",
                normalizedBoundsJson = "{}",
                faceEmbedding = emb
            )
        )

        assertEquals(3, FaceBatchHelper.countReviewedImages(decisions))

        val batch = FaceBatchHelper.buildBatchCommitMap(decisions)
        assertEquals(setOf(101L, 202L, 303L), batch.keys)

        val img101Commits = batch[101L]!!
        assertEquals(2, img101Commits.size)
        assertEquals(0, img101Commits[0].slotIndex)
        assertEquals(3L, img101Commits[0].targetPersonId)
        assertEquals(1, img101Commits[1].slotIndex)
        assertEquals(9L, img101Commits[1].targetPersonId)

        val img202Commits = batch[202L]!!
        assertTrue(img202Commits[0].markAsNotAPerson)

        val img303Commits = batch[303L]!!
        assertEquals("Ananya", img303Commits[0].createNewPersonName)
    }

    @Test
    fun `LowConfidenceDwellLogic enforces 2s dwell, Red 25 threshold, and anti-spam guards`() {
        assertEquals(2_000L, LowConfidenceDwellLogic.DWELL_DELAY_MS)
        assertEquals(25, LowConfidenceDwellLogic.MAX_CONFIDENCE_INCLUSIVE)

        val redNudge = LowConfidenceFaceNudge(
            imageId = 10L,
            personId = 2L,
            personName = null,
            avatarPath = "",
            faceBounds = "{}",
            confidencePercent = 22,
            isUserVerified = false,
            isNudgeDismissed = false
        )

        assertTrue(
            LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = redNudge,
                isVideo = false,
                isFullScreen = false,
                isTransformed = false,
                isOverlayOpen = false
            )
        )
        assertFalse(
            LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = redNudge.copy(confidencePercent = 26),
                isVideo = false,
                isFullScreen = false,
                isTransformed = false,
                isOverlayOpen = false
            )
        )
        assertFalse(
            LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = redNudge.copy(isUserVerified = true),
                isVideo = false,
                isFullScreen = false,
                isTransformed = false,
                isOverlayOpen = false
            )
        )
        assertFalse(
            LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = redNudge.copy(isNudgeDismissed = true),
                isVideo = false,
                isFullScreen = false,
                isTransformed = false,
                isOverlayOpen = false
            )
        )
        assertFalse(
            LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = redNudge,
                isVideo = false,
                isFullScreen = false,
                isTransformed = true,
                isOverlayOpen = false
            )
        )
        assertNotNull(
            DevelopmentRegistry.recentAdditions.firstOrNull {
                it.title.contains("Low-Confidence", ignoreCase = true)
            }
        )
    }
}
