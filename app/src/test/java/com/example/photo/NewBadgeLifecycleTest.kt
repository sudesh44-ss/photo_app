package com.example.photo

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import com.example.photo.data.MediaRepository
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.CategoryDao
import com.example.photo.engine.db.dao.CollectionDao
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe

/**
 * Verifies the one-way persistent "New" badge latch lifecycle for categories and collections:
 * - Default isNew = false; never derived dynamically from itemCount < 5 or createdAt.
 * - Folder creation sets isNew = true and createdAt.
 * - Reaching 5 non-hidden images via assign, add, move, or merge permanently clears isNew = false.
 * - Removing images below 5 afterwards never brings the "New" badge back.
 */
class NewBadgeLifecycleTest {

    private fun <T> allocateUnsafe(clazz: Class<T>): T {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as Unsafe
        @Suppress("UNCHECKED_CAST")
        return unsafe.allocateInstance(clazz) as T
    }

    private class InMemoryCategoryDao(dummyDb: SQLiteDatabase) : CategoryDao(dummyDb) {
        val categories = linkedMapOf<String, CategoryItem>()
        val imageAssignments = mutableMapOf<Long, MutableSet<String>>()
        val hiddenOrRecycledIds = mutableSetOf<Long>()
        val clearedBadgeIds = mutableListOf<String>()

        override fun insertOrUpdate(category: CategoryItem, isUserCreated: Boolean) {
            categories[category.id] = category.copy(isUserCreated = isUserCreated)
        }

        override fun assignCategory(
            imageId: Long,
            categoryId: String?,
            isPrimary: Boolean,
            confidence: Float,
            provenance: CategoryProvenance
        ) {
            if (categoryId == null) {
                imageAssignments.remove(imageId)
            } else {
                if (isPrimary) {
                    imageAssignments[imageId] = mutableSetOf(categoryId)
                } else {
                    imageAssignments.getOrPut(imageId) { mutableSetOf() }.add(categoryId)
                }
            }
        }

        override fun removeCategory(imageId: Long, categoryId: String) {
            imageAssignments[imageId]?.remove(categoryId)
        }

        override fun mergeCategories(sourceId: String, targetId: String) {
            imageAssignments.values.forEach { cats ->
                if (cats.remove(sourceId)) {
                    cats.add(targetId)
                }
            }
            categories.remove(sourceId)
        }

        override fun deleteCategory(id: String) {
            imageAssignments.values.forEach { it.remove(id) }
            categories.remove(id)
        }

        override fun isCategoryNew(categoryId: String): Boolean {
            return categories[categoryId]?.isNew == true
        }

        override fun getNonHiddenImageCountForCategory(categoryId: String): Int {
            return imageAssignments.entries.count { (imageId, cats) ->
                imageId !in hiddenOrRecycledIds && categoryId in cats
            }
        }

        override fun clearNewBadge(categoryId: String) {
            clearedBadgeIds.add(categoryId)
            categories[categoryId]?.let { categories[categoryId] = it.copy(isNew = false) }
        }
    }

    private class InMemoryCollectionDao(dummyDb: SQLiteDatabase) : CollectionDao(dummyDb) {
        val collections = linkedMapOf<String, CollectionItem>()
        val memberships = mutableMapOf<String, MutableSet<Long>>()
        val hiddenOrRecycledIds = mutableSetOf<Long>()
        val clearedBadgeIds = mutableListOf<String>()

        override fun insertOrUpdate(collection: CollectionItem) {
            collections[collection.id] = collection
        }

        override fun addToCollection(imageId: Long, collectionId: String) {
            memberships.getOrPut(collectionId) { mutableSetOf() }.add(imageId)
        }

        override fun removeFromCollection(imageId: Long, collectionId: String) {
            memberships[collectionId]?.remove(imageId)
        }

        override fun mergeCollections(sourceId: String, targetId: String) {
            val sourceMembers = memberships.remove(sourceId).orEmpty()
            memberships.getOrPut(targetId) { mutableSetOf() }.addAll(sourceMembers)
            collections.remove(sourceId)
        }

        override fun isCollectionNew(collectionId: String): Boolean {
            return collections[collectionId]?.isNew == true
        }

        override fun getNonHiddenImageCountForCollection(collectionId: String): Int {
            return memberships[collectionId].orEmpty().count { it !in hiddenOrRecycledIds }
        }

        override fun clearNewBadge(collectionId: String) {
            clearedBadgeIds.add(collectionId)
            collections[collectionId]?.let { collections[collectionId] = it.copy(isNew = false) }
        }
    }

    private fun createTestRepository(
        catDao: InMemoryCategoryDao,
        colDao: InMemoryCollectionDao
    ): MediaRepository {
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

        setField("context", allocateUnsafe(Application::class.java))
        setField("testCategoryDao", catDao)
        setField("testCollectionDao", colDao)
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
        setField("_collections", collectionsFlow)
        setField("collections", collectionsFlow.asStateFlow())
        setField("_hiddenCollections", hiddenCollectionsFlow)
        setField("hiddenCollections", hiddenCollectionsFlow.asStateFlow())
        setField("badgeScope", kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        return repo
    }

    @Test
    fun testModelsDefaultIsNewIsFalseAndNotDerivedFromCountOrAge() {
        val cat = CategoryItem(
            id = "cat_1",
            name = "Empty Recent",
            isUserCreated = true,
            imageCount = 0,
            createdAt = System.currentTimeMillis()
        )
        assertFalse("CategoryItem default isNew must be false", cat.isNew)

        val col = CollectionItem(
            id = "col_1",
            name = "Empty Collection",
            isAuto = false,
            imageCount = 0,
            createdAt = System.currentTimeMillis()
        )
        assertFalse("CollectionItem default isNew must be false", col.isNew)

        // Copying to count < 5 after latch was cleared must keep isNew = false
        val clearedCat = cat.copy(isNew = false, imageCount = 5).copy(imageCount = 1)
        assertFalse("Clearing isNew must never revert when count drops below 5", clearedCat.isNew)

        val clearedCol = col.copy(isNew = false, imageCount = 5).copy(imageCount = 0)
        assertFalse("Clearing isNew must never revert when count drops to 0", clearedCol.isNew)
    }

    @Test
    fun testDatabaseVersionBumpedForIsNewColumns() {
        assertTrue("Database version must be >= 9 for is_new migration", PhotoDatabaseHelper.DATABASE_VERSION >= 9)
        assertEquals(5, MediaRepository.NEW_BADGE_DISMISS_THRESHOLD)
    }

    @Test
    fun testCategoryOneWayLatchLifecycleAcrossAssignAndRemoval() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val catDao = InMemoryCategoryDao(dummyDb)
        val colDao = InMemoryCollectionDao(dummyDb)
        val repo = createTestRepository(catDao, colDao)

        // 1. Create folder via + FAB -> isNew = true
        val created = repo.createCategory("Receipts")
        assertTrue(created.isNew)
        assertTrue(created.createdAt > 0L)
        assertTrue(catDao.categories[created.id]?.isNew == true)

        // 2. Assign 4 images (< 5) -> isNew remains true
        repo.assignCategory(setOf(1L, 2L, 3L, 4L), created.id)
        val afterFour = repo.categories.value.first { it.id == created.id }
        assertEquals(4, catDao.getNonHiddenImageCountForCategory(created.id))
        assertTrue("Badge must remain New at 4 images", afterFour.isNew)
        assertTrue(catDao.clearedBadgeIds.isEmpty())

        // 3. Assign 5th image -> permanently clears isNew = false
        repo.assignCategory(setOf(5L), created.id)
        val afterFive = repo.categories.value.first { it.id == created.id }
        assertEquals(5, catDao.getNonHiddenImageCountForCategory(created.id))
        assertFalse("Badge must clear permanently at 5 images", afterFive.isNew)
        assertFalse("DB isNew must be cleared", catDao.categories[created.id]?.isNew ?: true)
        assertEquals(listOf(created.id), catDao.clearedBadgeIds)

        // 4. Remove images back down to 2 (< 5) -> badge must NOT come back
        repo.removeCategoryFromImages(setOf(3L, 4L, 5L), created.id)
        val afterRemoval = repo.categories.value.first { it.id == created.id }
        assertEquals(2, catDao.getNonHiddenImageCountForCategory(created.id))
        assertFalse("One-way latch must NOT restore New badge when count drops below 5", afterRemoval.isNew)
    }

    @Test
    fun testHiddenImagesDoNotTriggerCategoryBadgeDismissal() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val catDao = InMemoryCategoryDao(dummyDb)
        val colDao = InMemoryCollectionDao(dummyDb)
        catDao.hiddenOrRecycledIds.add(5L) // 5th image is hidden/recycled in DB
        val repo = createTestRepository(catDao, colDao)

        val created = repo.createCategory("Travel")
        repo.assignCategory(setOf(1L, 2L, 3L, 4L, 5L), created.id)

        val current = repo.categories.value.first { it.id == created.id }
        assertEquals(4, catDao.getNonHiddenImageCountForCategory(created.id))
        assertTrue("4 non-hidden + 1 hidden image must keep isNew = true", current.isNew)
        assertTrue(catDao.clearedBadgeIds.isEmpty())
    }

    @Test
    fun testCreateAndAssignCategoryWithFiveImagesImmediatelyClearsLatch() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val catDao = InMemoryCategoryDao(dummyDb)
        val colDao = InMemoryCollectionDao(dummyDb)
        val repo = createTestRepository(catDao, colDao)

        val result = repo.createAndAssignCategory(setOf(1L, 2L, 3L, 4L, 5L), "Work")
        assertFalse("Creating and immediately assigning 5 images must clear isNew", result.isNew)
        assertFalse(repo.categories.value.first { it.id == result.id }.isNew)
    }

    @Test
    fun testMergeCategoriesClearsNewBadgeWhenCombinedCountReachesFive() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val catDao = InMemoryCategoryDao(dummyDb)
        val colDao = InMemoryCollectionDao(dummyDb)
        val repo = createTestRepository(catDao, colDao)

        val source = repo.createCategory("Source")
        val target = repo.createCategory("Target")
        repo.assignCategory(setOf(1L, 2L, 3L), source.id)
        repo.assignCategory(setOf(4L, 5L), target.id)
        assertTrue(repo.categories.value.first { it.id == target.id }.isNew)

        repo.mergeCategories(source.id, target.id)

        val mergedTarget = repo.categories.value.first { it.id == target.id }
        assertEquals(5, catDao.getNonHiddenImageCountForCategory(target.id))
        assertFalse("Merging to >= 5 images must clear isNew", mergedTarget.isNew)
    }

    @Test
    fun testCollectionOneWayLatchLifecycleAddMoveMergeAndRemove() {
        val dummyDb = allocateUnsafe(SQLiteDatabase::class.java)
        val catDao = InMemoryCategoryDao(dummyDb)
        val colDao = InMemoryCollectionDao(dummyDb)
        val repo = createTestRepository(catDao, colDao)

        // Create collection -> isNew = true
        val colA = repo.createCollection("Inspiration")
        assertTrue(colA.isNew)

        // Add 4 images -> still isNew = true
        repo.addToCollection(setOf(1L, 2L, 3L, 4L), colA.id)
        assertTrue(repo.collections.value.first { it.id == colA.id }.isNew)

        // Move 5th image into colA -> clears isNew = false
        val colB = repo.createCollection("Temp")
        repo.addToCollection(setOf(5L), colB.id)
        repo.moveImagesToCollection(setOf(5L), colB.id, colA.id)

        val updatedA = repo.collections.value.first { it.id == colA.id }
        assertEquals(5, colDao.getNonHiddenImageCountForCollection(colA.id))
        assertFalse("5th image via move must clear collection isNew", updatedA.isNew)
        assertFalse(colDao.collections[colA.id]?.isNew ?: true)

        // Remove images back to 1 -> must NOT bring badge back
        repo.removeFromCollection(setOf(2L, 3L, 4L, 5L), colA.id)
        val afterRemove = repo.collections.value.first { it.id == colA.id }
        assertEquals(1, colDao.getNonHiddenImageCountForCollection(colA.id))
        assertFalse("Removing images below 5 must never restore collection isNew", afterRemove.isNew)

        // Merge collections -> reaching 5 clears isNew on target
        val colC = repo.createCollection("SourceCol")
        val colD = repo.createCollection("TargetCol")
        repo.addToCollection(setOf(1L, 2L, 3L), colC.id)
        repo.addToCollection(setOf(4L, 5L), colD.id)
        assertTrue(repo.collections.value.first { it.id == colD.id }.isNew)

        repo.mergeCollections(colC.id, colD.id)
        val mergedD = repo.collections.value.first { it.id == colD.id }
        assertEquals(5, colDao.getNonHiddenImageCountForCollection(colD.id))
        assertFalse("Merging collections to >= 5 images must clear isNew", mergedD.isNew)
    }
}
