package com.example.photo

import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.ContentTypeResult
import com.example.photo.engine.classification.IntelligenceDecisionEngine
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.classification.PurposeResult
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.discovery.ContextEngine
import com.example.photo.engine.discovery.DynamicCategoryDiscoveryEngine
import com.example.photo.engine.discovery.ImageCluster
import com.example.photo.engine.features.CodeIndicators
import com.example.photo.engine.features.ExtractedEntities
import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.features.FeatureExtractionEngine
import com.example.photo.engine.features.TemporalContext
import com.example.photo.engine.features.VisualSignals
import com.example.photo.engine.ingestion.DuplicateMatch
import com.example.photo.engine.ingestion.DuplicateType
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.ocr.OcrResult
import com.example.photo.model.CategoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class ScreenshotIntelligenceEngineTest {

    // ==========================================
    // 1. FINGERPRINT & DUPLICATE DETECTION TESTS
    // ==========================================

    @Test
    fun testSha256ChecksumCalculation() {
        val sampleData = "SmartScreenshotAppTestData".toByteArray(Charsets.UTF_8)
        val hash = FingerprintEngine.computeSha256(ByteArrayInputStream(sampleData))
        assertNotNull(hash)
        assertEquals(64, hash.length)
    }

    @Test
    fun testHammingDistance() {
        val hash1 = "ffff0000ffff0000"
        val hash2 = "ffff0000ffff0000"
        val hash3 = "ffff0000ffff0001" // Distance 1
        val hash4 = "0000ffff0000ffff" // Inverted

        assertEquals(0, FingerprintEngine.hammingDistance(hash1, hash2))
        assertEquals(1, FingerprintEngine.hammingDistance(hash1, hash3))
        assertTrue(FingerprintEngine.hammingDistance(hash1, hash4) > 10)
    }

    @Test
    fun testDuplicateClassificationExactAndNear() {
        val hash1 = "ffff0000ffff0000"
        val hash2 = "ffff0000ffff0000"
        val hash3 = "ffff0000ffff0001" // 1 bit diff

        val exactMatch = FingerprintEngine.evaluateSimilarity(hash1, hash2)
        assertNotNull(exactMatch)
        assertEquals(DuplicateType.EXACT, exactMatch!!.type)
        assertEquals(1.0f, exactMatch.similarityScore, 0.001f)

        val nearMatch = FingerprintEngine.evaluateSimilarity(hash1, hash3)
        assertNotNull(nearMatch)
        assertEquals(DuplicateType.NEAR_DUPLICATE, nearMatch!!.type)
        assertTrue(nearMatch.similarityScore >= 0.95f)
    }

    // ==========================================
    // 2. FEATURE EXTRACTION & PRIVACY TESTS
    // ==========================================

    @Test
    fun testFeatureExtractionAndPrivacySanitization() {
        val engine = FeatureExtractionEngine()
        val textWithSensitiveData = """
            Transaction of ₹1,499.50 paid to user@oksbi via UPI.
            Card: 4111 2222 3333 4444 used.
            Your OTP is 849201 for verification.
            Visit https://github.com/developer/project for details.
            Error: NullPointerException at com.example.photo.App.run
        """.trimIndent()

        val ocrResult = OcrResult(
            imageId = 101L,
            rawText = textWithSensitiveData,
            normalizedText = textWithSensitiveData.lowercase(),
            detectedLanguage = "en",
            confidence = 0.92f,
            ocrQuality = 0.88f,
            blocksCount = 5,
            linesCount = 5,
            wordCount = 28
        )

        val features = engine.extractFeatures(
            imageId = 101L,
            ocrResult = ocrResult,
            width = 1080,
            height = 2400,
            dateAddedTimestamp = 1700000000000L
        )

        // Verify entities extracted
        assertTrue(features.entities.urls.any { it.contains("github.com") })
        assertTrue(features.entities.upiIds.contains("user@oksbi"))
        assertTrue(features.entities.errorCodes.contains("NullPointerException"))
        assertTrue(features.entities.currencies.any { it.contains("1,499.50") })

        // Verify privacy redaction
        assertFalse(features.keywords.contains("4111"))
        assertFalse(features.keywords.contains("849201"))
        assertTrue(features.codeIndicators.hasStackTrace)
        assertTrue(features.visualSignals.isPortrait)
        assertTrue(features.visualSignals.isStandardScreenRatio)
    }

    @Test
    fun testCodeIndicatorDetection() {
        val engine = FeatureExtractionEngine()
        val codeText = """
            suspend fun fetchData(): Flow<Result> = withContext(Dispatchers.IO) {
                val response = api.fetch()
                return@withContext response
            }
        """.trimIndent()

        val ocrResult = OcrResult(102L, codeText, codeText.lowercase(), "en", 0.95f, 0.90f, 3, 4, 15)
        val features = engine.extractFeatures(102L, ocrResult, 1080, 2400, 1700000000000L)

        assertTrue(features.codeIndicators.isCodeLikely)
        assertEquals("Kotlin", features.codeIndicators.languageHint)
    }

    // ==========================================
    // 3. CONTENT TYPE DETECTION TESTS
    // ==========================================

    @Test
    fun testContentTypeDetectionPayment() {
        val detector = ContentTypeDetector()
        val features = ExtractedFeatures(
            imageId = 1L,
            keywords = listOf("paid", "payment", "successful", "transaction"),
            entities = ExtractedEntities(
                upiIds = listOf("merchant@paytm"),
                currencies = listOf("₹500")
            ),
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 20f),
            temporalContext = TemporalContext(1700000000000L, 14, 3, false),
            sanitizedSearchTerms = listOf("payment", "successful")
        )

        val result = detector.detectContentType(features, "Payment of ₹500 to merchant@paytm successful")
        assertEquals(ContentTypeDetector.TYPE_PAYMENT, result.primaryType)
        assertTrue(result.confidence >= 0.85f)
        assertTrue(result.evidence.isNotEmpty())
    }

    @Test
    fun testContentTypeDetectionError() {
        val detector = ContentTypeDetector()
        val features = ExtractedFeatures(
            imageId = 2L,
            keywords = listOf("fatal", "exception", "crash"),
            entities = ExtractedEntities(
                errorCodes = listOf("NullPointerException"),
                httpStatusCodes = listOf(500)
            ),
            codeIndicators = CodeIndicators(hasStackTrace = true),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 50f),
            temporalContext = TemporalContext(1700000000000L, 11, 2, false),
            sanitizedSearchTerms = listOf("exception", "crash")
        )

        val result = detector.detectContentType(features, "Fatal Exception: NullPointerException at line 42")
        assertEquals(ContentTypeDetector.TYPE_ERROR, result.primaryType)
        assertTrue(result.confidence >= 0.85f)
    }

    // ==========================================
    // 4. PURPOSE DETECTION TESTS
    // ==========================================

    @Test
    fun testPurposeDetectionTroubleshooting() {
        val detector = PurposeDetector()
        val features = ExtractedFeatures(
            imageId = 3L,
            keywords = listOf("error", "failed"),
            entities = ExtractedEntities(errorCodes = listOf("SyntaxError")),
            codeIndicators = CodeIndicators(hasStackTrace = true),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 40f),
            temporalContext = TemporalContext(1700000000000L, 10, 4, false),
            sanitizedSearchTerms = emptyList()
        )
        val contentType = ContentTypeResult(ContentTypeDetector.TYPE_ERROR, emptyList(), 0.90f, listOf("Error detected"))

        val purpose = detector.detectPurpose(features, contentType, "SyntaxError on line 12")
        assertEquals(PurposeDetector.PURPOSE_TROUBLESHOOTING, purpose.detectedPurpose)
        assertTrue(purpose.confidence >= 0.80f)
    }

    @Test
    fun testPurposeDetectionLowConfidenceUnassigned() {
        val detector = PurposeDetector()
        val features = ExtractedFeatures(
            imageId = 4L,
            keywords = emptyList(),
            entities = ExtractedEntities(),
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(1080, 1080, 1.0f, false, false, 2f),
            temporalContext = TemporalContext(1700000000000L, 12, 1, true),
            sanitizedSearchTerms = emptyList()
        )
        val contentType = ContentTypeResult(ContentTypeDetector.TYPE_OTHER, emptyList(), 0.40f, emptyList())

        val purpose = detector.detectPurpose(features, contentType, "random background graphic")
        assertNull("Low confidence purpose must be unassigned", purpose.detectedPurpose)
    }

    // ==========================================
    // 5. INTELLIGENCE DECISION & MULTI-LABEL TESTS
    // ==========================================

    @Test
    fun testIntelligenceFusionMultiLabelClassification() {
        val engine = IntelligenceDecisionEngine()
        val features = ExtractedFeatures(
            imageId = 5L,
            keywords = listOf("kotlin", "compose", "android", "development"),
            entities = ExtractedEntities(domains = listOf("developer.android.com")),
            codeIndicators = CodeIndicators(isCodeLikely = true, languageHint = "Kotlin"),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 45f),
            temporalContext = TemporalContext(1700000000000L, 15, 3, false),
            sanitizedSearchTerms = listOf("kotlin", "compose")
        )
        val contentType = ContentTypeResult(ContentTypeDetector.TYPE_CODE, emptyList(), 0.88f, listOf("Code syntax"))
        val purpose = PurposeResult(PurposeDetector.PURPOSE_REFERENCE, 0.80f, listOf("API docs"))

        val decision = engine.evaluate(
            imageId = 5L,
            features = features,
            contentTypeResult = contentType,
            purposeResult = purpose
        )

        assertEquals("Android Development", decision.primaryCategory)
        assertTrue(decision.confidence >= 0.75f)
        assertFalse(decision.needsReview)
        assertEquals("Kotlin", decision.mainTopic)
    }

    @Test
    fun testLowConfidenceRoutedToNeedsReview() {
        val engine = IntelligenceDecisionEngine()
        val features = ExtractedFeatures(
            imageId = 6L,
            keywords = emptyList(),
            entities = ExtractedEntities(),
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(1080, 1080, 1.0f, false, false, 0f),
            temporalContext = TemporalContext(1700000000000L, 2, 2, false),
            sanitizedSearchTerms = emptyList()
        )
        val contentType = ContentTypeResult(ContentTypeDetector.TYPE_OTHER, emptyList(), 0.30f, emptyList())
        val purpose = PurposeResult(null, 0f, emptyList())

        val decision = engine.evaluate(
            imageId = 6L,
            features = features,
            contentTypeResult = contentType,
            purposeResult = purpose
        )

        assertEquals(IntelligenceDecisionEngine.CATEGORY_NEEDS_REVIEW, decision.primaryCategory)
        assertTrue(decision.needsReview)
        assertTrue(decision.confidence < 0.45f)
    }

    // ==========================================
    // 6. CLUSTERING & COSINE SIMILARITY TESTS
    // ==========================================

    @Test
    fun testClusteringAndCentroidUpdate() {
        val clustering = ClusteringEngine(similarityThreshold = 0.80f)

        // Vector A: [1, 0, 0, 0]
        val vA = FloatArray(512) { if (it == 0) 1.0f else 0.0f }
        // Vector B: Very close [0.99, 0.01, 0, 0]
        val vB = FloatArray(512) { if (it == 0) 0.99f else if (it == 1) 0.01f else 0.0f }
        // Vector C: Orthogonal [0, 1, 0, 0]
        val vC = FloatArray(512) { if (it == 1) 1.0f else 0.0f }

        val simAB = clustering.cosineSimilarity(vA, vB)
        val simAC = clustering.cosineSimilarity(vA, vC)

        assertTrue("Vector A and B must have high similarity", simAB >= 0.95f)
        assertEquals(0.0f, simAC, 0.001f)

        val clusters = mutableListOf<ImageCluster>()
        val cluster1 = clustering.assignToCluster(1001L, vA, clusters, "Cluster 1")
        assertEquals(1, clusters.size)

        // Assigning vB should join cluster1
        val clusterJoined = clustering.assignToCluster(1002L, vB, clusters, "Cluster 2")
        assertEquals(cluster1.clusterId, clusterJoined.clusterId)
        assertEquals(2, clusterJoined.memberImageIds.size)

        // Assigning vC should create a second cluster
        val cluster2 = clustering.assignToCluster(1003L, vC, clusters, "Cluster 2")
        assertEquals(2, clusters.size)
        assertEquals(1, cluster2.memberImageIds.size)
    }

    // ==========================================
    // 7. CONTEXT & BURST DETECTION TESTS
    // ==========================================

    @Test
    fun testContextEngineBurstDetection() {
        val contextEngine = ContextEngine(maxBurstGapMs = 15 * 60 * 1000L) // 15 mins
        val baseTime = 1700000000000L

        val libraryTimestamps = listOf(
            Pair(1L, baseTime),
            Pair(2L, baseTime + 60_000L),      // 1 min later
            Pair(3L, baseTime + 120_000L),     // 2 mins later
            Pair(4L, baseTime + 180_000L),     // 3 mins later
            Pair(5L, baseTime + 3600_000L)     // 1 hour later (outside burst)
        )

        val targetContext = contextEngine.findTemporalContext(1L, baseTime, libraryTimestamps)
        assertTrue(targetContext.isPartOfBurst)
        assertEquals(3, targetContext.relatedNearbyImageIds.size)
        assertTrue(targetContext.relatedNearbyImageIds.contains(2L))
        assertTrue(targetContext.relatedNearbyImageIds.contains(3L))
        assertTrue(targetContext.relatedNearbyImageIds.contains(4L))
        assertFalse(targetContext.relatedNearbyImageIds.contains(5L))
    }

    // ==========================================
    // 8. DYNAMIC CATEGORY DISCOVERY TESTS
    // ==========================================

    @Test
    fun testDynamicDiscoveryRequiresMinimumItemsAndCoherence() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        // Case 1: Only 2 items for "Commerce" (insufficient for category genesis)
        val commerceDecisions = listOf(
            createSampleDecision(1L, "Commerce", "Accounting", 0.85f),
            createSampleDecision(2L, "Commerce", "Marginal Costing", 0.82f)
        )

        val result1 = discoveryEngine.discoverCategories(commerceDecisions)
        assertTrue(
            "Commerce should NOT be promoted to a category with only 2 items",
            result1.discoveredCategories.none { it.name.equals("Commerce", ignoreCase = true) }
        )
        assertEquals(2, result1.pendingUnsortedCount)

        // Case 2: 3 items for "Android Development" with high coherence -> PROMOTED!
        val androidDecisions = listOf(
            createSampleDecision(10L, "Android Development", "Compose", 0.90f),
            createSampleDecision(11L, "Android Development", "Coroutines", 0.88f),
            createSampleDecision(12L, "Android Development", "Gradle", 0.85f)
        )

        val result2 = discoveryEngine.discoverCategories(androidDecisions)
        assertTrue(
            "Android Development must be discovered and promoted",
            result2.promotedCandidateNames.any { it.contains("Android") }
        )
        assertEquals(0, result2.pendingUnsortedCount)

        // Verification of strict rule: NO hardcoded categories
        assertFalse(
            "Cybersecurity must NOT exist when no user content relates to it",
            result2.discoveredCategories.any { it.name.equals("Cybersecurity", ignoreCase = true) }
        )
    }

    @Test
    fun testDynamicDiscoveryPreservesUserCreatedCategories() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine()
        val userCategory = CategoryItem(
            id = "cat_user_custom",
            name = "Personal Receipts",
            iconName = "receipt",
            imageCount = 0
        )

        val decisions = listOf(
            createSampleDecision(20L, "Finance", "UPI", 0.85f),
            createSampleDecision(21L, "Finance", "Banking", 0.88f),
            createSampleDecision(22L, "Finance", "Invoice", 0.92f)
        )

        val result = discoveryEngine.discoverCategories(decisions, listOf(userCategory))
        assertTrue(
            "User-created categories must always be preserved",
            result.discoveredCategories.any { it.id == "cat_user_custom" }
        )
        assertTrue(
            "Finance must also be discovered",
            result.discoveredCategories.any { it.name.equals("Finance", ignoreCase = true) }
        )
    }

    private fun createSampleDecision(
        id: Long,
        category: String,
        topic: String,
        confidence: Float
    ): ClassificationDecision {
        return ClassificationDecision(
            imageId = id,
            primaryCategory = category,
            secondaryCategories = emptyList(),
            mainTopic = topic,
            subtopic = null,
            contentType = ContentTypeDetector.TYPE_APP_UI,
            purpose = null,
            tags = listOf(topic.lowercase()),
            confidence = confidence,
            needsReview = false,
            evidenceList = listOf("Sample test evidence"),
            summary = "$category • $topic"
        )
    }
}
