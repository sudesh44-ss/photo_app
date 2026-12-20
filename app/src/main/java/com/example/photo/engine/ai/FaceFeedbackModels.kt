package com.example.photo.engine.ai

import android.graphics.Bitmap
import com.example.photo.engine.db.dao.PersonWithCount
import com.example.photo.model.ScreenshotItem

enum class StagedFaceDecisionType {
    CONFIRMED,
    REASSIGNED,
    NEW_PERSON,
    IGNORED,
    NOT_SURE
}

data class StagedFaceDecision(
    val imageId: Long,
    val slotIndex: Int,
    val oldPersonId: Long?,
    val decisionType: StagedFaceDecisionType,
    val targetPersonId: Long? = null,
    val targetPersonName: String? = null,
    val createNewName: String? = null,
    val normalizedBoundsJson: String,
    val faceEmbedding: FloatArray,
    val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
    val yawDeg: Float = 0f,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val faceCropBitmap: Bitmap? = null,
    val calibrationBreakdownJson: String = ""
) {
    fun toCommit(): FaceCorrectionCommit = FaceCorrectionCommit(
        slotIndex = slotIndex,
        oldPersonId = oldPersonId,
        targetPersonId = when (decisionType) {
            StagedFaceDecisionType.CONFIRMED -> targetPersonId ?: oldPersonId
            StagedFaceDecisionType.REASSIGNED -> targetPersonId
            StagedFaceDecisionType.NEW_PERSON, StagedFaceDecisionType.IGNORED, StagedFaceDecisionType.NOT_SURE -> null
        },
        createNewPersonName = if (decisionType == StagedFaceDecisionType.NEW_PERSON) createNewName else null,
        markAsNotAPerson = decisionType == StagedFaceDecisionType.IGNORED,
        markAsNotSure = decisionType == StagedFaceDecisionType.NOT_SURE,
        normalizedBoundsJson = normalizedBoundsJson,
        faceEmbedding = faceEmbedding,
        poseBucket = poseBucket,
        yawDeg = yawDeg,
        gender = gender,
        faceCropBitmap = faceCropBitmap,
        calibrationBreakdownJson = calibrationBreakdownJson
    )
}

data class FaceReviewQueueState(
    val items: List<ScreenshotItem>,
    val startIndex: Int = 0
)

object FaceBatchHelper {
    fun buildBatchCommitMap(
        decisions: Collection<StagedFaceDecision>
    ): Map<Long, List<FaceCorrectionCommit>> = decisions
        .groupBy { it.imageId }
        .mapValues { (_, list) -> list.sortedBy { it.slotIndex }.map { it.toCommit() } }

    fun countReviewedImages(decisions: Collection<StagedFaceDecision>): Int =
        decisions.asSequence().map { it.imageId }.distinct().count()
}

data class FaceFeedbackSuggestion(
    val personId: Long,
    val name: String?,
    val avatarPath: String?,
    val photoCount: Int,
    val similarityScore: Float,
    val confidencePercent: Int = FaceConfidenceCalibrator.calibrateSuggestedCandidatePercent(similarityScore)
)

data class FaceCorrectionSlot(
    val slotIndex: Int,
    val currentPersonId: Long?,
    val currentPersonName: String?,
    val currentAvatarPath: String?,
    val normalizedBounds: NormalizedFaceBounds,
    val faceCropBitmap: Bitmap?,
    val faceEmbedding: FloatArray,
    val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
    val yawDeg: Float = 0f,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val suggestedCandidate: FaceFeedbackSuggestion? = null,
    val confidencePercent: Int = 0,
    val runnerUpClusterId: Long? = null,
    val runnerUpConfidencePercent: Int = 0,
    val isUserVerified: Boolean = false,
    val calibrationBreakdown: FaceCalibrationBreakdown? = null
)

data class FaceCorrectionCommit(
    val slotIndex: Int,
    val oldPersonId: Long?,
    val targetPersonId: Long?,
    val createNewPersonName: String? = null,
    val markAsNotAPerson: Boolean = false,
    val markAsNotSure: Boolean = false,
    val normalizedBoundsJson: String,
    val faceEmbedding: FloatArray,
    val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
    val yawDeg: Float = 0f,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val faceCropBitmap: Bitmap? = null,
    val calibrationBreakdownJson: String = ""
)

/**
 * Pure Active-Learning & Suggested-Match Ranking Helpers for `Identify & Fix` (`FaceFeedbackScreen`).
 */
object FaceFeedbackRanker {

    const val USER_VERIFIED_EXEMPLAR_QUALITY = 10_000f

    /**
     * Finds the strongest alternative existing `PersonCluster` candidate ("Could this be?")
     * using `GhostFaceNetV2` cosine similarity while excluding the face's currently assigned cluster.
     */
    fun findTopSuggestedMatch(
        faceEmbedding: FloatArray,
        currentPersonId: Long?,
        candidates: List<PersonWithCount>,
        similarityFn: (FloatArray, FloatArray) -> Float = HighPrecisionFaceEngine::cosineSimilarity
    ): FaceFeedbackSuggestion? {
        if (faceEmbedding.isEmpty() || candidates.isEmpty()) return null

        var bestPerson: PersonWithCount? = null
        var bestRawSim = -1f
        var bestRankScore = -1f

        for (cand in candidates) {
            if (cand.isHidden || cand.personId == currentPersonId) continue
            if (cand.embedding.size != faceEmbedding.size) continue
            val rawSim = similarityFn(faceEmbedding, cand.embedding).coerceIn(0f, 1f)
            // Tiny tie-breaker prefers already-named / larger clusters when cosine scores are identical
            val tieBreak = (if (!cand.name.isNullOrBlank()) 0.015f else 0f) +
                (cand.photoCount.coerceAtMost(10) * 0.001f)
            val rankScore = rawSim + tieBreak
            if (rankScore > bestRankScore) {
                bestRankScore = rankScore
                bestRawSim = rawSim
                bestPerson = cand
            }
        }

        val winner = bestPerson ?: return null
        return FaceFeedbackSuggestion(
            personId = winner.personId,
            name = winner.name,
            avatarPath = winner.avatarPath,
            photoCount = winner.photoCount,
            similarityScore = bestRawSim,
            confidencePercent = FaceConfidenceCalibrator.calibrateSuggestedCandidatePercent(bestRawSim)
        )
    }

    /**
     * Blends a user-corrected face embedding into the target cluster centroid with priority weight
     * so future scans recognize similar angles/lighting automatically.
     */
    fun blendVerifiedCentroid(
        existing: FloatArray,
        verifiedAddition: FloatArray,
        existingWeight: Float = 0.70f
    ): FloatArray {
        if (verifiedAddition.isEmpty()) return existing
        if (existing.isEmpty() || existing.size != verifiedAddition.size) {
            return HighPrecisionFaceEngine.l2Normalize(verifiedAddition)
        }
        val wOld = existingWeight.coerceIn(0.2f, 0.9f)
        val wNew = 1f - wOld
        val blended = FloatArray(existing.size) { i ->
            (existing[i] * wOld) + (verifiedAddition[i] * wNew)
        }
        return HighPrecisionFaceEngine.l2Normalize(blended)
    }
}
