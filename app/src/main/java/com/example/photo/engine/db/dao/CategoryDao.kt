package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.model.CategoryItem

class CategoryDao(private val db: SQLiteDatabase) {

    fun isCategoryUserCreatedInDb(id: String): Boolean {
        return try {
            val cursor = db.rawQuery("SELECT is_user_created FROM categories WHERE id = ?", arrayOf(id))
            cursor.use { c ->
                if (c.moveToNext()) c.getInt(0) == 1 else false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun insertOrUpdate(category: CategoryItem, isUserCreated: Boolean = category.isUserCreated) {
        val effectiveUserCreated = if (isUserCreated || category.isUserCreated || category.id.startsWith("cat_user_")) {
            true
        } else {
            isCategoryUserCreatedInDb(category.id)
        }

        val cv = ContentValues().apply {
            put("id", category.id)
            put("name", category.name.trim())
            put("icon_name", category.iconName)
            put("color_hex", category.colorHex)
            put("parent_id", category.parentId)
            put("is_hidden", if (category.isHidden) 1 else 0)
            put("is_user_created", if (effectiveUserCreated) 1 else 0)
            put("created_at", category.createdAt)
            put("updated_at", category.updatedAt)
        }
        db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllCategories(includeHidden: Boolean = false): List<CategoryItem> {
        val whereClause = if (includeHidden) "" else "WHERE c.is_hidden = 0"
        val query = """
            SELECT c.*, 
                   (SELECT COUNT(*) FROM image_categories ic 
                    JOIN images i ON ic.image_id = i.id 
                    WHERE ic.category_id = c.id AND i.is_recycled = 0 AND i.is_hidden = 0) AS image_count
            FROM categories c
            $whereClause
            ORDER BY c.is_user_created DESC, c.created_at DESC, image_count DESC, c.name ASC;
        """.trimIndent()

        val list = mutableListOf<CategoryItem>()
        val cursor = db.rawQuery(query, null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val iconCol = c.getColumnIndexOrThrow("icon_name")
            val colorCol = c.getColumnIndexOrThrow("color_hex")
            val parentCol = c.getColumnIndexOrThrow("parent_id")
            val hiddenCol = c.getColumnIndexOrThrow("is_hidden")
            val userCreatedCol = c.getColumnIndexOrThrow("is_user_created")
            val createdCol = c.getColumnIndexOrThrow("created_at")
            val updatedCol = c.getColumnIndexOrThrow("updated_at")
            val countCol = c.getColumnIndexOrThrow("image_count")

            while (c.moveToNext()) {
                list.add(
                    CategoryItem(
                        id = c.getString(idCol),
                        name = c.getString(nameCol),
                        iconName = c.getString(iconCol),
                        colorHex = if (!c.isNull(colorCol)) c.getString(colorCol) else null,
                        parentId = if (!c.isNull(parentCol)) c.getString(parentCol) else null,
                        isHidden = c.getInt(hiddenCol) == 1,
                        isUserCreated = c.getInt(userCreatedCol) == 1,
                        createdAt = c.getLong(createdCol),
                        updatedAt = c.getLong(updatedCol),
                        imageCount = c.getInt(countCol)
                    )
                )
            }
        }
        return list
    }

    fun getHiddenCategories(): List<CategoryItem> {
        val query = """
            SELECT c.*, 
                   (SELECT COUNT(DISTINCT i.id) FROM images i 
                    LEFT JOIN image_categories ic ON ic.image_id = i.id 
                    WHERE (ic.category_id = c.id OR i.hidden_by_folder_id = c.id) AND i.is_recycled = 0) AS image_count
            FROM categories c
            WHERE c.is_hidden = 1
            ORDER BY c.is_user_created DESC, c.created_at DESC, image_count DESC, c.name ASC;
        """.trimIndent()

        val list = mutableListOf<CategoryItem>()
        val cursor = db.rawQuery(query, null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val iconCol = c.getColumnIndexOrThrow("icon_name")
            val colorCol = c.getColumnIndexOrThrow("color_hex")
            val parentCol = c.getColumnIndexOrThrow("parent_id")
            val hiddenCol = c.getColumnIndexOrThrow("is_hidden")
            val userCreatedCol = c.getColumnIndexOrThrow("is_user_created")
            val createdCol = c.getColumnIndexOrThrow("created_at")
            val updatedCol = c.getColumnIndexOrThrow("updated_at")
            val countCol = c.getColumnIndexOrThrow("image_count")

            while (c.moveToNext()) {
                list.add(
                    CategoryItem(
                        id = c.getString(idCol),
                        name = c.getString(nameCol),
                        iconName = c.getString(iconCol),
                        colorHex = if (!c.isNull(colorCol)) c.getString(colorCol) else null,
                        parentId = if (!c.isNull(parentCol)) c.getString(parentCol) else null,
                        isHidden = c.getInt(hiddenCol) == 1,
                        isUserCreated = c.getInt(userCreatedCol) == 1,
                        createdAt = c.getLong(createdCol),
                        updatedAt = c.getLong(updatedCol),
                        imageCount = c.getInt(countCol)
                    )
                )
            }
        }
        return list
    }

    fun getCategoryById(id: String): CategoryItem? {
        val query = """
            SELECT c.*, 
                   (SELECT COUNT(*) FROM image_categories ic 
                    JOIN images i ON ic.image_id = i.id 
                    WHERE ic.category_id = c.id AND i.is_recycled = 0) AS image_count
            FROM categories c
            WHERE c.id = ?;
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(id))
        return cursor.use { c ->
            if (c.moveToNext()) {
                val idCol = c.getColumnIndexOrThrow("id")
                val nameCol = c.getColumnIndexOrThrow("name")
                val iconCol = c.getColumnIndexOrThrow("icon_name")
                val colorCol = c.getColumnIndexOrThrow("color_hex")
                val parentCol = c.getColumnIndexOrThrow("parent_id")
                val hiddenCol = c.getColumnIndexOrThrow("is_hidden")
                val userCreatedCol = c.getColumnIndexOrThrow("is_user_created")
                val createdCol = c.getColumnIndexOrThrow("created_at")
                val updatedCol = c.getColumnIndexOrThrow("updated_at")
                val countCol = c.getColumnIndexOrThrow("image_count")

                CategoryItem(
                    id = c.getString(idCol),
                    name = c.getString(nameCol),
                    iconName = c.getString(iconCol),
                    colorHex = if (!c.isNull(colorCol)) c.getString(colorCol) else null,
                    parentId = if (!c.isNull(parentCol)) c.getString(parentCol) else null,
                    isHidden = c.getInt(hiddenCol) == 1,
                    isUserCreated = c.getInt(userCreatedCol) == 1,
                    createdAt = c.getLong(createdCol),
                    updatedAt = c.getLong(updatedCol),
                    imageCount = c.getInt(countCol)
                )
            } else null
        }
    }

    fun getCategoryByName(name: String): CategoryItem? {
        val query = """
            SELECT c.*, 
                   (SELECT COUNT(*) FROM image_categories ic 
                    JOIN images i ON ic.image_id = i.id 
                    WHERE ic.category_id = c.id AND i.is_recycled = 0) AS image_count
            FROM categories c
            WHERE LOWER(TRIM(c.name)) = LOWER(TRIM(?));
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(name))
        return cursor.use { c ->
            if (c.moveToNext()) {
                val idCol = c.getColumnIndexOrThrow("id")
                val nameCol = c.getColumnIndexOrThrow("name")
                val iconCol = c.getColumnIndexOrThrow("icon_name")
                val colorCol = c.getColumnIndexOrThrow("color_hex")
                val parentCol = c.getColumnIndexOrThrow("parent_id")
                val hiddenCol = c.getColumnIndexOrThrow("is_hidden")
                val userCreatedCol = c.getColumnIndexOrThrow("is_user_created")
                val createdCol = c.getColumnIndexOrThrow("created_at")
                val updatedCol = c.getColumnIndexOrThrow("updated_at")
                val countCol = c.getColumnIndexOrThrow("image_count")

                CategoryItem(
                    id = c.getString(idCol),
                    name = c.getString(nameCol),
                    iconName = c.getString(iconCol),
                    colorHex = if (!c.isNull(colorCol)) c.getString(colorCol) else null,
                    parentId = if (!c.isNull(parentCol)) c.getString(parentCol) else null,
                    isHidden = c.getInt(hiddenCol) == 1,
                    isUserCreated = c.getInt(userCreatedCol) == 1,
                    createdAt = c.getLong(createdCol),
                    updatedAt = c.getLong(updatedCol),
                    imageCount = c.getInt(countCol)
                )
            } else null
        }
    }

    fun getImagesForCategory(categoryId: String): List<Long> {
        val list = mutableListOf<Long>()
        val cursor = db.rawQuery(
            """
            SELECT ic.image_id FROM image_categories ic
            JOIN images i ON ic.image_id = i.id
            WHERE ic.category_id = ? AND i.is_recycled = 0 AND i.is_hidden = 0
            ORDER BY ic.is_primary DESC, ic.confidence DESC
            """.trimIndent(),
            arrayOf(categoryId)
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getLong(0))
            }
        }
        return list
    }

    fun renameCategory(id: String, newName: String) {
        val cv = ContentValues().apply {
            put("name", newName.trim())
            put("updated_at", System.currentTimeMillis())
        }
        db.update("categories", cv, "id = ?", arrayOf(id))
    }

    fun hideCategory(id: String, isHidden: Boolean) {
        val cv = ContentValues().apply {
            put("is_hidden", if (isHidden) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("categories", cv, "id = ?", arrayOf(id))
    }

    fun deleteCategory(id: String) {
        db.beginTransaction()
        try {
            // Delete association mapping first (never deletes original image files!)
            db.delete("image_categories", "category_id = ?", arrayOf(id))
            db.delete("categories", "id = ?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun mergeCategories(sourceId: String, targetId: String) {
        db.beginTransaction()
        try {
            // Reassign items from source category to target category
            db.execSQL(
                """
                INSERT OR IGNORE INTO image_categories (image_id, category_id, is_primary, confidence)
                SELECT image_id, '$targetId', is_primary, confidence FROM image_categories WHERE category_id = '$sourceId';
                """.trimIndent()
            )
            db.delete("image_categories", "category_id = ?", arrayOf(sourceId))
            db.delete("categories", "id = ?", arrayOf(sourceId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun assignCategory(
        imageId: Long,
        categoryId: String?,
        isPrimary: Boolean = true,
        confidence: Float = 1.0f,
        provenance: CategoryProvenance = CategoryProvenance.AI_GENERATED
    ) {
        if (categoryId == null) {
            db.delete("image_categories", "image_id = ?", arrayOf(imageId.toString()))
        } else {
            // Protect explicit user assignments: AI must never overwrite user confirmed/corrected/assigned categories
            val existingProv = getPrimaryProvenance(imageId)
            if (existingProv?.isUserExplicit == true && !provenance.isUserExplicit) {
                return
            }

            if (isPrimary) {
                // If making this primary, clear previous primary flags for this image
                val cvOld = ContentValues().apply { put("is_primary", 0) }
                db.update("image_categories", cvOld, "image_id = ? AND is_primary = 1", arrayOf(imageId.toString()))
            }
            val cv = ContentValues().apply {
                put("image_id", imageId)
                put("category_id", categoryId)
                put("is_primary", if (isPrimary) 1 else 0)
                put("confidence", confidence)
                put("provenance", provenance.name)
                put("assigned_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("image_categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getPrimaryProvenance(imageId: Long): CategoryProvenance? {
        val cursor = db.rawQuery(
            "SELECT provenance FROM image_categories WHERE image_id = ? AND is_primary = 1 LIMIT 1",
            arrayOf(imageId.toString())
        )
        return cursor.use { c ->
            if (c.moveToFirst()) {
                CategoryProvenance.fromString(c.getString(0))
            } else null
        }
    }

    fun isImageUserProtected(imageId: Long): Boolean {
        val cursor = db.rawQuery(
            "SELECT 1 FROM image_categories WHERE image_id = ? AND provenance IN ('USER_CONFIRMED', 'USER_ASSIGNED', 'USER_CORRECTED') LIMIT 1",
            arrayOf(imageId.toString())
        )
        return cursor.use { it.moveToFirst() }
    }

    fun removeCategory(imageId: Long, categoryId: String) {
        db.delete("image_categories", "image_id = ? AND category_id = ?", arrayOf(imageId.toString(), categoryId))
    }

    fun getCategoriesForImage(imageId: Long): List<String> {
        val list = mutableListOf<String>()
        val cursor = db.rawQuery(
            "SELECT category_id FROM image_categories WHERE image_id = ? ORDER BY is_primary DESC, category_id ASC",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            val col = c.getColumnIndexOrThrow("category_id")
            while (c.moveToNext()) {
                list.add(c.getString(col))
            }
        }
        return list
    }
}
