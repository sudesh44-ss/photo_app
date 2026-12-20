package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceBackupManagerTest {

    private fun unitVec(vararg values: Float): FloatArray =
        FaceAdaptiveLearningEngine.l2Normalize(floatArrayOf(*values))

    @Test
    fun deduplicationSkipsIdenticalPairs() {
        val hash = FaceAdaptiveLearningEngine.computePairHash("a", "b")
        val existing = listOf(
            FaceFeedbackPair(
                faceIdA = "a",
                faceIdB = "b",
                clusterIdA = 1L,
                clusterIdB = 2L,
                label = FeedbackLabel.SAME,
                rawCosineSimilarity = 0.72f,
                qualityScoreA = 0.85f,
                qualityScoreB = 0.80f,
                pairHash = hash,
                updatedAt = 1000L
            )
        )
        val incoming = listOf(
            FaceBackupFeedbackRecord(
                pairHash = hash,
                label = FeedbackLabel.SAME,
                rawCosineSimilarity = 0.72f,
                qualityScoreA = 0.85f,
                qualityScoreB = 0.80f,
                updatedAt = 2000L
            )
        )
        val outcome = FaceBackupManager.mergeFeedbackPairs(existing, incoming)
        assertEquals(1, outcome.mergedPairs.size)
        assertEquals(0, outcome.insertedCount)
        assertEquals(0, outcome.updatedCount)
        assertEquals(1, outcome.skippedDuplicates)
    }

    @Test
    fun conflictResolutionLatestTimestampWins() {
        val hash = FaceAdaptiveLearningEngine.computePairHash("img1", "img2")
        val existingNewerDiff = listOf(
            FaceFeedbackPair(
                faceIdA = "img1",
                faceIdB = "img2",
                clusterIdA = 1L,
                clusterIdB = 2L,
                label = FeedbackLabel.DIFF,
                rawCosineSimilarity = 0.68f,
                qualityScoreA = 0.9f,
                qualityScoreB = 0.9f,
                pairHash = hash,
                updatedAt = 5000L
            )
        )
        // Older SAME backup must lose to newer local DIFF
        val olderSame = listOf(
            FaceBackupFeedbackRecord(
                pairHash = hash,
                label = FeedbackLabel.SAME,
                rawCosineSimilarity = 0.68f,
                qualityScoreA = 0.9f,
                qualityScoreB = 0.9f,
                updatedAt = 2000L
            )
        )
        val res1 = FaceBackupManager.mergeFeedbackPairs(existingNewerDiff, olderSame)
        assertEquals(FeedbackLabel.DIFF, res1.mergedPairs.single().label)
        assertEquals(0, res1.updatedCount)
        assertEquals(1, res1.skippedDuplicates)

        // Newer SAME backup must win over older local DIFF
        val newerSame = listOf(
            olderSame.single().copy(updatedAt = 9000L)
        )
        val res2 = FaceBackupManager.mergeFeedbackPairs(existingNewerDiff, newerSame)
        assertEquals(FeedbackLabel.SAME, res2.mergedPairs.single().label)
        assertEquals(1, res2.updatedCount)
    }

    @Test
    fun fourBucketAnchorMergePrioritizesVerifiedAndDropsNearDuplicatesAndLowQuality() {
        val frontVerified = PoseAnchor(unitVec(1f, 0f, 0f), FacePoseBucket.FRONT, 0f, 10_000f)
        val leftExisting = PoseAnchor(unitVec(0f, 1f, 0f), FacePoseBucket.LEFT_ANGLE, -30f, 0.8f)

        val incoming = listOf(
            // Near-duplicate of frontVerified (cosine ~1.0 > 0.96) -> dropped
            FaceBackupAnchorRecord(FacePoseBucket.FRONT, 2f, 0.9f, unitVec(0.999f, 0.01f, 0f)),
            // Distinct FRONT anchor -> kept
            FaceBackupAnchorRecord(FacePoseBucket.FRONT, 5f, 0.85f, unitVec(0.7f, 0.7f, 0f)),
            // Low quality (< 0.35f) -> dropped
            FaceBackupAnchorRecord(FacePoseBucket.RIGHT_ANGLE, 30f, 0.20f, unitVec(0f, 0f, 1f)),
            // Valid ALT_LOOK anchor -> kept
            FaceBackupAnchorRecord(FacePoseBucket.ALT_LOOK, 10f, 0.82f, unitVec(0.2f, 0.2f, 0.96f))
        )

        val merged = FaceBackupManager.mergePoseAnchorsByBucket(listOf(frontVerified, leftExisting), incoming)
        val fronts = merged.filter { it.poseBucket == FacePoseBucket.FRONT }
        val lefts = merged.filter { it.poseBucket == FacePoseBucket.LEFT_ANGLE }
        val rights = merged.filter { it.poseBucket == FacePoseBucket.RIGHT_ANGLE }
        val alts = merged.filter { it.poseBucket == FacePoseBucket.ALT_LOOK }

        assertEquals(2, fronts.size)
        assertEquals(10_000f, fronts.first().qualityScore, 1e-4f)
        assertEquals(1, lefts.size)
        assertEquals(0, rights.size)
        assertEquals(1, alts.size)
    }

    @Test
    fun modelSignatureCheckDetectsMismatch() {
        assertTrue(FaceBackupManager.isModelSignatureCompatible("GhostFaceNetV2_512D_INT8"))
        assertFalse(FaceBackupManager.isModelSignatureCompatible("NextGenFaceNet_v3_768D"))
    }

    @Test
    fun localBackupRoundTripsAndAnonymizedExportStripsPii() {
        val hash = FaceAdaptiveLearningEngine.computePairHash("faceA", "faceB")
        val payload = FaceBackupPayload(
            profiles = listOf(
                FaceBackupProfileRecord(
                    clusterId = 7L,
                    displayName = "Sudesh",
                    genderLock = FaceGender.MALE,
                    adaptiveThreshold = 0.62f,
                    anchors = listOf(
                        FaceBackupAnchorRecord(FacePoseBucket.FRONT, 0f, 10_000f, floatArrayOf(0.5f, 0.5f, 0.7f))
                    )
                )
            ),
            feedbackPairs = listOf(
                FaceBackupFeedbackRecord(
                    pairHash = hash,
                    label = FeedbackLabel.SAME,
                    rawCosineSimilarity = 0.64f,
                    qualityScoreA = 0.88f,
                    qualityScoreB = 0.84f,
                    reasonTag = "USER_MERGE",
                    updatedAt = 123456L,
                    sourceDeviceTag = "dev_abc123"
                )
            )
        )
        val json = FaceBackupManager.exportLocalBackupJson(payload)
        assertFalse(json.contains("/storage/"))
        assertFalse(json.contains("content://"))
        val parsed = FaceBackupManager.parseLocalBackupJson(json)
        assertNotNull(parsed)
        assertEquals("GhostFaceNetV2_512D_INT8", parsed!!.modelSignature)
        assertEquals("Sudesh", parsed.profiles.single().displayName)
        assertEquals(0.62f, parsed.profiles.single().adaptiveThreshold, 1e-4f)
        assertEquals(hash, parsed.feedbackPairs.single().pairHash)

        // Anonymized export must strip names, faceId, clusterId, sourceDeviceTag, and low-quality pairs
        val anonJson = FaceBackupManager.exportAnonymizedDatasetJson(
            listOf(
                FaceFeedbackPair(
                    faceIdA = "img_99:box",
                    faceIdB = "cluster:7",
                    clusterIdA = 7L,
                    clusterIdB = 8L,
                    label = FeedbackLabel.DIFF,
                    rawCosineSimilarity = 0.71f,
                    qualityScoreA = 0.80f,
                    qualityScoreB = 0.75f,
                    reasonTag = "USER_SPLIT_REASSIGN",
                    sourceDeviceTag = "secret_tag_xyz"
                ),
                FaceFeedbackPair(
                    faceIdA = "blur_1",
                    faceIdB = "blur_2",
                    clusterIdA = 1L,
                    clusterIdB = 2L,
                    label = FeedbackLabel.SAME,
                    rawCosineSimilarity = 0.40f,
                    qualityScoreA = 0.20f,
                    qualityScoreB = 0.90f
                )
            )
        )
        assertFalse(anonJson.contains("displayName"))
        assertFalse(anonJson.contains("faceId"))
        assertFalse(anonJson.contains("clusterId"))
        assertFalse(anonJson.contains("sourceDeviceTag"))
        assertFalse(anonJson.contains("secret_tag_xyz"))
        assertFalse(anonJson.contains("img_99"))
        assertTrue(anonJson.contains("\"DIFF\""))
        assertFalse(anonJson.contains("\"SAME\"")) // filtered out because qualityScoreA < 0.35f
    }
}
