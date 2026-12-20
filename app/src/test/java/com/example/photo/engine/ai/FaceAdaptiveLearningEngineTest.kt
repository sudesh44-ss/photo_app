package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceAdaptiveLearningEngineTest {

    private fun unitVec(vararg values: Float): FloatArray =
        FaceAdaptiveLearningEngine.l2Normalize(floatArrayOf(*values))

    @Test
    fun mergeUpdatesMultiPrototypesCappedAtFourAndLowersThreshold() {
        val p1 = unitVec(1f, 0f, 0f, 0f)
        val p2 = unitVec(0f, 1f, 0f, 0f)
        val p3 = unitVec(0f, 0f, 1f, 0f)
        val p4 = unitVec(0f, 0f, 0f, 1f)
        val p5 = unitVec(0.95f, 0.05f, 0f, 0f)

        val initial = PersonClusterProfile(
            clusterId = 10L,
            prototypes = listOf(p1, p2),
            adaptiveThreshold = 0.68f
        )

        val merged = FaceAdaptiveLearningEngine.updateProfileOnMerge(
            targetProfile = initial,
            sourcePrototypes = listOf(p3, p4, p5),
            rawCosineSimilarity = 0.56f,
            qualityScoreA = 0.85f,
            qualityScoreB = 0.80f
        )

        assertEquals(FaceAdaptiveLearningEngine.MAX_PROTOTYPES_PER_CLUSTER, merged.prototypes.size)
        assertTrue(
            "Expected adaptiveThreshold to lower on SAME merge: ${merged.adaptiveThreshold}",
            merged.adaptiveThreshold < initial.adaptiveThreshold
        )
        assertTrue(merged.adaptiveThreshold >= FaceAdaptiveLearningEngine.MIN_ADAPTIVE_THRESHOLD)
        assertTrue(merged.adaptiveThreshold <= FaceAdaptiveLearningEngine.MAX_ADAPTIVE_THRESHOLD)
    }

    @Test
    fun splitTightensThresholdWithinBounds() {
        val initial = PersonClusterProfile(
            clusterId = 20L,
            prototypes = listOf(unitVec(1f, 0f, 0f)),
            adaptiveThreshold = 0.65f
        )

        val tightened = FaceAdaptiveLearningEngine.updateProfileOnSplit(
            profile = initial,
            rawCosineSimilarity = 0.74f,
            qualityScoreA = 0.90f,
            qualityScoreB = 0.75f
        )

        assertTrue(
            "Expected adaptiveThreshold to tighten on DIFF split: ${tightened.adaptiveThreshold}",
            tightened.adaptiveThreshold > initial.adaptiveThreshold
        )
        assertTrue(tightened.adaptiveThreshold <= FaceAdaptiveLearningEngine.MAX_ADAPTIVE_THRESHOLD)

        val clamped = FaceAdaptiveLearningEngine.updateProfileOnSplit(
            profile = initial.copy(adaptiveThreshold = 0.82f),
            rawCosineSimilarity = 0.99f,
            qualityScoreA = 0.95f,
            qualityScoreB = 0.95f
        )
        assertEquals(FaceAdaptiveLearningEngine.MAX_ADAPTIVE_THRESHOLD, clamped.adaptiveThreshold, 1e-5f)
    }

    @Test
    fun qualitySafeguardIgnoresThresholdShiftsBelow035() {
        val initial = PersonClusterProfile(
            clusterId = 30L,
            prototypes = listOf(unitVec(1f, 0f, 0f)),
            adaptiveThreshold = 0.65f
        )

        val afterLowQualityMerge = FaceAdaptiveLearningEngine.updateProfileOnMerge(
            targetProfile = initial,
            sourcePrototypes = listOf(unitVec(0.5f, 0.5f, 0f)),
            rawCosineSimilarity = 0.50f,
            qualityScoreA = 0.30f,
            qualityScoreB = 0.90f
        )
        assertEquals(0.65f, afterLowQualityMerge.adaptiveThreshold, 1e-5f)

        val afterLowQualitySplit = FaceAdaptiveLearningEngine.updateProfileOnSplit(
            profile = initial,
            rawCosineSimilarity = 0.80f,
            qualityScoreA = 0.80f,
            qualityScoreB = 0.25f
        )
        assertEquals(0.65f, afterLowQualitySplit.adaptiveThreshold, 1e-5f)
    }

    @Test
    fun assignFaceToClusterEnforcesDiffBlockSameLinkAndAdaptiveThreshold() {
        val clusterA = PersonClusterProfile(
            clusterId = 1L,
            prototypes = listOf(unitVec(1f, 0f, 0f)),
            adaptiveThreshold = 0.70f
        )
        val clusterB = PersonClusterProfile(
            clusterId = 2L,
            prototypes = listOf(unitVec(0f, 1f, 0f), unitVec(0.7f, 0.7f, 0f)),
            adaptiveThreshold = 0.65f
        )
        val faceVec = unitVec(1f, 0f, 0f)

        // 1. DIFF hard constraint prevents matching clusterA even with 1.0 similarity
        val diffPairs = listOf(
            FaceFeedbackPair(
                faceIdA = "img1:boxA",
                faceIdB = "cluster:1",
                clusterIdA = 1L,
                clusterIdB = 2L,
                label = FeedbackLabel.DIFF,
                rawCosineSimilarity = 0.95f,
                qualityScoreA = 0.9f,
                qualityScoreB = 0.9f
            )
        )
        val blockedDecision = FaceAdaptiveLearningEngine.assignFaceToCluster(
            faceId = "img1:boxA",
            faceEmbedding = faceVec,
            clusterProfiles = listOf(clusterA, clusterB),
            feedbackPairs = diffPairs
        )
        assertNull(blockedDecision.matchedClusterId)

        // 2. SAME link resolves directly
        val samePairs = listOf(
            FaceFeedbackPair(
                faceIdA = "img2:boxB",
                faceIdB = "cluster:2",
                clusterIdA = 2L,
                clusterIdB = 2L,
                label = FeedbackLabel.SAME,
                rawCosineSimilarity = 0.60f,
                qualityScoreA = 0.8f,
                qualityScoreB = 0.8f
            )
        )
        val sameDecision = FaceAdaptiveLearningEngine.assignFaceToCluster(
            faceId = "img2:boxB",
            faceEmbedding = unitVec(0.2f, 0.2f, 0.9f),
            clusterProfiles = listOf(clusterA, clusterB),
            feedbackPairs = samePairs
        )
        assertEquals(2L, sameDecision.matchedClusterId)
        assertEquals("SAME_LINK", sameDecision.reason)

        // 3. Multi-prototype max similarity matches clusterB's secondary prototype above adaptiveThreshold
        val multiProtoDecision = FaceAdaptiveLearningEngine.assignFaceToCluster(
            faceId = "img3:boxC",
            faceEmbedding = unitVec(0.68f, 0.72f, 0f),
            clusterProfiles = listOf(clusterB),
            feedbackPairs = emptyList()
        )
        assertEquals(2L, multiProtoDecision.matchedClusterId)
        assertEquals("PROTOTYPE_MATCH", multiProtoDecision.reason)

        // 4. Below per-person adaptiveThreshold returns null
        val belowDecision = FaceAdaptiveLearningEngine.assignFaceToCluster(
            faceId = "img4:boxD",
            faceEmbedding = unitVec(0.55f, 0f, 0.835f),
            clusterProfiles = listOf(clusterA),
            feedbackPairs = emptyList()
        )
        assertNull(belowDecision.matchedClusterId)
        assertEquals("BELOW_THRESHOLD", belowDecision.reason)
    }

    @Test
    fun prototypeSerializationRoundTripsCleanly() {
        val original = listOf(
            floatArrayOf(0.1f, -0.25f, 0.75f),
            floatArrayOf(0.5f, 0.5f, -0.5f)
        )
        val json = FaceAdaptiveLearningEngine.serializePrototypes(original)
        val restored = FaceAdaptiveLearningEngine.deserializePrototypes(json)
        assertEquals(original.size, restored.size)
        for (i in original.indices) {
            assertEquals(original[i].size, restored[i].size)
            for (j in original[i].indices) {
                assertEquals(original[i][j], restored[i][j], 1e-5f)
            }
        }
        assertNotNull(FaceAdaptiveLearningEngine.deserializePrototypes("[]"))
        assertTrue(FaceAdaptiveLearningEngine.deserializePrototypes("[]").isEmpty())
    }
}
