package com.example.photo

import com.example.photo.data.MediaRepository
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.ContentTypeResult
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.classification.PurposeResult
import com.example.photo.engine.features.CodeIndicators
import com.example.photo.engine.features.ExtractedEntities
import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.features.TemporalContext
import com.example.photo.engine.features.VisualSignals
import com.example.photo.engine.intelligence.ConceptTaxonomy
import com.example.photo.engine.intelligence.ConflictResolver
import com.example.photo.engine.intelligence.EvidenceReliability
import com.example.photo.engine.intelligence.EvidenceSourceType
import com.example.photo.engine.intelligence.ImageStructuralType
import com.example.photo.engine.intelligence.ImageUnderstandingResult
import com.example.photo.engine.intelligence.UnifiedImageIntelligenceEngine
import com.example.photo.engine.ocr.NormalizedOcrResult
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class UnifiedImageIntelligenceEngineTest {

    private val engine = UnifiedImageIntelligenceEngine()

    // ==========================================
    // 1. CONCEPT NORMALIZATION & TAXONOMY TESTS
    // ==========================================

    @Test
    fun testConceptNormalization() {
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("upi"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("upi payment"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("UPI Transaction"))
        assertEquals("Android Development", ConceptTaxonomy.normalizeConceptName("kotlin compose"))
        assertEquals("Errors & Exceptions", ConceptTaxonomy.normalizeConceptName("stack trace"))
        assertEquals("Study Notes", ConceptTaxonomy.normalizeConceptName("marginal costing"))
        assertEquals("Terminal & CLI", ConceptTaxonomy.normalizeConceptName("powershell"))
    }

    @Test
    fun testTaxonomyHierarchyAndRelationships() {
        assertEquals("Payment", ConceptTaxonomy.getParentConcept("UPI"))
        assertEquals("Finance", ConceptTaxonomy.getParentConcept("Payment"))
        assertNull(ConceptTaxonomy.getParentConcept("Finance"))

        assertEquals("Development", ConceptTaxonomy.getParentConcept("Android Development"))
        assertEquals("Troubleshooting", ConceptTaxonomy.getParentConcept("Errors & Exceptions"))

        val relatedToUpi = ConceptTaxonomy.getRelatedConcepts("UPI")
        assertTrue("Related to UPI must include Payment", relatedToUpi.contains("Payment"))
        assertFalse("Related concepts must not contain itself", relatedToUpi.contains("UPI"))
    }

    // ==========================================
    // 2. STRUCTURAL IMAGE TYPE VS CONTENT CONCEPTS
    // ==========================================

    @Test
    fun testStructuralTypeDistinction() {
        // Mobile portrait screenshot
        val mobileFeatures = createDummyFeatures(
            keywords = listOf("payment", "successful", "upi"),
            width = 1080,
            height = 2400,
            aspectRatio = 2.22f,
            isPortrait = true
        )
        val ocr = NormalizedOcrResult(1L, "Payment Successful UPI", "payment successful upi", "en", 0.9f, 0.9f, 1, 1, 3)

        val result = engine.analyze(
            imageId = 1L,
            bitmap = null,
            ocrResult = ocr,
            features = mobileFeatures,
            visualEmbedding = FloatArray(1024) { 0.1f },
            modelVersion = "MobileNetV3-Small-LiteRT-v1"
        )

        // Structural type is Mobile Screenshot, while semantic content is UPI/Payment
        assertEquals(ImageStructuralType.SCREENSHOT_MOBILE, result.structuralType.structuralType)
        assertEquals("UPI", result.primaryConcept.name)
        assertEquals("Payment", result.primaryConcept.parentConcept)
        assertTrue(result.confidence >= 0.85f)
    }

    @Test
    fun testDesktopScreenshotStructuralType() {
        val desktopFeatures = createDummyFeatures(
            keywords = listOf("pull request", "merge", "github"),
            width = 1920,
            height = 1080,
            aspectRatio = 1.77f,
            isPortrait = false
        )
        val ocr = NormalizedOcrResult(2L, "GitHub Pull Request Merge", "github pull request merge", "en", 0.9f, 0.9f, 1, 1, 4)

        val result = engine.analyze(
            imageId = 2L,
            bitmap = null,
            ocrResult = ocr,
            features = desktopFeatures,
            visualEmbedding = null,
            modelVersion = "OCR-ONLY"
        )

        assertEquals(ImageStructuralType.SCREENSHOT_DESKTOP, result.structuralType.structuralType)
    }

    // ==========================================
    // 3. CONFLICT RESOLUTION & CONTRADICTIONS
    // ==========================================

    @Test
    fun testCodeScreenshotWithFinancialIdentifiersDemotesFinance() {
        // Code screenshot that has variable names like "paymentAmount" or "payment"
        val codeFeatures = ExtractedFeatures(
            imageId = 3L,
            keywords = listOf("fun", "calculatePayment", "val", "payment", "override"),
            entities = ExtractedEntities(domains = emptyList(), upiIds = emptyList(), currencies = emptyList()),
            codeIndicators = CodeIndicators(
                isCodeLikely = true,
                languageHint = "Kotlin",
                detectedKeywords = listOf("fun", "val", "override")
            ),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 45f),
            temporalContext = TemporalContext(1700000000000L, 14, 3, false),
            sanitizedSearchTerms = listOf("fun", "calculatePayment", "payment")
        )
        val ocr = NormalizedOcrResult(3L, "override fun calculatePayment(payment: Double)", "override fun calculatepayment payment", "en", 0.9f, 0.9f, 1, 1, 5)

        val result = engine.analyze(
            imageId = 3L,
            bitmap = null,
            ocrResult = ocr,
            features = codeFeatures,
            visualEmbedding = FloatArray(1024) { 0.1f },
            modelVersion = "MobileNetV3-Small-LiteRT-v1"
        )

        // Must be Android Development or Development, NOT Finance or Payment!
        assertEquals("Android Development", result.primaryConcept.name)
        assertFalse(result.isNeedsReview)
        val hasDemotionEvidence = result.evidenceList.any { it.description.contains("code syntax dominates") }
        assertTrue("Must record evidence explaining why finance was demoted", hasDemotionEvidence)
    }

    @Test
    fun testStudyNotesTakesPrecedenceOverFinanceInAcademicContext() {
        val academicFeatures = ExtractedFeatures(
            imageId = 4L,
            keywords = listOf("marginal costing", "formula", "break even point", "accounting lecture", "exam"),
            entities = ExtractedEntities(currencies = emptyList(), upiIds = emptyList()),
            codeIndicators = CodeIndicators(isCodeLikely = false),
            visualSignals = VisualSignals(1080, 2400, 2.22f, true, true, 85f), // High text density
            temporalContext = TemporalContext(1700000000000L, 10, 2, false),
            sanitizedSearchTerms = listOf("costing", "formula")
        )
        val ocr = NormalizedOcrResult(4L, "Chapter 4: Marginal Costing Formula for Exam", "chapter 4 marginal costing formula for exam", "en", 0.9f, 0.9f, 1, 1, 7)

        val result = engine.analyze(
            imageId = 4L,
            bitmap = null,
            ocrResult = ocr,
            features = academicFeatures,
            visualEmbedding = FloatArray(1024) { 0.1f },
            modelVersion = "MobileNetV3-Small-LiteRT-v1"
        )

        assertEquals("Study Notes", result.primaryConcept.name)
        assertEquals("Education", result.primaryConcept.parentConcept)
    }

    // ==========================================
    // 4. UNCERTAINTY & LOW CONFIDENCE HANDLING
    // ==========================================

    @Test
    fun testUncertaintyHandlingOnEmptyOcrAndMissingVisualEmbedding() {
        val emptyFeatures = ExtractedFeatures(
            imageId = 5L,
            keywords = emptyList(),
            entities = ExtractedEntities(),
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(1080, 1080, 1.0f, false, false, 0f),
            temporalContext = TemporalContext(1700000000000L, 2, 2, false),
            sanitizedSearchTerms = emptyList()
        )
        val ocr = NormalizedOcrResult(5L, "", "", "und", 0.0f, 0.0f, 0, 0, 0)

        val result = engine.analyze(
            imageId = 5L,
            bitmap = null,
            ocrResult = ocr,
            features = emptyFeatures,
            visualEmbedding = null,
            modelVersion = "OCR-ONLY"
        )

        assertTrue(result.isNeedsReview)
        assertTrue("Confidence must be low under full uncertainty", result.confidence < 0.50f)
        assertTrue("Must provide explicit uncertainty reason", result.uncertaintyReasons.isNotEmpty())
        assertEquals("Needs Review", result.primaryConcept.name)
    }

    // ==========================================
    // 5. STRUCTURED OUTPUT SERIALIZATION & JSON
    // ==========================================

    @Test
    fun testSerializationAndDeserialization() {
        val features = createDummyFeatures(
            keywords = listOf("upi", "payment", "successful"),
            width = 1080,
            height = 2400,
            aspectRatio = 2.22f,
            isPortrait = true
        )
        val ocr = NormalizedOcrResult(6L, "Payment Successful UPI", "payment successful upi", "en", 0.9f, 0.9f, 1, 1, 3)

        val original = engine.analyze(
            imageId = 6L,
            bitmap = null,
            ocrResult = ocr,
            features = features,
            visualEmbedding = FloatArray(1024) { 0.1f },
            modelVersion = "MobileNetV3-Small-LiteRT-v1"
        )

        val json = original.toJson()
        assertNotNull(json)
        assertTrue(json.contains("\"imageId\":6"))
        assertTrue(json.contains("\"primaryConcept\":\"UPI\""))

        val restored = ImageUnderstandingResult.fromJson(json)
        assertNotNull(restored)
        assertEquals(original.imageId, restored!!.imageId)
        assertEquals(original.engineVersion, restored.engineVersion)
        assertEquals(original.primaryConcept.name, restored.primaryConcept.name)
        assertEquals(original.structuralType.structuralType, restored.structuralType.structuralType)
        assertEquals(original.confidence, restored.confidence, 0.001f)
    }

    // ==========================================
    // 6. CACHE INVALIDATION & VERSIONING
    // ==========================================

    @Test
    fun testCacheInvalidationCriteria() {
        val unanalyzedStale = MediaRepository.isAnalysisStale(dateModified = 1000L, analysisTimestamp = null, analysisVersion = null)
        assertTrue("Unanalyzed item must be flagged stale", unanalyzedStale)

        val modifiedStale = MediaRepository.isAnalysisStale(dateModified = 2000L, analysisTimestamp = 1000L, analysisVersion = "Unified-v2:MobileNetV3")
        assertTrue("Modified item must be flagged stale", modifiedStale)

        val legacyVersionStale = MediaRepository.isAnalysisStale(dateModified = 1000L, analysisTimestamp = 2000L, analysisVersion = "MobileCLIP-S0-v1")
        assertTrue("Legacy engine version must be flagged stale", legacyVersionStale)

        val validNotStale = MediaRepository.isAnalysisStale(dateModified = 1000L, analysisTimestamp = 2000L, analysisVersion = "Unified-v2:MobileNetV3-Small-LiteRT-v1")
        assertFalse("Current analysis must not be flagged stale", validNotStale)
    }

    @Test
    fun nonScreenshotCameraAndWhatsAppPhotosClassifyAccuratelyWithoutScreenshotLeak() {
        // 16:9 portrait Camera photo must classify as Camera Photo, NOT Mobile Screenshot
        val cameraPortrait = createDummyFeatures(
            keywords = listOf("mountain", "sky"),
            width = 1800,
            height = 4000,
            aspectRatio = 2.22f,
            isPortrait = true
        )
        val cameraResult = engine.analyze(
            imageId = 501L,
            bitmap = null,
            ocrResult = NormalizedOcrResult(501L, "", "", "en", 0f, 0f, 0, 0, 0),
            features = cameraPortrait,
            visualEmbedding = FloatArray(512) { 0.05f },
            modelVersion = "MobileCLIP-S0-INT8",
            isScreenshot = false,
            folderHint = "Camera"
        )
        assertEquals(ImageStructuralType.CAMERA_PHOTO, cameraResult.structuralType.structuralType)
        assertEquals("Camera Photo", cameraResult.structuralType.structuralType.displayName)

        // WhatsApp folder photo classifies cleanly as WhatsApp Media
        val waFeatures = createDummyFeatures(
            keywords = listOf("birthday", "cake"),
            width = 1280,
            height = 720,
            aspectRatio = 1.77f,
            isPortrait = false
        )
        val waResult = engine.analyze(
            imageId = 502L,
            bitmap = null,
            ocrResult = NormalizedOcrResult(502L, "", "", "en", 0f, 0f, 0, 0, 0),
            features = waFeatures,
            visualEmbedding = FloatArray(512) { 0.05f },
            modelVersion = "MobileCLIP-S0-INT8",
            isScreenshot = false,
            folderHint = "WhatsApp Images"
        )
        assertEquals(ImageStructuralType.WHATSAPP_MEDIA, waResult.structuralType.structuralType)

        // Legacy non-screenshot erroneously tagged Mobile Screenshot is marked stale for refresh
        val mislabeledCamera = ScreenshotItem(
            id = 503L,
            uri = android.net.TestUri("content://media/external/images/media/503"),
            filePath = "/storage/emulated/0/DCIM/Camera/IMG_503.jpg",
            filename = "IMG_503.jpg",
            dateAdded = 1000L,
            dateModified = 1000L,
            isScreenshot = false,
            contentType = "Mobile Screenshot",
            analysisVersion = "Unified-v2:MobileCLIP-S0-INT8",
            analysisTimestamp = 2000L
        )
        assertTrue(MediaRepository.isAnalysisStale(mislabeledCamera))
        assertEquals("Camera", MediaRepository.inferSourcePlatformLabel(mislabeledCamera))

        val properlyLabeledCamera = mislabeledCamera.copy(contentType = "Camera Photo")
        assertFalse(MediaRepository.isAnalysisStale(properlyLabeledCamera))
    }

    // ==========================================
    // HELPER BUILDERS
    // ==========================================

    private fun createDummyFeatures(
        keywords: List<String>,
        width: Int,
        height: Int,
        aspectRatio: Float,
        isPortrait: Boolean
    ): ExtractedFeatures {
        return ExtractedFeatures(
            imageId = 100L,
            keywords = keywords,
            entities = ExtractedEntities(),
            codeIndicators = CodeIndicators(),
            visualSignals = VisualSignals(width, height, aspectRatio, isPortrait, true, 30f),
            temporalContext = TemporalContext(1700000000000L, 12, 2, false),
            sanitizedSearchTerms = keywords
        )
    }
}
