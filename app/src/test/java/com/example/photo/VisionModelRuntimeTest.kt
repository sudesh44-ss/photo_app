package com.example.photo

import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.ContentTypeResult
import com.example.photo.engine.classification.IntelligenceDecisionEngine
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.classification.PurposeResult
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.discovery.ImageCluster
import com.example.photo.engine.features.CodeIndicators
import com.example.photo.engine.features.ExtractedEntities
import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.features.TemporalContext
import com.example.photo.engine.features.VisualSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.math.sqrt

class VisionModelRuntimeTest {

    // ==========================================
    // 1. MODEL ASSET & PACKAGING VERIFICATION
    // ==========================================

    @Test
    fun testModelAssetIntegrityAndChecksum() {
        val modelFile = File("src/main/assets/models/mobilenet_v3_small.tflite")
        assertTrue("Model file must exist in assets/models/", modelFile.exists())
        assertEquals("Model file size must match 4,117,670 bytes", 4117670L, modelFile.length())

        val bytes = modelFile.readBytes()
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        val sha256 = digest.joinToString("") { "%02x".format(it) }

        assertEquals(
            "Model SHA-256 checksum must match official release",
            "bbbb4c51a55a53905af1daec995ca1aae355046f8839bb8c9f5ce9271394bc40",
            sha256.lowercase()
        )

        // FlatBuffer file identifier at offset 4..7 must be 'TFL3'
        val magic = String(bytes.sliceArray(4..7))
        assertEquals("FlatBuffer identifier must be TFL3", "TFL3", magic)
    }

    @Test
    fun testModelMetadataContents() {
        val modelFile = File("src/main/assets/models/mobilenet_v3_small.tflite")
        val content = String(modelFile.readBytes(), Charsets.ISO_8859_1)

        assertTrue("Must contain MobileNetV3 reference", content.contains("MobilenetV3"))
        assertTrue("Must contain Logits/AvgPool embedding layer", content.contains("predict/MobilenetV3/Logits/AvgPool"))
        assertTrue("Must contain 224 input dimension specification", content.contains("224"))
    }

    // ==========================================
    // 2. VECTOR MATHEMATICS & L2 NORMALIZATION
    // ==========================================

    @Test
    fun testVectorNormalizationAndCosineSimilarity() {
        val clusteringEngine = ClusteringEngine()

        // 1024-dimensional test vectors
        val dim = 1024
        val vec1 = FloatArray(dim) { 0.5f }
        val vec2 = FloatArray(dim) { 0.5f }

        val simIdentical = clusteringEngine.cosineSimilarity(vec1, vec2)
        assertEquals("Cosine similarity between identical vectors must be 1.0", 1.0f, simIdentical, 0.0001f)

        // Orthogonal vectors
        val vecOrthogonal1 = FloatArray(dim)
        val vecOrthogonal2 = FloatArray(dim)
        for (i in 0 until dim) {
            if (i < dim / 2) {
                vecOrthogonal1[i] = 1.0f
            } else {
                vecOrthogonal2[i] = 1.0f
            }
        }
        val simOrthogonal = clusteringEngine.cosineSimilarity(vecOrthogonal1, vecOrthogonal2)
        assertEquals("Cosine similarity between orthogonal vectors must be 0.0", 0.0f, simOrthogonal, 0.0001f)
    }

    // ==========================================
    // 3. CLUSTERING ENGINE WITH 1024-DIM EMBEDDINGS
    // ==========================================

    @Test
    fun testClusteringEngineWith1024DimensionVectors() {
        val clusteringEngine = ClusteringEngine(similarityThreshold = 0.80f)
        val existingClusters = mutableListOf<ImageCluster>()

        val dim = 1024
        val emb1 = FloatArray(dim) { 0.1f }
        val emb2 = FloatArray(dim) { 0.105f } // Very close to emb1
        val embDifferent = FloatArray(dim) { if (it % 2 == 0) 0.8f else -0.8f }

        // Assign first image
        val cluster1 = clusteringEngine.assignToCluster(
            imageId = 101L,
            embedding = emb1,
            existingClusters = existingClusters,
            suggestedName = "Visual Group A"
        )
        assertEquals(1, existingClusters.size)
        assertEquals(1, cluster1.memberImageIds.size)
        assertEquals(dim, cluster1.centroid.size)

        // Assign second similar image -> should be grouped into cluster1
        val cluster2 = clusteringEngine.assignToCluster(
            imageId = 102L,
            embedding = emb2,
            existingClusters = existingClusters,
            suggestedName = "Visual Group A"
        )
        assertEquals(1, existingClusters.size)
        assertEquals(cluster1.clusterId, cluster2.clusterId)
        assertEquals(2, cluster1.memberImageIds.size)

        // Assign distinct image -> should create new cluster
        val cluster3 = clusteringEngine.assignToCluster(
            imageId = 103L,
            embedding = embDifferent,
            existingClusters = existingClusters,
            suggestedName = "Visual Group B"
        )
        assertEquals(2, existingClusters.size)
        assertEquals(1, cluster3.memberImageIds.size)
    }

    // ==========================================
    // 4. MULTI-SIGNAL INTELLIGENCE DECISION FUSION
    // ==========================================

    @Test
    fun testIntelligenceFusionWith1024DimVisualAiEmbedding() {
        val engine = IntelligenceDecisionEngine()

        val mockFeatures = ExtractedFeatures(
            imageId = 1L,
            keywords = listOf("dashboard", "metrics", "analytics"),
            entities = ExtractedEntities(domains = listOf("analytics.google.com")),
            codeIndicators = CodeIndicators(isCodeLikely = false, languageHint = null),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 45f),
            temporalContext = TemporalContext(1700000000000L, 10, 2, false),
            sanitizedSearchTerms = listOf("dashboard", "metrics")
        )

        val mockContentType = ContentTypeResult(
            primaryType = ContentTypeDetector.TYPE_APP_UI,
            secondaryTypes = emptyList(),
            confidence = 0.85f,
            evidence = listOf("UI layout")
        )
        val mockPurpose = PurposeResult(
            detectedPurpose = PurposeDetector.PURPOSE_REFERENCE,
            confidence = 0.80f,
            evidence = listOf("Reference metrics")
        )

        // Create normalized 1024-dim embedding
        val dim = 1024
        val rawVec = FloatArray(dim) { 0.2f }
        var sumSquares = 0.0
        for (v in rawVec) sumSquares += (v * v)
        val norm = sqrt(sumSquares).toFloat()
        val normalizedEmbedding = FloatArray(dim) { rawVec[it] / norm }

        val decisionWithAi = engine.evaluate(
            imageId = 1L,
            features = mockFeatures,
            contentTypeResult = mockContentType,
            purposeResult = mockPurpose,
            visualEmbedding = normalizedEmbedding
        )

        assertNotNull(decisionWithAi)
        val visualEvidence = decisionWithAi.evidenceList.firstOrNull { it.contains("Visual AI: 1024-dim") }
        assertNotNull("Decision evidence list must acknowledge 1024-dim Visual AI embedding", visualEvidence)

        // Decision without visual embedding
        val decisionWithoutAi = engine.evaluate(
            imageId = 2L,
            features = mockFeatures,
            contentTypeResult = mockContentType,
            purposeResult = mockPurpose,
            visualEmbedding = null
        )

        val visualEvidenceNone = decisionWithoutAi.evidenceList.firstOrNull { it.contains("Visual AI") }
        assertTrue("Decision evidence without AI embedding must not claim Visual AI", visualEvidenceNone == null)
    }
}
