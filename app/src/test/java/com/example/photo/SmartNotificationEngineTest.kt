package com.example.photo

import com.example.photo.data.AutoIndexSummary
import com.example.photo.engine.service.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartNotificationEngineTest {

    @Test
    fun testFormatOrganizedSummary_SingleCategory() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 4,
            updatedCategoryCounts = mapOf("UPI" to 4)
        )
        assertEquals("4 new screenshots organized", title)
        assertEquals("4 new screenshots added to UPI", body)
    }

    @Test
    fun testFormatOrganizedSummary_MultipleCategories() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 3,
            updatedCategoryCounts = mapOf("Kotlin" to 1, "UPI" to 2)
        )
        assertEquals("3 new screenshots organized", title)
        assertEquals("Added to UPI (2) & Kotlin (1)", body)
    }

    @Test
    fun testFormatOrganizedSummary_UncategorizedFallback() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 1,
            updatedCategoryCounts = emptyMap()
        )
        assertEquals("1 new screenshot organized", title)
        assertEquals("1 new screenshot indexed and organized", body)
    }

    @Test
    fun testChannelIdsAndDeepLinkExtras() {
        assertEquals("smart_organization", NotificationHelper.CHANNEL_SMART_ORGANIZATION)
        assertEquals("new_categories", NotificationHelper.CHANNEL_NEW_CATEGORIES)
        assertEquals("app_updates", NotificationHelper.CHANNEL_APP_UPDATES)
        assertEquals("OPEN_CATEGORY_ID", NotificationHelper.EXTRA_OPEN_CATEGORY_ID)
        assertEquals("OPEN_RECENTLY_ADDED", NotificationHelper.EXTRA_OPEN_RECENTLY_ADDED)
        assertEquals("OPEN_UPDATE_DIALOG", NotificationHelper.EXTRA_OPEN_UPDATE_DIALOG)
    }

    @Test
    fun testAutoIndexSummary_HasChangesFlags() {
        val empty = AutoIndexSummary()
        assertFalse(empty.hasChanges)

        val nonEmpty = AutoIndexSummary(
            updatedCategoryCounts = mapOf("UPI" to 2),
            newlyCreatedCategories = listOf(
                com.example.photo.model.CategoryItem(
                    id = "cat_bp",
                    name = "Boarding Pass",
                    iconName = "flight",
                    imageCount = 3,
                    isNew = true
                )
            )
        )
        assertTrue(nonEmpty.hasChanges)
    }
}
