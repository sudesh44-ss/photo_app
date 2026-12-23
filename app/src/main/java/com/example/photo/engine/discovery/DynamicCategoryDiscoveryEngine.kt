package com.example.photo.engine.discovery

import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.db.dao.CategoryDao
import com.example.photo.engine.intelligence.ConceptTaxonomy
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.model.CategoryItem
import java.util.Locale

/**
 * Detailed assignment record linking an image to a category with primary status and confidence.
 */
data class ImageCategoryAssignment(
    val imageId: Long,
    val categoryId: String,
    val isPrimary: Boolean,
    val confidence: Float,
    val matchedConcept: String? = null
)

/**
 * Result of dynamic category discovery scan.
 */
data class DiscoveryResult(
    val discoveredCategories: List<CategoryItem>,
    val promotedCandidateNames: List<String>,
    val pendingUnsortedCount: Int,
    val assignments: List<ImageCategoryAssignment> = emptyList()
)

/**
 * Discovers categories dynamically from the user's actual image library data.
 * Adheres strictly to the rule: NO universal hardcoded categories.
 * A concept is promoted to a category only when sufficient items and topic coherence exist.
 * Reuses existing categories before creating duplicates.
 */
class DynamicCategoryDiscoveryEngine(
    private val categoryDao: CategoryDao? = null,
    private val minItemsForCategory: Int = 3,
    private val minCoherenceScore: Float = 0.60f
) {

    companion object {
        // Aesthetic Material icons mapped by semantic keywords
        private val ICON_KEYWORDS = mapOf(
            "finance" to "account_balance_wallet",
            "transaction" to "receipt_long",
            "payment" to "payments",
            "upi" to "payments",
            "bank" to "account_balance",
            "code" to "code",
            "development" to "terminal",
            "programming" to "data_object",
            "android" to "android",
            "troubleshoot" to "bug_report",
            "error" to "error_outline",
            "study" to "school",
            "education" to "menu_book",
            "notes" to "edit_note",
            "shopping" to "shopping_bag",
            "product" to "local_mall",
            "cart" to "shopping_cart",
            "travel" to "flight",
            "ticket" to "confirmation_number",
            "map" to "map",
            "social" to "people",
            "chat" to "chat",
            "gaming" to "sports_esports",
            "receipt" to "receipt",
            "document" to "description",
            "entertainment" to "movie",
            "health" to "favorite"
        )

        private val COLOR_PALETTE = listOf(
            "#4285F4", "#34A853", "#FBBC05", "#EA4335",
            "#9C27B0", "#00BCD4", "#FF9800", "#3F51B5",
            "#009688", "#E91E63", "#795548", "#607D8B"
        )

        private val GENERIC_STOPWORDS = setOf(
            "unsorted", "needs review", "image", "screenshot", "misc",
            "unknown", "other", "photo", "screen", "general", "item", "items",
            "promoted", "sponsored", "ad", "ads", "level", "rate", "sector",
            "male", "female", "total", "view", "more", "share", "save",
            "edit", "delete", "next", "back", "open", "close", "done",
            "cancel", "settings", "home", "search", "menu", "tap", "click",
            "like", "comment", "follow", "subscribe", "reply", "send",
            "status", "today", "yesterday", "time", "date", "am", "pm",
            "page", "version", "update"
        )
    }

    /**
     * Inspects classification decisions across the library and discovers emerging categories.
     * Incorporates existing categories from database / user-created categories to avoid duplication.
     */
    fun discoverCategories(
        decisions: List<ClassificationDecision>,
        userCreatedCategories: List<CategoryItem> = emptyList()
    ): DiscoveryResult {
        val activeCategories = mutableListOf<CategoryItem>()
        val promotedNames = mutableListOf<String>()
        val assignments = mutableListOf<ImageCategoryAssignment>()
        var unsortedCount = 0

        // 1. Seed existing categories from Database and/or user-supplied list
        if (categoryDao != null) {
            val dbCats = categoryDao.getAllCategories()
            for (dbCat in dbCats) {
                if (activeCategories.none { it.id == dbCat.id || it.name.equals(dbCat.name, ignoreCase = true) }) {
                    activeCategories.add(dbCat)
                }
            }
        }
        for (userCat in userCreatedCategories) {
            if (activeCategories.none { it.id == userCat.id || it.name.equals(userCat.name, ignoreCase = true) }) {
                activeCategories.add(userCat)
            }
        }

        // 2. Separate decisions into:
        //    a) Ignored / Unsorted
        //    b) Decisions matching existing categories
        //    c) Decisions candidate for new category clustering
        val unmatchedDecisions = mutableListOf<ClassificationDecision>()

        for (d in decisions) {
            if (d.needsReview || d.primaryCategory == "Needs Review" || d.primaryCategory == "Unsorted") {
                unsortedCount++
                continue
            }

            // Check if matches an existing category
            val existingMatch = ConceptTaxonomy.findMatchingCategory(d.primaryCategory, activeCategories)
                ?: if (d.mainTopic.isNotBlank()) ConceptTaxonomy.findMatchingCategory(d.mainTopic, activeCategories) else null

            if (existingMatch != null) {
                // Assign to matched existing category as primary
                assignments.add(
                    ImageCategoryAssignment(
                        imageId = d.imageId,
                        categoryId = existingMatch.id,
                        isPrimary = true,
                        confidence = d.confidence,
                        matchedConcept = d.primaryCategory
                    )
                )
                categoryDao?.assignCategory(
                    imageId = d.imageId,
                    categoryId = existingMatch.id,
                    isPrimary = true,
                    confidence = d.confidence,
                    provenance = CategoryProvenance.AUTOMATIC_DISCOVERY
                )

                // Assign any relevant secondary categories
                assignSecondaryCategories(d, existingMatch.id, activeCategories, assignments)
            } else {
                unmatchedDecisions.add(d)
            }
        }

        // 3. Cluster unmatched decisions by normalized concept
        val topicGroups = mutableMapOf<String, MutableList<ClassificationDecision>>()
        for (d in unmatchedDecisions) {
            val groupKey = ConceptTaxonomy.normalizeConceptName(d.primaryCategory)
            topicGroups.getOrPut(groupKey) { mutableListOf() }.add(d)
        }

        var paletteIndex = activeCategories.size

        for ((topicName, items) in topicGroups) {
            val count = items.size
            val avgConfidence = items.map { it.confidence }.average().toFloat()

            // Evaluation Rule:
            // 1. Must satisfy minItemsForCategory (>= minItemsForCategory)
            // 2. Average confidence must satisfy minCoherenceScore (>= minCoherenceScore)
            // 3. Concept must be meaningful (not generic stopword or placeholder)
            // 4. Must not collide with an existing category
            if (count >= minItemsForCategory && avgConfidence >= minCoherenceScore && isMeaningfulConcept(topicName)) {
                val formattedName = formatCategoryTitle(topicName)
                val isAlreadyPresent = activeCategories.any {
                    it.name.equals(formattedName, ignoreCase = true) || it.name.equals(topicName, ignoreCase = true)
                }

                if (!isAlreadyPresent) {
                    val icon = resolveIconForTopic(formattedName)
                    val color = COLOR_PALETTE[paletteIndex % COLOR_PALETTE.size]
                    paletteIndex++

                    val slug = formattedName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "_")
                    val newCategory = CategoryItem(
                        id = "cat_ai_$slug",
                        name = formattedName,
                        iconName = icon,
                        colorHex = color,
                        imageCount = count,
                        isUserCreated = false,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )

                    activeCategories.add(newCategory)
                    promotedNames.add(formattedName)

                    // Persist to database
                    categoryDao?.insertOrUpdate(newCategory, isUserCreated = false)

                    // Associate member images
                    for (item in items) {
                        assignments.add(
                            ImageCategoryAssignment(
                                imageId = item.imageId,
                                categoryId = newCategory.id,
                                isPrimary = true,
                                confidence = item.confidence,
                                matchedConcept = formattedName
                            )
                        )
                        categoryDao?.assignCategory(
                            imageId = item.imageId,
                            categoryId = newCategory.id,
                            isPrimary = true,
                            confidence = item.confidence,
                            provenance = CategoryProvenance.AUTOMATIC_DISCOVERY
                        )

                        // Secondary categories
                        assignSecondaryCategories(item, newCategory.id, activeCategories, assignments)
                    }
                } else {
                    // Already present in active categories, assign to it
                    val targetCat = activeCategories.first {
                        it.name.equals(formattedName, ignoreCase = true) || it.name.equals(topicName, ignoreCase = true)
                    }
                    for (item in items) {
                        assignments.add(
                            ImageCategoryAssignment(
                                imageId = item.imageId,
                                categoryId = targetCat.id,
                                isPrimary = true,
                                confidence = item.confidence,
                                matchedConcept = targetCat.name
                            )
                        )
                        categoryDao?.assignCategory(
                            imageId = item.imageId,
                            categoryId = targetCat.id,
                            isPrimary = true,
                            confidence = item.confidence,
                            provenance = CategoryProvenance.AUTOMATIC_DISCOVERY
                        )
                        assignSecondaryCategories(item, targetCat.id, activeCategories, assignments)
                    }
                }
            } else {
                // Item count insufficient to form a stable category
                unsortedCount += count
                for (item in items) {
                    // If image is not yet assigned in database, ensure clean state
                    if (categoryDao != null && categoryDao.getCategoriesForImage(item.imageId).isEmpty()) {
                        categoryDao.assignCategory(item.imageId, null)
                    }
                }
            }
        }

        // 4. Reload final categories with accurate active counts
        val finalCategories = if (categoryDao != null) {
            categoryDao.getAllCategories()
        } else {
            activeCategories.map { cat ->
                val activeCount = assignments.count { it.categoryId == cat.id && it.isPrimary }
                cat.copy(imageCount = if (activeCount > 0) activeCount else cat.imageCount)
            }
        }

        return DiscoveryResult(
            discoveredCategories = finalCategories,
            promotedCandidateNames = promotedNames,
            pendingUnsortedCount = unsortedCount,
            assignments = assignments
        )
    }

    private fun assignSecondaryCategories(
        decision: ClassificationDecision,
        primaryCategoryId: String,
        categories: List<CategoryItem>,
        assignments: MutableList<ImageCategoryAssignment>
    ) {
        for (secConcept in decision.secondaryCategories) {
            val secMatch = ConceptTaxonomy.findMatchingCategory(secConcept, categories)
            if (secMatch != null && secMatch.id != primaryCategoryId) {
                // Avoid duplicate secondary assignments
                if (assignments.none { it.imageId == decision.imageId && it.categoryId == secMatch.id }) {
                    val secConfidence = decision.confidence * 0.85f
                    assignments.add(
                        ImageCategoryAssignment(
                            imageId = decision.imageId,
                            categoryId = secMatch.id,
                            isPrimary = false,
                            confidence = secConfidence,
                            matchedConcept = secConcept
                        )
                    )
                    categoryDao?.assignCategory(
                        imageId = decision.imageId,
                        categoryId = secMatch.id,
                        isPrimary = false,
                        confidence = secConfidence,
                        provenance = CategoryProvenance.AUTOMATIC_DISCOVERY
                    )
                }
            }
        }
    }

    private fun isMeaningfulConcept(concept: String): Boolean {
        val trimmed = concept.trim().lowercase(Locale.ROOT)
        if (trimmed in GENERIC_STOPWORDS) return false
        if (trimmed.none { it.isLetter() }) return false
        if (trimmed.length < 3 && trimmed !in setOf("ai", "ui", "ux", "db", "ml", "os", "go")) return false
        return true
    }

    private fun formatCategoryTitle(name: String): String {
        return name.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                when (word.lowercase(Locale.ROOT)) {
                    "dev" -> "Development"
                    "cli" -> "CLI"
                    "ui" -> "UI"
                    "upi" -> "UPI"
                    "ide" -> "IDE"
                    "ocr" -> "OCR"
                    "api" -> "API"
                    "db" -> "Database"
                    else -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
                }
            }
    }

    private fun resolveIconForTopic(topic: String): String {
        val lower = topic.lowercase(Locale.ROOT)
        for ((keyword, icon) in ICON_KEYWORDS) {
            if (lower.contains(keyword)) {
                return icon
            }
        }
        return "folder"
    }
}
