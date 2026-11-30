package com.example.photo.engine.intelligence

import com.example.photo.engine.features.ExtractedFeatures

/**
 * Result of conflict resolution containing filtered and adjusted concept scores,
 * uncertainty indicators, and calibrated confidence.
 */
data class ResolutionResult(
    val primaryConcept: SemanticConcept,
    val secondaryConcepts: List<SemanticConcept>,
    val allRankedConcepts: List<SemanticConcept>,
    val finalConfidence: Float,
    val isNeedsReview: Boolean,
    val uncertaintyReasons: List<String>,
    val resolutionEvidence: List<IntelligenceEvidence>
)

/**
 * Resolves contradictions between evidence sources, manages ambiguities,
 * and calibrates confidence based on signal agreement.
 */
object ConflictResolver {

    const val HIGH_CONFIDENCE_THRESHOLD = 0.75f
    const val MEDIUM_CONFIDENCE_THRESHOLD = 0.50f

    /**
     * Evaluates raw candidate concepts against structural features, code indicators,
     * entity presence, and visual signals to resolve conflicts.
     */
    fun resolveConflicts(
        features: ExtractedFeatures,
        rawConceptScores: Map<String, Float>,
        conceptSources: Map<String, List<EvidenceSourceType>>,
        visualEmbeddingPresent: Boolean,
        hasOcrText: Boolean,
        ocrWordCount: Int,
        structuralType: ImageStructuralType
    ): ResolutionResult {
        val adjustedScores = rawConceptScores.toMutableMap()
        val uncertaintyReasons = mutableListOf<String>()
        val resolutionEvidence = mutableListOf<IntelligenceEvidence>()

        // 1. Conflict: Programming Code vs Financial/Commerce Identifiers
        // e.g., code containing `val paymentAmount = 500` or `import com.stripe.payment`
        val hasStrongCode = features.codeIndicators.isCodeLikely ||
                features.codeIndicators.hasStackTrace ||
                features.codeIndicators.languageHint != null

        if (hasStrongCode) {
            val financeConcepts = listOf("Finance", "Payment", "UPI", "Banking")
            for (f in financeConcepts) {
                if (adjustedScores.containsKey(f) && features.entities.upiIds.isEmpty()) {
                    // Reduce finance score when it's just identifiers in code
                    val prev = adjustedScores[f] ?: 0f
                    adjustedScores[f] = prev * 0.25f
                    resolutionEvidence.add(
                        IntelligenceEvidence(
                            sourceType = EvidenceSourceType.LIGHTWEIGHT_ALGORITHM,
                            description = "Demoted '$f' score because code syntax dominates",
                            weight = 0.70f,
                            reliability = EvidenceReliability.HIGH,
                            associatedConcept = f
                        )
                    )
                }
            }

            // Ensure Development or Android Development is elevated
            val codeConcept = if (features.codeIndicators.languageHint == "Kotlin") "Android Development" else "Development"
            adjustedScores[codeConcept] = maxOf(adjustedScores[codeConcept] ?: 0f, 0.85f)
        }

        // 2. Conflict: Study Notes vs Financial/Commercial Topics
        // e.g., "Marginal Costing", "Depreciation formula", "Accounting lecture"
        val isAcademicContext = features.keywords.any { 
            it in setOf("marginal costing", "formula", "chapter", "lecture", "syllabus", "exam", "definition", "theorem", "economics") 
        } || features.visualSignals.textDensity > 75f

        if (isAcademicContext && features.entities.upiIds.isEmpty() && features.entities.currencies.isEmpty()) {
            if (adjustedScores.containsKey("Finance") || adjustedScores.containsKey("Payment")) {
                // Set Study Notes as primary, keep Finance as secondary
                adjustedScores["Study Notes"] = maxOf(adjustedScores["Study Notes"] ?: 0f, 0.82f)
                resolutionEvidence.add(
                    IntelligenceEvidence(
                        sourceType = EvidenceSourceType.OCR_TEXT_RECOGNITION,
                        description = "Elevated 'Study Notes' over commercial finance based on high text density and academic terminology",
                        weight = 0.80f,
                        reliability = EvidenceReliability.MEDIUM,
                        associatedConcept = "Study Notes"
                    )
                )
            }
        }

        // 3. Conflict: Isolated Keyword in Meme / Social Media
        // Prevent random single words in memes from creating erroneous serious categories
        if (structuralType == ImageStructuralType.MEME_GRAPHIC && ocrWordCount < 20) {
            if (features.entities.upiIds.isEmpty() && features.entities.errorCodes.isEmpty()) {
                val nonMeme = adjustedScores.filter { it.key != "Memes" && it.key != "Social Media" }
                for ((k, v) in nonMeme) {
                    if (v < 0.60f) {
                        adjustedScores[k] = v * 0.4f
                    }
                }
                adjustedScores["Memes"] = maxOf(adjustedScores["Memes"] ?: 0f, 0.75f)
            }
        }

        // 4. Uncertainty Evaluation
        if (!hasOcrText && !visualEmbeddingPresent) {
            uncertaintyReasons.add("Both OCR text and Vision AI embedding are absent or unreadable")
        } else if (!hasOcrText && visualEmbeddingPresent) {
            uncertaintyReasons.add("Image contains no readable text; visual embedding is the sole semantic source")
        } else if (hasOcrText && ocrWordCount < 4 && !visualEmbeddingPresent) {
            uncertaintyReasons.add("Sparse OCR text (<4 words) without visual embedding verification")
        }

        // Check for conflicting top signals
        val sortedCandidates = adjustedScores.entries
            .filter { it.value > 0.15f }
            .sortedByDescending { it.value }

        if (sortedCandidates.size >= 2) {
            val topDiff = sortedCandidates[0].value - sortedCandidates[1].value
            if (topDiff < 0.08f && sortedCandidates[0].value < 0.65f) {
                uncertaintyReasons.add("Ambiguous: Top concepts '${sortedCandidates[0].key}' and '${sortedCandidates[1].key}' have nearly equal evidence scores")
            }
        }

        // 5. Final Confidence Calibration
        val topScore = sortedCandidates.firstOrNull()?.value ?: 0f
        var calibratedConfidence = topScore

        // Boost confidence if multi-modal concordance exists (OCR + Entity + Visual AI)
        if (visualEmbeddingPresent && hasOcrText && topScore > 0.50f) {
            calibratedConfidence = (calibratedConfidence + 0.10f).coerceAtMost(0.98f)
        }

        // Explicit entity boost
        if (features.entities.upiIds.isNotEmpty() && sortedCandidates.any { it.key in listOf("UPI", "Payment", "Finance") }) {
            calibratedConfidence = maxOf(calibratedConfidence, 0.95f)
        }
        if (features.entities.errorCodes.isNotEmpty() && sortedCandidates.any { it.key in listOf("Errors & Exceptions", "Troubleshooting") }) {
            calibratedConfidence = maxOf(calibratedConfidence, 0.93f)
        }

        // Penalty for high uncertainty
        if (uncertaintyReasons.isNotEmpty()) {
            calibratedConfidence = (calibratedConfidence * 0.85f).coerceAtLeast(0.15f)
        }

        val isNeedsReview = calibratedConfidence < MEDIUM_CONFIDENCE_THRESHOLD || sortedCandidates.isEmpty()

        // 6. Build Structured Semantic Concepts
        val allConcepts = mutableListOf<SemanticConcept>()
        for ((idx, entry) in sortedCandidates.withIndex()) {
            val canonical = ConceptTaxonomy.normalizeConceptName(entry.key)
            val parent = ConceptTaxonomy.getParentConcept(canonical)
            val related = ConceptTaxonomy.getRelatedConcepts(canonical)
            val sources = conceptSources[entry.key] ?: emptyList()

            allConcepts.add(
                SemanticConcept(
                    name = canonical,
                    normalizedName = canonical.lowercase(),
                    score = entry.value.coerceIn(0.0f, 1.0f),
                    parentConcept = parent,
                    relatedConcepts = related,
                    evidenceSources = sources,
                    isPrimary = (idx == 0 && !isNeedsReview)
                )
            )
        }

        val primary = allConcepts.firstOrNull() ?: SemanticConcept(
            name = if (isNeedsReview) "Needs Review" else "Unsorted",
            normalizedName = if (isNeedsReview) "needs review" else "unsorted",
            score = calibratedConfidence,
            parentConcept = null,
            relatedConcepts = emptyList(),
            evidenceSources = emptyList(),
            isPrimary = true
        )

        val secondary = allConcepts.drop(1).filter { it.score >= 0.30f }

        return ResolutionResult(
            primaryConcept = primary,
            secondaryConcepts = secondary,
            allRankedConcepts = allConcepts,
            finalConfidence = calibratedConfidence,
            isNeedsReview = isNeedsReview,
            uncertaintyReasons = uncertaintyReasons,
            resolutionEvidence = resolutionEvidence
        )
    }
}
