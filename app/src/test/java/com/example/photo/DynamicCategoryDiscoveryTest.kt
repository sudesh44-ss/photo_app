package com.example.photo

import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.discovery.DynamicCategoryDiscoveryEngine
import com.example.photo.engine.intelligence.ConceptTaxonomy
import com.example.photo.model.CategoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive Phase 3 unit tests covering:
 * - Dynamic category discovery from real recurring themes
 * - Concept normalization & deduplication
 * - Existing category matching before creation
 * - Protection of user-created categories
 * - Multi-category assignment (primary & secondary)
 * - Thresholding & overcategorization controls
 * - Idempotency across repeated scans
 * - Incremental discovery
 */
class DynamicCategoryDiscoveryTest {

    private fun createDecision(
        imageId: Long,
        category: String,
        topic: String,
        confidence: Float,
        secondary: List<String> = emptyList(),
        tags: List<String> = emptyList()
    ): ClassificationDecision {
        return ClassificationDecision(
            imageId = imageId,
            primaryCategory = category,
            secondaryCategories = secondary,
            mainTopic = topic,
            subtopic = null,
            contentType = "Screenshot",
            purpose = "Reference",
            tags = tags,
            confidence = confidence,
            needsReview = false,
            evidenceList = emptyList(),
            summary = "Summary for $imageId: $category - $topic"
        )
    }

    @Test
    fun testConceptNormalizationAndDeduplication() {
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("upi"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("upi payment"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("upi transaction"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("gpay"))
        assertEquals("UPI", ConceptTaxonomy.normalizeConceptName("phonepe"))
        assertEquals("Android Development", ConceptTaxonomy.normalizeConceptName("kotlin"))
        assertEquals("Android Development", ConceptTaxonomy.normalizeConceptName("kotlin compose"))
        assertEquals("Android Development", ConceptTaxonomy.normalizeConceptName("jetpack compose"))
        assertEquals("Errors & Exceptions", ConceptTaxonomy.normalizeConceptName("nullpointerexception"))
        assertEquals("Terminal & CLI", ConceptTaxonomy.normalizeConceptName("powershell"))
    }

    @Test
    fun testTaxonomyRelationships() {
        assertTrue("UPI and Payment should be related", ConceptTaxonomy.areRelated("UPI", "Payment"))
        assertTrue("UPI and Finance should be related", ConceptTaxonomy.areRelated("UPI", "Finance"))
        assertTrue("Android Development and Development should be related", ConceptTaxonomy.areRelated("Android Development", "Development"))
        assertFalse("Finance and Travel should NOT be related", ConceptTaxonomy.areRelated("Finance", "Travel"))
        assertFalse("Development and Shopping should NOT be related", ConceptTaxonomy.areRelated("Development", "Shopping"))
    }

    @Test
    fun testMatchingBeforeCreation_ExistingCategoryReused() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        val existingCategories = listOf(
            CategoryItem(
                id = "cat_finance",
                name = "Finance",
                iconName = "account_balance_wallet",
                colorHex = "#4285F4",
                isUserCreated = false
            )
        )

        // Incoming UPI items - should match existing "Finance" category rather than creating duplicate
        val upiDecisions = listOf(
            createDecision(1L, "UPI", "GPay Payment", 0.92f),
            createDecision(2L, "Payment", "PhonePe Transfer", 0.88f),
            createDecision(3L, "UPI", "Paytm Bill", 0.85f)
        )

        val result = discoveryEngine.discoverCategories(upiDecisions, existingCategories)

        // No new category should be created because existing "Finance" absorbed them
        assertTrue("Existing Finance category should be retained", result.discoveredCategories.any { it.name == "Finance" })
        assertFalse("Should not create redundant UPI category when Finance exists", result.promotedCandidateNames.contains("UPI"))
        assertEquals("All items should be assigned, 0 unsorted", 0, result.pendingUnsortedCount)

        // Verify image assignments
        val assignedCategories = result.assignments.map { it.categoryId }.toSet()
        assertTrue("Items should be assigned to cat_finance", assignedCategories.contains("cat_finance"))
    }

    @Test
    fun testUserCreatedCategoryProtection() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        val userCat = CategoryItem(
            id = "cat_user_receipts",
            name = "Personal Receipts",
            iconName = "receipt",
            colorHex = "#34A853",
            isUserCreated = true,
            createdAt = 12345L,
            updatedAt = 12345L
        )

        val decisions = listOf(
            createDecision(10L, "Finance", "Invoice", 0.85f),
            createDecision(11L, "Finance", "Bank Slip", 0.90f),
            createDecision(12L, "Finance", "Statement", 0.88f)
        )

        val result = discoveryEngine.discoverCategories(decisions, listOf(userCat))

        // User-created category must remain untouched
        val preservedUserCat = result.discoveredCategories.find { it.id == "cat_user_receipts" }
        assertNotNull("User category must exist", preservedUserCat)
        assertTrue("isUserCreated must remain true", preservedUserCat!!.isUserCreated)
        assertEquals("Personal Receipts", preservedUserCat.name)
        assertEquals(12345L, preservedUserCat.createdAt)

        // "Finance" must emerge as AI category
        val aiCat = result.discoveredCategories.find { it.name.equals("Finance", ignoreCase = true) }
        assertNotNull("Finance must emerge", aiCat)
        assertFalse("AI category must not be marked user-created", aiCat!!.isUserCreated)
    }

    @Test
    fun testCategoryGenesisRequiresThreshold() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        // 2 items for "Study Notes" (below minItemsForCategory = 3)
        // 3 items for "Android Development" (meets minItemsForCategory = 3)
        val decisions = listOf(
            createDecision(101L, "Study Notes", "Costing Lecture", 0.85f),
            createDecision(102L, "Study Notes", "Economics Chapter 4", 0.80f),
            createDecision(201L, "Android Development", "Compose UI", 0.95f),
            createDecision(202L, "Android Development", "ViewModel", 0.90f),
            createDecision(203L, "Android Development", "Room DB", 0.92f)
        )

        val result = discoveryEngine.discoverCategories(decisions)

        // Android Development must emerge
        assertTrue("Android Development must emerge", result.promotedCandidateNames.any { it.contains("Android") })
        // Study Notes must NOT emerge because only 2 items
        assertFalse("Study Notes should NOT emerge with only 2 items", result.promotedCandidateNames.contains("Study Notes"))
        assertEquals("2 items for Study Notes remain pending/unsorted", 2, result.pendingUnsortedCount)
    }

    @Test
    fun testOvercategorizationControls_GenericStopwordsRejected() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        val genericDecisions = listOf(
            createDecision(1L, "Unsorted", "Random", 0.90f),
            createDecision(2L, "Screenshot", "Screen capture", 0.85f),
            createDecision(3L, "Image", "Misc image", 0.80f),
            createDecision(4L, "Misc", "Other item", 0.75f)
        )

        val result = discoveryEngine.discoverCategories(genericDecisions)
        assertTrue("No categories should emerge from generic stopwords", result.promotedCandidateNames.isEmpty())
        assertTrue("No categories in discovered list", result.discoveredCategories.isEmpty())
        assertEquals(4, result.pendingUnsortedCount)
    }

    @Test
    fun testMultiCategoryAssignment_PrimaryAndSecondary() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 2,
            minCoherenceScore = 0.60f
        )

        val existingCategories = listOf(
            CategoryItem(id = "cat_dev", name = "Development", iconName = "code", isUserCreated = false),
            CategoryItem(id = "cat_edu", name = "Education", iconName = "school", isUserCreated = false)
        )

        // Item with primary "Development" and secondary "Education"
        val decision = createDecision(
            imageId = 42L,
            category = "Development",
            topic = "Kotlin Tutorial",
            confidence = 0.90f,
            secondary = listOf("Education")
        )

        val result = discoveryEngine.discoverCategories(listOf(decision), existingCategories)

        val primaryAssignment = result.assignments.find { it.imageId == 42L && it.isPrimary }
        assertNotNull("Must have a primary assignment", primaryAssignment)
        assertEquals("cat_dev", primaryAssignment!!.categoryId)

        val secondaryAssignment = result.assignments.find { it.imageId == 42L && !it.isPrimary }
        assertNotNull("Must have a secondary assignment for Education", secondaryAssignment)
        assertEquals("cat_edu", secondaryAssignment!!.categoryId)
        assertTrue("Secondary confidence should be weighted properly", secondaryAssignment.confidence > 0.70f)
    }

    @Test
    fun testRepeatedScansAreIdempotent() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        val decisions = listOf(
            createDecision(1L, "Gaming", "Level 5", 0.85f),
            createDecision(2L, "Gaming", "Leaderboard", 0.90f),
            createDecision(3L, "Gaming", "Inventory", 0.88f)
        )

        // Scan 1
        val result1 = discoveryEngine.discoverCategories(decisions)
        assertEquals(1, result1.promotedCandidateNames.size)
        assertEquals("Gaming", result1.promotedCandidateNames.first())
        val catId = result1.discoveredCategories.first().id

        // Scan 2 with existing categories from Scan 1
        val result2 = discoveryEngine.discoverCategories(decisions, result1.discoveredCategories)
        assertEquals("Repeated scan must NOT promote Gaming a second time", 0, result2.promotedCandidateNames.size)
        assertEquals("Still exactly 1 category active", 1, result2.discoveredCategories.size)
        assertEquals("Category ID must be identical", catId, result2.discoveredCategories.first().id)
        assertEquals(3, result2.assignments.size)
    }

    @Test
    fun testIncrementalDiscovery() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine(
            categoryDao = null,
            minItemsForCategory = 3,
            minCoherenceScore = 0.60f
        )

        // Batch 1: 3 Finance items
        val batch1 = listOf(
            createDecision(1L, "Finance", "UPI", 0.90f),
            createDecision(2L, "Finance", "Bank", 0.85f),
            createDecision(3L, "Finance", "Card", 0.88f)
        )
        val result1 = discoveryEngine.discoverCategories(batch1)
        assertEquals(1, result1.promotedCandidateNames.size)
        assertTrue(result1.promotedCandidateNames.contains("Finance"))

        // Batch 2: 1 new Finance item + 3 new Travel items
        val batch2 = listOf(
            createDecision(4L, "Finance", "UPI Transfer", 0.95f),
            createDecision(10L, "Travel", "Flight Ticket", 0.92f),
            createDecision(11L, "Travel", "Hotel Booking", 0.89f),
            createDecision(12L, "Travel", "Boarding Pass", 0.91f)
        )
        val result2 = discoveryEngine.discoverCategories(batch2, result1.discoveredCategories)

        // Only "Travel" should be newly promoted; Finance should be reused
        assertEquals(1, result2.promotedCandidateNames.size)
        assertEquals("Travel", result2.promotedCandidateNames.first())
        assertEquals(2, result2.discoveredCategories.size)

        // Item 4 should be assigned to the existing Finance category
        val item4Assignment = result2.assignments.find { it.imageId == 4L }
        assertNotNull(item4Assignment)
        val financeCat = result2.discoveredCategories.find { it.name == "Finance" }
        assertEquals(financeCat!!.id, item4Assignment!!.categoryId)
    }

    @Test
    fun testEmptyLibraryProducesZeroCategories() {
        val discoveryEngine = DynamicCategoryDiscoveryEngine()
        val result = discoveryEngine.discoverCategories(emptyList())
        assertTrue(result.discoveredCategories.isEmpty())
        assertTrue(result.promotedCandidateNames.isEmpty())
        assertEquals(0, result.pendingUnsortedCount)
    }
}
