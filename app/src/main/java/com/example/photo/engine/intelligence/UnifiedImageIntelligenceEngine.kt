package com.example.photo.engine.intelligence

import android.graphics.Bitmap
import com.example.photo.engine.ai.SemanticSceneClassification
import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.ContentTypeResult
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.classification.PurposeResult
import com.example.photo.engine.features.ExtractedFeatures
import com.example.photo.engine.learning.ConfidenceLevel
import com.example.photo.engine.ocr.NormalizedOcrResult
import java.util.Locale

/**
 * Unified Image Intelligence Engine fusing Vision AI embeddings, OCR textual understanding,
 * entity extraction, structural image-type assessment, and contextual relationship analysis.
 */
class UnifiedImageIntelligenceEngine(
    private val contentTypeDetector: ContentTypeDetector = ContentTypeDetector(),
    private val purposeDetector: PurposeDetector = PurposeDetector()
) {

    companion object {
        const val ENGINE_VERSION = "2.0.0"
        private const val TAG = "UnifiedIntelligence"
    }

    /**
     * Executes end-to-end multi-signal intelligence analysis and produces a structured ImageUnderstandingResult.
     */
    fun analyze(
        imageId: Long,
        bitmap: Bitmap?,
        ocrResult: NormalizedOcrResult,
        features: ExtractedFeatures,
        visualEmbedding: FloatArray?,
        modelVersion: String,
        userCorrectionCategory: String? = null,
        existingLibraryCategories: List<String> = emptyList(),
        learnedConceptBoosts: Map<String, Float> = emptyMap(),
        startTimeMs: Long = System.currentTimeMillis(),
        semanticClassification: SemanticSceneClassification? = null,
        isScreenshot: Boolean = true,
        folderHint: String? = null
    ): ImageUnderstandingResult {
        val evidenceList = mutableListOf<IntelligenceEvidence>()
        val rawConceptScores = mutableMapOf<String, Float>()
        val conceptSources = mutableMapOf<String, MutableList<EvidenceSourceType>>()

        fun addConceptScore(concept: String, score: Float, source: EvidenceSourceType, desc: String, rel: EvidenceReliability = EvidenceReliability.MEDIUM) {
            val canonical = ConceptTaxonomy.normalizeConceptName(concept)
            rawConceptScores[canonical] = (rawConceptScores[canonical] ?: 0f) + score
            conceptSources.getOrPut(canonical) { mutableListOf() }.add(source)
            evidenceList.add(IntelligenceEvidence(source, desc, score, rel, canonical))
        }

        // 1. Structural Image Type Assessment (Format distinction across Screenshots, Camera, WhatsApp, Documents)
        val structuralAssessment = assessStructuralType(
            bitmap = bitmap,
            features = features,
            ocrResult = ocrResult,
            isScreenshot = isScreenshot,
            folderHint = folderHint
        )
        evidenceList.add(
            IntelligenceEvidence(
                sourceType = EvidenceSourceType.LIGHTWEIGHT_ALGORITHM,
                description = "Assessed format: ${structuralAssessment.structuralType.displayName} (${(structuralAssessment.confidence * 100).toInt()}%)",
                weight = structuralAssessment.confidence,
                reliability = EvidenceReliability.HIGH
            )
        )

        // 2. User Explicit Feedback Signal (highest priority when present)
        if (!userCorrectionCategory.isNullOrBlank()) {
            addConceptScore(
                concept = userCorrectionCategory,
                score = 1.0f,
                source = EvidenceSourceType.USER_FEEDBACK,
                desc = "User explicitly assigned category '$userCorrectionCategory'",
                rel = EvidenceReliability.HIGH
            )
        }

        // 3. OCR Textual Understanding & Semantic Keywords
        val rawOcrText = ocrResult.fullText
        val words = rawOcrText.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9_\\-]"))
            .filter { it.isNotBlank() }
            .toSet()

        val matchedTaxonomyConcepts = ConceptTaxonomy.matchConceptsFromText(words)
        for ((concept, score) in matchedTaxonomyConcepts) {
            addConceptScore(
                concept = concept,
                score = score * 0.45f,
                source = EvidenceSourceType.OCR_TEXT_RECOGNITION,
                desc = "OCR keywords matched taxonomy concept '$concept'",
                rel = EvidenceReliability.MEDIUM
            )
        }

        // 4. Entity Extraction Signals
        if (words.contains("upi") || features.entities.upiIds.isNotEmpty()) {
            val upiDesc = if (features.entities.upiIds.isNotEmpty()) "UPI handle: ${features.entities.upiIds.first()}" else "UPI token in OCR"
            addConceptScore("UPI", 0.95f, EvidenceSourceType.OCR_TEXT_RECOGNITION, upiDesc, EvidenceReliability.HIGH)
            addConceptScore("Payment", 0.85f, EvidenceSourceType.OCR_TEXT_RECOGNITION, "Payment signaled by UPI", EvidenceReliability.HIGH)
            addConceptScore("Finance", 0.80f, EvidenceSourceType.OCR_TEXT_RECOGNITION, "Finance signaled by UPI entity", EvidenceReliability.HIGH)
        }
        if (features.entities.currencies.isNotEmpty()) {
            addConceptScore("Finance", 0.50f, EvidenceSourceType.ENTITY_EXTRACTION, "Currency detected: ${features.entities.currencies.first()}", EvidenceReliability.MEDIUM)
        }
        if (features.entities.errorCodes.isNotEmpty() || features.codeIndicators.hasStackTrace) {
            val errDesc = features.entities.errorCodes.firstOrNull() ?: "Stack Trace"
            addConceptScore("Errors & Exceptions", 0.90f, EvidenceSourceType.ENTITY_EXTRACTION, "Error pattern: $errDesc", EvidenceReliability.HIGH)
            addConceptScore("Troubleshooting", 0.85f, EvidenceSourceType.ENTITY_EXTRACTION, "Troubleshooting triggered by error", EvidenceReliability.HIGH)
        }
        if (features.codeIndicators.isCodeLikely) {
            val lang = features.codeIndicators.languageHint
            val target = if (lang == "Kotlin") "Android Development" else "Development"
            addConceptScore(target, 0.88f, EvidenceSourceType.ENTITY_EXTRACTION, "Programming syntax: ${lang ?: "Code"}", EvidenceReliability.HIGH)
        }

        // 5. Content Type Detection
        val contentTypeResult = contentTypeDetector.detectContentType(features, rawOcrText)
        mapContentTypeToConcepts(contentTypeResult, ::addConceptScore)

        // 6. Real Vision AI Embedding Signal (512D MobileCLIP-S0 zero-OCR scene classification)
        val visualEmbeddingPresent = visualEmbedding != null && visualEmbedding.isNotEmpty()
        if (visualEmbeddingPresent) {
            val dim = visualEmbedding!!.size
            var sumSq = 0.0
            for (v in visualEmbedding) sumSq += (v * v)
            val norm = Math.sqrt(sumSq).toFloat()
            if (norm > 0.5f) {
                evidenceList.add(
                    IntelligenceEvidence(
                        sourceType = EvidenceSourceType.VISION_AI_MODEL,
                        description = "Visual AI: $dim-dim embedding normalized (magnitude ${"%.2f".format(Locale.ROOT, norm)})",
                        weight = 0.75f,
                        reliability = EvidenceReliability.HIGH
                    )
                )
            }
        }
        val confidentSceneLabel = semanticClassification?.primaryLabel
        if (!confidentSceneLabel.isNullOrBlank()) {
            val pct = (semanticClassification.bestScore * 100).toInt()
            addConceptScore(
                concept = confidentSceneLabel,
                score = 0.92f + (semanticClassification.bestScore * 0.45f),
                source = EvidenceSourceType.VISION_AI_MODEL,
                desc = "Zero-OCR MobileCLIP scene match '$confidentSceneLabel' ($pct%, margin +${"%.3f".format(Locale.ROOT, semanticClassification.margin)})",
                rel = EvidenceReliability.HIGH
            )
        }

        // 7. Context Signal: Existing Library Alignment
        for (existingCat in existingLibraryCategories) {
            val canonicalExisting = ConceptTaxonomy.normalizeConceptName(existingCat)
            if (rawConceptScores.containsKey(canonicalExisting)) {
                rawConceptScores[canonicalExisting] = (rawConceptScores[canonicalExisting] ?: 0f) + 0.12f
                evidenceList.add(
                    IntelligenceEvidence(
                        sourceType = EvidenceSourceType.LIGHTWEIGHT_ALGORITHM,
                        description = "Alignment boost with existing category '$existingCat'",
                        weight = 0.12f,
                        reliability = EvidenceReliability.MEDIUM,
                        associatedConcept = canonicalExisting
                    )
                )
            }
        }

        // 7b. Learned Adaptive Association Boosts
        for ((catName, boost) in learnedConceptBoosts) {
            val canonical = ConceptTaxonomy.normalizeConceptName(catName)
            val currentScore = rawConceptScores[canonical] ?: 0f
            rawConceptScores[canonical] = currentScore + boost
            conceptSources.getOrPut(canonical) { mutableListOf() }.add(EvidenceSourceType.USER_FEEDBACK)
            evidenceList.add(
                IntelligenceEvidence(
                    sourceType = EvidenceSourceType.USER_FEEDBACK,
                    description = "Alignment boost from user learning rule for '$catName' (+${String.format(Locale.ROOT, "%.2f", boost)})",
                    weight = boost,
                    reliability = EvidenceReliability.HIGH,
                    associatedConcept = canonical
                )
            )
        }

        // 8. Conflict Resolution & Contradiction Handling
        val resolution = ConflictResolver.resolveConflicts(
            features = features,
            rawConceptScores = rawConceptScores,
            conceptSources = conceptSources,
            visualEmbeddingPresent = visualEmbeddingPresent,
            hasOcrText = rawOcrText.isNotBlank(),
            ocrWordCount = ocrResult.wordCount,
            structuralType = structuralAssessment.structuralType
        )
        evidenceList.addAll(resolution.resolutionEvidence)

        // 9. Purpose Detection
        val purposeResult = purposeDetector.detectPurpose(features, contentTypeResult, rawOcrText)

        // 10. Topic & Subtopic Extraction
        val mainTopic = if (!confidentSceneLabel.isNullOrBlank() && rawOcrText.isBlank()) {
            confidentSceneLabel
        } else {
            deriveMainTopic(features, resolution.primaryConcept, contentTypeResult)
        }
        val subtopic = deriveSubtopic(features, resolution.secondaryConcepts)

        // 11. Tags
        val semanticSynonymTags = if (!confidentSceneLabel.isNullOrBlank()) {
            listOf(confidentSceneLabel)
        } else {
            emptyList()
        }
        val rawTags = (semanticSynonymTags +
            features.keywords.take(6) +
            features.entities.domains +
            features.entities.errorCodes +
            resolution.allRankedConcepts.take(3).map { it.name })
        val tags = OcrTagCleaner.sanitizeTags(rawTags, limit = 10)

        // 12. Summary Generation & Grounded Explanation
        val summary = generateSummary(
            primaryConcept = resolution.primaryConcept.name,
            mainTopic = mainTopic,
            formatType = structuralAssessment.structuralType.displayName,
            purpose = purposeResult.detectedPurpose,
            confidence = resolution.finalConfidence,
            uncertaintyReasons = resolution.uncertaintyReasons
        )

        val confidenceLevel = ConfidenceLevel.fromScoreAndUncertainty(
            score = resolution.finalConfidence,
            reasons = resolution.uncertaintyReasons
        )

        val explanation = generateExplanation(evidenceList, structuralAssessment, resolution)

        val duration = System.currentTimeMillis() - startTimeMs

        return ImageUnderstandingResult(
            imageId = imageId,
            engineVersion = ENGINE_VERSION,
            modelVersion = modelVersion,
            analyzedAt = System.currentTimeMillis(),
            structuralType = structuralAssessment,
            primaryConcept = resolution.primaryConcept,
            secondaryConcepts = resolution.secondaryConcepts,
            allRankedConcepts = resolution.allRankedConcepts,
            mainTopic = mainTopic,
            subtopic = subtopic,
            detectedPurpose = purposeResult.detectedPurpose,
            keywords = features.keywords,
            entities = features.entities,
            tags = tags,
            visualEmbeddingDimension = visualEmbedding?.size ?: 0,
            confidence = resolution.finalConfidence,
            isNeedsReview = resolution.isNeedsReview,
            uncertaintyReasons = resolution.uncertaintyReasons,
            confidenceLevel = confidenceLevel.name,
            explanation = explanation,
            evidenceList = evidenceList,
            summary = summary,
            processingDurationMs = duration
        )
    }

    private fun generateExplanation(
        evidenceList: List<IntelligenceEvidence>,
        structuralAssessment: ImageTypeAssessment,
        resolution: ResolutionResult
    ): String {
        val significantEvidence = evidenceList
            .filter { it.reliability == EvidenceReliability.HIGH || it.reliability == EvidenceReliability.MEDIUM }
            .map { it.description }
            .distinct()
            .take(4)

        val baseExplanation = if (significantEvidence.isNotEmpty()) {
            significantEvidence.joinToString(" • ")
        } else {
            "Assessed format: ${structuralAssessment.structuralType.displayName}"
        }

        return if (resolution.uncertaintyReasons.isNotEmpty()) {
            "$baseExplanation [Note: ${resolution.uncertaintyReasons.joinToString("; ")}]"
        } else {
            baseExplanation
        }
    }

    /**
     * Bridges structured ImageUnderstandingResult into legacy ClassificationDecision
     * for seamless backward compatibility.
     */
    fun toClassificationDecision(result: ImageUnderstandingResult): ClassificationDecision {
        return ClassificationDecision(
            imageId = result.imageId,
            primaryCategory = result.primaryConcept.name,
            secondaryCategories = result.secondaryConcepts.map { it.name },
            mainTopic = result.mainTopic,
            subtopic = result.subtopic,
            contentType = result.structuralType.structuralType.displayName,
            purpose = result.detectedPurpose,
            tags = result.tags,
            confidence = result.confidence,
            needsReview = result.isNeedsReview,
            evidenceList = result.evidenceList.map { it.description },
            summary = result.summary
        )
    }

    private fun assessStructuralType(
        bitmap: Bitmap?,
        features: ExtractedFeatures,
        ocrResult: NormalizedOcrResult,
        isScreenshot: Boolean = true,
        folderHint: String? = null
    ): ImageTypeAssessment {
        val width = features.visualSignals.width
        val height = features.visualSignals.height
        val aspectRatio = features.visualSignals.aspectRatio
        val textDensity = features.visualSignals.textDensity
        val evidence = mutableListOf<String>()
        val cleanHint = folderHint.orEmpty()

        // Non-screenshot media (Camera, WhatsApp, Instagram, Pins, Downloads) must NEVER be labeled as Screenshots
        if (!isScreenshot) {
            if (textDensity > 80f && ocrResult.wordCount > 40) {
                evidence.add("High text density ($textDensity words/MP) in non-screenshot photo")
                return ImageTypeAssessment(ImageStructuralType.DOCUMENT_RECEIPT, 0.85f, evidence)
            }
            if (cleanHint.contains("whatsapp", ignoreCase = true)) {
                evidence.add("Media stored in WhatsApp folder ($width x $height)")
                return ImageTypeAssessment(ImageStructuralType.WHATSAPP_MEDIA, 0.90f, evidence)
            }
            if (ocrResult.wordCount in 3..25 && (aspectRatio in 0.85f..1.15f || width == height)) {
                evidence.add("Square format with text overlay ($width x $height)")
                return ImageTypeAssessment(ImageStructuralType.MEME_GRAPHIC, 0.78f, evidence)
            }
            evidence.add("Standard photo dimensions $width x $height${if (cleanHint.isNotBlank()) " in $cleanHint" else ""}")
            return ImageTypeAssessment(ImageStructuralType.CAMERA_PHOTO, 0.88f, evidence)
        }

        // Mobile Screenshot: Portrait, typical smartphone ratios (16:9 to 21:9)
        if (aspectRatio in 1.70f..2.35f && features.visualSignals.isPortrait) {
            evidence.add("Mobile screen aspect ratio ($aspectRatio) in portrait")
            return ImageTypeAssessment(ImageStructuralType.SCREENSHOT_MOBILE, 0.92f, evidence)
        }

        // Desktop / Web Capture: Landscape 16:9, 16:10, 4:3
        if (!features.visualSignals.isPortrait && aspectRatio in 1.30f..2.40f) {
            evidence.add("Desktop/web landscape aspect ratio ($aspectRatio)")
            return ImageTypeAssessment(ImageStructuralType.SCREENSHOT_DESKTOP, 0.88f, evidence)
        }

        // Document / Receipt: High text density, portrait
        if (textDensity > 80f && ocrResult.wordCount > 40) {
            evidence.add("High text density ($textDensity words/MP) typical of documents/receipts")
            return ImageTypeAssessment(ImageStructuralType.DOCUMENT_RECEIPT, 0.85f, evidence)
        }

        // Meme / Graphic: Low-moderate text, often square or centered
        if (ocrResult.wordCount in 3..25 && (aspectRatio in 0.85f..1.15f || width == height)) {
            evidence.add("Square format with punchy text overlay typical of digital memes")
            return ImageTypeAssessment(ImageStructuralType.MEME_GRAPHIC, 0.78f, evidence)
        }

        // Default: Camera Photo or Unknown
        evidence.add("Image dimensions $width x $height")
        return ImageTypeAssessment(ImageStructuralType.CAMERA_PHOTO, 0.65f, evidence)
    }

    private fun mapContentTypeToConcepts(
        contentType: ContentTypeResult,
        addScore: (String, Float, EvidenceSourceType, String, EvidenceReliability) -> Unit
    ) {
        val conf = contentType.confidence
        when (contentType.primaryType) {
            ContentTypeDetector.TYPE_PAYMENT -> {
                addScore("Finance", conf * 0.80f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Payment/Transaction", EvidenceReliability.HIGH)
                addScore("Payment", conf * 0.85f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Payment/Transaction", EvidenceReliability.HIGH)
            }
            ContentTypeDetector.TYPE_CODE, ContentTypeDetector.TYPE_TERMINAL -> {
                addScore("Development", conf * 0.85f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Code/Terminal", EvidenceReliability.HIGH)
            }
            ContentTypeDetector.TYPE_ERROR -> {
                addScore("Troubleshooting", conf * 0.88f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Error/Bug", EvidenceReliability.HIGH)
            }
            ContentTypeDetector.TYPE_PRODUCT -> {
                addScore("Shopping", conf * 0.82f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Product/Shopping", EvidenceReliability.MEDIUM)
            }
            ContentTypeDetector.TYPE_NOTES, ContentTypeDetector.TYPE_DOCUMENT -> {
                addScore("Study Notes", conf * 0.75f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Notes/Document", EvidenceReliability.MEDIUM)
            }
            ContentTypeDetector.TYPE_SOCIAL_MEDIA, ContentTypeDetector.TYPE_CHAT -> {
                addScore("Social Media", conf * 0.80f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Social Media/Chat", EvidenceReliability.MEDIUM)
            }
            ContentTypeDetector.TYPE_MAP -> {
                addScore("Travel", conf * 0.82f, EvidenceSourceType.LIGHTWEIGHT_ALGORITHM, "Content type: Map/Navigation", EvidenceReliability.MEDIUM)
            }
        }
    }

    private fun deriveMainTopic(
        features: ExtractedFeatures,
        primaryConcept: SemanticConcept,
        contentType: ContentTypeResult
    ): String {
        return when {
            features.codeIndicators.languageHint != null -> features.codeIndicators.languageHint!!
            features.entities.errorCodes.isNotEmpty() -> features.entities.errorCodes.first()
            features.entities.domains.isNotEmpty() -> features.entities.domains.first()
            features.keywords.isNotEmpty() -> features.keywords.first().replaceFirstChar { it.uppercase() }
            else -> primaryConcept.name
        }
    }

    private fun deriveSubtopic(
        features: ExtractedFeatures,
        secondaryConcepts: List<SemanticConcept>
    ): String? {
        return when {
            features.codeIndicators.hasStackTrace -> "Stack Trace"
            features.entities.httpStatusCodes.isNotEmpty() -> "HTTP ${features.entities.httpStatusCodes.first()}"
            secondaryConcepts.isNotEmpty() -> secondaryConcepts.first().name
            features.keywords.size > 1 -> features.keywords[1].replaceFirstChar { it.uppercase() }
            else -> null
        }
    }

    private fun generateSummary(
        primaryConcept: String,
        mainTopic: String,
        formatType: String,
        purpose: String?,
        confidence: Float,
        uncertaintyReasons: List<String>
    ): String {
        val confPct = (confidence * 100).toInt()
        val purposeStr = if (!purpose.isNullOrBlank()) " for $purpose" else ""
        val uncertaintyStr = if (uncertaintyReasons.isNotEmpty()) " [Uncertain: ${uncertaintyReasons.first()}]" else ""
        return "$primaryConcept • $mainTopic ($formatType$purposeStr) [$confPct% confidence]$uncertaintyStr"
    }
}
