package com.example.photo

import android.net.Uri
import com.example.photo.model.AnalysisStatusFilter
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAndStateTest {

    @Test
    fun testThemeModes() {
        val modes = ThemeMode.values()
        assertEquals(4, modes.size)
        assertTrue(modes.contains(ThemeMode.SYSTEM))
        assertTrue(modes.contains(ThemeMode.LIGHT))
        assertTrue(modes.contains(ThemeMode.DARK))
        assertTrue(modes.contains(ThemeMode.AMOLED))
        assertEquals("AMOLED Black", ThemeMode.AMOLED.displayName)
    }

    @Test
    fun testFilterCriteriaActive() {
        val defaultFilter = FilterCriteria()
        assertFalse(defaultFilter.isActive)

        val favoritesFilter = FilterCriteria(onlyFavorites = true)
        assertTrue(favoritesFilter.isActive)

        val categoryFilter = FilterCriteria(categoryId = "cat_123")
        assertTrue(categoryFilter.isActive)

        val collectionFilter = FilterCriteria(collectionId = "col_456")
        assertTrue(collectionFilter.isActive)

        val statusFilter = FilterCriteria(analysisStatus = AnalysisStatusFilter.NEEDS_REVIEW)
        assertTrue(statusFilter.isActive)
    }

    @Test
    fun testScanProgressFraction() {
        val initialProgress = ScanProgressInfo()
        assertEquals(0f, initialProgress.progressFraction, 0.001f)

        val runningProgress = ScanProgressInfo(
            state = ScanState.RUNNING,
            totalDiscovered = 100,
            imagesProcessed = 45
        )
        assertEquals(0.45f, runningProgress.progressFraction, 0.001f)

        val completeProgress = ScanProgressInfo(
            state = ScanState.COMPLETED,
            totalDiscovered = 100,
            imagesProcessed = 100
        )
        assertEquals(1.0f, completeProgress.progressFraction, 0.001f)
    }

    @Test
    fun testSortOrderValues() {
        val orders = SortOrder.values()
        assertEquals(5, orders.size)
        assertTrue(orders.contains(SortOrder.RECENTLY_ADDED))
        assertTrue(orders.contains(SortOrder.OLDEST))
        assertTrue(orders.contains(SortOrder.NAME))
        assertTrue(orders.contains(SortOrder.RELEVANCE))
        assertTrue(orders.contains(SortOrder.RECENTLY_ANALYZED))
    }

    @Test
    fun testCategoryItemModel() {
        val category = CategoryItem(
            id = "cat_1",
            name = "Invoices",
            imageCount = 12
        )
        assertEquals("Invoices", category.name)
        assertEquals(12, category.imageCount)
        assertFalse(category.isHidden)
        assertNull(category.parentId)
    }

    @Test
    fun testCollectionItemModel() {
        val autoCol = CollectionItem(
            id = "col_fav",
            name = "Favorites",
            isAuto = true,
            isFavoriteCollection = true
        )
        assertTrue(autoCol.isAuto)
        assertTrue(autoCol.isFavoriteCollection)
        assertFalse(autoCol.isSavedCollection)

        val userCol = CollectionItem(
            id = "col_project",
            name = "Project Receipts",
            description = "Expense receipts",
            isAuto = false
        )
        assertFalse(userCol.isAuto)
        assertEquals("Project Receipts", userCol.name)
        assertEquals("Expense receipts", userCol.description)
    }
}
