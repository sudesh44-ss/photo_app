package com.example.photo

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe

/**
 * Verifies DB v11 schema version and Duplicate/Failed status tracking in ImageEntity,
 * ScreenshotItem, and ImageRecordDao queries.
 */
class SmartCollectionsDuplicateAndFailedTest {

    private fun <T> allocateUnsafe(clazz: Class<T>): T {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as Unsafe
        @Suppress("UNCHECKED_CAST")
        return unsafe.allocateInstance(clazz) as T
    }

    private class FakeImageDao(
        dummyDb: SQLiteDatabase,
        private val items: List<ScreenshotItem>
    ) : ImageRecordDao(dummyDb) {
        override fun getAllActiveImages(): List<ScreenshotItem> =
            items.filter { !it.isRecycled && !it.isHidden }
    }

    private fun fakeItem(
        id: Long,
        dateAdded: Long,
        isDuplicate: Boolean = false,
        isFailed: Boolean = false,
        isRecycled: Boolean = false,
        isHidden: Boolean = false
    ): ScreenshotItem {
        val item = allocateUnsafe(ScreenshotItem::class.java)
        fun setField(name: String, value: Any?) {
            ScreenshotItem::class.java.getDeclaredField(name).apply { isAccessible = true }.set(item, value)
        }
        setField("id", id)
        setField("filePath", "/storage/emulated/0/Pictures/Screenshots/s_$id.png")
        setField("filename", "s_$id.png")
        setField("dateAdded", dateAdded)
        setField("dateModified", dateAdded)
        setField("isScreenshot", true)
        setField("isDuplicate", isDuplicate)
        setField("isFailed", isFailed)
        setField("isRecycled", isRecycled)
        setField("isHidden", isHidden)
        setField("additionalCategoryIds", emptyList<String>())
        setField("tags", emptyList<String>())
        setField("collectionIds", emptyList<String>())
        setField("relatedConcepts", emptyList<String>())
        setField("uncertaintyReasons", emptyList<String>())
        setField("relatedImageIds", emptyList<Long>())
        return item
    }

    @Test
    fun testDatabaseVersionAndEntityFlags() {
        assertTrue("Database version must be >= 11 for duplicate/failed tracking", PhotoDatabaseHelper.DATABASE_VERSION >= 11)

        val defaultEntity = ImageEntity(
            id = 1L,
            uriString = "content://media/external/images/media/1",
            filePath = "/tmp/1.png",
            filename = "1.png",
            mimeType = "image/png",
            sizeBytes = 1024L,
            width = 100,
            height = 200,
            dateAdded = 1000L,
            dateModified = 1000L
        )
        assertFalse(defaultEntity.isDuplicate)
        assertFalse(defaultEntity.isFailed)

        val flaggedEntity = defaultEntity.copy(isDuplicate = true, isFailed = true)
        assertTrue(flaggedEntity.isDuplicate)
        assertTrue(flaggedEntity.isFailed)
    }

    @Test
    fun testDuplicateAndFailedDaoQueriesExcludeRecycledAndHiddenAndSortNewestFirst() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val items = listOf(
            fakeItem(id = 1L, dateAdded = 100L, isDuplicate = true),
            fakeItem(id = 2L, dateAdded = 300L, isDuplicate = true),
            fakeItem(id = 3L, dateAdded = 400L, isDuplicate = true, isRecycled = true),
            fakeItem(id = 4L, dateAdded = 500L, isDuplicate = true, isHidden = true),
            fakeItem(id = 5L, dateAdded = 200L, isFailed = true),
            fakeItem(id = 6L, dateAdded = 600L, isFailed = true),
            fakeItem(id = 7L, dateAdded = 700L, isFailed = true, isRecycled = true)
        )
        val dao = FakeImageDao(dummyDb, items)

        assertEquals(2, dao.getDuplicateCount())
        assertEquals(listOf(2L, 1L), dao.getDuplicateImages().map { it.id })

        assertEquals(2, dao.getFailedCount())
        assertEquals(listOf(6L, 5L), dao.getFailedImages().map { it.id })
    }
}
