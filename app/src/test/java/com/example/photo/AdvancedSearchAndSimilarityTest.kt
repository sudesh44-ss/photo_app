package com.example.photo

import android.database.sqlite.SQLiteDatabase
import com.example.photo.data.AppPreferences
import com.example.photo.engine.db.dao.AnalysisDao
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.SearchDao
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.ingestion.DuplicateType
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.RefinementType
import com.example.photo.engine.search.SearchFilters
import com.example.photo.engine.search.SimilarityType
import com.example.photo.engine.search.SmartSearchEngine
import com.example.photo.model.CategoryItem
import com.example.photo.model.DatePreset
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ImageTypeFilter
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe

/**
 * Phase 5 Unit Tests verifying:
 * - Advanced multi-filter combination & individual removal
 * - Empty query browsing by filter
 * - Sorting: Relevance, Recently Added, Oldest, Name
 * - Query refinement generation grounded in retrieved matches
 * - Similar image discovery: Visual (LiteRT 1024-d), Semantic, Text (OCR)
 * - Exact duplicate (SHA-256) and Near duplicate (dHash) discovery
 * - Strict source-image and recycled-image exclusion
 */
class AdvancedSearchAndSimilarityTest {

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
        collectionIds: List<String> = emptyList(),
        isFavorite: Boolean = false,
        isScreenshot: Boolean = true,
        isRecycled: Boolean = false,
        confidence: Float? = 0.90f,
        dateAdded: Long = System.currentTimeMillis(),
        sha256Hash: String? = null,
        dhash: String? = null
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
        setField(item, "isScreenshot", isScreenshot)
        setField(item, "isFavorite", isFavorite)
        setField(item, "isRecycled", isRecycled)
        setField(item, "recycledAt", if (isRecycled) System.currentTimeMillis() else null)
        setField(item, "categoryId", categoryId)
        setField(item, "additionalCategoryIds", additionalCategoryIds)
        setField(item, "collectionIds", collectionIds)
        setField(item, "ocrText", ocrText)
        setField(item, "aiTitle", if (topic != null) "$topic - $filename" else null)
        setField(item, "aiDescription", if (ocrText != null) "Contains $ocrText" else null)
        setField(item, "topic", topic)
        setField(item, "subtopic", subtopic)
        setField(item, "contentType", contentType)
        setField(item, "relatedConcepts", relatedConcepts)
        setField(item, "tags", tags)
        setField(item, "relatedImageIds", emptyList<Long>())
        setField(item, "confidence", confidence)
        setField(item, "sha256Hash", sha256Hash)
        setField(item, "dhash", dhash)

        return item
    }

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
                if (filter.collectionId != null && filter.collectionId !in item.collectionIds) return@filter false
                if (filter.contentType != null && !item.contentType.equals(filter.contentType, ignoreCase = true)) return@filter false
                if (filter.startDate != null && item.dateAdded < filter.startDate) return@filter false
                if (filter.endDate != null && item.dateAdded > filter.endDate) return@filter false

                if (terms.isEmpty()) return@filter true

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
    fun testEmptyQueryWithActiveFilters_BrowsesByFilter() {
        val now = System.currentTimeMillis()
        val items = listOf(
            createSampleItem(id = 1L, filename = "fav_cat1.png", isFavorite = true, categoryId = "cat_finance", dateAdded = now),
            createSampleItem(id = 2L, filename = "nonfav_cat1.png", isFavorite = false, categoryId = "cat_finance", dateAdded = now),
            createSampleItem(id = 3L, filename = "fav_cat2.png", isFavorite = true, categoryId = "cat_tech", dateAdded = now),
            createSampleItem(id = 4L, filename = "trashed_fav.png", isFavorite = true, categoryId = "cat_finance", isRecycled = true, dateAdded = now)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        // 1. Empty query with categoryId = "cat_finance" & onlyFavorites = true
        val matches = searchEngine.search(
            query = "",
            filters = SearchFilters(categoryId = "cat_finance", onlyFavorites = true)
        )

        assertEquals("Must match exactly 1 active favorite finance image", 1, matches.size)
        assertEquals(1L, matches.first().image.id)
        assertFalse("Recycled image must never match", matches.any { it.image.id == 4L })

        // 2. Empty query with no active filters must return emptyList()
        val emptyMatches = searchEngine.search(query = "", filters = SearchFilters())
        assertTrue("Empty query with no filters must be empty", emptyMatches.isEmpty())
    }

    @Test
    fun testMultiFilterCombinationAndRemoval() {
        val filterCriteria = FilterCriteria(
            categoryId = "cat_finance",
            collectionId = "col_saved",
            onlyFavorites = true,
            contentType = "Receipt",
            datePreset = DatePreset.LAST_7_DAYS
        )
        assertTrue("FilterCriteria must be active", filterCriteria.isActive)

        // Simulate individual filter removal
        val noCategory = filterCriteria.copy(categoryId = null)
        assertTrue(noCategory.isActive)
        assertEquals(null, noCategory.categoryId)
        assertEquals("col_saved", noCategory.collectionId)

        val noFavorites = noCategory.copy(onlyFavorites = false)
        assertFalse(noFavorites.onlyFavorites)

        // Clear all filters
        val cleared = FilterCriteria()
        assertFalse("Cleared filter must not be active", cleared.isActive)
    }

    @Test
    fun testSortingOptions_RelevanceDateAndName() {
        val now = System.currentTimeMillis()
        val oneDay = 24L * 60 * 60 * 1000

        val items = listOf(
            createSampleItem(id = 1L, filename = "zebra.png", ocrText = "tax payment", dateAdded = now - 2 * oneDay),
            createSampleItem(id = 2L, filename = "apple.png", ocrText = "payment receipt", dateAdded = now - oneDay),
            createSampleItem(id = 3L, filename = "mango.png", ocrText = "quick payment", dateAdded = now)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        // 1. Sort by RECENTLY_ADDED
        val byRecent = searchEngine.search("payment", sortOrder = SortOrder.RECENTLY_ADDED)
        assertEquals(3, byRecent.size)
        assertEquals(3L, byRecent[0].image.id) // newest dateAdded = now
        assertEquals(2L, byRecent[1].image.id)
        assertEquals(1L, byRecent[2].image.id)

        // 2. Sort by OLDEST
        val byOldest = searchEngine.search("payment", sortOrder = SortOrder.OLDEST)
        assertEquals(1L, byOldest[0].image.id) // oldest dateAdded = now - 2*oneDay
        assertEquals(3L, byOldest[2].image.id)

        // 3. Sort by NAME (A-Z)
        val byName = searchEngine.search("payment", sortOrder = SortOrder.NAME)
        assertEquals("apple.png", byName[0].image.filename)
        assertEquals("mango.png", byName[1].image.filename)
        assertEquals("zebra.png", byName[2].image.filename)
    }

    @Test
    fun testQueryRefinementGeneration() {
        val categories = listOf(
            CategoryItem(id = "cat_finance", name = "Finance", isUserCreated = false),
            CategoryItem(id = "cat_dev", name = "Development", isUserCreated = false)
        )

        val items = listOf(
            createSampleItem(
                id = 1L,
                filename = "gpay.png",
                ocrText = "UPI transaction",
                categoryId = "cat_finance",
                tags = listOf("invoice", "receipt")
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        val matches = searchEngine.search("UPI", existingCategories = categories)
        val refinements = searchEngine.getQueryRefinements("UPI", matches, categories)

        assertTrue("Should produce refinements", refinements.isNotEmpty())
        // Should suggest matching category "Finance"
        assertTrue("Must suggest Finance category", refinements.any { it.label.contains("Finance") && it.type == RefinementType.CATEGORY })
        // Should suggest related concept or tags like #invoice or #receipt
        assertTrue("Must suggest tag or concept", refinements.any { it.type == RefinementType.TAG || it.type == RefinementType.RELATED_CONCEPT })
    }

    @Test
    fun testSimilarImages_VisualSemanticAndText() {
        // Target image (payment receipt)
        val vecTarget = FloatArray(1024) { if (it < 100) 0.5f else 0.0f }
        val vecSimilar = FloatArray(1024) { if (it < 100) 0.49f else 0.0f } // High cosine similarity
        val vecDiff = FloatArray(1024) { if (it >= 500) 0.5f else 0.0f }

        val embeddings = listOf(
            Pair(1L, vecTarget),
            Pair(2L, vecSimilar),
            Pair(3L, vecDiff)
        )

        val items = listOf(
            createSampleItem(
                id = 1L,
                filename = "target_bill.png",
                ocrText = "Electricity bill payment of Rs 1500 for Consumer 987654321",
                categoryId = "cat_finance",
                topic = "Bills",
                relatedConcepts = listOf("Payment", "Utility")
            ),
            createSampleItem(
                id = 2L,
                filename = "visually_similar.png",
                ocrText = "Water utility bill",
                categoryId = "cat_finance",
                topic = "Bills",
                relatedConcepts = listOf("Payment", "Utility")
            ),
            createSampleItem(
                id = 3L,
                filename = "text_similar.png",
                ocrText = "Electricity bill payment receipt for Consumer 987654321",
                categoryId = "cat_other",
                topic = "Other"
            ),
            createSampleItem(
                id = 4L,
                filename = "unrelated.png",
                ocrText = "A sunset at the beach",
                categoryId = "cat_travel"
            )
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao(embeddings = embeddings),
            clusteringEngine = ClusteringEngine()
        )

        // 1. Detailed similar images for target (id = 1L)
        val results = searchEngine.findSimilarImagesDetailed(targetImageId = 1L, topK = 10)
        assertTrue("Must discover similar images", results.isNotEmpty())

        // Target image must NEVER be included in its own results
        assertFalse("Target image must be excluded", results.any { it.image.id == 1L })

        // Item 2 must have Visual & Semantic similarity
        val item2Result = results.find { it.image.id == 2L }
        assertNotNull("Item 2 must be found", item2Result)
        assertTrue("Item 2 must have Visual match", item2Result!!.matchTypes.contains(SimilarityType.VISUAL))
        assertTrue("Item 2 must have Semantic match", item2Result.matchTypes.contains(SimilarityType.SEMANTIC))

        // Item 3 must have Text (OCR) similarity
        val item3Result = results.find { it.image.id == 3L }
        assertNotNull("Item 3 must be found via OCR text overlap", item3Result)
        assertTrue("Item 3 must have Text match", item3Result!!.matchTypes.contains(SimilarityType.TEXT))

        // Item 4 (unrelated) must NOT be returned
        assertFalse("Unrelated image must not be matched", results.any { it.image.id == 4L })
    }

    @Test
    fun testExactAndNearDuplicateDiscovery() {
        val targetSha = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        val targetDhash = "ffff88880000ffff"
        val nearDhash = "ffff88880000fffe" // Hamming distance = 1 bit out of 64
        val differentDhash = "00007777ffff0000"

        val items = listOf(
            createSampleItem(id = 10L, filename = "original.png", sha256Hash = targetSha, dhash = targetDhash),
            createSampleItem(id = 11L, filename = "exact_copy.png", sha256Hash = targetSha, dhash = targetDhash),
            createSampleItem(id = 12L, filename = "near_copy.png", sha256Hash = "diff_sha", dhash = nearDhash),
            createSampleItem(id = 13L, filename = "different.png", sha256Hash = "diff_sha_2", dhash = differentDhash),
            createSampleItem(id = 14L, filename = "recycled_copy.png", sha256Hash = targetSha, isRecycled = true)
        )

        val searchEngine = SmartSearchEngine(
            searchDao = FakeSearchDao(items),
            imageRecordDao = FakeImageRecordDao(items),
            analysisDao = FakeAnalysisDao()
        )

        // 1. Similar search from id 10L
        val similar = searchEngine.findSimilarImagesDetailed(targetImageId = 10L)

        val exactMatch = similar.find { it.image.id == 11L }
        assertNotNull("Exact duplicate must be found", exactMatch)
        assertEquals(SimilarityType.EXACT_DUPLICATE, exactMatch!!.primaryType)
        assertEquals(1.0f, exactMatch.score, 0.001f)

        val nearMatch = similar.find { it.image.id == 12L }
        assertNotNull("Near duplicate must be found", nearMatch)
        assertTrue("Must be near duplicate", nearMatch!!.matchTypes.contains(SimilarityType.NEAR_DUPLICATE))

        // Recycled copy must NEVER appear
        assertFalse("Recycled image must be excluded", similar.any { it.image.id == 14L })

        // 2. Library-wide duplicate detection
        val libraryDuplicates = searchEngine.findLibraryDuplicates()
        assertTrue("Must find duplicate groups", libraryDuplicates.isNotEmpty())

        val exactGroup = libraryDuplicates.find { it.type == DuplicateType.EXACT }
        assertNotNull("Must find exact duplicate group", exactGroup)
        assertEquals("Canonical item must be 10L or 11L", true, exactGroup!!.canonicalItem.id == 10L || exactGroup.canonicalItem.id == 11L)
        assertEquals(1, exactGroup.duplicates.size)
    }
}
