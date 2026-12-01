package com.example.photo

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import com.example.photo.data.MediaRepository
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.ExistingImageMeta
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import sun.misc.Unsafe
import java.io.File

/**
 * Verifies the persistent write-once thumbnail cache (`filesDir/persistent_thumbs`),
 * modification signature validation (`cachedSourceModified` + `cachedSourceSize`),
 * and Recycle Bin lifecycle cleanup rules.
 */
class PersistentThumbnailAndDeltaSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun <T> allocateUnsafe(clazz: Class<T>): T {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as Unsafe
        @Suppress("UNCHECKED_CAST")
        return unsafe.allocateInstance(clazz) as T
    }

    private fun createTempContext(): Context {
        val filesRoot = tempFolder.newFolder("files")
        val cacheRoot = tempFolder.newFolder("cache")
        val app = allocateUnsafe(Application::class.java)
        return object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = filesRoot
            override fun getCacheDir(): File = cacheRoot
        }
    }

    private class InMemoryImageRecordDao(dummyDb: SQLiteDatabase) : ImageRecordDao(dummyDb) {
        val recycledIds = mutableSetOf<Long>()
        val permanentlyDeletedIds = mutableSetOf<Long>()

        override fun getAllActiveImages(): List<ScreenshotItem> = emptyList()
        override fun getAllRecycledImages(): List<ScreenshotItem> = emptyList()
        override fun getAllHiddenImages(): List<ScreenshotItem> = emptyList()

        override fun moveToRecycleBin(ids: Set<Long>) {
            recycledIds.addAll(ids)
        }

        override fun restoreFromRecycleBin(ids: Set<Long>) {
            recycledIds.removeAll(ids)
        }

        override fun getRecycledExistingIds(): Set<Long> = recycledIds.toSet()

        override fun permanentlyDelete(ids: Set<Long>) {
            recycledIds.removeAll(ids)
            permanentlyDeletedIds.addAll(ids)
        }

        override fun emptyRecycleBin() {
            permanentlyDeletedIds.addAll(recycledIds)
            recycledIds.clear()
        }
    }

    private fun createTestRepository(context: Context, imageDao: ImageRecordDao): MediaRepository {
        val repo = allocateUnsafe(MediaRepository::class.java)
        fun setField(name: String, value: Any?) {
            MediaRepository::class.java.getDeclaredField(name).apply { isAccessible = true }.set(repo, value)
        }
        val itemsFlow = MutableStateFlow(emptyList<ScreenshotItem>())
        val hiddenItemsFlow = MutableStateFlow(emptyList<ScreenshotItem>())
        val recycledItemsFlow = MutableStateFlow(emptyList<ScreenshotItem>())
        val categoriesFlow = MutableStateFlow(emptyList<CategoryItem>())
        val hiddenCategoriesFlow = MutableStateFlow(emptyList<CategoryItem>())
        val collectionsFlow = MutableStateFlow(emptyList<CollectionItem>())
        val hiddenCollectionsFlow = MutableStateFlow(emptyList<CollectionItem>())

        setField("context", context)
        setField("testImageRecordDao", imageDao)
        setField("_items", itemsFlow)
        setField("items", itemsFlow.asStateFlow())
        setField("_hiddenItems", hiddenItemsFlow)
        setField("hiddenItems", hiddenItemsFlow.asStateFlow())
        setField("_recycledItems", recycledItemsFlow)
        setField("recycledItems", recycledItemsFlow.asStateFlow())
        setField("_categories", categoriesFlow)
        setField("categories", categoriesFlow.asStateFlow())
        setField("_hiddenCategories", hiddenCategoriesFlow)
        setField("hiddenCategories", hiddenCategoriesFlow.asStateFlow())
        val allTagsFlow = MutableStateFlow(emptyList<String>())
        setField("_allTagsCache", mutableSetOf<String>())
        setField("_allExistingTags", allTagsFlow)
        setField("allExistingTags", allTagsFlow.asStateFlow())
        setField("_collections", collectionsFlow)
        setField("collections", collectionsFlow.asStateFlow())
        setField("_hiddenCollections", hiddenCollectionsFlow)
        setField("hiddenCollections", hiddenCollectionsFlow.asStateFlow())
        return repo
    }

    @Test
    fun testDatabaseSchemaAndPersistentDirConfiguration() {
        assertTrue("Database version must be >= 10", PhotoDatabaseHelper.DATABASE_VERSION >= 10)
        assertEquals("persistent_thumbs", ThumbnailCacheManager.PERSISTENT_THUMB_DIR)

        val ctx = createTempContext()
        val manager = ThumbnailCacheManager(ctx)
        val thumbFile = manager.getThumbnailFile(id = 42L, isHidden = false)

        assertTrue(
            "Thumbnails must be stored under filesDir/persistent_thumbs",
            thumbFile.absolutePath.contains("files${File.separator}persistent_thumbs${File.separator}42.webp")
        )
        assertFalse(
            "Public persistent thumbnails must NOT be stored in cacheDir",
            thumbFile.absolutePath.startsWith(ctx.cacheDir.absolutePath)
        )
    }

    @Test
    fun testImageEntityAndMetaPersistSignatureFields() {
        val entity = ImageEntity(
            id = 99L,
            uriString = "content://media/external/images/media/99",
            filePath = "/storage/emulated/0/Pictures/Screenshots/s99.png",
            filename = "s99.png",
            mimeType = "image/png",
            sizeBytes = 204800L,
            width = 1080,
            height = 2400,
            dateAdded = 1700000000000L,
            dateModified = 1700000005000L,
            thumbnailPath = "/data/user/0/com.example.photo/files/persistent_thumbs/99.webp",
            cachedSourceModified = 1700000005000L,
            cachedSourceSize = 204800L
        )
        assertEquals("/data/user/0/com.example.photo/files/persistent_thumbs/99.webp", entity.thumbnailPath)
        assertEquals(1700000005000L, entity.cachedSourceModified)
        assertEquals(204800L, entity.cachedSourceSize)

        val meta = ExistingImageMeta(
            id = 99L,
            uriString = entity.uriString,
            dateModified = entity.dateModified,
            sizeBytes = entity.sizeBytes,
            dhash = "abcd",
            isHidden = false,
            isRecycled = false,
            status = "ANALYZED",
            analysisTimestamp = 1700000009000L,
            thumbnailPath = entity.thumbnailPath,
            cachedSourceModified = entity.cachedSourceModified,
            cachedSourceSize = entity.cachedSourceSize
        )
        assertEquals(entity.thumbnailPath, meta.thumbnailPath)
        assertEquals(entity.cachedSourceModified, meta.cachedSourceModified)
        assertEquals(entity.cachedSourceSize, meta.cachedSourceSize)
    }

    @Test
    fun testWriteOnceGuardSkipsUnmodifiedAndInvalidatesOnModification() = runBlocking {
        val ctx = createTempContext()
        val manager = ThumbnailCacheManager(ctx)
        val thumbFile = manager.getThumbnailFile(id = 77L, isHidden = false)
        thumbFile.writeBytes(byteArrayOf(1, 2, 3, 4))

        // Unmodified source signature -> valid & returns immediately without regenerating
        assertTrue(
            ThumbnailCacheManager.isThumbnailValidForSignature(
                thumbFile = thumbFile,
                cachedSourceModified = 1000L,
                cachedSourceSize = 5000L,
                currentModified = 1000L,
                currentSize = 5000L
            )
        )
        val resolvedPath = manager.ensureThumbnail(
            id = 77L,
            uri = null,
            filePath = null, // Proves ensureThumbnail returned early without attempting decode
            isHidden = false,
            cachedSourceModified = 1000L,
            cachedSourceSize = 5000L,
            currentModified = 1000L,
            currentSize = 5000L
        )
        assertEquals(thumbFile.absolutePath, resolvedPath)

        // Modified DATE_MODIFIED (e.g., cropped/edited externally) -> invalidated
        assertFalse(
            ThumbnailCacheManager.isThumbnailValidForSignature(
                thumbFile = thumbFile,
                cachedSourceModified = 1000L,
                cachedSourceSize = 5000L,
                currentModified = 2000L,
                currentSize = 5000L
            )
        )

        // Modified SIZE -> invalidated
        assertFalse(
            ThumbnailCacheManager.isThumbnailValidForSignature(
                thumbFile = thumbFile,
                cachedSourceModified = 1000L,
                cachedSourceSize = 5000L,
                currentModified = 1000L,
                currentSize = 4200L
            )
        )
    }

    @Test
    fun testRecycleBinPreservesThumbnailUntilPermanentDelete() {
        ThumbnailCacheManager.resetForTest()
        try {
            val ctx = createTempContext()
            val thumbManager = ThumbnailCacheManager.getInstance(ctx)
            val thumb1 = thumbManager.getThumbnailFile(id = 101L, isHidden = false).apply { writeBytes(byteArrayOf(9, 8, 7)) }
            val thumb2 = thumbManager.getThumbnailFile(id = 102L, isHidden = false).apply { writeBytes(byteArrayOf(6, 5, 4)) }

            val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
            val dao = InMemoryImageRecordDao(dummyDb)
            val repo = createTestRepository(ctx, dao)

            // Move to Recycle Bin -> cached thumbnails MUST remain intact on disk
            repo.moveToRecycleBin(setOf(101L, 102L))
            assertTrue("Thumbnail 101 must remain intact in Recycle Bin", thumb1.exists())
            assertTrue("Thumbnail 102 must remain intact in Recycle Bin", thumb2.exists())

            // Restore 101 -> thumbnail still intact
            repo.restoreFromRecycleBin(setOf(101L))
            assertTrue("Restored thumbnail 101 must remain intact", thumb1.exists())

            // Permanently delete 101 -> thumbnail deleted from disk
            repo.permanentlyDelete(setOf(101L))
            assertFalse("Permanently deleted thumbnail 101 must be removed from disk", thumb1.exists())
            assertTrue("Thumbnail 102 in Recycle Bin must still remain intact", thumb2.exists())

            // Empty Recycle Bin -> remaining recycled thumbnail 102 deleted from disk
            repo.emptyRecycleBin()
            assertFalse("Emptying Recycle Bin must remove thumbnail 102 from disk", thumb2.exists())
        } finally {
            ThumbnailCacheManager.resetForTest()
        }
    }
}
