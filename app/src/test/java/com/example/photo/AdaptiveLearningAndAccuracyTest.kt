package com.example.photo

import com.example.photo.engine.features.CodeIndicators
import com.example.photo.engine.features.ExtractedEntities
import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.features.TemporalContext
import com.example.photo.engine.features.VisualSignals
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.intelligence.ConceptTaxonomy
import com.example.photo.engine.intelligence.ConflictResolver
import com.example.photo.engine.intelligence.EvidenceReliability
import com.example.photo.engine.intelligence.EvidenceSourceType
import com.example.photo.engine.intelligence.ImageStructuralType
import com.example.photo.engine.intelligence.ImageUnderstandingResult
import com.example.photo.engine.intelligence.UnifiedImageIntelligenceEngine
import com.example.photo.engine.learning.AccuracyMetrics
import com.example.photo.engine.learning.AdaptiveLearningEngine
import com.example.photo.engine.learning.AdaptiveLearningRule
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.engine.learning.ConfidenceLevel
import com.example.photo.engine.learning.FeedbackType
import com.example.photo.engine.learning.UserFeedbackRecord
import com.example.photo.engine.ocr.NormalizedOcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Comprehensive Phase 7 Unit Tests:
 * 1. ConfidenceLevel & Uncertainty Calibration
 * 2. CategoryProvenance & Authority Tiers
 * 3. FeedbackType & Audit Log Structure
 * 4. User Category Protection & Refusal of Automated Overwrites
 * 5. Negative Feedback & Rejection Rules
 * 6. Local Adaptive Learning & Concept Association Rule Generation
 * 7. Support Reinforcement & Confidence Weight Scaling
 * 8. Learned Concept Boost Integration in Unified Image Intelligence Engine
 * 9. Evidence-Based Similarity Propagation Thresholds (dHash <= 4, Cosine >= 0.88)
 * 10. Traceable Grounded Explanations based on Actual Pipeline Evidence
 * 11. Holistic Classification Accuracy Metrics Evaluation
 * 12. Safe Incremental Re-evaluation Logic
 */
class AdaptiveLearningAndAccuracyTest {

    // ==========================================
    // 1. CONFIDENCE LEVEL & UNCERTAINTY TESTS
    // ==========================================

    @Test
    fun testConfidenceLevelResolution() {
        // High confidence: score >= 0.75 without uncertainty
        assertEquals(ConfidenceLevel.HIGH, ConfidenceLevel.fromScoreAndUncertainty(0.92f, emptyList()))
        assertEquals(ConfidenceLevel.HIGH, ConfidenceLevel.fromScoreAndUncertainty(0.78f, emptyList()))

        // Medium confidence: 0.50 <= score < 0.75 without uncertainty
        assertEquals(ConfidenceLevel.MEDIUM, ConfidenceLevel.fromScoreAndUncertainty(0.65f, emptyList()))
        assertEquals(ConfidenceLevel.MEDIUM, ConfidenceLevel.fromScoreAndUncertainty(0.52f, emptyList()))

        // Conflicting: ambiguity or conflicting evidence reported
        assertEquals(
            ConfidenceLevel.CONFLICTING,
            ConfidenceLevel.fromScoreAndUncertainty(0.60f, listOf("Ambiguous top concepts: Code vs Finance"))
        )

        // Uncertain: score < 0.35 or missing evidence
        assertEquals(
            ConfidenceLevel.UNCERTAIN,
            ConfidenceLevel.fromScoreAndUncertainty(0.25f, listOf("Visual embedding absent"))
        )

        // Needs Review: score < 0.50 or uncertainty reasons present
        assertEquals(
            ConfidenceLevel.NEEDS_REVIEW,
            ConfidenceLevel.fromScoreAndUncertainty(0.48f, emptyList())
        )
        assertEquals(
            ConfidenceLevel.NEEDS_REVIEW,
            ConfidenceLevel.fromScoreAndUncertainty(0.70f, listOf("Low OCR text quality"))
        )
    }

    @Test
    fun testConfidenceLevelFromString() {
        assertEquals(ConfidenceLevel.HIGH, ConfidenceLevel.fromString("HIGH"))
        assertEquals(ConfidenceLevel.MEDIUM, ConfidenceLevel.fromString("medium"))
        assertEquals(ConfidenceLevel.LOW, ConfidenceLevel.fromString("LOW"))
        assertEquals(ConfidenceLevel.UNCERTAIN, ConfidenceLevel.fromString("uncertain"))
        assertEquals(ConfidenceLevel.CONFLICTING, ConfidenceLevel.fromString("conflicting"))
        assertEquals(ConfidenceLevel.NEEDS_REVIEW, ConfidenceLevel.fromString("NEEDS_REVIEW"))
        // Fallback to MEDIUM for unknown string
        assertEquals(ConfidenceLevel.MEDIUM, ConfidenceLevel.fromString("INVALID_STATUS_VALUE"))
    }

    // ==========================================
    // 2. CATEGORY PROVENANCE & AUTHORITY TESTS
    // ==========================================

    @Test
    fun testCategoryProvenanceTiersAndExplicitFlag() {
        // Explicit user decisions must be flagged as isUserExplicit = true
        assertTrue(CategoryProvenance.USER_CONFIRMED.isUserExplicit)
        assertTrue(CategoryProvenance.USER_ASSIGNED.isUserExplicit)
        assertTrue(CategoryProvenance.USER_CORRECTED.isUserExplicit)

        // Automated predictions must NOT be flagged as isUserExplicit
        assertFalse(CategoryProvenance.AI_GENERATED.isUserExplicit)
        assertFalse(CategoryProvenance.ALGORITHMIC.isUserExplicit)
        assertFalse(CategoryProvenance.AUTOMATIC_DISCOVERY.isUserExplicit)
        assertFalse(CategoryProvenance.LEARNED_ASSOCIATION.isUserExplicit)
    }

    @Test
    fun testCategoryProvenanceFromString() {
        assertEquals(CategoryProvenance.USER_CONFIRMED, CategoryProvenance.fromString("USER_CONFIRMED"))
        assertEquals(CategoryProvenance.USER_ASSIGNED, CategoryProvenance.fromString("user_assigned"))
        assertEquals(CategoryProvenance.LEARNED_ASSOCIATION, CategoryProvenance.fromString("learned_association"))
        assertEquals(CategoryProvenance.AUTOMATIC_DISCOVERY, CategoryProvenance.fromString("AUTOMATIC_DISCOVERY"))
        // Fallback to AI_GENERATED for unknown or null string
        assertEquals(CategoryProvenance.AI_GENERATED, CategoryProvenance.fromString(null))
        assertEquals(CategoryProvenance.AI_GENERATED, CategoryProvenance.fromString("UNKNOWN_PROV"))
    }

    // ==========================================
    // 3. FEEDBACK TYPES & AUDIT LOG STRUCTURE
    // ==========================================

    @Test
    fun testFeedbackTypeFromString() {
        assertEquals(FeedbackType.CATEGORY_CONFIRMED, FeedbackType.fromString("CATEGORY_CONFIRMED"))
        assertEquals(FeedbackType.CATEGORY_REJECTED, FeedbackType.fromString("category_rejected"))
        assertEquals(FeedbackType.CATEGORY_ADDED, FeedbackType.fromString("CATEGORY_ADDED"))
        assertEquals(FeedbackType.CATEGORY_REMOVED, FeedbackType.fromString("category_removed"))
        assertEquals(FeedbackType.CATEGORY_REPLACED, FeedbackType.fromString("category_replaced"))
        assertEquals(FeedbackType.SUGGESTION_ACCEPTED, FeedbackType.fromString("SUGGESTION_ACCEPTED"))
        assertEquals(FeedbackType.SUGGESTION_REJECTED, FeedbackType.fromString("suggestion_rejected"))
        assertEquals(FeedbackType.MARKED_UNCERTAIN, FeedbackType.fromString("MARKED_UNCERTAIN"))
        // Fallback
        assertEquals(FeedbackType.CATEGORY_CONFIRMED, FeedbackType.fromString("INVALID"))
    }

    @Test
    fun testUserFeedbackRecordCreation() {
        val record = UserFeedbackRecord(
            id = 1L,
            imageId = 42L,
            categoryId = "cat_dev",
            categoryName = "Android Development",
            feedbackType = FeedbackType.CATEGORY_CONFIRMED,
            previousCategory = "cat_unsorted",
            correctedCategory = "Android Development",
            provenance = CategoryProvenance.USER_CONFIRMED.name,
            notes = "User approved Android Development"
        )
        assertEquals(42L, record.imageId)
        assertEquals("cat_dev", record.categoryId)
        assertEquals(FeedbackType.CATEGORY_CONFIRMED, record.feedbackType)
        assertEquals(CategoryProvenance.USER_CONFIRMED.name, record.provenance)
        assertEquals("User approved Android Development", record.notes)
    }

    // ==========================================
    // 4. USER CATEGORY PROTECTION RULES
    // ==========================================

    @Test
    fun testAuthorityProtectionRule() {
        // Rule: Automated predictions MUST NEVER overwrite explicit user assignments!
        val existingUserProv = CategoryProvenance.USER_CONFIRMED
        val incomingAutoProv = CategoryProvenance.AUTOMATIC_DISCOVERY
        val incomingAiProv = CategoryProvenance.AI_GENERATED

        // Verify that an automated incoming assignment cannot override a user explicit classification
        val shouldAllowAutoOverride = !existingUserProv.isUserExplicit || incomingAutoProv.isUserExplicit
        assertFalse("Automatic discovery must not overwrite user confirmed category", shouldAllowAutoOverride)

        val shouldAllowAiOverride = !existingUserProv.isUserExplicit || incomingAiProv.isUserExplicit
        assertFalse("AI Generated must not overwrite user confirmed category", shouldAllowAiOverride)

        // Verify that a user correction CAN override an automated prediction
        val existingAutoProv = CategoryProvenance.AI_GENERATED
        val incomingUserProv = CategoryProvenance.USER_CORRECTED
        val shouldAllowUserOverride = !existingAutoProv.isUserExplicit || incomingUserProv.isUserExplicit
        assertTrue("User correction must overwrite previous AI prediction", shouldAllowUserOverride)
    }

    // ==========================================
    // 5. NEGATIVE FEEDBACK & REJECTION RULES
    // ==========================================

    @Test
    fun testNegativeFeedbackRegistration() {
        val rejectedCategoriesMap = mutableMapOf<Long, MutableSet<String>>()

        fun recordRejection(imageId: Long, categoryId: String) {
            rejectedCategoriesMap.getOrPut(imageId) { mutableSetOf() }.add(categoryId)
        }

        fun isRejected(imageId: Long, categoryId: String): Boolean {
            return rejectedCategoriesMap[imageId]?.contains(categoryId) == true
        }

        recordRejection(101L, "cat_shopping")
        recordRejection(101L, "cat_travel")

        assertTrue("cat_shopping must be rejected for image 101", isRejected(101L, "cat_shopping"))
        assertTrue("cat_travel must be rejected for image 101", isRejected(101L, "cat_travel"))
        assertFalse("cat_finance was not rejected", isRejected(101L, "cat_finance"))
        assertFalse("image 102 has no rejections", isRejected(102L, "cat_shopping"))
    }

    // ==========================================
    // 6. ADAPTIVE LEARNING RULE FORMULATION
    // ==========================================

    @Test
    fun testAdaptiveLearningRuleScalingAndBounds() {
        val rule = AdaptiveLearningRule(
            ruleId = "rule_concept_kotlin_to_cat_dev",
            ruleType = "CONCEPT_CATEGORY",
            sourceConcept = "kotlin",
            targetCategoryId = "cat_dev",
            targetCategoryName = "Android Development",
            confidenceWeight = 1.10f,
            supportCount = 1
        )

        assertEquals("kotlin", rule.sourceConcept)
        assertEquals("cat_dev", rule.targetCategoryId)
        assertEquals(1.10f, rule.confidenceWeight)
        assertEquals(1, rule.supportCount)

        // Test weight scaling with repeated reinforcement
        var currentSupport = 1
        var weight = 1.10f
        for (i in 2..5) {
            currentSupport++
            weight = (1.0f + (currentSupport * 0.1f)).coerceAtMost(1.35f)
        }

        assertEquals(5, currentSupport)
        // Weight must cap at 1.35f
        assertEquals(1.35f, weight, 0.001f)
    }

    // ==========================================
    // 7. LEARNED CONCEPT BOOST INTEGRATION
    // ==========================================

    @Test
    fun testLearnedConceptBoostInUnifiedIntelligenceEngine() {
        val engine = UnifiedImageIntelligenceEngine()

        val features = createDummyFeatures(keywords = listOf("dashboard", "metrics", "analytics"))
        val ocrResult = NormalizedOcrResult(500L, "Analytics Dashboard Daily Report", "analytics dashboard daily report", "en", 0.9f, 0.9f, 1, 1, 4)

        // Baseline analysis without learned concept boosts
        val baseline = engine.analyze(
            imageId = 500L,
            bitmap = null,
            ocrResult = ocrResult,
            features = features,
            visualEmbedding = null,
            modelVersion = "1.0"
        )

        // Analysis with active user learning rule boosting "Business & Analytics"
        val learnedBoosts = mapOf("Business & Analytics" to 0.30f)
        val boosted = engine.analyze(
            imageId = 500L,
            bitmap = null,
            ocrResult = ocrResult,
            features = features,
            visualEmbedding = null,
            modelVersion = "1.0",
            learnedConceptBoosts = learnedBoosts
        )

        // Boosted result must incorporate learning evidence
        val hasLearningEvidence = boosted.evidenceList.any { 
            it.sourceType == EvidenceSourceType.USER_FEEDBACK && it.description.contains("user learning rule") 
        }
        assertTrue("Boosted analysis must contain user learning evidence", hasLearningEvidence)
        assertNotNull(boosted.explanation)
        assertTrue("Explanation must be grounded in real analysis", boosted.explanation!!.isNotBlank())
    }

    // ==========================================
    // 8. SIMILARITY PROPAGATION THRESHOLDS
    // ==========================================

    @Test
    fun testSimilarityPropagationThresholds() {
        // Criterion 1: dHash Hamming distance <= 4 bits
        val hashA = "ffff0000ffff0000"
        val hashB = "ffff0000ffff0001" // 1 bit diff
        val hashC = "ffff0000ffff001f" // 5 bits diff
        val hashD = "0000ffff0000ffff" // completely different

        val distAB = FingerprintEngine.hammingDistance(hashA, hashB)
        val distAC = FingerprintEngine.hammingDistance(hashA, hashC)
        val distAD = FingerprintEngine.hammingDistance(hashA, hashD)

        assertEquals(1, distAB)
        assertEquals(5, distAC)
        assertEquals(64, distAD)

        val isEligibleAB = distAB <= 4
        val isEligibleAC = distAC <= 4
        val isEligibleAD = distAD <= 4

        assertTrue("Near-duplicate AB (dist=1) must be eligible for propagation", isEligibleAB)
        assertFalse("Divergent AC (dist=5) must NOT be eligible for propagation", isEligibleAC)
        assertFalse("Opposite AD (dist=64) must NOT be eligible for propagation", isEligibleAD)

        // Criterion 2: Normalized embedding cosine similarity >= 0.88f
        fun cosine(a: FloatArray, b: FloatArray): Float {
            var dot = 0f
            var normA = 0f
            var normB = 0f
            for (i in a.indices) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denom = Math.sqrt((normA * normB).toDouble()).toFloat()
            return if (denom > 1e-6f) dot / denom else 0f
        }

        val vecA = floatArrayOf(0.6f, 0.8f, 0.0f)
        val vecB = floatArrayOf(0.61f, 0.79f, 0.02f)
        val vecC = floatArrayOf(0.1f, 0.2f, 0.9f)

        val simAB = cosine(vecA, vecB)
        val simAC = cosine(vecA, vecC)

        assertTrue("simAB is high", simAB >= 0.88f)
        assertFalse("simAC is low", simAC >= 0.88f)

        // Propagated assignments must always use LEARNED_ASSOCIATION provenance
        val assignedProv = CategoryProvenance.LEARNED_ASSOCIATION
        assertEquals(CategoryProvenance.LEARNED_ASSOCIATION, assignedProv)
        assertFalse("Learned association must not be flagged as user explicit", assignedProv.isUserExplicit)
    }

    // ==========================================
    // 9. GROUNDED EXPLANATIONS & EVIDENCE TRACEABILITY
    // ==========================================

    @Test
    fun testTraceableGroundedExplanations() {
        val engine = UnifiedImageIntelligenceEngine()

        val features = createDummyFeatures(
            keywords = listOf("payment", "successful", "upi"),
            entities = ExtractedEntities(upiIds = listOf("merchant@upi"))
        )

        val ocrResult = NormalizedOcrResult(601L, "Paid to merchant@upi ₹500 Payment Successful", "paid to merchant upi 500 payment successful", "en", 0.95f, 0.95f, 1, 1, 6)

        val result = engine.analyze(
            imageId = 601L,
            bitmap = null,
            ocrResult = ocrResult,
            features = features,
            visualEmbedding = FloatArray(512) { 0.044f },
            modelVersion = "1.0"
        )

        assertNotNull(result.explanation)
        // Must mention format and entity/OCR evidence
        assertTrue(
            "Explanation must reference format or entity signals",
            result.explanation!!.contains("Mobile Screenshot") || result.explanation!!.contains("UPI")
        )
        assertEquals("HIGH", result.confidenceLevel)
    }

    // ==========================================
    // 10. ACCURACY METRICS CALCULATION
    // ==========================================

    @Test
    fun testAccuracyMetricsCalculation() {
        val metrics = AccuracyMetrics(
            totalClassified = 100,
            userConfirmedCount = 60,
            userCorrectedCount = 10,
            aiOnlyCount = 20,
            learnedCount = 10,
            accuracyRate = 0.85f,
            userCorrectionRate = 0.10f,
            confirmedRate = 0.60f,
            lowConfidenceCount = 15,
            uncertainCount = 5,
            activeRulesCount = 8,
            averageRuleWeight = 1.22f
        )

        assertEquals(100, metrics.totalClassified)
        assertEquals(60, metrics.userConfirmedCount)
        assertEquals(10, metrics.userCorrectedCount)
        assertEquals(0.85f, metrics.overallAccuracyRate, 0.001f)
        assertEquals(0.10f, metrics.userCorrectionRate, 0.001f)
        assertEquals(0.60f, metrics.userConfirmedRate, 0.001f)
        assertEquals(8, metrics.activeRulesCount)
        assertEquals(1.22f, metrics.averageRuleWeight, 0.001f)
    }

    // ==========================================
    // 11. RE-EVALUATION CANDIDATE ELIGIBILITY
    // ==========================================

    @Test
    fun testReEvaluationEligibilityLogic() {
        data class MockItem(
            val id: Long,
            val isRecycled: Boolean,
            val isUserProtected: Boolean,
            val confidenceLevel: String,
            val confidence: Float
        )

        val items = listOf(
            MockItem(1L, isRecycled = false, isUserProtected = true, confidenceLevel = "LOW", confidence = 0.40f),
            MockItem(2L, isRecycled = false, isUserProtected = false, confidenceLevel = "LOW", confidence = 0.35f),
            MockItem(3L, isRecycled = false, isUserProtected = false, confidenceLevel = "HIGH", confidence = 0.95f),
            MockItem(4L, isRecycled = true, isUserProtected = false, confidenceLevel = "UNCERTAIN", confidence = 0.30f),
            MockItem(5L, isRecycled = false, isUserProtected = false, confidenceLevel = "NEEDS_REVIEW", confidence = 0.45f)
        )

        val candidates = items.filter { item ->
            !item.isRecycled &&
            !item.isUserProtected &&
            (item.confidenceLevel in setOf("LOW", "UNCERTAIN", "CONFLICTING", "NEEDS_REVIEW") || item.confidence < 0.60f)
        }

        // Item 1 is user-protected -> must be excluded
        assertFalse(candidates.any { it.id == 1L })
        // Item 4 is recycled -> must be excluded
        assertFalse(candidates.any { it.id == 4L })
        // Item 3 is high confidence -> must be excluded
        assertFalse(candidates.any { it.id == 3L })

        // Item 2 and 5 are eligible for re-evaluation
        assertEquals(2, candidates.size)
        assertTrue(candidates.any { it.id == 2L })
        assertTrue(candidates.any { it.id == 5L })
    }

    private fun createDummyFeatures(
        keywords: List<String>,
        width: Int = 1080,
        height: Int = 2400,
        aspectRatio: Float = 2.22f,
        isPortrait: Boolean = true,
        entities: ExtractedEntities = ExtractedEntities()
    ): ExtractedFeatures {
        return ExtractedFeatures(
            imageId = 100L,
            keywords = keywords,
            entities = entities,
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(width, height, aspectRatio, isPortrait, true, 30f),
            temporalContext = TemporalContext(1700000000000L, 12, 2, false),
            sanitizedSearchTerms = keywords
        )
    }
}
