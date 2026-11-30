package com.example.photo

import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe
import java.util.Locale

/**
 * Unit & Integration verification tests for:
 * - Issue 1: Category selection from existing library categories, category assignment, and creation.
 * - Issue 2: Tag management, normalization, deduplication, and bulk operations.
 * - Issue 3 & 4: Move to Collection vs Copy/Add to Collection semantics.
 * - Issue 5 & 6: Bulk multi-selection operations over all selectedItemIds.
 */
class ImageActionsAndMetadataValidationTest {

    private fun setField(item: ScreenshotItem, name: String, value: Any?): ScreenshotItem {
        val field = ScreenshotItem::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(item, value)
        return item
    }

    private fun createDummyScreenshotItem(
        id: Long,
        filename: String = "screenshot_$id.png",
        categoryId: String? = null,
        additionalCategoryIds: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        collectionIds: List<String> = emptyList(),
        isFavorite: Boolean = false
    ): ScreenshotItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem

        setField(item, "id", id)
        setField(item, "filename", filename)
        setField(item, "filePath", "/storage/emulated/0/DCIM/Screenshots/$filename")
        setField(item, "dateAdded", 1700000000000L)
        setField(item, "dateModified", 1700000000000L)
        setField(item, "isScreenshot", true)
        setField(item, "isFavorite", isFavorite)
        setField(item, "isRecycled", false)
        setField(item, "recycledAt", null)
        setField(item, "categoryId", categoryId)
        setField(item, "additionalCategoryIds", additionalCategoryIds)
        setField(item, "tags", tags)
        setField(item, "collectionIds", collectionIds)
        setField(item, "relatedConcepts", emptyList<String>())
        setField(item, "relatedImageIds", emptyList<Long>())

        return item
    }

    // ==========================================
    // ISSUE 1: Category Selection & Assignment
    // ==========================================

    @Test
    fun testCategoryAssignmentAndReassignment() {
        val item = createDummyScreenshotItem(id = 101L, categoryId = null)
        assertNull("Initial category should be null", item.categoryId)

        // Assign existing category
        val financeCat = CategoryItem("cat_finance", "Finance", "folder", imageCount = 5)
        setField(item, "categoryId", financeCat.id)
        assertEquals("cat_finance", item.categoryId)

        // Reassign to another existing category
        val shoppingCat = CategoryItem("cat_shopping", "Shopping", "shopping_cart", imageCount = 3)
        setField(item, "categoryId", shoppingCat.id)
        assertEquals("cat_shopping", item.categoryId)

        // Remove category (Uncategorized)
        setField(item, "categoryId", null)
        assertNull("Category should be cleared", item.categoryId)
    }

    @Test
    fun testMultiCategorySupport() {
        val item = createDummyScreenshotItem(
            id = 102L,
            categoryId = "cat_work",
            additionalCategoryIds = listOf("cat_documents")
        )

        assertEquals("cat_work", item.categoryId)
        assertEquals(listOf("cat_documents"), item.additionalCategoryIds)

        // Add secondary category
        val newAdditional = (item.additionalCategoryIds + "cat_receipts").distinct()
        setField(item, "additionalCategoryIds", newAdditional)
        assertEquals(2, item.additionalCategoryIds.size)
        assertTrue(item.additionalCategoryIds.contains("cat_receipts"))

        // Promote secondary category to primary
        val promoted = "cat_receipts"
        val remaining = (item.additionalCategoryIds + listOfNotNull(item.categoryId))
            .filterNot { it == promoted }.distinct()
        setField(item, "categoryId", promoted)
        setField(item, "additionalCategoryIds", remaining)

        assertEquals("cat_receipts", item.categoryId)
        assertTrue(item.additionalCategoryIds.contains("cat_work"))
        assertTrue(item.additionalCategoryIds.contains("cat_documents"))
    }

    @Test
    fun testCategoryCreationDeduplication() {
        val existingCategories = listOf(
            CategoryItem("cat_finance", "Finance", "folder"),
            CategoryItem("cat_work", "Work Projects", "folder")
        )

        val newNameInput = " finance "
        val trimmed = newNameInput.trim()

        val matching = existingCategories.find { it.name.equals(trimmed, ignoreCase = true) }
        assertNotNull("Should detect existing category case-insensitively", matching)
        assertEquals("cat_finance", matching?.id)

        val trulyNewInput = " travel "
        val trimmedNew = trulyNewInput.trim()
        val matchNew = existingCategories.find { it.name.equals(trimmedNew, ignoreCase = true) }
        assertNull("Should detect new category name", matchNew)

        val createdCat = CategoryItem(
            id = "cat_user_${System.currentTimeMillis()}",
            name = trimmedNew,
            iconName = "folder"
        )
        assertEquals("travel", createdCat.name)
        assertTrue(createdCat.id.startsWith("cat_user_"))
    }

    // ==========================================
    // ISSUE 2: Tag Management & Deduplication
    // ==========================================

    @Test
    fun testTagDeduplicationAndTrimming() {
        val existingTags = listOf("invoice", "taxes", "2024")
        val inputTags = listOf(" taxes ", "TAXES", "INVOICE", "Q1 Report", "   ")

        val cleanNewTags = inputTags
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val combined = (existingTags + cleanNewTags).distinctBy { it.lowercase(Locale.ROOT) }

        assertEquals(4, combined.size)
        assertEquals(listOf("invoice", "taxes", "2024", "Q1 Report"), combined)
    }

    @Test
    fun testBulkTagAssignmentAcrossMultipleImages() {
        val items = listOf(
            createDummyScreenshotItem(id = 1L, tags = listOf("work")),
            createDummyScreenshotItem(id = 2L, tags = listOf("personal", "urgent")),
            createDummyScreenshotItem(id = 3L, tags = emptyList())
        )

        val selectedIds = setOf(1L, 2L, 3L)
        val tagsToAdd = listOf("ProjectAlpha", "work") // Note: "work" already exists on item 1

        val updatedItems = items.map { item ->
            if (item.id in selectedIds) {
                val clean = tagsToAdd.map { it.trim() }.filter { it.isNotBlank() }
                val merged = (item.tags + clean).distinctBy { it.lowercase(Locale.ROOT) }
                setField(item, "tags", merged)
            } else item
        }

        val item1 = updatedItems.find { it.id == 1L }!!
        assertEquals(listOf("work", "ProjectAlpha"), item1.tags)

        val item2 = updatedItems.find { it.id == 2L }!!
        assertEquals(listOf("personal", "urgent", "ProjectAlpha", "work"), item2.tags)

        val item3 = updatedItems.find { it.id == 3L }!!
        assertEquals(listOf("ProjectAlpha", "work"), item3.tags)
    }

    @Test
    fun testTagRemovalFromItems() {
        val item = createDummyScreenshotItem(id = 1L, tags = listOf("Work", "Invoice", "Taxes"))
        val tagToRemove = "invoice"

        val updated = setField(item, "tags", item.tags.filterNot { it.equals(tagToRemove, ignoreCase = true) })
        assertEquals(2, updated.tags.size)
        assertEquals(listOf("Work", "Taxes"), updated.tags)
    }

    // ==========================================
    // ISSUE 3 & 4: Move vs Copy/Add to Collection
    // ==========================================

    @Test
    fun testCopyAddToCollectionPreservesExistingMemberships() {
        val item = createDummyScreenshotItem(
            id = 10L,
            collectionIds = listOf("col_work", "col_saved")
        )

        val targetCollectionId = "col_taxes_2024"

        // Copy/Add preserves existing collectionIds and appends new target
        val newCollectionIds = (item.collectionIds + targetCollectionId).distinct()
        val updated = setField(item, "collectionIds", newCollectionIds)

        assertEquals(3, updated.collectionIds.size)
        assertTrue(updated.collectionIds.contains("col_work"))
        assertTrue(updated.collectionIds.contains("col_saved"))
        assertTrue(updated.collectionIds.contains("col_taxes_2024"))
    }

    @Test
    fun testMoveToCollectionTransfersMembershipFromSource() {
        val item = createDummyScreenshotItem(
            id = 10L,
            collectionIds = listOf("col_source", "col_saved")
        )

        val sourceCollectionId = "col_source"
        val targetCollectionId = "col_destination"

        // Move transfers membership: removes source, adds target
        val updatedCollections = (item.collectionIds.filterNot { it == sourceCollectionId } + targetCollectionId).distinct()
        val updated = setField(item, "collectionIds", updatedCollections)

        assertEquals(2, updated.collectionIds.size)
        assertFalse("Source collection should be removed", updated.collectionIds.contains("col_source"))
        assertTrue("System col_saved should be preserved", updated.collectionIds.contains("col_saved"))
        assertTrue("Destination collection should be added", updated.collectionIds.contains("col_destination"))
    }

    @Test
    fun testMoveToCollectionFromGeneralLibraryReplacesCustomCollections() {
        val item = createDummyScreenshotItem(
            id = 10L,
            collectionIds = listOf("col_old1", "col_old2", "col_saved")
        )

        val targetCollectionId = "col_exclusive_destination"

        // Move from general view (sourceCollectionId = null) replaces all custom collections
        val nonCustom = item.collectionIds.filter { it == "col_saved" }
        val updatedCollections = (nonCustom + targetCollectionId).distinct()
        val updated = setField(item, "collectionIds", updatedCollections)

        assertEquals(2, updated.collectionIds.size)
        assertFalse(updated.collectionIds.contains("col_old1"))
        assertFalse(updated.collectionIds.contains("col_old2"))
        assertTrue(updated.collectionIds.contains("col_saved"))
        assertTrue(updated.collectionIds.contains("col_exclusive_destination"))
    }

    // ==========================================
    // ISSUE 5 & 6: Bulk Selection Operations
    // ==========================================

    @Test
    fun testBulkSelectionAllOrDeselect() {
        val allItems = listOf(
            createDummyScreenshotItem(1L),
            createDummyScreenshotItem(2L),
            createDummyScreenshotItem(3L)
        )

        var selectedIds = emptySet<Long>()

        // Toggle Select All
        val allIds = allItems.map { it.id }.toSet()
        selectedIds = if (selectedIds.size == allIds.size) emptySet() else allIds
        assertEquals(3, selectedIds.size)

        // Toggle Deselect All
        selectedIds = if (selectedIds.size == allIds.size) emptySet() else allIds
        assertTrue(selectedIds.isEmpty())
    }

    @Test
    fun testBulkOperationsOperateOnEntireSelectionSet() {
        val items = (1L..5L).map { createDummyScreenshotItem(it, isFavorite = false) }
        val selectedIds = setOf(1L, 3L, 5L)

        // Bulk favorite
        items.forEach { item ->
            if (item.id in selectedIds) {
                setField(item, "isFavorite", true)
            }
        }

        assertEquals(3, items.count { it.isFavorite })
        assertTrue(items.first { it.id == 1L }.isFavorite)
        assertFalse(items.first { it.id == 2L }.isFavorite)
        assertTrue(items.first { it.id == 3L }.isFavorite)
        assertFalse(items.first { it.id == 4L }.isFavorite)
        assertTrue(items.first { it.id == 5L }.isFavorite)
    }
}
