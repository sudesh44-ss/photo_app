package com.example.photo.engine.search

import java.util.Locale

data class OcrLayoutBlock(
    val text: String,
    val isHeaderOrLargeFont: Boolean = false
)

data class HybridRankInput(
    val imageId: Long,
    val visualConceptScore: Float = 0f,
    val ocrLayoutScore: Float = 0f,
    val faceOrEventScore: Float = 0f,
    val matchedVisualIcon: Boolean = false,
    val matchedEventWindow: Boolean = false,
    val eventChipLabel: String = "Matched party event",
    val matchedOcrText: Boolean = false,
    val matchedPersonNames: List<String> = emptyList()
)

data class HybridRankResult(
    val imageId: Long,
    val finalScore: Float,
    val visualContribution: Float,
    val ocrContribution: Float,
    val faceEventContribution: Float,
    val matchReasons: List<String>
)

/**
 * Unified Multimodal Hybrid Search Ranker (100% On-Device).
 *
 * Implements Google Photos-grade relevance fusion:
 * `FinalScore = (0.50 * VisualConceptScore) + (0.30 * OcrLayoutSemanticScore) + (0.20 * FaceAndTemporalEventScore)`
 * with a `1.35x` boost on Title / Large-Font OCR Header blocks and transparent explainability chips.
 */
object HybridSearchRanker {

    const val WEIGHT_VISUAL_CONCEPT = 0.50f
    const val WEIGHT_OCR_LAYOUT_SEMANTIC = 0.30f
    const val WEIGHT_FACE_AND_TEMPORAL_EVENT = 0.20f
    const val OCR_HEADER_TITLE_BOOST = 1.35f

    /**
     * Computes exact weighted multimodal score in `0f..1f`.
     */
    fun computeHybridScore(
        visualConceptScore: Float,
        ocrLayoutSemanticScore: Float,
        faceAndTemporalEventScore: Float
    ): Float {
        val v = visualConceptScore.coerceIn(0f, 1f) * WEIGHT_VISUAL_CONCEPT
        val o = ocrLayoutSemanticScore.coerceIn(0f, 1f) * WEIGHT_OCR_LAYOUT_SEMANTIC
        val f = faceAndTemporalEventScore.coerceIn(0f, 1f) * WEIGHT_FACE_AND_TEMPORAL_EVENT
        return (v + o + f).coerceIn(0f, 1f)
    }

    /**
     * Scores OCR text match with layout awareness (`1.35x` boost on Title / Large-Font Headers
     * and expanded offline synonyms such as `"paise"` -> `"paid"`, `"gpay"`, `"upi"`, `"₹"`).
     */
    fun scoreOcrWithLayoutHierarchy(
        queryTokens: List<String>,
        synonymTokens: List<String>,
        fullOcrText: String?,
        headerLines: List<String> = emptyList(),
        rawBlocks: List<OcrLayoutBlock> = emptyList()
    ): Float {
        if (fullOcrText.isNullOrBlank() && headerLines.isEmpty() && rawBlocks.isEmpty()) return 0f
        val cleanTokens = queryTokens.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
        val cleanSyns = synonymTokens.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
        if (cleanTokens.isEmpty() && cleanSyns.isEmpty()) return 0f

        val ocrLower = fullOcrText.orEmpty().lowercase(Locale.ROOT)
        val headerBlockTexts = buildList {
            for (line in headerLines) if (line.isNotBlank()) add(line.lowercase(Locale.ROOT))
            for (blk in rawBlocks) if (blk.isHeaderOrLargeFont && blk.text.isNotBlank()) add(blk.text.lowercase(Locale.ROOT))
            // Fallback: treat top 2 non-blank lines of raw OCR as likely title/header if explicit headers omitted
            if (isEmpty() && ocrLower.isNotBlank()) {
                ocrLower.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).forEach { add(it) }
            }
        }

        var tokenHits = 0
        var headerHit = false
        for (tok in cleanTokens) {
            if (ocrLower.contains(tok) || headerBlockTexts.any { it.contains(tok) }) {
                tokenHits++
            }
            if (headerBlockTexts.any { it.contains(tok) }) {
                headerHit = true
            }
        }

        var synHits = 0
        for (syn in cleanSyns) {
            if (ocrLower.contains(syn) || headerBlockTexts.any { it.contains(syn) }) {
                synHits++
                if (!headerHit && headerBlockTexts.any { it.contains(syn) }) {
                    headerHit = true
                }
            }
        }

        if (tokenHits == 0 && synHits == 0) return 0f

        val directRatio = if (cleanTokens.isNotEmpty()) tokenHits.toFloat() / cleanTokens.size.toFloat() else 0f
        val synBoost = if (synHits > 0) (0.35f + (synHits.coerceAtMost(4) * 0.10f)) else 0f
        val baseScore = maxOf(directRatio * 0.72f, synBoost).coerceIn(0f, 0.74f)
        val multiplier = if (headerHit) OCR_HEADER_TITLE_BOOST else 1.0f
        return (baseScore * multiplier).coerceIn(0f, 1f)
    }

    /**
     * Produces composite rank score + human-readable reason chips (`"Matched visual icon"`,
     * `"Matched party event"`, `"Matched OCR text"`, `"Person: ..."`).
     */
    fun rankHybridMatch(input: HybridRankInput): HybridRankResult {
        val v = input.visualConceptScore.coerceIn(0f, 1f) * WEIGHT_VISUAL_CONCEPT
        val o = input.ocrLayoutScore.coerceIn(0f, 1f) * WEIGHT_OCR_LAYOUT_SEMANTIC
        val f = input.faceOrEventScore.coerceIn(0f, 1f) * WEIGHT_FACE_AND_TEMPORAL_EVENT
        val total = (v + o + f).coerceIn(0f, 1f)

        val reasons = mutableListOf<String>()
        if (input.matchedPersonNames.isNotEmpty()) {
            reasons += "Person: ${input.matchedPersonNames.distinct().joinToString(", ")}"
        }
        if (input.matchedVisualIcon || input.visualConceptScore >= 0.28f) {
            reasons += "Matched visual icon"
        }
        if (input.matchedEventWindow) {
            reasons += input.eventChipLabel
        }
        if (input.matchedOcrText || input.ocrLayoutScore >= 0.25f) {
            reasons += "Matched OCR text"
        }

        return HybridRankResult(
            imageId = input.imageId,
            finalScore = total,
            visualContribution = v,
            ocrContribution = o,
            faceEventContribution = f,
            matchReasons = reasons.distinct()
        )
    }
}
