package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.photo.model.CollectionItem

open class CollectionDao(private val db: SQLiteDatabase) {

    open fun insertOrUpdate(collection: CollectionItem) {
        val cv = ContentValues().apply {
            put("id", collection.id)
            put("name", collection.name.trim())
            put("description", collection.description.trim())
            if (collection.coverScreenshotId != null) {
                put("cover_screenshot_id", collection.coverScreenshotId)
            } else {
                putNull("cover_screenshot_id")
            }
            put("is_auto", if (collection.isAuto) 1 else 0)
            put("is_favorite", if (collection.isFavoriteCollection) 1 else 0)
            put("is_hidden", if (collection.isHidden) 1 else 0)
            put("is_new", if (collection.isNew) 1 else 0)
            put("is_pinned", if (collection.isPinned) 1 else 0)
            put("created_at", collection.createdAt)
            put("updated_at", collection.updatedAt)
        }
        db.insertWithOnConflict("collections", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun setCollectionPinned(collectionId: String, isPinned: Boolean) {
        val cv = ContentValues().apply {
            put("is_pinned", if (isPinned) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("collections", cv, "id = ?", arrayOf(collectionId))
    }

    open fun setCollectionCover(collectionId: String, coverScreenshotId: Long?) {
        val cv = ContentValues().apply {
            if (coverScreenshotId != null) {
                put("cover_screenshot_id", coverScreenshotId)
            } else {
                putNull("cover_screenshot_id")
            }
            put("updated_at", System.currentTimeMillis())
        }
        db.update("collections", cv, "id = ?", arrayOf(collectionId))
    }

    private fun readCollectionList(cursor: Cursor): List<CollectionItem> {
        val list = mutableListOf<CollectionItem>()
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val descCol = c.getColumnIndexOrThrow("description")
            val coverCol = c.getColumnIndex("cover_screenshot_id")
            val autoCol = c.getColumnIndexOrThrow("is_auto")
            val favCol = c.getColumnIndexOrThrow("is_favorite")
            val hiddenCol = c.getColumnIndex("is_hidden")
            val newCol = c.getColumnIndex("is_new")
            val pinnedCol = c.getColumnIndex("is_pinned")
            val createdCol = c.getColumnIndexOrThrow("created_at")
            val updatedCol = c.getColumnIndexOrThrow("updated_at")
            val countCol = c.getColumnIndexOrThrow("item_count")

            while (c.moveToNext()) {
                val isAuto = c.getInt(autoCol) == 1
                val isFav = c.getInt(favCol) == 1
                val isHidden = if (hiddenCol != -1 && !c.isNull(hiddenCol)) c.getInt(hiddenCol) == 1 else false
                val isNew = if (newCol != -1 && !c.isNull(newCol)) c.getInt(newCol) == 1 else false
                val isPinned = if (pinnedCol != -1 && !c.isNull(pinnedCol)) c.getInt(pinnedCol) == 1 else false
                val coverId = if (coverCol != -1 && !c.isNull(coverCol)) c.getLong(coverCol) else null
                val id = c.getString(idCol)
                list.add(
                    CollectionItem(
                        id = id,
                        name = c.getString(nameCol),
                        description = c.getString(descCol),
                        coverScreenshotId = coverId,
                        isAuto = isAuto,
                        isFavoriteCollection = isFav,
                        isSavedCollection = id == "col_saved",
                        isTaggedCollection = id == "col_tagged",
                        isHidden = isHidden,
                        createdAt = c.getLong(createdCol),
                        updatedAt = c.getLong(updatedCol),
                        imageCount = c.getInt(countCol),
                        isNew = isNew,
                        isPinned = isPinned
                    )
                )
            }
        }
        return list
    }

    fun getAllCollections(includeHidden: Boolean = false): List<CollectionItem> {
        val whereClause = if (includeHidden) "" else "WHERE col.is_hidden = 0"
        val query = """
            SELECT col.*,
                   CASE 
                       WHEN col.is_favorite = 1 THEN (SELECT COUNT(*) FROM images WHERE is_favorite = 1 AND is_recycled = 0 AND is_hidden = 0)
                       WHEN col.id = 'col_tagged' THEN (SELECT COUNT(DISTINCT a.image_id) FROM analysis_metadata a JOIN images i ON a.image_id = i.id WHERE a.tags_csv IS NOT NULL AND a.tags_csv != '' AND i.is_recycled = 0 AND i.is_hidden = 0)
                       ELSE (SELECT COUNT(*) FROM image_collections ic JOIN images i ON ic.image_id = i.id WHERE ic.collection_id = col.id AND i.is_recycled = 0 AND i.is_hidden = 0)
                   END AS item_count
            FROM collections col
            $whereClause
            ORDER BY col.is_auto DESC, col.created_at DESC, col.name ASC;
        """.trimIndent()

        return readCollectionList(db.rawQuery(query, null))
    }

    fun getHiddenCollections(): List<CollectionItem> {
        val query = """
            SELECT col.*,
                   CASE 
                       WHEN col.is_favorite = 1 THEN (SELECT COUNT(*) FROM images WHERE is_favorite = 1 AND is_recycled = 0)
                       WHEN col.id = 'col_tagged' THEN (SELECT COUNT(DISTINCT a.image_id) FROM analysis_metadata a JOIN images i ON a.image_id = i.id WHERE a.tags_csv IS NOT NULL AND a.tags_csv != '' AND i.is_recycled = 0)
                       ELSE (SELECT COUNT(DISTINCT i.id) FROM images i LEFT JOIN image_collections ic ON ic.image_id = i.id WHERE (ic.collection_id = col.id OR i.hidden_by_folder_id = col.id) AND i.is_recycled = 0)
                   END AS item_count
            FROM collections col
            WHERE col.is_hidden = 1
            ORDER BY col.name ASC;
        """.trimIndent()

        return readCollectionList(db.rawQuery(query, null))
    }

    fun getCollectionById(id: String): CollectionItem? {
        val query = """
            SELECT col.*,
                   CASE 
                       WHEN col.is_favorite = 1 THEN (SELECT COUNT(*) FROM images WHERE is_favorite = 1 AND is_recycled = 0 AND is_hidden = 0)
                       WHEN col.id = 'col_tagged' THEN (SELECT COUNT(DISTINCT a.image_id) FROM analysis_metadata a JOIN images i ON a.image_id = i.id WHERE a.tags_csv IS NOT NULL AND a.tags_csv != '' AND i.is_recycled = 0 AND i.is_hidden = 0)
                       ELSE (SELECT COUNT(*) FROM image_collections ic JOIN images i ON ic.image_id = i.id WHERE ic.collection_id = col.id AND i.is_recycled = 0 AND i.is_hidden = 0)
                   END AS item_count
            FROM collections col
            WHERE col.id = ?;
        """.trimIndent()
        return readCollectionList(db.rawQuery(query, arrayOf(id))).firstOrNull()
    }

    open fun isCollectionNew(collectionId: String): Boolean {
        val cursor = db.rawQuery("SELECT is_new FROM collections WHERE id = ?", arrayOf(collectionId))
        return cursor.use { c -> if (c.moveToNext()) c.getInt(0) == 1 else false }
    }

    open fun getNonHiddenImageCountForCollection(collectionId: String): Int {
        val query = when (collectionId) {
            "col_favorites" -> "SELECT COUNT(*) FROM images WHERE is_favorite = 1 AND is_recycled = 0 AND is_hidden = 0"
            "col_tagged" -> "SELECT COUNT(DISTINCT a.image_id) FROM analysis_metadata a JOIN images i ON a.image_id = i.id WHERE a.tags_csv IS NOT NULL AND a.tags_csv != '' AND i.is_recycled = 0 AND i.is_hidden = 0"
            else -> "SELECT COUNT(*) FROM image_collections ic JOIN images i ON ic.image_id = i.id WHERE ic.collection_id = ? AND i.is_recycled = 0 AND i.is_hidden = 0"
        }
        val cursor = if (collectionId == "col_favorites" || collectionId == "col_tagged") {
            db.rawQuery(query, null)
        } else {
            db.rawQuery(query, arrayOf(collectionId))
        }
        return cursor.use { c -> if (c.moveToNext()) c.getInt(0) else 0 }
    }

    open fun clearNewBadge(collectionId: String) {
        db.execSQL("UPDATE collections SET is_new = 0 WHERE id = ?", arrayOf(collectionId))
    }

    fun hideCollection(id: String, isHidden: Boolean) {
        val cv = ContentValues().apply {
            put("is_hidden", if (isHidden) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("collections", cv, "id = ?", arrayOf(id))
    }

    fun renameCollection(id: String, newName: String, newDescription: String? = null) {
        val cv = ContentValues().apply {
            put("name", newName.trim())
            newDescription?.let { put("description", it.trim()) }
            put("updated_at", System.currentTimeMillis())
        }
        db.update("collections", cv, "id = ?", arrayOf(id))
    }

    fun deleteCollection(id: String) {
        db.beginTransaction()
        try {
            db.delete("image_collections", "collection_id = ?", arrayOf(id))
            db.delete("collections", "id = ?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun mergeCollections(sourceId: String, targetId: String) {
        db.beginTransaction()
        try {
            db.execSQL(
                """
                INSERT OR IGNORE INTO image_collections (image_id, collection_id, added_at)
                SELECT image_id, ?, added_at FROM image_collections WHERE collection_id = ?;
                """.trimIndent(),
                arrayOf(targetId, sourceId)
            )
            db.delete("image_collections", "collection_id = ?", arrayOf(sourceId))
            db.delete("collections", "id = ?", arrayOf(sourceId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun addToCollection(imageId: Long, collectionId: String) {
        val cv = ContentValues().apply {
            put("image_id", imageId)
            put("collection_id", collectionId)
            put("added_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("image_collections", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun addImageToCollection(collectionId: String, imageId: Long) = addToCollection(imageId, collectionId)

    open fun removeFromCollection(imageId: Long, collectionId: String) {
        db.delete("image_collections", "image_id = ? AND collection_id = ?", arrayOf(imageId.toString(), collectionId))
    }

    open fun removeImageFromCollection(collectionId: String, imageId: Long) = removeFromCollection(imageId, collectionId)

    fun getImagesForCollection(collectionId: String): List<Long> {
        val list = mutableListOf<Long>()
        val query = when (collectionId) {
            "col_favorites" -> "SELECT id FROM images WHERE is_favorite = 1 AND is_recycled = 0 AND is_hidden = 0"
            "col_tagged" -> "SELECT DISTINCT a.image_id FROM analysis_metadata a JOIN images i ON a.image_id = i.id WHERE a.tags_csv IS NOT NULL AND a.tags_csv != '' AND i.is_recycled = 0 AND i.is_hidden = 0"
            else -> "SELECT ic.image_id FROM image_collections ic JOIN images i ON ic.image_id = i.id WHERE ic.collection_id = ? AND i.is_recycled = 0 AND i.is_hidden = 0"
        }
        val cursor = if (collectionId == "col_favorites" || collectionId == "col_tagged") {
            db.rawQuery(query, null)
        } else {
            db.rawQuery(query, arrayOf(collectionId))
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getLong(0))
            }
        }
        return list
    }
}
