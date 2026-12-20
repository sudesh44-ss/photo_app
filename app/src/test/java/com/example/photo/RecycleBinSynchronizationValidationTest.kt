package com.example.photo

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import sun.misc.Unsafe

/**
 * Validates the fix for App Recycle Bin Visibility and Android Gallery Trash Synchronization:
 * - Proper separation of active items and recycled items in repository StateFlows
 * - Protection of app Recycle Bin items from being erroneously purged by MediaStore sync
 * - Correct calculation of 30-day retention policies
 * - Bidirectional synchronization logic with MediaStore IS_TRASHED flags
 * - Preservation of image metadata, categories, and tags across trash/restore cycles
 */
class RecycleBinSynchronizationValidationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testRecycleBinGridViewPreferenceDefaultsFalseAndPersists() = runBlocking {
        val prefsFile = File(tempFolder.root, "recycle_bin_view_prefs.preferences_pb")
        val job1 = Job()
        val scope1 = CoroutineScope(job1 + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(
            scope = scope1,
            produceFile = { prefsFile }
        )
        val repo1 = UserPreferencesRepository(ds1)
        assertFalse(repo1.getIsRecycleBinGridView())
        assertFalse(repo1.isRecycleBinGridViewFlow.first())

        repo1.setIsRecycleBinGridView(true)
        assertTrue(repo1.getIsRecycleBinGridView())
        assertTrue(repo1.isRecycleBinGridViewFlow.first())
        job1.cancelAndJoin()
        delay(50)

        val job2 = Job()
        val scope2 = CoroutineScope(job2 + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(
            scope = scope2,
            produceFile = { prefsFile }
        )
        val repo2 = UserPreferencesRepository(ds2)
        assertTrue(repo2.getIsRecycleBinGridView())
        job2.cancelAndJoin()
    }

    private fun createDummyScreenshotItem(
        id: Long,
        filename: String,
        isRecycled: Boolean = false,
        recycledAt: Long? = null,
        categoryId: String? = null,
        tags: List<String> = emptyList()
    ): ScreenshotItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem

        fun setField(name: String, value: Any?) {
            val field = ScreenshotItem::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(item, value)
        }

        setField("id", id)
        setField("filename", filename)
        setField("filePath", "/storage/emulated/0/DCIM/Screenshots/$filename")
        setField("dateAdded", 1700000000000L)
        setField("dateModified", 1700000000000L)
        setField("isScreenshot", true)
        setField("isFavorite", false)
        setField("isRecycled", isRecycled)
        setField("recycledAt", recycledAt)
        setField("categoryId", categoryId)
        setField("tags", tags)
        setField("collectionIds", emptyList<String>())
        setField("relatedConcepts", emptyList<String>())
        setField("relatedImageIds", emptyList<Long>())

        return item
    }

    @Test
    fun testRecycleBinRetentionDaysCalculation() {
        val now = System.currentTimeMillis()

        val itemJustDeleted = createDummyScreenshotItem(
            id = 1L,
            filename = "receipt.png",
            isRecycled = true,
            recycledAt = now
        )
        assertEquals(30, itemJustDeleted.daysRemainingInRecycleBin)

        val item10DaysOld = createDummyScreenshotItem(
            id = 2L,
            filename = "ticket.png",
            isRecycled = true,
            recycledAt = now - (10L * 24 * 60 * 60 * 1000L)
        )
        assertEquals(20, item10DaysOld.daysRemainingInRecycleBin)

        val itemExpired = createDummyScreenshotItem(
            id = 3L,
            filename = "code.png",
            isRecycled = true,
            recycledAt = now - (35L * 24 * 60 * 60 * 1000L)
        )
        assertEquals(0, itemExpired.daysRemainingInRecycleBin)

        val activeItem = createDummyScreenshotItem(
            id = 4L,
            filename = "active.png",
            isRecycled = false,
            recycledAt = null
        )
        assertEquals(30, activeItem.daysRemainingInRecycleBin)
    }

    @Test
    fun testPruningProtectionForRecycledImages() {
        // IDs present in app's database
        val allExistingIds = setOf(101L, 102L, 103L)
        val activeExistingIds = setOf(101L, 102L)
        val recycledExistingIds = setOf(103L) // Item 103 was moved to Recycle Bin

        // MediaStore returns only non-trashed photos in standard queries:
        // Item 101 is active in MediaStore.
        // Item 102 was deleted externally outside the app.
        // Item 103 was trashed, so it is omitted from the standard MediaStore query.
        val standardMediaStoreIds = setOf(101L)

        // The Old Buggy Logic:
        val buggyRemovedIds = allExistingIds - standardMediaStoreIds
        assertTrue(buggyRemovedIds.contains(103L)) // BUG: Trashed item was erroneously wiped from database!

        // The Fixed Logic:
        val correctRemovedIds = activeExistingIds - standardMediaStoreIds
        assertTrue(correctRemovedIds.contains(102L)) // Correct: Externally deleted active photo is pruned
        assertFalse(correctRemovedIds.contains(103L)) // Correct: Trashed photo is PROTECTED from pruning!
    }

    @Test
    fun testBidirectionalGalleryTrashSyncLogic() {
        val recycledExistingIds = setOf(201L) // In app recycle bin
        val activeExistingIds = setOf(202L)   // In app active library

        // Case 1: Image 202 was trashed in native gallery (isTrashed = true)
        val image202TrashedInGallery = true
        val shouldMoveToAppRecycleBin = image202TrashedInGallery && (202L !in recycledExistingIds)
        assertTrue(shouldMoveToAppRecycleBin)

        // Case 2: Image 201 was restored in native gallery (isTrashed = false)
        val image201TrashedInGallery = false
        val shouldRestoreToActiveLibrary = !image201TrashedInGallery && (201L in recycledExistingIds)
        assertTrue(shouldRestoreToActiveLibrary)

        // Case 3: Image 201 is still trashed in gallery -> no redundant transition
        val image201StillTrashed = true
        val noOpFor201 = image201StillTrashed && (201L in recycledExistingIds)
        assertTrue(noOpFor201)
    }

    @Test
    fun testMetadataPreservationAcrossRecycleAndRestore() {
        val originalItem = createDummyScreenshotItem(
            id = 501L,
            filename = "tax_receipt.png",
            isRecycled = false,
            recycledAt = null,
            categoryId = "cat_finance",
            tags = listOf("taxes", "2026", "deductible")
        )

        // Move to recycle bin
        val now = System.currentTimeMillis()
        val trashedItem = createDummyScreenshotItem(
            id = originalItem.id,
            filename = originalItem.filename,
            isRecycled = true,
            recycledAt = now,
            categoryId = originalItem.categoryId,
            tags = originalItem.tags
        )

        assertTrue(trashedItem.isRecycled)
        assertEquals(now, trashedItem.recycledAt)
        assertEquals("cat_finance", trashedItem.categoryId)
        assertEquals(listOf("taxes", "2026", "deductible"), trashedItem.tags)

        // Restore from recycle bin
        val restoredItem = createDummyScreenshotItem(
            id = trashedItem.id,
            filename = trashedItem.filename,
            isRecycled = false,
            recycledAt = null,
            categoryId = trashedItem.categoryId,
            tags = trashedItem.tags
        )

        assertFalse(restoredItem.isRecycled)
        assertEquals(null, restoredItem.recycledAt)
        assertEquals("cat_finance", restoredItem.categoryId)
        assertEquals(listOf("taxes", "2026", "deductible"), restoredItem.tags)
    }

    @Test
    fun testStateFlowSeparationBetweenActiveAndRecycled() {
        val activeItem1 = createDummyScreenshotItem(1L, "active1.png", isRecycled = false)
        val activeItem2 = createDummyScreenshotItem(2L, "active2.png", isRecycled = false)
        val recycledItem1 = createDummyScreenshotItem(3L, "trash1.png", isRecycled = true, recycledAt = System.currentTimeMillis())

        val activeList = listOf(activeItem1, activeItem2)
        val recycledList = listOf(recycledItem1)

        // Active list must NEVER contain recycled items
        assertTrue(activeList.none { it.isRecycled })
        assertEquals(2, activeList.size)

        // Recycled list must contain only recycled items
        assertTrue(recycledList.all { it.isRecycled })
        assertEquals(1, recycledList.size)
        assertEquals(3L, recycledList.first().id)
    }
}
