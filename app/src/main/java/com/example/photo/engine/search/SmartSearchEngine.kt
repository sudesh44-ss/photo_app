package com.example.photo.engine.search

import com.example.photo.engine.ai.ConceptAnchorBank
import com.example.photo.engine.db.dao.AnalysisDao
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.SearchDao
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.ingestion.DuplicateType
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.intelligence.ConceptTaxonomy
import com.example.photo.model.CategoryItem
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ImageTypeFilter
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import java.util.Locale

/**
 * Filter configuration for smart search.
 */
data class SearchFilters(
    val categoryId: String? = null,
    val collectionId: String? = null,
    val contentType: String? = null,
    val tag: String? = null,
    val isScreenshotOnly: Boolean? = null,
    val dateStartMs: Long? = null,
    val dateEndMs: Long? = null,
    val onlyFavorites: Boolean = false,
    val ocrEnabled: Boolean = true,
    val topicEnabled: Boolean = true
) {
    val isActive: Boolean
        get() = categoryId != null ||
                collectionId != null ||
                contentType != null ||
                tag != null ||
                isScreenshotOnly != null ||
                dateStartMs != null ||
                dateEndMs != null ||
                onlyFavorites
}

/**
 * Ranked search match item with composite relevance score and explainable reasons.
 */
data class SearchMatch(
    val image: ScreenshotItem,
    val relevanceScore: Float,
    val matchedField: String,
    val matchReasons: List<String> = emptyList(),
    val confidence: Float = 1.0f
)

/**
 * Structured parsed query representation.
 */
data class ParsedQuery(
    val rawQuery: String,
    val cleanQuery: String,
    val tokens: List<String>,
    val detectedConcepts: List<String>,
    val relatedConcepts: List<String>,
    val detectedCategoryNames: List<String>,
    val inferredFavoritesOnly: Boolean = false,
    val inferredDateRange: Pair<Long, Long>? = null
)

/**
 * Query refinement and related search suggestion types.
 */
enum class RefinementType {
    CATEGORY,
    CONCEPT,
    RELATED_CONCEPT,
    TAG,
    SUBTOPIC
}

/**
 * Structured query refinement suggestion chip.
 */
data class QueryRefinement(
    val label: String,
    val queryText: String,
    val type: RefinementType,
    val categoryId: String? = null
)

/**
 * Distinct similarity modalities supported by genuine offline evidence.
 */
enum class SimilarityType(val displayName: String) {
    ALL("All Similar"),
    VISUAL("Visual (LiteRT)"),
    SEMANTIC("Semantic (Concepts)"),
    TEXT("Text (OCR)"),
    EXACT_DUPLICATE("Exact Duplicate"),
    NEAR_DUPLICATE("Near Duplicate")
}

/**
 * Discovered similar image with multi-evidence score and human-readable explanation.
 */
data class SimilarImageResult(
    val image: ScreenshotItem,
    val score: Float,
    val primaryType: SimilarityType,
    val matchTypes: Set<SimilarityType> = setOf(primaryType),
    val explanation: String
)

/**
 * Group of detected identical or near-duplicate screenshots in the library.
 */
data class DuplicateGroup(
    val canonicalItem: ScreenshotItem,
    val duplicates: List<ScreenshotItem>,
    val type: DuplicateType,
    val explanation: String
)

/**
 * Smart Search Engine orchestrating multi-channel offline retrieval (OCR, Semantic Concepts,
 * Categories, Metadata, and Visual Similarity) with explainable composite relevance ranking.
 */
class SmartSearchEngine(
    private val searchDao: SearchDao,
    private val imageRecordDao: ImageRecordDao,
    private val analysisDao: AnalysisDao,
    private val clusteringEngine: ClusteringEngine = ClusteringEngine()
) {

    /**
     * Parses and understands user query to extract semantic concepts, taxonomy relationships,
     * category matches, and implicit intents (e.g. favorites, dates).
     */
    fun parseQuery(rawQuery: String, existingCategories: List<CategoryItem> = emptyList()): ParsedQuery {
        val clean = rawQuery.trim()
        if (clean.isBlank()) {
            return ParsedQuery(
                rawQuery = rawQuery,
                cleanQuery = "",
                tokens = emptyList(),
                detectedConcepts = emptyList(),
                relatedConcepts = emptyList(),
                detectedCategoryNames = emptyList()
            )
        }

        // Tokenize query preserving Unicode and alphanumerics (supports English, Hindi/Devanagari, numbers)
        val tokens = clean.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.isNotBlank() }

        // 1. Extract semantic concepts via ConceptTaxonomy
        val tokenSet = tokens.toSet()
        val taxonomyMatches = ConceptTaxonomy.matchConceptsFromText(tokenSet)
        val detectedConcepts = mutableListOf<String>()
        detectedConcepts.addAll(taxonomyMatches.map { it.first })

        // Check if full phrase or single tokens normalize to a canonical concept
        val normalizedPhrase = ConceptTaxonomy.normalizeConceptName(clean)
        if (normalizedPhrase.isNotBlank() && normalizedPhrase.lowercase(Locale.ROOT) != clean.lowercase(Locale.ROOT)) {
            detectedConcepts.add(normalizedPhrase)
        }
        for (tok in tokens) {
            val normTok = ConceptTaxonomy.normalizeConceptName(tok)
            if (normTok.isNotBlank() && normTok.lowercase(Locale.ROOT) != tok) {
                detectedConcepts.add(normTok)
            }
        }

        val distinctDetected = detectedConcepts.distinct()

        // 2. Resolve related concepts for multi-concept expansion
        val relatedConcepts = mutableListOf<String>()
        for (concept in distinctDetected) {
            relatedConcepts.addAll(ConceptTaxonomy.getRelatedConcepts(concept))
        }
        val distinctRelated = relatedConcepts.distinct().filter { it !in distinctDetected }

        // 3. Match against library categories
        val matchedCategories = mutableListOf<String>()
        for (cat in existingCategories) {
            val catLower = cat.name.lowercase(Locale.ROOT)
            if (clean.lowercase(Locale.ROOT).contains(catLower) || tokens.any { catLower.contains(it) }) {
                matchedCategories.add(cat.name)
            }
        }

        // 4. Inferred intents (e.g. favorites, dates)
        val hasFavoriteIntent = tokens.any { it in setOf("favorite", "favorites", "starred", "favourite", "saved") }

        var dateRange: Pair<Long, Long>? = null
        val now = System.currentTimeMillis()
        val oneDayMs = 24L * 60 * 60 * 1000
        if (tokens.contains("today")) {
            dateRange = Pair(now - oneDayMs, now)
        } else if (tokens.contains("yesterday")) {
            dateRange = Pair(now - 2 * oneDayMs, now - oneDayMs)
        } else if (tokens.contains("recent") || tokens.any { it == "week" }) {
            dateRange = Pair(now - 7 * oneDayMs, now)
        } else if (tokens.any { it == "month" }) {
            dateRange = Pair(now - 30 * oneDayMs, now)
        }

        return ParsedQuery(
            rawQuery = rawQuery,
            cleanQuery = clean,
            tokens = tokens,
            detectedConcepts = distinctDetected,
            relatedConcepts = distinctRelated,
            detectedCategoryNames = matchedCategories.distinct(),
            inferredFavoritesOnly = hasFavoriteIntent,
            inferredDateRange = dateRange
        )
    }

    /**
     * Executes multi-layer search combining FTS5, metadata matching, concept expansion,
     * and filter constraints with unified relevance ranking.
     */
    fun search(
        query: String,
        filters: SearchFilters = SearchFilters(),
        sortOrder: SortOrder = SortOrder.RELEVANCE,
        existingCategories: List<CategoryItem> = emptyList(),
        limit: Int = 120,
        onProgress: (Int) -> Unit = {}
    ): List<SearchMatch> {
        val startMs = System.currentTimeMillis()
        val cleanQuery = query.trim()

        // Multi-level comparator for deterministic, stable sorting
        val comparator = when (sortOrder) {
            SortOrder.RELEVANCE -> compareByDescending<SearchMatch> { it.relevanceScore }
                .thenByDescending { it.image.dateAdded }
                .thenByDescending { it.image.id }
            SortOrder.RECENTLY_ADDED -> compareByDescending<SearchMatch> { it.image.dateAdded }
                .thenByDescending { it.relevanceScore }
                .thenByDescending { it.image.id }
            SortOrder.OLDEST -> compareBy<SearchMatch> { it.image.dateAdded }
                .thenByDescending { it.relevanceScore }
                .thenBy { it.image.id }
            SortOrder.NAME -> compareBy<SearchMatch> { it.image.filename.lowercase(Locale.ROOT) }
                .thenByDescending { it.relevanceScore }
                .thenBy { it.image.id }
            SortOrder.RECENTLY_ANALYZED -> compareByDescending<SearchMatch> { it.image.analysisTimestamp ?: it.image.dateAdded }
                .thenByDescending { it.relevanceScore }
                .thenByDescending { it.image.id }
        }

        // Case 1: Empty text query with active filters (Browse by Filter)
        if (cleanQuery.isBlank()) {
            if (!filters.isActive) return emptyList()

            val filterIds = searchDao.searchImages(
                query = "",
                additionalTerms = emptyList(),
                ocrEnabled = filters.ocrEnabled,
                topicEnabled = filters.topicEnabled,
                filter = FilterCriteria(
                    categoryId = filters.categoryId,
                    collectionId = filters.collectionId,
                    contentType = filters.contentType,
                    tag = filters.tag,
                    isScreenshotOnly = filters.isScreenshotOnly,
                    startDate = filters.dateStartMs,
                    endDate = filters.dateEndMs,
                    onlyFavorites = filters.onlyFavorites
                ),
                sort = sortOrder
            )
            val candidateImages = if (filterIds.isNotEmpty()) {
                imageRecordDao.getImagesByIds(filterIds)
            } else {
                imageRecordDao.getAllActiveImages()
            }

            val filterMatches = mutableListOf<SearchMatch>()
            for (img in candidateImages) {
                if (img.isRecycled || img.isHidden) continue
                if (filters.onlyFavorites && !img.isFavorite) continue
                if (filters.categoryId != null) {
                    val matchesPrimary = img.categoryId == filters.categoryId
                    val matchesAdditional = filters.categoryId in img.additionalCategoryIds
                    if (!matchesPrimary && !matchesAdditional) continue
                }
                if (filters.collectionId != null && filters.collectionId !in img.collectionIds) continue
                if (filters.contentType != null && !img.contentType.equals(filters.contentType, ignoreCase = true)) continue
                if (filters.tag != null && !img.tags.any { it.equals(filters.tag, ignoreCase = true) }) continue
                if (filters.isScreenshotOnly != null && img.isScreenshot != filters.isScreenshotOnly) continue
                if (filters.dateStartMs != null && img.dateAdded < filters.dateStartMs) continue
                if (filters.dateEndMs != null && img.dateAdded > filters.dateEndMs) continue

                val reasons = mutableListOf<String>()
                if (filters.onlyFavorites) reasons.add("Favorites")
                if (filters.categoryId != null) reasons.add("Category filter")
                if (filters.collectionId != null) reasons.add("Collection filter")
                if (filters.contentType != null) reasons.add("Type: ${filters.contentType}")
                if (filters.tag != null) reasons.add("Tag: #${filters.tag}")
                if (filters.isScreenshotOnly != null) reasons.add(if (filters.isScreenshotOnly) "Screenshots only" else "Photos only")
                if (filters.dateStartMs != null || filters.dateEndMs != null) reasons.add("Date range")

                filterMatches.add(
                    SearchMatch(
                        image = img,
                        relevanceScore = 1.0f,
                        matchedField = "Filter",
                        matchReasons = reasons,
                        confidence = img.confidence ?: 1.0f
                    )
                )
            }
            return filterMatches.sortedWith(comparator).take(limit)
        }

        val parsedQuery = parseQuery(cleanQuery, existingCategories)
        val lowerQuery = cleanQuery.lowercase(Locale.ROOT)
        val categoryMap = existingCategories.associateBy { it.id }

        // Separate intent-only modifier tokens from content tokens when the intent was inferred
        val modifierStopwords = buildSet {
            if (parsedQuery.inferredFavoritesOnly) {
                addAll(listOf("favorite", "favorites", "starred", "favourite", "saved"))
            }
            if (parsedQuery.inferredDateRange != null) {
                addAll(listOf("today", "yesterday", "recent", "week", "month"))
            }
        }
        val baseTokens = parsedQuery.tokens.filter { it.length >= 2 }.ifEmpty { parsedQuery.tokens }
        val contentTokens = baseTokens.filter { it !in modifierStopwords }.ifEmpty { baseTokens }

        // Build per-token and query-wide offline synonym/concept expansions
        val perTokenSynonyms: Map<String, List<String>> = contentTokens.associateWith { tok ->
            val directSyns = ConceptTaxonomy.getQuerySynonymExpansions(tok)
            val bankSyns = ConceptAnchorBank.expandOcrSynonyms(tok)
            val norm = ConceptTaxonomy.normalizeConceptName(tok).lowercase(Locale.ROOT)
            val related = if (contentTokens.size == 1) {
                ConceptTaxonomy.getRelatedConcepts(tok).map { it.lowercase(Locale.ROOT) }
            } else {
                emptyList()
            }
            (directSyns + bankSyns + listOfNotNull(norm.takeIf { it.isNotBlank() && it != tok }) + related).distinct()
        }
        val querySynonymExpansions = (ConceptTaxonomy.getQuerySynonymExpansions(lowerQuery) +
            ConceptAnchorBank.expandOcrSynonyms(lowerQuery) +
            perTokenSynonyms.values.flatten()).distinct()

        // Expand candidate search terms for SearchDao (synonyms + concepts)
        val candidateExpansionTerms = (
            querySynonymExpansions +
            parsedQuery.detectedConcepts +
            parsedQuery.relatedConcepts
        ).distinct().take(20)

        // 1. Indexed Candidate Retrieval (Category/Tag SQL + standalone FTS, bounded to <= 260 IDs)
        onProgress(25)
        val tDaoStart = System.currentTimeMillis()
        val sqlCandidateLimit = (limit * 2).coerceIn(180, 260)
        val matchingIds = searchDao.searchImages(
            query = cleanQuery,
            additionalTerms = candidateExpansionTerms,
            ocrEnabled = filters.ocrEnabled,
            topicEnabled = filters.topicEnabled,
            filter = FilterCriteria(
                categoryId = filters.categoryId,
                collectionId = filters.collectionId,
                contentType = filters.contentType,
                tag = filters.tag,
                isScreenshotOnly = filters.isScreenshotOnly,
                startDate = filters.dateStartMs ?: parsedQuery.inferredDateRange?.first,
                endDate = filters.dateEndMs ?: parsedQuery.inferredDateRange?.second,
                onlyFavorites = filters.onlyFavorites || parsedQuery.inferredFavoritesOnly
            ),
            sort = sortOrder
        )

        val matchedCategoryIds = existingCategories
            .filter { cat ->
                !cat.isHidden && parsedQuery.detectedCategoryNames.any { it.equals(cat.name, ignoreCase = true) }
            }
            .map { it.id }
            .toSet()

        // Indexed lookup for matched categories so category-only hits appear in Tier 1 without crowding out OCR/Tag matches
        val categoryCandidateIds = if (matchedCategoryIds.isNotEmpty()) {
            imageRecordDao.getActiveImageIdsForCategories(matchedCategoryIds, limit.coerceAtMost(140))
        } else {
            emptyList()
        }

        val candidateIds = linkedSetOf<Long>().apply {
            addAll(categoryCandidateIds)
            addAll(matchingIds)
        }.take(sqlCandidateLimit)
        val daoMs = System.currentTimeMillis() - tDaoStart

        if (candidateIds.isEmpty()) {
            try {
                android.util.Log.i(
                    "SearchPerf",
                    "search('$cleanQuery') -> 0 candidates in ${System.currentTimeMillis() - startMs}ms (dao=${daoMs}ms, matchedCats=${matchedCategoryIds.size})"
                )
            } catch (_: Throwable) {}
            onProgress(100)
            return emptyList()
        }

        // Fetch ONLY the bounded matching items by ID instead of deserializing all 6,000+ rows on every query
        onProgress(60)
        val tFetchStart = System.currentTimeMillis()
        val candidateImages = imageRecordDao.getImagesByIds(candidateIds)
        val fetchMs = System.currentTimeMillis() - tFetchStart
        onProgress(88)
        val tScoreStart = System.currentTimeMillis()
        val imageMap = candidateImages.associateBy { it.id }

        val matches = mutableListOf<SearchMatch>()

        for (id in candidateIds) {
            val img = imageMap[id] ?: continue

            // 2. Strict Filter Enforcement
            if (img.isRecycled || img.isHidden) continue // Hidden and recycled images must NEVER appear
            if ((filters.onlyFavorites || parsedQuery.inferredFavoritesOnly) && !img.isFavorite) continue
            if (filters.categoryId != null) {
                val matchesPrimary = img.categoryId == filters.categoryId
                val matchesAdditional = filters.categoryId in img.additionalCategoryIds
                if (!matchesPrimary && !matchesAdditional) continue
            }
            if (filters.collectionId != null && filters.collectionId !in img.collectionIds) continue
            if (filters.contentType != null && !img.contentType.equals(filters.contentType, ignoreCase = true)) continue
            if (filters.tag != null && !img.tags.any { it.equals(filters.tag, ignoreCase = true) }) continue
            if (filters.isScreenshotOnly != null && img.isScreenshot != filters.isScreenshotOnly) continue
            if (filters.dateStartMs != null && img.dateAdded < filters.dateStartMs) continue
            if (filters.dateEndMs != null && img.dateAdded > filters.dateEndMs) continue
            if (parsedQuery.inferredDateRange != null) {
                if (img.dateAdded < parsedQuery.inferredDateRange.first || img.dateAdded > parsedQuery.inferredDateRange.second) {
                    continue
                }
            }

            // Collect non-hidden category names (fallback to raw ID only when category list was omitted, e.g. minimal unit tests)
            val primaryCategoryItem = img.categoryId?.let { categoryMap[it] }
            val primaryCategoryName = when {
                primaryCategoryItem != null && primaryCategoryItem.isHidden -> ""
                primaryCategoryItem != null -> primaryCategoryItem.name
                categoryMap.isEmpty() -> img.categoryId ?: ""
                else -> ""
            }
            val additionalCategoryNames = img.additionalCategoryIds.mapNotNull { secId ->
                val item = categoryMap[secId]
                when {
                    item != null && item.isHidden -> null
                    item != null -> item.name
                    categoryMap.isEmpty() -> secId
                    else -> null
                }
            }
            val allCategoryNamesLower = (listOf(primaryCategoryName) + additionalCategoryNames)
                .filter { it.isNotBlank() }
                .map { it.lowercase(Locale.ROOT) }

            val tagsLower = img.tags.map { it.lowercase(Locale.ROOT) }
            val aiFieldsLower = if (filters.topicEnabled) {
                listOfNotNull(
                    img.topic,
                    img.subtopic,
                    img.contentType,
                    img.aiTitle,
                    img.aiDescription,
                    img.explanation,
                    img.purpose,
                    img.sourcePlatform
                ).map { it.lowercase(Locale.ROOT) }
            } else emptyList()
            val conceptsLower = if (filters.topicEnabled) {
                (listOfNotNull(img.topic, img.subtopic, img.contentType) + img.relatedConcepts)
                    .map { it.lowercase(Locale.ROOT) }
            } else emptyList()
            val ocrLower = if (filters.ocrEnabled) img.ocrText?.lowercase(Locale.ROOT) ?: "" else ""
            val filenameLower = img.filename.lowercase(Locale.ROOT)

            // Multi-word query constraint: every content token must match at least one channel (literal, concept, or synonym)
            if (contentTokens.size > 1) {
                val allTokensSatisfied = contentTokens.all { tok ->
                    val syns = perTokenSynonyms[tok].orEmpty()
                    val termsForTok = listOf(tok) + syns
                    allCategoryNamesLower.any { c -> termsForTok.any { t -> c.contains(t) } } ||
                        tagsLower.any { tag -> termsForTok.any { t -> tag.contains(t) } } ||
                        aiFieldsLower.any { field -> termsForTok.any { t -> field.contains(t) } } ||
                        conceptsLower.any { c -> termsForTok.any { t -> c.contains(t) } } ||
                        (ocrLower.isNotEmpty() && termsForTok.any { t -> ocrLower.contains(t) }) ||
                        termsForTok.any { t -> filenameLower.contains(t) }
                }
                if (!allTokensSatisfied) continue
            }

            // 3. Tiered Relevance Scoring (Tier 1 Category/Tag > Tier 2 AI/Subtopic > Tier 3 OCR > Tier 4 Filename)
            val reasons = mutableListOf<String>()
            var primaryMatchedField = "General"

            var tier1Matched = false
            var tier1Bonus = 0.0f
            var tier2Matched = false
            var tier2Bonus = 0.0f
            var tier3Matched = false
            var tier3Bonus = 0.0f
            var tier4Matched = false
            var tier4Bonus = 0.0f

            // Tier 1A: Category / Folder Name Matching
            if (primaryCategoryName.isNotBlank()) {
                val primLower = primaryCategoryName.lowercase(Locale.ROOT)
                val primMatched = lowerQuery.contains(primLower) ||
                    primLower.contains(lowerQuery) ||
                    contentTokens.any { primLower.contains(it) } ||
                    parsedQuery.detectedCategoryNames.any { it.equals(primaryCategoryName, ignoreCase = true) }
                if (primMatched) {
                    tier1Matched = true
                    tier1Bonus += if (primLower == lowerQuery) 20.0f else 15.0f
                    reasons.add("Category: $primaryCategoryName")
                    primaryMatchedField = "Category"
                }
            }
            for (secName in additionalCategoryNames) {
                val secLower = secName.lowercase(Locale.ROOT)
                val secMatched = lowerQuery.contains(secLower) ||
                    secLower.contains(lowerQuery) ||
                    contentTokens.any { secLower.contains(it) } ||
                    parsedQuery.detectedCategoryNames.any { it.equals(secName, ignoreCase = true) }
                if (secMatched) {
                    tier1Matched = true
                    tier1Bonus += 10.0f
                    reasons.add("Additional category: $secName")
                    if (primaryMatchedField == "General") primaryMatchedField = "Category"
                }
            }

            // Tier 1B: User / Extracted Tags Matching
            val matchedTags = img.tags.filter { tag ->
                val tagLower = tag.lowercase(Locale.ROOT)
                tagLower.contains(lowerQuery) ||
                    lowerQuery.contains(tagLower) ||
                    contentTokens.any { tagLower.contains(it) } ||
                    querySynonymExpansions.any { syn -> tagLower.contains(syn) }
            }
            if (matchedTags.isNotEmpty()) {
                tier1Matched = true
                val hasExactTag = matchedTags.any { t ->
                    val tl = t.lowercase(Locale.ROOT)
                    tl == lowerQuery || tl in contentTokens
                }
                tier1Bonus += if (hasExactTag) 15.0f else 9.0f
                reasons.add("Tags: ${matchedTags.joinToString(", ")}")
                if (primaryMatchedField == "General") primaryMatchedField = "Tag"
            }

            // Tier 2: Subtopic, AI Concepts, and AI Insights Matching
            if (filters.topicEnabled) {
                val subtopicLower = img.subtopic?.lowercase(Locale.ROOT) ?: ""
                val topicLower = img.topic?.lowercase(Locale.ROOT) ?: ""
                val contentTypeLower = img.contentType?.lowercase(Locale.ROOT) ?: ""

                val directSubtopicOrTopic = listOf(subtopicLower, topicLower, contentTypeLower).any { field ->
                    field.isNotEmpty() && (
                        field.contains(lowerQuery) ||
                            contentTokens.any { field.contains(it) }
                        )
                }
                if (directSubtopicOrTopic) {
                    tier2Matched = true
                    tier2Bonus += 15.0f
                    reasons.add("Topic/Subtopic: ${img.subtopic ?: img.topic ?: img.contentType}")
                    if (primaryMatchedField == "General") primaryMatchedField = "Subtopic"
                }

                val titleLower = img.aiTitle?.lowercase(Locale.ROOT) ?: ""
                val descLower = img.aiDescription?.lowercase(Locale.ROOT) ?: ""
                val explanationLower = img.explanation?.lowercase(Locale.ROOT) ?: ""
                val aiTextCombined = "$titleLower $descLower $explanationLower"
                if (aiTextCombined.isNotBlank()) {
                    val matchedAi = aiTextCombined.contains(lowerQuery) ||
                        contentTokens.any { aiTextCombined.contains(it) }
                    if (matchedAi) {
                        tier2Matched = true
                        tier2Bonus += if (titleLower.contains(lowerQuery)) 12.0f else 7.0f
                        reasons.add("AI Insights match")
                        if (primaryMatchedField == "General") primaryMatchedField = "AI Insights"
                    }
                }

                val matchedDetected = parsedQuery.detectedConcepts.filter { dc ->
                    val dcLower = dc.lowercase(Locale.ROOT)
                    conceptsLower.any { it.contains(dcLower) || dcLower.contains(it) }
                }
                if (matchedDetected.isNotEmpty()) {
                    tier2Matched = true
                    tier2Bonus += 12.0f
                    reasons.add("Semantic concept: ${matchedDetected.joinToString(", ")}")
                    if (primaryMatchedField == "General") primaryMatchedField = "Semantic Concept"
                }

                val matchedRelated = parsedQuery.relatedConcepts.filter { rc ->
                    val rcLower = rc.lowercase(Locale.ROOT)
                    conceptsLower.any { it.contains(rcLower) || rcLower.contains(it) }
                }
                if (matchedRelated.isNotEmpty()) {
                    tier2Matched = true
                    tier2Bonus += 6.0f
                    reasons.add("Related concept: ${matchedRelated.joinToString(", ")}")
                    if (primaryMatchedField == "General") primaryMatchedField = "Related Concept"
                }
            }

            // Tier 3: OCR Text Content Matching (exact phrase, tokens, and offline domain synonyms)
            if (filters.ocrEnabled && ocrLower.isNotEmpty()) {
                if (ocrLower.contains(lowerQuery)) {
                    tier3Matched = true
                    tier3Bonus += 20.0f
                    reasons.add("Exact OCR phrase match")
                    if (primaryMatchedField == "General") primaryMatchedField = "OCR Text"
                } else {
                    val matchingTokens = contentTokens.filter { ocrLower.contains(it) }
                    if (matchingTokens.isNotEmpty()) {
                        tier3Matched = true
                        val allTokensBonus = if (matchingTokens.size == contentTokens.size) 6.0f else 0.0f
                        tier3Bonus += (matchingTokens.size * 4.0f + allTokensBonus).coerceAtMost(16.0f)
                        reasons.add("OCR keywords: ${matchingTokens.joinToString(", ")}")
                        if (primaryMatchedField == "General") primaryMatchedField = "OCR Text"
                    }
                    val matchingSynonyms = querySynonymExpansions.filter { syn -> ocrLower.contains(syn) }
                    if (matchingSynonyms.isNotEmpty()) {
                        tier3Matched = true
                        tier3Bonus += (matchingSynonyms.size * 2.5f).coerceAtMost(8.0f)
                        reasons.add("OCR domain signals: ${matchingSynonyms.take(3).joinToString(", ")}")
                        if (primaryMatchedField == "General") primaryMatchedField = "OCR Text"
                    }
                }
            }

            // Tier 4: Filename Match (Lowest tier)
            if (filenameLower.contains(lowerQuery)) {
                tier4Matched = true
                tier4Bonus += 12.0f
                reasons.add("Filename match")
                if (primaryMatchedField == "General") primaryMatchedField = "Filename"
            } else {
                val fnTokens = contentTokens.filter { filenameLower.contains(it) }
                if (fnTokens.isNotEmpty()) {
                    tier4Matched = true
                    tier4Bonus += 6.0f
                    reasons.add("Filename tokens: ${fnTokens.joinToString(", ")}")
                    if (primaryMatchedField == "General") primaryMatchedField = "Filename"
                }
            }

            val highestTierBase = when {
                tier1Matched -> 400.0f
                tier2Matched -> 300.0f
                tier3Matched -> 200.0f
                tier4Matched -> 100.0f
                else -> 0.0f
            }
            if (highestTierBase <= 0.0f) continue

            val withinTierBonus = (tier1Bonus + tier2Bonus + tier3Bonus + tier4Bonus).coerceAtMost(45.0f)
            var finalScore = highestTierBase + withinTierBonus

            // Contextual Disambiguation & Demotion: demote incidental code hits for financial queries
            val isFinancialQuery = parsedQuery.tokens.any {
                it in setOf("payment", "upi", "bank", "banking", "transaction", "invoice", "receipt")
            }
            val isCodeImage = img.contentType?.contains("Code", ignoreCase = true) == true ||
                img.topic?.contains("Development", ignoreCase = true) == true
            if (isFinancialQuery && isCodeImage && !tier1Matched) {
                finalScore = (withinTierBonus * 0.25f).coerceIn(1.0f, 30.0f)
                reasons.add("Demoted: Code context for financial query")
            }

            if (parsedQuery.inferredDateRange != null) {
                reasons.add("Date context")
            }

            matches.add(
                SearchMatch(
                    image = img,
                    relevanceScore = finalScore,
                    matchedField = primaryMatchedField,
                    matchReasons = reasons,
                    confidence = img.confidence ?: 0.8f
                )
            )
        }

        // Return sorted strictly by tier/relevance DESC, then dateAdded DESC tie-breaker, capped at limit
        val sorted = matches.sortedWith(comparator).take(limit)
        val scoreMs = System.currentTimeMillis() - tScoreStart
        try {
            android.util.Log.i(
                "SearchPerf",
                "search('$cleanQuery') -> ${sorted.size} results from ${candidateIds.size} candidates in ${System.currentTimeMillis() - startMs}ms (dao=${daoMs}ms, fetch=${fetchMs}ms, score=${scoreMs}ms)"
            )
        } catch (_: Throwable) {}
        onProgress(100)
        return sorted
    }

    /**
     * Generates search suggestions derived strictly from the user's actual library data.
     * Prevents displaying universal hardcoded topics when they do not exist in user data.
     */
    fun getDynamicSearchSuggestions(
        existingCategories: List<CategoryItem>,
        recentSearches: List<String> = emptyList(),
        queryPrefix: String = "",
        maxSuggestions: Int = 10
    ): List<String> {
        val suggestions = mutableListOf<String>()
        val prefix = queryPrefix.trim().lowercase(Locale.ROOT)

        // 1. Add recent user searches
        suggestions.addAll(recentSearches.filter { it.isNotBlank() })

        // 2. Add verified library categories (ordered by image frequency)
        for (cat in existingCategories) {
            if (cat.imageCount > 0 && !cat.isHidden) {
                suggestions.add(cat.name)
            }
        }

        // 3. Add unique verified tags from database
        try {
            val uniqueTags = analysisDao.getAllUniqueTags()
            suggestions.addAll(uniqueTags)
        } catch (_: Exception) {}

        // Distinct and prefix filter
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()

        for (s in suggestions) {
            val key = s.trim().lowercase(Locale.ROOT)
            if (key.length < 2) continue
            if (prefix.isNotEmpty() && !key.contains(prefix)) continue

            if (!seen.contains(key)) {
                seen.add(key)
                result.add(s.trim())
            }
            if (result.size >= maxSuggestions) break
        }
        return result
    }

    /**
     * Generates query refinement suggestions grounded in actual retrieved search matches,
     * taxonomic concept expansion, and discovered library categories.
     */
    fun getQueryRefinements(
        query: String,
        currentMatches: List<SearchMatch>,
        existingCategories: List<CategoryItem>
    ): List<QueryRefinement> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()

        val parsed = parseQuery(clean, existingCategories)
        val refinements = mutableListOf<QueryRefinement>()

        // 1. Categories frequently present in current search results
        val categoryMap = existingCategories.associateBy { it.id }
        val categoryFrequencies = currentMatches
            .mapNotNull { it.image.categoryId }
            .groupingBy { it }
            .eachCount()
            .toList()
            .sortedByDescending { it.second }

        for ((catId, _) in categoryFrequencies.take(2)) {
            val cat = categoryMap[catId]
            if (cat != null && !cat.name.equals(clean, ignoreCase = true)) {
                refinements.add(
                    QueryRefinement(
                        label = "Category: ${cat.name}",
                        queryText = cat.name,
                        type = RefinementType.CATEGORY,
                        categoryId = cat.id
                    )
                )
            }
        }

        // 2. Related concepts from ConceptTaxonomy
        for (rel in parsed.relatedConcepts.take(2)) {
            if (!rel.equals(clean, ignoreCase = true) && refinements.none { it.queryText.equals(rel, ignoreCase = true) }) {
                refinements.add(
                    QueryRefinement(
                        label = "Related: $rel",
                        queryText = rel,
                        type = RefinementType.RELATED_CONCEPT
                    )
                )
            }
        }

        // 3. Prominent tags among search results
        val prominentTags = currentMatches
            .flatMap { it.image.tags }
            .filter { it.length > 2 && !it.equals(clean, ignoreCase = true) }
            .groupingBy { it.lowercase(Locale.ROOT) }
            .eachCount()
            .toList()
            .sortedByDescending { it.second }

        for ((tag, _) in prominentTags.take(2)) {
            if (refinements.none { it.queryText.equals(tag, ignoreCase = true) }) {
                refinements.add(
                    QueryRefinement(
                        label = "#$tag",
                        queryText = tag,
                        type = RefinementType.TAG
                    )
                )
            }
        }

        return refinements.take(6)
    }

    /**
     * Multi-faceted similar image retrieval distinguishing:
     * - Visual similarity (1024-d LiteRT visual embeddings via Cosine Distance)
     * - Semantic similarity (ConceptTaxonomy topics, subtopics, and concepts)
     * - Text similarity (OCR text token Jaccard overlap)
     * - Exact duplicate detection (Cryptographic SHA-256)
     * - Near-duplicate detection (Perceptual dHash, Hamming distance <= 4)
     */
    fun findSimilarImagesDetailed(
        targetImageId: Long,
        filterType: SimilarityType = SimilarityType.ALL,
        topK: Int = 20
    ): List<SimilarImageResult> {
        val allImages = imageRecordDao.getAllActiveImages()
        val imageMap = allImages.associateBy { it.id }
        val target = imageMap[targetImageId] ?: return emptyList()
        if (target.isRecycled) return emptyList()

        val allEmbeddings = analysisDao.getAllEmbeddings()
        val targetEmbedding = allEmbeddings.firstOrNull { it.first == targetImageId }?.second

        val targetOcrWords = if (!target.ocrText.isNullOrBlank()) {
            target.ocrText.lowercase(Locale.ROOT)
                .split("\\W+".toRegex())
                .filter { it.length >= 3 }
                .toSet()
        } else emptySet()

        val results = mutableListOf<SimilarImageResult>()

        for (candidate in allImages) {
            if (candidate.id == targetImageId || candidate.isRecycled) continue

            val matchTypes = mutableSetOf<SimilarityType>()
            var primaryType = SimilarityType.VISUAL
            var maxScore = 0.0f
            val explanations = mutableListOf<String>()

            // 1. Exact Duplicate (Cryptographic SHA-256)
            if (!target.sha256Hash.isNullOrBlank() && target.sha256Hash == candidate.sha256Hash) {
                matchTypes.add(SimilarityType.EXACT_DUPLICATE)
                primaryType = SimilarityType.EXACT_DUPLICATE
                maxScore = 1.0f
                explanations.add("Exact duplicate (identical SHA-256 hash)")
            }

            // 2. Near Duplicate (Perceptual dHash, Hamming distance <= 4)
            if (!target.dhash.isNullOrBlank() && !candidate.dhash.isNullOrBlank()) {
                val dist = FingerprintEngine.hammingDistance(target.dhash, candidate.dhash)
                if (dist <= 4 && primaryType != SimilarityType.EXACT_DUPLICATE) {
                    val nearScore = (64 - dist) / 64f
                    matchTypes.add(SimilarityType.NEAR_DUPLICATE)
                    if (nearScore > maxScore) {
                        maxScore = nearScore
                        primaryType = SimilarityType.NEAR_DUPLICATE
                    }
                    explanations.add("Near duplicate (dHash difference: $dist/64 bits)")
                }
            }

            // 3. Visual Similarity (1024-d LiteRT visual embeddings via Cosine Distance)
            if (targetEmbedding != null) {
                val candidateEmbedding = allEmbeddings.firstOrNull { it.first == candidate.id }?.second
                if (candidateEmbedding != null) {
                    val cosineSim = clusteringEngine.cosineSimilarity(targetEmbedding, candidateEmbedding)
                    if (cosineSim >= 0.70f) {
                        matchTypes.add(SimilarityType.VISUAL)
                        if (cosineSim > maxScore) {
                            maxScore = cosineSim
                            primaryType = SimilarityType.VISUAL
                        }
                        explanations.add("Visual similarity: ${(cosineSim * 100).toInt()}%")
                    }
                }
            }

            // 4. Semantic Concept Similarity
            val sharedConcepts = target.relatedConcepts.intersect(candidate.relatedConcepts.toSet())
            val sameCategory = target.categoryId != null && (target.categoryId == candidate.categoryId || target.categoryId in candidate.additionalCategoryIds)
            val sameTopic = !target.topic.isNullOrBlank() && target.topic.equals(candidate.topic, ignoreCase = true)

            var semScore = 0.0f
            if (sameCategory) semScore += 0.35f
            if (sameTopic) semScore += 0.35f
            if (sharedConcepts.isNotEmpty()) {
                val unionSize = (target.relatedConcepts + candidate.relatedConcepts).distinct().size
                if (unionSize > 0) {
                    semScore += (sharedConcepts.size.toFloat() / unionSize) * 0.40f
                }
            }
            if (semScore >= 0.45f) {
                matchTypes.add(SimilarityType.SEMANTIC)
                if (semScore > maxScore) {
                    maxScore = semScore.coerceAtMost(0.95f)
                    primaryType = SimilarityType.SEMANTIC
                }
                val details = mutableListOf<String>()
                if (sameCategory) details.add("category")
                if (sameTopic) details.add("topic")
                if (sharedConcepts.isNotEmpty()) details.add("concepts: ${sharedConcepts.take(2).joinToString()}")
                explanations.add("Semantic overlap (${details.joinToString(", ")})")
            }

            // 5. Text (OCR) Jaccard Similarity
            if (targetOcrWords.isNotEmpty() && !candidate.ocrText.isNullOrBlank()) {
                val candidateOcrWords = candidate.ocrText.lowercase(Locale.ROOT)
                    .split("\\W+".toRegex())
                    .filter { it.length >= 3 }
                    .toSet()

                val commonWords = targetOcrWords.intersect(candidateOcrWords)
                val unionWords = targetOcrWords.union(candidateOcrWords)
                if (commonWords.size >= 3 && unionWords.isNotEmpty()) {
                    val jaccard = commonWords.size.toFloat() / unionWords.size
                    if (jaccard >= 0.25f) {
                        matchTypes.add(SimilarityType.TEXT)
                        if (jaccard > maxScore) {
                            maxScore = jaccard.coerceAtMost(0.95f)
                            primaryType = SimilarityType.TEXT
                        }
                        explanations.add("Text overlap: ${(jaccard * 100).toInt()}% (${commonWords.size} words)")
                    }
                }
            }

            // Check if matches requested filter
            val matchesFilter = when (filterType) {
                SimilarityType.ALL -> matchTypes.isNotEmpty()
                SimilarityType.VISUAL -> SimilarityType.VISUAL in matchTypes
                SimilarityType.SEMANTIC -> SimilarityType.SEMANTIC in matchTypes
                SimilarityType.TEXT -> SimilarityType.TEXT in matchTypes
                SimilarityType.EXACT_DUPLICATE -> SimilarityType.EXACT_DUPLICATE in matchTypes
                SimilarityType.NEAR_DUPLICATE -> SimilarityType.NEAR_DUPLICATE in matchTypes
            }

            if (matchesFilter && maxScore > 0.0f) {
                results.add(
                    SimilarImageResult(
                        image = candidate,
                        score = maxScore,
                        primaryType = primaryType,
                        matchTypes = matchTypes,
                        explanation = explanations.joinToString("; ")
                    )
                )
            }
        }

        // Rank by score descending, with exact and near duplicates prioritized
        return results.sortedWith(
            compareByDescending<SimilarImageResult> {
                if (it.primaryType == SimilarityType.EXACT_DUPLICATE) 2.0f
                else if (it.primaryType == SimilarityType.NEAR_DUPLICATE) 1.5f
                else it.score
            }.thenByDescending { it.image.dateAdded }
        ).take(topK)
    }

    /**
     * Library-wide duplicate detection discovering exact (SHA-256) and near-duplicate (dHash) groups.
     * Purely read-only and non-destructive.
     */
    fun findLibraryDuplicates(): List<DuplicateGroup> {
        val allImages = imageRecordDao.getAllActiveImages().filterNot { it.isRecycled }
        val groups = mutableListOf<DuplicateGroup>()
        val processedIds = mutableSetOf<Long>()

        // 1. Exact Duplicates by cryptographic SHA-256
        val bySha = allImages.filter { !it.sha256Hash.isNullOrBlank() }
            .groupBy { it.sha256Hash!! }

        for ((_, items) in bySha) {
            if (items.size > 1) {
                val canonical = items.minByOrNull { it.dateAdded } ?: items.first()
                val dups = items.filter { it.id != canonical.id }
                groups.add(
                    DuplicateGroup(
                        canonicalItem = canonical,
                        duplicates = dups,
                        type = DuplicateType.EXACT,
                        explanation = "Identical SHA-256 cryptographic hash (${items.size} copies)"
                    )
                )
                items.forEach { processedIds.add(it.id) }
            }
        }

        // 2. Near Duplicates by perceptual dHash (Hamming distance <= 4)
        val remaining = allImages.filter { it.id !in processedIds && !it.dhash.isNullOrBlank() }
        val nearProcessed = mutableSetOf<Long>()

        for (i in remaining.indices) {
            val itemA = remaining[i]
            if (itemA.id in nearProcessed) continue

            val nearCopies = mutableListOf<ScreenshotItem>()
            for (j in i + 1 until remaining.size) {
                val itemB = remaining[j]
                if (itemB.id in nearProcessed) continue

                val dist = FingerprintEngine.hammingDistance(itemA.dhash, itemB.dhash)
                if (dist <= 4) {
                    nearCopies.add(itemB)
                    nearProcessed.add(itemB.id)
                }
            }

            if (nearCopies.isNotEmpty()) {
                nearProcessed.add(itemA.id)
                groups.add(
                    DuplicateGroup(
                        canonicalItem = itemA,
                        duplicates = nearCopies,
                        type = DuplicateType.NEAR_DUPLICATE,
                        explanation = "Perceptual dHash near-duplicate (${nearCopies.size + 1} screenshots)"
                    )
                )
            }
        }

        return groups
    }

    /**
     * Retrieves images visually and conceptually similar to the target image
     * using 1024-dimensional LiteRT visual embeddings and cosine similarity.
     */
    fun findSimilarImages(
        targetImageId: Long,
        topK: Int = 10,
        minSimilarity: Float = 0.65f
    ): List<Pair<ScreenshotItem, Float>> {
        val allEmbeddings = analysisDao.getAllEmbeddings()
        val targetEmbedding = allEmbeddings.firstOrNull { it.first == targetImageId }?.second
            ?: return emptyList()

        val allImages = imageRecordDao.getAllActiveImages()
        val imageMap = allImages.associateBy { it.id }

        val scored = mutableListOf<Pair<ScreenshotItem, Float>>()

        for ((otherId, embedding) in allEmbeddings) {
            if (otherId == targetImageId) continue
            val sim = clusteringEngine.cosineSimilarity(targetEmbedding, embedding)
            if (sim >= minSimilarity) {
                val img = imageMap[otherId]
                if (img != null && !img.isRecycled) {
                    scored.add(img to sim)
                }
            }
        }

        return scored.sortedByDescending { it.second }.take(topK)
    }
}
