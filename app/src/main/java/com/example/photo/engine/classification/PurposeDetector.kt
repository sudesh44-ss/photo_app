package com.example.photo.engine.classification

import com.example.photo.engine.features.ExtractedFeatures
import java.util.Locale

/**
 * Result of purpose detection.
 */
data class PurposeResult(
    val detectedPurpose: String?, // Null when low confidence / unassigned
    val confidence: Float,
    val evidence: List<String>
)

/**
 * Evaluates the functional reason why the user captured or stored the screenshot.
 * Uses strict evidence and leaves purpose unassigned when confidence is insufficient.
 */
class PurposeDetector {

    companion object {
        const val PURPOSE_TROUBLESHOOTING = "Troubleshooting"
        const val PURPOSE_IMPORTANT_INFO = "Important information"
        const val PURPOSE_SHOPPING = "Shopping/product research"
        const val PURPOSE_STUDY = "Study"
        const val PURPOSE_LEARNING = "Learning"
        const val PURPOSE_DOCUMENTATION = "Documentation"
        const val PURPOSE_REFERENCE = "Reference"
        const val PURPOSE_INSPIRATION = "Inspiration"
        const val PURPOSE_PROJECT_IDEA = "Project idea"
        const val PURPOSE_ENTERTAINMENT = "Entertainment"
        const val PURPOSE_SAVE_FOR_LATER = "Save for later"

        private val STUDY_KEYWORDS = setOf(
            "formula", "chapter", "definition", "theorem", "exam", "syllabus", "notes", "lecture",
            "marginal costing", "accounting", "economics", "physics", "chemistry", "biology", "math",
            "derive", "equation", "diagram", "exercise", "question", "answer", "solution"
        )

        private val IMPORTANT_INFO_KEYWORDS = setOf(
            "pnr", "ticket", "boarding pass", "booking", "flight", "train", "seat", "invoice",
            "receipt", "utr", "transaction id", "order confirmed", "due date", "bill", "payment successful"
        )

        private val REFERENCE_KEYWORDS = setOf(
            "api", "cheatsheet", "syntax", "reference", "documentation", "guide", "manual", "config", "endpoint"
        )
    }

    /**
     * Determines likely intent / purpose based on text features, content type, and entities.
     */
    fun detectPurpose(
        features: ExtractedFeatures,
        contentType: ContentTypeResult,
        rawOcrText: String
    ): PurposeResult {
        val lowerText = rawOcrText.lowercase(Locale.ROOT)
        val words = lowerText.split(Regex("[^a-z0-9_\\-]")).filter { it.isNotBlank() }.toSet()

        val candidates = mutableListOf<Triple<String, Float, List<String>>>()

        // 1. Troubleshooting (Errors, stack traces, bug reports)
        if (contentType.primaryType == ContentTypeDetector.TYPE_ERROR ||
            features.entities.errorCodes.isNotEmpty() ||
            features.codeIndicators.hasStackTrace
        ) {
            val evidence = mutableListOf<String>()
            if (features.entities.errorCodes.isNotEmpty()) evidence.add("Error code: ${features.entities.errorCodes.first()}")
            if (features.codeIndicators.hasStackTrace) evidence.add("Stack trace detected")
            candidates.add(Triple(PURPOSE_TROUBLESHOOTING, 0.88f, evidence))
        }

        // 2. Important Information (Payments, bookings, receipts)
        val matchedImportant = words.intersect(IMPORTANT_INFO_KEYWORDS)
        if (contentType.primaryType == ContentTypeDetector.TYPE_PAYMENT ||
            matchedImportant.isNotEmpty() ||
            features.entities.upiIds.isNotEmpty()
        ) {
            val score = 0.82f + (matchedImportant.size * 0.04f).coerceAtMost(0.12f)
            val evidence = mutableListOf<String>()
            if (contentType.primaryType == ContentTypeDetector.TYPE_PAYMENT) evidence.add("Payment/transaction confirmation")
            if (matchedImportant.isNotEmpty()) evidence.add("Keywords: ${matchedImportant.take(3).joinToString(", ")}")
            candidates.add(Triple(PURPOSE_IMPORTANT_INFO, score.coerceAtMost(0.96f), evidence))
        }

        // 3. Shopping / Product Research
        if (contentType.primaryType == ContentTypeDetector.TYPE_PRODUCT) {
            val evidence = listOf("Product listing and pricing signals")
            candidates.add(Triple(PURPOSE_SHOPPING, 0.82f, evidence))
        }

        // 4. Study / Learning
        val matchedStudy = words.intersect(STUDY_KEYWORDS)
        if (matchedStudy.size >= 2 || (matchedStudy.isNotEmpty() && features.visualSignals.textDensity > 80f)) {
            val score = 0.72f + (matchedStudy.size * 0.04f).coerceAtMost(0.18f)
            val evidence = listOf("Academic/study terminology: ${matchedStudy.take(4).joinToString(", ")}")
            val label = if (lowerText.contains("chapter") || lowerText.contains("exam") || lowerText.contains("syllabus")) PURPOSE_STUDY else PURPOSE_LEARNING
            candidates.add(Triple(label, score.coerceAtMost(0.94f), evidence))
        }

        // 5. Documentation / Reference
        val matchedRef = words.intersect(REFERENCE_KEYWORDS)
        if (matchedRef.isNotEmpty() && (contentType.primaryType == ContentTypeDetector.TYPE_CODE || contentType.primaryType == ContentTypeDetector.TYPE_WEBSITE)) {
            val score = 0.75f + (matchedRef.size * 0.03f).coerceAtMost(0.15f)
            val evidence = listOf("Reference keywords: ${matchedRef.joinToString(", ")}")
            candidates.add(Triple(PURPOSE_DOCUMENTATION, score.coerceAtMost(0.92f), evidence))
        }

        // 6. Entertainment (Memes, games)
        if (contentType.primaryType == ContentTypeDetector.TYPE_MEME || contentType.primaryType == ContentTypeDetector.TYPE_GAME) {
            candidates.add(Triple(PURPOSE_ENTERTAINMENT, 0.75f, listOf("Meme/game content type")))
        }

        // Sort descending by score
        val best = candidates.maxByOrNull { it.second }

        // Rule: When confidence is low (< 0.50), leave the purpose unassigned
        return if (best != null && best.second >= 0.50f) {
            PurposeResult(
                detectedPurpose = best.first,
                confidence = best.second,
                evidence = best.third
            )
        } else {
            PurposeResult(
                detectedPurpose = null,
                confidence = 0f,
                evidence = emptyList()
            )
        }
    }
}
