package com.example.photo.engine.classification

import com.example.photo.engine.features.ExtractedFeatures
import java.util.Locale

/**
 * Result of content type evaluation.
 */
data class ContentTypeResult(
    val primaryType: String,
    val secondaryTypes: List<String> = emptyList(),
    val confidence: Float,
    val evidence: List<String> = emptyList()
)

/**
 * Classifies the structural and presentation format of the screenshot
 * independently of its topical semantic category.
 */
class ContentTypeDetector {

    companion object {
        const val TYPE_APP_UI = "App UI"
        const val TYPE_WEBSITE = "Website"
        const val TYPE_CHAT = "Chat/Message"
        const val TYPE_CODE = "Code"
        const val TYPE_TERMINAL = "Terminal"
        const val TYPE_ERROR = "Error/Bug"
        const val TYPE_DOCUMENT = "Document"
        const val TYPE_TUTORIAL = "Tutorial"
        const val TYPE_INFOGRAPHIC = "Infographic"
        const val TYPE_CHART = "Chart/Diagram"
        const val TYPE_SOCIAL_MEDIA = "Social Media"
        const val TYPE_VIDEO_REEL = "Video/Reel"
        const val TYPE_PRODUCT = "Product/Shopping"
        const val TYPE_MEME = "Meme"
        const val TYPE_PHOTO = "Photo"
        const val TYPE_GAME = "Game"
        const val TYPE_PAYMENT = "Payment/Transaction"
        const val TYPE_MAP = "Map"
        const val TYPE_NEWS = "News/Article"
        const val TYPE_NOTES = "Notes/Text"
        const val TYPE_OTHER = "Other"

        private val PAYMENT_KEYWORDS = setOf(
            "paid", "payment", "transaction", "transferred", "upi", "gpay", "phonepe", "paytm",
            "utr", "debited", "credited", "successful", "bank", "account", "balance", "rupees", "inr"
        )

        private val TERMINAL_KEYWORDS = setOf(
            "bash", "zsh", "cmd", "powershell", "npm", "git", "yarn", "pip", "docker",
            "sudo", "exit code", "command not found", "directory", "root@"
        )

        private val CHAT_KEYWORDS = setOf(
            "type a message", "message", "online", "typing", "whatsapp", "telegram", "discord",
            "chat", "seen", "delivered", "read", "unread"
        )

        private val SOCIAL_KEYWORDS = setOf(
            "like", "comment", "share", "retweet", "follow", "followers", "following",
            "subscribers", "subscribe", "reels", "shorts", "views", "instagram", "reddit", "twitter", "linkedin"
        )

        private val PRODUCT_KEYWORDS = setOf(
            "add to cart", "buy now", "in stock", "out of stock", "delivery", "free delivery",
            "rating", "reviews", "amazon", "flipkart", "order", "price"
        )

        private val MAP_KEYWORDS = setOf(
            "directions", "navigate", "traffic", "routes", "google maps", "km", "miles", "min away"
        )

        private val NEWS_KEYWORDS = setOf(
            "breaking news", "headline", "editor", "published", "reuters", "times", "post", "bbc", "cnn"
        )
    }

    /**
     * Determines content types and associated confidence and evidence.
     */
    fun detectContentType(features: ExtractedFeatures, rawOcrText: String): ContentTypeResult {
        val lowerText = rawOcrText.lowercase(Locale.ROOT)
        val words = lowerText.split(Regex("[^a-z0-9_\\-]")).filter { it.isNotBlank() }.toSet()

        val scoredTypes = mutableListOf<Triple<String, Float, List<String>>>()

        // 1. Payment / Transaction check
        val matchedPayment = words.intersect(PAYMENT_KEYWORDS)
        if (features.entities.upiIds.isNotEmpty() || (matchedPayment.size >= 2 && features.entities.currencies.isNotEmpty())) {
            val score = 0.85f + (matchedPayment.size * 0.03f).coerceAtMost(0.12f)
            val evidence = mutableListOf<String>()
            if (features.entities.upiIds.isNotEmpty()) evidence.add("UPI ID: ${features.entities.upiIds.first()}")
            if (features.entities.currencies.isNotEmpty()) evidence.add("Currency: ${features.entities.currencies.first()}")
            evidence.add("Payment keywords: ${matchedPayment.take(4).joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_PAYMENT, score.coerceAtMost(0.98f), evidence))
        }

        // 2. Terminal check
        val matchedTerminal = words.intersect(TERMINAL_KEYWORDS)
        if (matchedTerminal.size >= 2 || (matchedTerminal.isNotEmpty() && lowerText.contains("$ "))) {
            val score = 0.82f + (matchedTerminal.size * 0.04f).coerceAtMost(0.15f)
            val evidence = listOf("Terminal keywords: ${matchedTerminal.joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_TERMINAL, score.coerceAtMost(0.97f), evidence))
        }

        // 3. Error / Bug check
        if (features.entities.errorCodes.isNotEmpty() || features.entities.httpStatusCodes.isNotEmpty() || features.codeIndicators.hasStackTrace) {
            val score = 0.88f
            val evidence = mutableListOf<String>()
            if (features.entities.errorCodes.isNotEmpty()) evidence.add("Errors: ${features.entities.errorCodes.take(3).joinToString(", ")}")
            if (features.entities.httpStatusCodes.isNotEmpty()) evidence.add("HTTP Codes: ${features.entities.httpStatusCodes.joinToString(", ")}")
            if (features.codeIndicators.hasStackTrace) evidence.add("Stack trace pattern detected")
            scoredTypes.add(Triple(TYPE_ERROR, score, evidence))
        }

        // 4. Code check
        if (features.codeIndicators.isCodeLikely) {
            val score = 0.84f + (features.codeIndicators.detectedKeywords.size * 0.02f).coerceAtMost(0.12f)
            val evidence = listOf(
                "Code keywords: ${features.codeIndicators.detectedKeywords.take(5).joinToString(", ")}",
                "Lang hint: ${features.codeIndicators.languageHint ?: "Unknown"}"
            )
            scoredTypes.add(Triple(TYPE_CODE, score.coerceAtMost(0.96f), evidence))
        }

        // 5. Website check
        if (features.entities.urls.isNotEmpty() || features.entities.domains.isNotEmpty()) {
            val score = 0.78f + (features.entities.domains.size * 0.05f).coerceAtMost(0.15f)
            val evidence = mutableListOf<String>()
            if (features.entities.urls.isNotEmpty()) evidence.add("URL: ${features.entities.urls.first()}")
            if (features.entities.domains.isNotEmpty()) evidence.add("Domain: ${features.entities.domains.first()}")
            scoredTypes.add(Triple(TYPE_WEBSITE, score.coerceAtMost(0.95f), evidence))
        }

        // 6. Chat check
        val matchedChat = words.intersect(CHAT_KEYWORDS)
        if (matchedChat.size >= 2 || lowerText.contains("type a message")) {
            val score = 0.75f + (matchedChat.size * 0.04f).coerceAtMost(0.18f)
            val evidence = listOf("Chat indicators: ${matchedChat.joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_CHAT, score.coerceAtMost(0.95f), evidence))
        }

        // 7. Social Media check
        val matchedSocial = words.intersect(SOCIAL_KEYWORDS)
        if (matchedSocial.size >= 2) {
            val score = 0.72f + (matchedSocial.size * 0.04f).coerceAtMost(0.20f)
            val evidence = listOf("Social signals: ${matchedSocial.joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_SOCIAL_MEDIA, score.coerceAtMost(0.95f), evidence))
        }

        // 8. Product / Shopping check
        val matchedProduct = words.intersect(PRODUCT_KEYWORDS)
        if (matchedProduct.size >= 2 && features.entities.currencies.isNotEmpty()) {
            val score = 0.80f + (matchedProduct.size * 0.03f).coerceAtMost(0.15f)
            val evidence = listOf("Shopping signals: ${matchedProduct.joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_PRODUCT, score.coerceAtMost(0.95f), evidence))
        }

        // 9. Map check
        val matchedMap = words.intersect(MAP_KEYWORDS)
        if (matchedMap.size >= 2) {
            val score = 0.80f
            val evidence = listOf("Navigation signals: ${matchedMap.joinToString(", ")}")
            scoredTypes.add(Triple(TYPE_MAP, score, evidence))
        }

        // 10. News / Article check
        val matchedNews = words.intersect(NEWS_KEYWORDS)
        if (matchedNews.size >= 2 && features.visualSignals.textDensity > 80f) {
            val score = 0.75f
            val evidence = listOf("News terminology and high text density")
            scoredTypes.add(Triple(TYPE_NEWS, score, evidence))
        }

        // 11. Notes / Text check
        if (features.visualSignals.textDensity > 120f && scoredTypes.none { it.first == TYPE_CODE || it.first == TYPE_TERMINAL }) {
            val score = 0.70f
            val evidence = listOf("Dense text block (density: ${features.visualSignals.textDensity.toInt()} words/MP)")
            scoredTypes.add(Triple(TYPE_NOTES, score, evidence))
        }

        // 12. App UI vs Photo
        if (scoredTypes.isEmpty()) {
            if (features.visualSignals.isStandardScreenRatio && features.visualSignals.textDensity > 10f) {
                scoredTypes.add(Triple(TYPE_APP_UI, 0.65f, listOf("Standard screen aspect ratio with UI text elements")))
            } else if (features.visualSignals.textDensity < 5f && !features.visualSignals.isStandardScreenRatio) {
                scoredTypes.add(Triple(TYPE_PHOTO, 0.60f, listOf("Low text density and non-screen aspect ratio")))
            } else {
                scoredTypes.add(Triple(TYPE_OTHER, 0.40f, listOf("General content without distinct structural markers")))
            }
        }

        // Sort descending by score
        val sorted = scoredTypes.sortedByDescending { it.second }
        val primary = sorted.first()
        val secondaries = sorted.drop(1).filter { it.second >= 0.50f }.map { it.first }

        return ContentTypeResult(
            primaryType = primary.first,
            secondaryTypes = secondaries,
            confidence = primary.second,
            evidence = primary.third
        )
    }
}
