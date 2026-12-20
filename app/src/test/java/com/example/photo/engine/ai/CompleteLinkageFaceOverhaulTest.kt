package com.example.photo.engine.ai

import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.engine.db.dao.PersonWithCount
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class CompleteLinkageFaceOverhaulTest {

    private fun basisVec(dim: Int, dominantIndex: Int, secondaryIndex: Int = -1, secWeight: Float = 0f): FloatArray {
        val v = FloatArray(dim)
        v[dominantIndex] = 1f
        if (secondaryIndex in 0 until dim) {
            v[secondaryIndex] = secWeight
        }
        return FaceMathUtils.l2Normalize(v)
    }

    @Test
    fun `resolveInputLayout handles both NHWC and NCHW TFLite tensor shapes safely`() {
        val nhwc = FaceEmbeddingExtractor.resolveInputLayout(intArrayOf(1, 112, 112, 3))
        assertEquals(112, nhwc.inputSize)
        assertFalse(nhwc.isChannelsFirstNchw)

        val nchw = FaceEmbeddingExtractor.resolveInputLayout(intArrayOf(1, 3, 112, 112))
        assertEquals(112, nchw.inputSize)
        assertTrue(nchw.isChannelsFirstNchw)
    }

    @Test
    fun `complete linkage blocks snowball cross person merge through outlier bridge anchor`() {
        val dim = 512
        val coreAnchorA = basisVec(dim, 0)
        // Simulated outlier anchor blended between A and B
        val outlierBridge = FaceMathUtils.l2Normalize(
            FloatArray(dim).apply {
                this[0] = 0.72f
                this[1] = 0.69f
            }
        )
        val personA = MultiAnchorPersonTarget(
            personId = 101L,
            centroidEmbedding = coreAnchorA,
            exemplarEmbeddings = listOf(coreAnchorA, outlierBridge),
            poseAnchors = listOf(
                PoseAnchor(coreAnchorA, FacePoseBucket.FRONT),
                PoseAnchor(outlierBridge, FacePoseBucket.LEFT_ANGLE)
            ),
            photoCount = 5,
            avatarScore = 0.9f,
            gender = FaceGender.MALE
        )
        // Distinct Person B happens to be ~0.69 close to outlierBridge, yet orthogonal (~0.0) to coreAnchorA!
        val personB = basisVec(dim, 1)
        val result = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(
                FaceMatchInput(
                    index = 0,
                    embedding = personB,
                    faceWidthPx = 110f,
                    gender = FaceGender.MALE,
                    poseBucket = FacePoseBucket.LEFT_ANGLE
                )
            ),
            existingPeople = listOf(personA)
        )
        assertEquals(1, result.size)
        assertNull(
            "Complete-Linkage minMemberSim guard must block Person B from merging via outlierBridge into Person A",
            result.first().matchedPersonId
        )
        assertTrue(result.first().isTransitiveBridge)
    }

    @Test
    fun `pass 2 attaches angled face only to verified core cluster and preserves core centroid purity`() {
        val dim = 512
        val coreVec = basisVec(dim, 10)
        val tiltedSamePerson = FaceMathUtils.l2Normalize(
            FloatArray(dim).apply {
                this[10] = 0.61f
                this[11] = sqrt(1f - 0.61f * 0.61f)
            }
        )

        val verifiedCore = MultiAnchorPersonTarget(
            personId = 201L,
            centroidEmbedding = coreVec,
            exemplarEmbeddings = listOf(coreVec),
            poseAnchors = listOf(PoseAnchor(coreVec, FacePoseBucket.FRONT)),
            photoCount = 4,
            avatarScore = 0.9f,
            gender = FaceGender.FEMALE
        )
        val unverifiedSingleton = verifiedCore.copy(personId = 202L, photoCount = 1)

        val attached = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, tiltedSamePerson, 96f, FaceGender.FEMALE, FacePoseBucket.RIGHT_ANGLE)),
            existingPeople = listOf(verifiedCore)
        )
        assertEquals(201L, attached.first().matchedPersonId)
        assertTrue("Secondary Pass-2 attachment should set isTransitiveBridge=true so centroid stays pure", attached.first().isTransitiveBridge)

        val rejectedSingleton = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, tiltedSamePerson, 96f, FaceGender.FEMALE, FacePoseBucket.RIGHT_ANGLE)),
            existingPeople = listOf(unverifiedSingleton)
        )
        assertNull("Unverified singletons must not absorb borderline secondary faces in Pass 2", rejectedSingleton.first().matchedPersonId)
    }

    @Test
    fun `planFragmentedClusterMerges blocks chain merge when centroids fail complete linkage`() {
        val dim = 512
        val coreA = basisVec(dim, 20)
        val coreB = basisVec(dim, 21)
        val sharedBridge = FaceMathUtils.l2Normalize(
            FloatArray(dim).apply {
                this[20] = 0.72f
                this[21] = 0.69f
            }
        )
        val clusterA = ClusterMergeInput(
            personId = 1L,
            name = "Alice",
            photoCount = 3,
            centroidEmbedding = coreA,
            poseAnchors = listOf(
                PoseAnchor(coreA, FacePoseBucket.FRONT),
                PoseAnchor(sharedBridge, FacePoseBucket.LEFT_ANGLE)
            ),
            gender = FaceGender.FEMALE
        )
        val clusterB = ClusterMergeInput(
            personId = 2L,
            name = null,
            photoCount = 2,
            centroidEmbedding = coreB,
            poseAnchors = listOf(
                PoseAnchor(coreB, FacePoseBucket.FRONT),
                PoseAnchor(sharedBridge, FacePoseBucket.RIGHT_ANGLE)
            ),
            gender = FaceGender.FEMALE
        )
        val merges = HighPrecisionFaceEngine.planFragmentedClusterMerges(listOf(clusterA, clusterB))
        assertTrue("Expected zero merges when orthogonal centroids violate Complete-Linkage >= 0.52f", merges.isEmpty())
    }

    @Test
    fun `cluster similarity diagnostics distinguish healthy separation from representation collapse`() {
        val dim = 512
        val p1 = basisVec(dim, 30)
        val p1Var = basisVec(dim, 30, secondaryIndex = 31, secWeight = 0.25f)
        val p2 = basisVec(dim, 40)
        val p2Var = basisVec(dim, 40, secondaryIndex = 41, secWeight = 0.20f)

        val healthy = PersonDao.computeClusterSimilarityDiagnostics(
            clusters = listOf(
                PersonWithCount(1L, "P1", "", 2, false, 0L, p1),
                PersonWithCount(2L, "P2", "", 2, false, 0L, p2)
            ),
            exemplarsByPerson = mapOf(1L to listOf(p1Var), 2L to listOf(p2Var))
        )
        assertTrue(healthy.avgIntraClusterSimilarity > 0.90f)
        assertTrue(healthy.avgInterClusterSimilarity < 0.10f)
        assertFalse(healthy.hasCollapseWarning)

        val collapsedP2 = basisVec(dim, 30, secondaryIndex = 32, secWeight = 0.30f)
        val collapsed = PersonDao.computeClusterSimilarityDiagnostics(
            clusters = listOf(
                PersonWithCount(1L, "P1", "", 2, false, 0L, p1),
                PersonWithCount(2L, "P2", "", 2, false, 0L, collapsedP2)
            ),
            exemplarsByPerson = mapOf(1L to listOf(p1Var), 2L to listOf(collapsedP2))
        )
        assertTrue("Expected collapse warning when inter-cluster cosine exceeds 0.45f", collapsed.hasCollapseWarning)
    }

    @Test
    fun `development registry records v8_44_0 complete linkage overhaul`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.44.0" }
        assertTrue("Expected v8.44.0 entry in DevelopmentRegistry", entry != null)
        assertTrue(entry!!.summary.contains("Complete-Linkage"))
    }
}
