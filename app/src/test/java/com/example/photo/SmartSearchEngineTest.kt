package com.example.photo

import android.database.sqlite.SQLiteDatabase
import com.example.photo.data.AppPreferences
import com.example.photo.engine.db.dao.AnalysisDao
import com.example.photo.engine.db.dao.AnalysisRecord
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.SearchDao
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.search.ParsedQuery
import com.example.photo.engine.search.SearchFilters
import com.example.photo.engine.search.SmartSearchEngine
import com.example.photo.model.CategoryItem
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import sun.misc.Unsafe

/**
 * Comprehensive Phase 4 unit tests covering:
 * - Query understanding and tokenization (Unicode, Devanagari, English)
 * - Multi-channel retrieval (OCR, Semantic Concepts, Categories, Metadata)
 * - Composite relevance ranking and contextual disambiguation
 * - Strict exclusion of recycled images from active search
 * - Image-to-image visual similarity using 1024-dim LiteRT embeddings
 * - Privacy-respecting search history (explicit submission only)
 * - Dynamic library-grounded search suggestions
 */
class SmartSearchEngineTest {

    private fun setField(item: ScreenshotItem, name: String, value: Any?): ScreenshotItem {
        val field = ScreenshotItem::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(item, value)
        return item
    }

    private fun createSampleItem(
        id: Long,
        filename: String = "screenshot_$id.png",
        ocrText: String? = null,
        topic: String? = null,
        subtopic: String? = null,
        contentType: String? = null,
        relatedConcepts: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        categoryId: String? = null,
        additionalCategoryIds: List<String> = emptyList(),
        isFavorite: Boolean = false,
        isHidden: Boolean = false,
        isRecycled: Boolean = false,
        confidence: Float? = 0.90f,
        dateAdded: Long = System.currentTimeMillis(),
        aiDescription: String? = if (ocrText != null) "Contains $ocrText" else null
    ): ScreenshotItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem

        setField(item, "id", id)
        setField(item, "filename", filename)
        setField(item, "filePath", "/storage/emulated/0/DCIM/Screenshots/$filename")
        setField(item, "dateAdded", dateAdded)
        setField(item, "dateModified", dateAdded)
        setField(item, "isScreenshot", true)
        setField(item, "isFavorite", isFavorite)
        setField(item, "isHidden", isHidden)
        setField(item, "isRecycled", isRecycled)
        setField(item, "recycledAt", if (isRecycled) System.currentTimeMillis() else null)
        setField(item, "categoryId", categoryId)
        setField(item, "additionalCategoryIds", additionalCategoryIds)
        setField(item, "ocrText", ocrText)
        setField(item, "aiTitle", if (topic != null) "$topic - $filename" else null)
        setField(item, "aiDescription", aiDescription)
        setField(item, "topic", topic)
        setField(item, "subtopic", subtopic)
        setField(item, "contentType", contentType)
        setField(item, "relatedConcepts", relatedConcepts)
        setField(item, "tags", tags)
        setField(item, "collectionIds", emptyList<String>())
        setField(item, "relatedImageIds", emptyList<Long>())
        setField(item, "confidence", confidence)

        return item
    }

    // Lightweight mock SearchDao simulating database queries for unit testing
    private class FakeSearchDao(private val activeItems: List<ScreenshotItem>) : SearchDao(
        sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").let {
            it.isAccessible = true
            (it.get(null) as sun.misc.Unsafe).allocateInstance(SQLiteDatabase::class.java) as SQLiteDatabase
        }
    ) {
        override fun searchImages(
            query: String,
            additionalTerms: List<String>,
            ocrEnabled: Boolean,
            topicEnabled: Boolean,
            filter: FilterCriteria,
            sort: SortOrder
        ): List<Long> {
            val terms = (listOf(query.lowercase()) + additionalTerms.map { it.lowercase() }).filter { it.isNotBlank() }
            return activeItems.filter { item ->
                if (item.isRecycled) return@filter false
                if (filter.onlyFavorites && !item.isFavorite) return@filter false
                if (filter.categoryId != null && item.categoryId != filter.categoryId && filter.categoryId !in item.additionalCategoryIds) return@filter false

                val ocrMatch = ocrEnabled && item.ocrText?.let { ocr -> terms.any { ocr.lowercase().contains(it) } } == true
                val topicMatch = topicEnabled && (
                    terms.any { item.topic?.lowercase()?.contains(it) == true } ||
                    terms.any { item.subtopic?.lowercase()?.contains(it) == true } ||
                    item.relatedConcepts.any { c -> terms.any { c.lowercase().contains(it) } }
                )
                val filenameMatch = terms.any { item.filename.lowercase().contains(it) }
                val tagMatch = item.tags.any { tag -> terms.any { tag.lowercase().contains(it) } }
                val categoryMatch = terms.any { term ->
                    item.categoryId?.lowercase()?.contains(term) == true ||
                    item.additionalCategoryIds.any { it.lowercase().contains(term) }
                }

                ocrMatch || topicMatch || filenameMatch || tagMatch || categoryMatch
            }.map { it.id }
        }
    }

    // Lightweight mock ImageRecordDao
    private class FakeImageRecordDao(private val activeItems: List<ScreenshotItem>) : ImageRecordDao(
        sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").let {
            it.isAccessible = true
            (it.get(null) as sun.misc.Unsafe).allocateInstance(SQLiteDatabase::class.java) as SQLiteDatabase
        }
    ) {
        override fun getAllActiveImages(): List<ScreenshotItem> {
            return activeItems.filterNot { it.isRecycled }
        }
    }

    // Lightweight mock AnalysisDao
    private class FakeAnalysisDao(
        private val embeddings: List<Pair<Long, FloatArray>> = emptyList(),
        private val tags: List<String> = emptyList()
    ) : AnalysisDao(
        sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").let {
            it.isAccessible = true
            (it.get(null) as sun.misc.Unsafe).allocateInstance(SQLiteDatabase::class.java) as SQLiteDatabase
        }
    ) {
        override fun getAllEmbeddings(): List<Pair<Long, FloatArray>> = embeddings
        override fun getAllUniqueTags(): List<String> = tags
    }

    @Test
    fun testQueryUnderstanding_ConceptAndTokenExtraction() {
        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(emptyList()),
            imageRecordDao = FakeImageRecordDao(emptyList()),
            analysisDao = FakeAnalysisDao()
        )

        // 1. English payment query
        val parsed1 = searchEngine.parseQuery("UPI payment successful")
        assertEquals(3, parsed1.tokens.size)
        assertTrue(parsed1.detectedConcepts.contains("UPI"))
        assertTrue(parsed1.relatedConcepts.contains("Payment") || parsed1.relatedConcepts.contains("Banking"))

        // 2. Programming error query
        val parsed2 = searchEngine.parseQuery("nullpointerexception in kotlin")
        assertTrue(parsed2.detectedConcepts.contains("Errors & Exceptions"))
        assertTrue(parsed2.detectedConcepts.contains("Android Development"))

        // 3. Devanagari / Hindi Unicode query
        val parsed3 = searchEngine.parseQuery("भुगतान ₹500 सफल")
        assertTrue(parsed3.tokens.isNotEmpty())
        assertEquals("भुगतान ₹500 सफल", parsed3.cleanQuery)
    }

    @Test
    fun testSemanticConceptRetrieval_PaymentRetrievesUpiAndBanking() {
        val items = listOf(
            createSampleItem(
                id = 1L,
                filename = "screenshot_gpay.png",
                ocrText = "Paid ₹750 to Groceries via UPI UTR: 3290123",
                topic = "Finance",
                subtopic = "UPI",
                relatedConcepts = listOf("Payment", "Banking")
            ),
            createSampleItem(
                id = 2L,
                filename = "screenshot_code.png",
                ocrText = "val calculatePayment = 500",
                topic = "Development",
                subtopic = "Kotlin",
                contentType = "Code"
            ),
            createSampleItem(
                id = 3L,
                filename = "screenshot_nature.png",
                ocrText = "A beautiful mountain view",
                topic = "Nature"
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val results = searchEngine.search("payment")
        assertTrue("Should return results for payment", results.isNotEmpty())

        // Item 1 (genuine UPI transaction) must rank highest
        val topMatch = results.first()
        assertEquals(1L, topMatch.image.id)
        assertTrue("Top match must have high relevance score", topMatch.relevanceScore > 8.0f)

        // Item 2 (code screenshot mentioning calculatePayment) must be demoted below genuine transaction
        val codeMatch = results.find { it.image.id == 2L }
        if (codeMatch != null) {
            assertTrue("Code screenshot must be demoted below genuine payment", topMatch.relevanceScore > codeMatch.relevanceScore)
            assertTrue("Demotion reason must be recorded", codeMatch.matchReasons.any { it.contains("Demoted") })
        }

        // Item 3 (nature) must NOT match
        assertFalse(results.any { it.image.id == 3L })
    }

    @Test
    fun testCategoryAwareSearch() {
        val items = listOf(
            createSampleItem(
                id = 10L,
                filename = "bill.png",
                categoryId = "cat_finance",
                additionalCategoryIds = listOf("cat_shopping"),
                topic = "Bills"
            ),
            createSampleItem(
                id = 20L,
                filename = "notes.png",
                categoryId = "cat_study",
                topic = "Costing Lecture"
            )
        )

        val categories = listOf(
            CategoryItem(id = "cat_finance", name = "Finance", isUserCreated = false),
            CategoryItem(id = "cat_shopping", name = "Shopping", isUserCreated = false),
            CategoryItem(id = "cat_study", name = "Study Notes", isUserCreated = true)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        // Search by category name "Finance"
        val financeResults = searchEngine.search("Finance", existingCategories = categories)
        assertTrue(financeResults.any { it.image.id == 10L })
        assertFalse(financeResults.any { it.image.id == 20L })

        // Search by additional category name "Shopping"
        val shoppingResults = searchEngine.search("Shopping", existingCategories = categories)
        assertTrue(shoppingResults.any { it.image.id == 10L })

        // Search by user-created category name "Study Notes"
        val studyResults = searchEngine.search("Study Notes", existingCategories = categories)
        assertTrue(studyResults.any { it.image.id == 20L })
    }

    @Test
    fun testRecycledImagesStrictlyExcludedFromSearch() {
        val activeItem = createSampleItem(
            id = 100L,
            filename = "active_doc.png",
            ocrText = "Official passport document",
            isRecycled = false
        )
        val recycledItem = createSampleItem(
            id = 101L,
            filename = "trashed_doc.png",
            ocrText = "Official passport document in trash",
            isRecycled = true
        )

        val items = listOf(activeItem, recycledItem)
        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val results = searchEngine.search("passport")
        assertEquals(1, results.size)
        assertEquals(100L, results.first().image.id)
        assertFalse("Recycled image must NEVER appear in active search results", results.any { it.image.id == 101L })
    }

    @Test
    fun testVisualSimilaritySearch_Uses1024DimVectors() {
        val vecTarget = FloatArray(1024) { if (it < 100) 0.5f else 0.0f }
        val vecSimilar = FloatArray(1024) { if (it < 100) 0.48f else 0.0f } // High cosine similarity (~0.99)
        val vecDifferent = FloatArray(1024) { if (it >= 500) 0.5f else 0.0f } // Orthogonal (similarity ~0.0)

        val embeddings = listOf(
            Pair(1L, vecTarget),
            Pair(2L, vecSimilar),
            Pair(3L, vecDifferent)
        )

        val items = listOf(
            createSampleItem(id = 1L, filename = "target.png"),
            createSampleItem(id = 2L, filename = "similar.png"),
            createSampleItem(id = 3L, filename = "different.png")
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao(embeddings = embeddings),
            clusteringEngine = ClusteringEngine()
        )

        val similarMatches = searchEngine.findSimilarImages(targetImageId = 1L, topK = 5, minSimilarity = 0.65f)
        assertEquals(1, similarMatches.size)
        assertEquals(2L, similarMatches.first().first.id)
        assertTrue("Cosine similarity should be > 0.90", similarMatches.first().second > 0.90f)
        assertFalse("Different image must not match", similarMatches.any { it.first.id == 3L })
    }

    @Test
    fun testSearchHistory_OnlyExplicitSubmissionPersists() {
        val fakePrefs = FakeSharedPreferences()
        val appPrefs = AppPreferences(fakePrefs)

        // Typing query without submitting -> NOT in history
        val typedQuery = "paym"
        assertFalse("Typing alone must not persist to history", appPrefs.searchHistory.value.contains(typedQuery))

        // Explicit submission -> Persisted
        appPrefs.addSearchQuery("UPI payment")
        assertTrue("Explicit submission must be added to history", appPrefs.searchHistory.value.contains("UPI payment"))

        // Duplicate submission -> Deduplicated
        appPrefs.addSearchQuery("UPI payment")
        assertEquals(1, appPrefs.searchHistory.value.count { it == "UPI payment" })

        // Clear history
        appPrefs.clearSearchHistory()
        assertTrue("Search history must be empty after clearing", appPrefs.searchHistory.value.isEmpty())

        // Search history disabled -> Rejected
        appPrefs.setSearchHistoryEnabled(false)
        appPrefs.addSearchQuery("Secret Search")
        assertTrue("Queries must not be saved when search history is disabled", appPrefs.searchHistory.value.isEmpty())
    }

    @Test
    fun testDynamicSearchSuggestions_GroundedInLibraryData() {
        val categories = listOf(
            CategoryItem(id = "cat_1", name = "Android Development", imageCount = 5),
            CategoryItem(id = "cat_2", name = "Finance", imageCount = 12),
            CategoryItem(id = "cat_empty", name = "Empty Cat", imageCount = 0) // 0 items, should not suggest
        )
        val recentSearches = listOf("UPI", "Compose")
        val uniqueTags = listOf("invoice", "receipt", "kotlin")

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(emptyList()),
            imageRecordDao = FakeImageRecordDao(emptyList()),
            analysisDao = FakeAnalysisDao(tags = uniqueTags)
        )

        // Suggestions with empty prefix
        val allSuggestions = searchEngine.getDynamicSearchSuggestions(
            existingCategories = categories,
            recentSearches = recentSearches,
            maxSuggestions = 10
        )
        assertTrue(allSuggestions.contains("UPI"))
        assertTrue(allSuggestions.contains("Android Development"))
        assertTrue(allSuggestions.contains("Finance"))
        assertTrue(allSuggestions.contains("invoice"))
        assertFalse("Empty category must NOT be suggested", allSuggestions.contains("Empty Cat"))

        // Suggestions with prefix filter "inv"
        val filtered = searchEngine.getDynamicSearchSuggestions(
            existingCategories = categories,
            recentSearches = recentSearches,
            queryPrefix = "inv"
        )
        assertEquals(1, filtered.size)
        assertEquals("invoice", filtered.first())
    }

    @Test
    fun testFilterCombination_FavoritesAndDate() {
        val now = System.currentTimeMillis()
        val oldDate = now - (60L * 24 * 60 * 60 * 1000) // 60 days ago

        val items = listOf(
            createSampleItem(id = 1L, filename = "fav_recent.png", ocrText = "Project roadmap", isFavorite = true, dateAdded = now),
            createSampleItem(id = 2L, filename = "nonfav_recent.png", ocrText = "Project roadmap", isFavorite = false, dateAdded = now),
            createSampleItem(id = 3L, filename = "fav_old.png", ocrText = "Project roadmap", isFavorite = true, dateAdded = oldDate)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        // Filter: Favorites only
        val favResults = searchEngine.search("roadmap", filters = SearchFilters(onlyFavorites = true))
        assertEquals(2, favResults.size)
        assertTrue(favResults.all { it.image.isFavorite })

        // Filter: Favorites + Date within last 30 days
        val thirtyDaysAgo = now - (30L * 24 * 60 * 60 * 1000)
        val combinedResults = searchEngine.search(
            "roadmap",
            filters = SearchFilters(onlyFavorites = true, dateStartMs = thirtyDaysAgo)
        )
        assertEquals(1, combinedResults.size)
        assertEquals(1L, combinedResults.first().image.id)
    }

    @Test
    fun testUnicodeAndDevanagariSearch() {
        val items = listOf(
            createSampleItem(
                id = 50L,
                filename = "receipt_hindi.png",
                ocrText = "सफल भुगतान ₹500 भारतीय स्टेट बैंक"
            ),
            createSampleItem(
                id = 51L,
                filename = "english_receipt.png",
                ocrText = "Successful payment of $500 State Bank of India"
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val hindiResults = searchEngine.search("सफल भुगतान")
        assertTrue("Hindi OCR text must match properly", hindiResults.any { it.image.id == 50L })
        assertFalse(hindiResults.any { it.image.id == 51L })
    }

    @Test
    fun testUnifiedUpiSearch_MatchesCategorySynonymsAndExcludesHiddenAndDeleted() {
        val categories = listOf(
            CategoryItem(id = "cat_upi", name = "UPI", isUserCreated = false)
        )
        val items = listOf(
            // Assigned to UPI category even with generic filename & no "upi" in OCR
            createSampleItem(id = 1L, filename = "Screenshot_20260401.png", categoryId = "cat_upi", ocrText = "Sent Rs 250 to Cafe"),
            // Offline synonym match in OCR (@ybl, gpay, phonepe, @ok, upi ref)
            createSampleItem(id = 2L, filename = "Screenshot_20260402.png", ocrText = "Paid to merchant@ybl via GPay"),
            createSampleItem(id = 3L, filename = "Screenshot_20260403.png", ocrText = "PhonePe transfer complete UPI Ref 987654"),
            createSampleItem(id = 4L, filename = "Screenshot_20260404.png", ocrText = "Paytm BHIM transfer alex@ok"),
            // Hidden & recycled items must NEVER appear
            createSampleItem(id = 5L, filename = "hidden_upi.png", categoryId = "cat_upi", ocrText = "upi hidden", isHidden = true),
            createSampleItem(id = 6L, filename = "deleted_upi.png", categoryId = "cat_upi", ocrText = "upi deleted", isRecycled = true),
            // Unrelated item
            createSampleItem(id = 7L, filename = "wallpaper.png", ocrText = "Mountain sunset")
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val results = searchEngine.search("upi", existingCategories = categories)
        val resultIds = results.map { it.image.id }

        assertEquals(listOf(1L, 2L, 3L, 4L).toSet(), resultIds.toSet())
        assertEquals("Category match (Tier 1) must rank first", 1L, resultIds.first())
        assertFalse("Hidden image must never appear", resultIds.contains(5L))
        assertFalse("Recycled image must never appear", resultIds.contains(6L))
    }

    @Test
    fun testTieredRelevanceRanking_CategoryOverSubtopicOverOcrOverFilename() {
        val now = 1_700_000_000_000L
        val categories = listOf(
            CategoryItem(id = "cat_upi", name = "UPI", isUserCreated = false)
        )
        val items = listOf(
            // Tier 4: Filename only
            createSampleItem(id = 40L, filename = "upi_backup_screenshot.png", dateAdded = now + 5000L),
            // Tier 3: OCR only
            createSampleItem(id = 30L, filename = "img_a.png", ocrText = "Paid with UPI ref 112233", aiDescription = null, dateAdded = now + 4000L),
            // Tier 2: Subtopic / AI concept match
            createSampleItem(id = 20L, filename = "img_b.png", subtopic = "UPI Transfer", relatedConcepts = listOf("UPI"), dateAdded = now + 3000L),
            // Tier 1: Direct Category match (older & newer to verify dateAdded DESC tie-breaker)
            createSampleItem(id = 10L, filename = "img_c_older.png", categoryId = "cat_upi", dateAdded = now + 1000L),
            createSampleItem(id = 11L, filename = "img_d_newer.png", categoryId = "cat_upi", dateAdded = now + 2000L),
            // Tier 1: Direct Tag match
            createSampleItem(id = 12L, filename = "img_e_tag.png", tags = listOf("upi"), dateAdded = now)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val results = searchEngine.search("upi", existingCategories = categories)
        val ids = results.map { it.image.id }

        assertEquals(6, ids.size)
        // Tier 1: Category matches (newer 11L before older 10L) and Tag match (12L) come before Tier 2, Tier 3, Tier 4
        assertEquals(11L, ids[0])
        assertEquals(10L, ids[1])
        assertEquals(12L, ids[2])
        assertEquals(20L, ids[3]) // Tier 2: Subtopic/Concept
        assertEquals(30L, ids[4]) // Tier 3: OCR
        assertEquals(40L, ids[5]) // Tier 4: Filename
    }

    @Test
    fun testMultiWordTokenizedQuery_MatchesAcrossCategoryAndOcr() {
        val categories = listOf(
            CategoryItem(id = "cat_upi", name = "UPI", isUserCreated = false)
        )
        val items = listOf(
            // Matches "sbi" in OCR AND "upi" in Category!
            createSampleItem(
                id = 1L,
                filename = "Screenshot_20260410.png",
                categoryId = "cat_upi",
                ocrText = "State Bank of India SBI transfer successful Rs 1000"
            ),
            // Only matches "upi" (HDFC, not SBI) -> excluded for "sbi upi"
            createSampleItem(
                id = 2L,
                filename = "Screenshot_20260411.png",
                categoryId = "cat_upi",
                ocrText = "HDFC transfer successful Rs 500"
            ),
            // Only matches "sbi" (not UPI) -> excluded for "sbi upi"
            createSampleItem(
                id = 3L,
                filename = "sbi_branch_map.png",
                ocrText = "SBI Branch locator address"
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val results = searchEngine.search("sbi upi", existingCategories = categories)
        assertEquals(listOf(1L), results.map { it.image.id })
    }

    @Test
    fun testTechnicalAndStudyQueries_MatchesPrimarySecondaryCategoriesTagsSubtopicAndOcr() {
        val now = 1_700_000_000_000L
        val categories = listOf(
            CategoryItem(id = "cat_upi", name = "UPI", isUserCreated = false),
            CategoryItem(id = "cat_study", name = "Study Notes", isUserCreated = false),
            CategoryItem(id = "cat_kotlin", name = "Kotlin", isUserCreated = true)
        )
        val items = listOf(
            createSampleItem(
                id = 101L,
                categoryId = "cat_upi",
                ocrText = "GPay transfer complete",
                dateAdded = now + 100L
            ),
            createSampleItem(
                id = 102L,
                categoryId = "cat_study",
                additionalCategoryIds = listOf("cat_upi"),
                ocrText = "Fintech case study",
                dateAdded = now + 200L
            ),
            createSampleItem(
                id = 103L,
                categoryId = "cat_kotlin",
                ocrText = "suspend fun fetch() = withContext(Dispatchers.IO)",
                dateAdded = now + 300L
            ),
            createSampleItem(
                id = 104L,
                tags = listOf("mysql", "database"),
                ocrText = "SELECT * FROM users WHERE active = 1;",
                dateAdded = now + 400L
            ),
            createSampleItem(
                id = 105L,
                subtopic = "Java Concurrency",
                ocrText = "CompletableFuture.supplyAsync(() -> 42)",
                dateAdded = now + 500L
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val upiIds = searchEngine.search("upi", existingCategories = categories).map { it.image.id }
        assertTrue("UPI primary and secondary category items must match", upiIds.containsAll(listOf(101L, 102L)))

        val kotlinIds = searchEngine.search("kotlin", existingCategories = categories).map { it.image.id }
        assertTrue("Kotlin folder item must match", 103L in kotlinIds)

        val sqlIds = searchEngine.search("sql", existingCategories = categories).map { it.image.id }
        assertTrue("SQL tag/query item must match", 104L in sqlIds)

        val javaIds = searchEngine.search("java", existingCategories = categories).map { it.image.id }
        assertTrue("Java subtopic item must match", 105L in javaIds)

        val studyIds = searchEngine.search("study", existingCategories = categories).map { it.image.id }
        assertTrue("Study Notes folder item must match", 102L in studyIds)
    }

    @Test
    fun testSearchEmitsStagedProgressMilestones() {
        val categories = listOf(
            CategoryItem(id = "cat_upi", name = "UPI", isUserCreated = false)
        )
        val items = listOf(
            createSampleItem(id = 1L, categoryId = "cat_upi", ocrText = "UPI ref 123")
        )
        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )
        val milestones = mutableListOf<Int>()
        val results = searchEngine.search(
            query = "upi",
            existingCategories = categories,
            onProgress = { milestones.add(it) }
        )
        assertEquals(1, results.size)
        assertEquals(listOf(25, 60, 88, 100), milestones)
    }
}
