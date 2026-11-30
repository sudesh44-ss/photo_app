package com.example.photo.engine.classification

import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.intelligence.UnifiedImageIntelligenceEngine
import com.example.photo.engine.ocr.NormalizedOcrResult

/**
 * Detailed output from multi-signal intelligence analysis.
 */
data class ClassificationDecision(
    val imageId: Long,
    val primaryCategory: String,
    val secondaryCategories: List<String>,
    val mainTopic: String,
    val subtopic: String?,
    val contentType: String,
    val purpose: String?,
    val tags: List<String>,
    val confidence: Float,
    val needsReview: Boolean,
    val evidenceList: List<String>,
    val summary: String
)

/**
 * Signal fusion configuration weights.
 */
data class FusionWeights(
    val ocrWeight: Float = 0.30f,
    val visualWeight: Float = 0.20f,
    val conceptWeight: Float = 0.20f,
    val contentTypeWeight: Float = 0.10f,
    val contextWeight: Float = 0.10f,
    val relatedImagesWeight: Float = 0.05f,
    val userFeedbackWeight: Float = 0.05f
)

/**
 * Main Kotlin Intelligence Engine combining OCR, visual features, content types,
 * entity relationships, and user corrections into multi-label classifications.
 * Powered by UnifiedImageIntelligenceEngine for robust semantic fusion.
 */
class IntelligenceDecisionEngine(
    private val weights: FusionWeights = FusionWeights(),
    val unifiedEngine: UnifiedImageIntelligenceEngine = UnifiedImageIntelligenceEngine()
) {

    companion object {
        const val HIGH_CONFIDENCE_THRESHOLD = 0.75f
        const val MEDIUM_CONFIDENCE_THRESHOLD = 0.45f

        const val CATEGORY_UNSORTED = "Unsorted"
        const val CATEGORY_NEEDS_REVIEW = "Needs Review"
    }

    /**
     * Executes the multi-signal fusion algorithm and returns a comprehensive classification decision.
     */
    fun evaluate(
        imageId: Long,
        features: ExtractedFeatures,
        contentTypeResult: ContentTypeResult,
        purposeResult: PurposeResult,
        visualEmbedding: FloatArray? = null,
        userFeedbackCategory: String? = null,
        existingLibraryCategories: List<String> = emptyList()
    ): ClassificationDecision {
        val ocrResult = NormalizedOcrResult(
            imageId = imageId,
            rawText = features.keywords.joinToString(" "),
            normalizedText = features.keywords.joinToString(" ").lowercase(),
            detectedLanguage = "en",
            confidence = 0.9f,
            ocrQuality = 0.9f,
            blocksCount = 1,
            linesCount = 1,
            wordCount = features.keywords.size
        )

        val understanding = unifiedEngine.analyze(
            imageId = imageId,
            bitmap = null,
            ocrResult = ocrResult,
            features = features,
            visualEmbedding = visualEmbedding,
            modelVersion = if (visualEmbedding != null) "MobileNetV3-Small-LiteRT-v1" else "OCR-ONLY",
            userCorrectionCategory = userFeedbackCategory,
            existingLibraryCategories = existingLibraryCategories
        )

        return unifiedEngine.toClassificationDecision(understanding)
    }
}
