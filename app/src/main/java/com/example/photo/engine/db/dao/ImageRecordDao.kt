package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.photo.model.ScreenshotItem

data class ImageEntity(
    val id: Long,
    val uriString: String,
    val filePath: String,
    val filename: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val dateModified: Long,
    val sha256Hash: String? = null,
    val dhash: String? = null,
    val phash: String? = null,
    val isScreenshot: Boolean = true,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val isRecycled: Boolean = false,
    val recycledAt: Long? = null,
    val status: String = "PENDING",
    val analysisVersion: String? = null,
    val analysisTimestamp: Long? = null,
    val vaultFilePath: String? = null,
    val originalRelativePath: String? = null,
    val originalDisplayName: String? = null,
    val originalMimeType: String? = null,
    val originalDateTaken: Long? = null,
    val hiddenByFolderId: String? = null,
    val thumbnailPath: String? = null,
    val cachedSourceModified: Long = 0L,
    val cachedSourceSize: Long = 0L
)

data class ExistingImageMeta(
    val id: Long,
    val uriString: String,
    val dateModified: Long,
    val sizeBytes: Long,
    val dhash: String?,
    val isHidden: Boolean = false,
    val isRecycled: Boolean,
    val status: String,
    val analysisTimestamp: Long?,
    val thumbnailPath: String? = null,
    val cachedSourceModified: Long = 0L,
    val cachedSourceSize: Long = 0L
)

open class ImageRecordDao(private val db: SQLiteDatabase) {

    fun insertOrUpdate(entity: ImageEntity) {
        val values = ContentValues().apply {
            put("id", entity.id)
            put("uri", entity.uriString)
            put("file_path", entity.filePath)
            put("filename", entity.filename)
            put("mime_type", entity.mimeType)
            put("size_bytes", entity.sizeBytes)
            put("width", entity.width)
            put("height", entity.height)
            put("date_added", entity.dateAdded)
            put("date_modified", entity.dateModified)
            put("sha256_hash", entity.sha256Hash)
            put("dhash", entity.dhash)
            put("phash", entity.phash)
            put("is_screenshot", if (entity.isScreenshot) 1 else 0)
            put("is_favorite", if (entity.isFavorite) 1 else 0)
            put("is_hidden", if (entity.isHidden) 1 else 0)
            put("is_recycled", if (entity.isRecycled) 1 else 0)
            put("recycled_at", entity.recycledAt)
            put("status", entity.status)
            put("analysis_version", entity.analysisVersion)
            put("analysis_timestamp", entity.analysisTimestamp)
            put("vault_file_path", entity.vaultFilePath)
            put("original_relative_path", entity.originalRelativePath)
            put("original_display_name", entity.originalDisplayName)
            put("original_mime_type", entity.originalMimeType)
            put("original_date_taken", entity.originalDateTaken)
            put("hidden_by_folder_id", entity.hiddenByFolderId)
            put("thumbnail_path", entity.thumbnailPath)
            put("cached_source_modified", entity.cachedSourceModified)
            put("cached_source_size", entity.cachedSourceSize)
        }
        db.insertWithOnConflict("images", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun insertBatch(entities: List<ImageEntity>) {
        db.beginTransaction()
        try {
            entities.forEach { insertOrUpdate(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getTotalImageCount(): Int {
        if (!hasLiveDatabase) return 0
        val cursor = db.rawQuery("SELECT COUNT(*) FROM images;", null)
        return cursor.use { if (it.moveToNext()) it.getInt(0) else 0 }
    }

    /**
     * Fast startup slice for the Home screen ("Recently Added") avoiding full-table scan
     * and megabytes of OCR text so initial DB readiness finishes in milliseconds.
     */
    open fun getInitialHomeActiveImages(limit: Int = 50): List<ScreenshotItem> {
        if (!hasLiveDatabase) return getAllActiveImages().take(limit)
        val safeLimit = limit.coerceAtLeast(1)
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   NULL AS additional_cat_ids,
                   NULL AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   NULL AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.is_recycled = 0 AND i.is_hidden = 0
            ORDER BY i.date_added DESC
            LIMIT ?;
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(safeLimit.toString()))
        return cursor.use { parseCursorToScreenshots(it) }
    }

    private fun loadAdditionalCategoryMap(): Map<Long, List<String>> {
        val map = HashMap<Long, MutableList<String>>()
        val cursor = db.rawQuery(
            "SELECT image_id, category_id FROM image_categories WHERE is_primary = 0;",
            null
        )
        cursor.use { c ->
            val imgCol = c.getColumnIndexOrThrow("image_id")
            val catCol = c.getColumnIndexOrThrow("category_id")
            while (c.moveToNext()) {
                val catId = c.getString(catCol)
                if (!catId.isNullOrBlank()) {
                    map.getOrPut(c.getLong(imgCol)) { mutableListOf() }.add(catId)
                }
            }
        }
        return map
    }

    private fun loadCollectionMap(): Map<Long, List<String>> {
        val map = HashMap<Long, MutableList<String>>()
        val cursor = db.rawQuery(
            "SELECT image_id, collection_id FROM image_collections;",
            null
        )
        cursor.use { c ->
            val imgCol = c.getColumnIndexOrThrow("image_id")
            val colCol = c.getColumnIndexOrThrow("collection_id")
            while (c.moveToNext()) {
                val colId = c.getString(colCol)
                if (!colId.isNullOrBlank()) {
                    map.getOrPut(c.getLong(imgCol)) { mutableListOf() }.add(colId)
                }
            }
        }
        return map
    }

    open fun getAllActiveImages(): List<ScreenshotItem> {
        val additionalCatsByImage = if (hasLiveDatabase) loadAdditionalCategoryMap() else null
        val collectionsByImage = if (hasLiveDatabase) loadCollectionMap() else null
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   NULL AS additional_cat_ids,
                   NULL AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   o.raw_text AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.is_recycled = 0 AND i.is_hidden = 0
            ORDER BY i.date_added DESC;
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        return cursor.use {
            parseCursorToScreenshots(
                cursor = it,
                additionalCatsByImage = additionalCatsByImage,
                collectionsByImage = collectionsByImage
            )
        }
    }

    data class ThumbnailCacheUpdate(
        val id: Long,
        val thumbnailPath: String,
        val cachedSourceModified: Long,
        val cachedSourceSize: Long
    )

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getImagesByIds(ids: Collection<Long>): List<ScreenshotItem> {
        if (ids.isEmpty()) return emptyList()
        if (!hasLiveDatabase) {
            val idSet = ids.toSet()
            return getAllActiveImages().filter { it.id in idSet }
        }
        val idList = ids.distinct()
        val results = mutableListOf<ScreenshotItem>()
        for (chunk in idList.chunked(450)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val query = """
                SELECT i.*, 
                       ic.category_id,
                       ic.provenance AS category_provenance,
                       (SELECT GROUP_CONCAT(category_id, ',') FROM image_categories WHERE image_id = i.id AND is_primary = 0) AS additional_cat_ids,
                       (SELECT GROUP_CONCAT(collection_id, ',') FROM image_collections WHERE image_id = i.id) AS collection_ids,
                       a.ai_title, a.ai_description, a.topic, a.subtopic,
                       a.content_type, a.purpose, a.source_platform,
                       a.tags_csv, a.concepts_csv, a.confidence,
                       a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                       a.model_version,
                       o.raw_text AS ocr_text, o.ocr_quality
                FROM images i
                LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
                LEFT JOIN analysis_metadata a ON i.id = a.image_id
                LEFT JOIN ocr_data o ON i.id = o.image_id
                WHERE i.is_recycled = 0 AND i.is_hidden = 0
                  AND i.id IN ($placeholders);
            """.trimIndent()
            val args = chunk.map { it.toString() }.toTypedArray()
            val cursor = db.rawQuery(query, args)
            results.addAll(cursor.use { parseCursorToScreenshots(it) })
        }
        return results
    }

    open fun getActiveImageIdsForCategories(categoryIds: Set<String>, limit: Int = 200): List<Long> {
        if (categoryIds.isEmpty()) return emptyList()
        if (!hasLiveDatabase) {
            return getAllActiveImages()
                .filter { it.categoryId in categoryIds || it.additionalCategoryIds.any { sec -> sec in categoryIds } }
                .take(limit)
                .map { it.id }
        }
        val catList = categoryIds.toList()
        val placeholders = catList.joinToString(",") { "?" }
        val sql = """
            SELECT DISTINCT i.id
            FROM images i
            JOIN image_categories ic ON i.id = ic.image_id
            WHERE i.is_recycled = 0 AND i.is_hidden = 0
              AND ic.category_id IN ($placeholders)
            ORDER BY i.date_added DESC
            LIMIT ?;
        """.trimIndent()
        val args = (catList + limit.toString()).toTypedArray()
        val ids = mutableListOf<Long>()
        val cursor = db.rawQuery(sql, args)
        cursor.use { c ->
            val col = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) {
                ids.add(c.getLong(col))
            }
        }
        return ids
    }

    open fun getImagesMissingThumbnails(limit: Int = 10000): List<ScreenshotItem> {
        if (!hasLiveDatabase) return emptyList()
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   NULL AS additional_cat_ids,
                   NULL AS collection_ids,
                   NULL AS ai_title, NULL AS ai_description, NULL AS topic, NULL AS subtopic,
                   NULL AS content_type, NULL AS purpose, NULL AS source_platform,
                   NULL AS tags_csv, NULL AS concepts_csv, NULL AS confidence,
                   NULL AS confidence_level, NULL AS uncertainty_reasons_csv, NULL AS explanation,
                   NULL AS model_version,
                   NULL AS ocr_text, NULL AS ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            WHERE i.is_recycled = 0
              AND (
                  i.thumbnail_path IS NULL OR i.thumbnail_path = '' OR
                  (i.is_hidden = 0 AND i.thumbnail_path NOT LIKE '%persistent_thumbs%') OR
                  (i.is_hidden = 1 AND i.thumbnail_path NOT LIKE '%hidden_vault/thumbs%') OR
                  i.cached_source_modified != i.date_modified OR
                  i.cached_source_size != i.size_bytes
              )
            ORDER BY i.date_added DESC
            LIMIT ?;
        """.trimIndent()
        val cursor = db.rawQuery(query, arrayOf(limit.toString()))
        return cursor.use { parseCursorToScreenshots(it) }
    }

    open fun batchUpdateThumbnailCacheInfo(updates: List<ThumbnailCacheUpdate>) {
        if (updates.isEmpty() || !hasLiveDatabase) return
        db.beginTransaction()
        try {
            val cv = ContentValues()
            for (u in updates) {
                cv.clear()
                cv.put("thumbnail_path", u.thumbnailPath)
                cv.put("cached_source_modified", u.cachedSourceModified)
                cv.put("cached_source_size", u.cachedSourceSize)
                db.update("images", cv, "id = ?", arrayOf(u.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getTaggedImages(): List<ScreenshotItem> {
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   (SELECT GROUP_CONCAT(category_id, ',') FROM image_categories WHERE image_id = i.id AND is_primary = 0) AS additional_cat_ids,
                   (SELECT GROUP_CONCAT(collection_id, ',') FROM image_collections WHERE image_id = i.id) AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   o.raw_text AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.is_recycled = 0 AND i.is_hidden = 0
              AND a.tags_csv IS NOT NULL AND a.tags_csv != ''
            ORDER BY i.date_added DESC;
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        return cursor.use { parseCursorToScreenshots(it) }
    }

    open fun getTaggedImagesCount(): Int {
        val query = """
            SELECT COUNT(*) 
            FROM images i
            JOIN analysis_metadata a ON i.id = a.image_id
            WHERE i.is_recycled = 0 AND i.is_hidden = 0
              AND a.tags_csv IS NOT NULL AND a.tags_csv != '';
        """.trimIndent()
        val cursor = db.rawQuery(query, null)
        return cursor.use { if (it.moveToNext()) it.getInt(0) else 0 }
    }

    open fun getAllHiddenImages(): List<ScreenshotItem> {
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   (SELECT GROUP_CONCAT(category_id, ',') FROM image_categories WHERE image_id = i.id AND is_primary = 0) AS additional_cat_ids,
                   (SELECT GROUP_CONCAT(collection_id, ',') FROM image_collections WHERE image_id = i.id) AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   o.raw_text AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.is_hidden = 1 AND i.is_recycled = 0
            ORDER BY i.date_added DESC;
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        return cursor.use { parseCursorToScreenshots(it) }
    }

    open fun getAllRecycledImages(): List<ScreenshotItem> {
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   (SELECT GROUP_CONCAT(category_id, ',') FROM image_categories WHERE image_id = i.id AND is_primary = 0) AS additional_cat_ids,
                   (SELECT GROUP_CONCAT(collection_id, ',') FROM image_collections WHERE image_id = i.id) AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   o.raw_text AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.is_recycled = 1
            ORDER BY i.recycled_at DESC;
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        return cursor.use { parseCursorToScreenshots(it) }
    }

    open fun getImageById(id: Long): ScreenshotItem? {
        val query = """
            SELECT i.*, 
                   ic.category_id,
                   ic.provenance AS category_provenance,
                   (SELECT GROUP_CONCAT(category_id, ',') FROM image_categories WHERE image_id = i.id AND is_primary = 0) AS additional_cat_ids,
                   (SELECT GROUP_CONCAT(collection_id, ',') FROM image_collections WHERE image_id = i.id) AS collection_ids,
                   a.ai_title, a.ai_description, a.topic, a.subtopic,
                   a.content_type, a.purpose, a.source_platform,
                   a.tags_csv, a.concepts_csv, a.confidence,
                   a.confidence_level, a.uncertainty_reasons_csv, a.explanation,
                   a.model_version,
                   o.raw_text AS ocr_text, o.ocr_quality
            FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id AND ic.is_primary = 1
            LEFT JOIN analysis_metadata a ON i.id = a.image_id
            LEFT JOIN ocr_data o ON i.id = o.image_id
            WHERE i.id = ?;
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(id.toString()))
        return cursor.use {
            val list = parseCursorToScreenshots(it)
            list.firstOrNull()
        }
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        val cv = ContentValues().apply {
            put("is_favorite", if (favorite) 1 else 0)
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    fun setImagesHidden(ids: Set<Long>, isHidden: Boolean) {
        if (ids.isEmpty()) return
        val cv = ContentValues().apply {
            put("is_hidden", if (isHidden) 1 else 0)
        }
        db.beginTransaction()
        try {
            ids.forEach { id ->
                db.update("images", cv, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateHiddenVaultStatus(
        id: Long,
        isHidden: Boolean,
        vaultFilePath: String?,
        uriString: String,
        filePath: String,
        originalRelativePath: String? = null,
        originalDisplayName: String? = null,
        originalMimeType: String? = null,
        originalDateTaken: Long? = null,
        hiddenByFolderId: String? = null
    ) {
        val cv = ContentValues().apply {
            put("is_hidden", if (isHidden) 1 else 0)
            put("vault_file_path", vaultFilePath)
            put("uri", uriString)
            put("file_path", filePath)
            if (originalRelativePath != null) put("original_relative_path", originalRelativePath)
            if (originalDisplayName != null) put("original_display_name", originalDisplayName)
            if (originalMimeType != null) put("original_mime_type", originalMimeType)
            if (originalDateTaken != null) put("original_date_taken", originalDateTaken)
            if (isHidden) {
                if (hiddenByFolderId != null) put("hidden_by_folder_id", hiddenByFolderId)
            } else {
                putNull("hidden_by_folder_id")
            }
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    fun getImageEntityById(id: Long): ImageEntity? {
        val query = "SELECT * FROM images WHERE id = ? LIMIT 1;"
        val cursor = db.rawQuery(query, arrayOf(id.toString()))
        return cursor.use { c ->
            if (c.moveToFirst()) {
                val idCol = c.getColumnIndexOrThrow("id")
                val uriCol = c.getColumnIndexOrThrow("uri")
                val pathCol = c.getColumnIndexOrThrow("file_path")
                val nameCol = c.getColumnIndexOrThrow("filename")
                val mimeCol = c.getColumnIndex("mime_type")
                val sizeCol = c.getColumnIndexOrThrow("size_bytes")
                val widthCol = c.getColumnIndexOrThrow("width")
                val heightCol = c.getColumnIndexOrThrow("height")
                val addedCol = c.getColumnIndexOrThrow("date_added")
                val modCol = c.getColumnIndexOrThrow("date_modified")
                val shaCol = c.getColumnIndex("sha256_hash")
                val dhashCol = c.getColumnIndex("dhash")
                val phashCol = c.getColumnIndex("phash")
                val scCol = c.getColumnIndexOrThrow("is_screenshot")
                val favCol = c.getColumnIndexOrThrow("is_favorite")
                val hidCol = c.getColumnIndex("is_hidden")
                val recCol = c.getColumnIndexOrThrow("is_recycled")
                val recAtCol = c.getColumnIndex("recycled_at")
                val stCol = c.getColumnIndexOrThrow("status")
                val verCol = c.getColumnIndex("analysis_version")
                val tsCol = c.getColumnIndex("analysis_timestamp")
                val vaultCol = c.getColumnIndex("vault_file_path")
                val origRelCol = c.getColumnIndex("original_relative_path")
                val origDispCol = c.getColumnIndex("original_display_name")
                val origMimeCol = c.getColumnIndex("original_mime_type")
                val origDateCol = c.getColumnIndex("original_date_taken")
                val folderCol = c.getColumnIndex("hidden_by_folder_id")
                val thumbPathCol = c.getColumnIndex("thumbnail_path")
                val cachedModCol = c.getColumnIndex("cached_source_modified")
                val cachedSizeCol = c.getColumnIndex("cached_source_size")

                ImageEntity(
                    id = c.getLong(idCol),
                    uriString = c.getString(uriCol),
                    filePath = c.getString(pathCol),
                    filename = c.getString(nameCol),
                    mimeType = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) else null,
                    sizeBytes = c.getLong(sizeCol),
                    width = c.getInt(widthCol),
                    height = c.getInt(heightCol),
                    dateAdded = c.getLong(addedCol),
                    dateModified = c.getLong(modCol),
                    sha256Hash = if (shaCol != -1 && !c.isNull(shaCol)) c.getString(shaCol) else null,
                    dhash = if (dhashCol != -1 && !c.isNull(dhashCol)) c.getString(dhashCol) else null,
                    phash = if (phashCol != -1 && !c.isNull(phashCol)) c.getString(phashCol) else null,
                    isScreenshot = c.getInt(scCol) == 1,
                    isFavorite = c.getInt(favCol) == 1,
                    isHidden = if (hidCol != -1 && !c.isNull(hidCol)) c.getInt(hidCol) == 1 else false,
                    isRecycled = c.getInt(recCol) == 1,
                    recycledAt = if (recAtCol != -1 && !c.isNull(recAtCol)) c.getLong(recAtCol) else null,
                    status = c.getString(stCol),
                    analysisVersion = if (verCol != -1 && !c.isNull(verCol)) c.getString(verCol) else null,
                    analysisTimestamp = if (tsCol != -1 && !c.isNull(tsCol)) c.getLong(tsCol) else null,
                    vaultFilePath = if (vaultCol != -1 && !c.isNull(vaultCol)) c.getString(vaultCol) else null,
                    originalRelativePath = if (origRelCol != -1 && !c.isNull(origRelCol)) c.getString(origRelCol) else null,
                    originalDisplayName = if (origDispCol != -1 && !c.isNull(origDispCol)) c.getString(origDispCol) else null,
                    originalMimeType = if (origMimeCol != -1 && !c.isNull(origMimeCol)) c.getString(origMimeCol) else null,
                    originalDateTaken = if (origDateCol != -1 && !c.isNull(origDateCol)) c.getLong(origDateCol) else null,
                    hiddenByFolderId = if (folderCol != -1 && !c.isNull(folderCol)) c.getString(folderCol) else null,
                    thumbnailPath = if (thumbPathCol != -1 && !c.isNull(thumbPathCol)) c.getString(thumbPathCol) else null,
                    cachedSourceModified = if (cachedModCol != -1 && !c.isNull(cachedModCol)) c.getLong(cachedModCol) else 0L,
                    cachedSourceSize = if (cachedSizeCol != -1 && !c.isNull(cachedSizeCol)) c.getLong(cachedSizeCol) else 0L
                )
            } else null
        }
    }

    fun getHiddenImageIdsForCategory(categoryId: String): List<Long> {
        val query = """
            SELECT DISTINCT i.id FROM images i
            LEFT JOIN image_categories ic ON i.id = ic.image_id
            WHERE (i.hidden_by_folder_id = ? OR ic.category_id = ?)
              AND i.is_hidden = 1 AND i.vault_file_path IS NOT NULL
        """.trimIndent()
        val list = mutableListOf<Long>()
        val cursor = db.rawQuery(query, arrayOf(categoryId, categoryId))
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getLong(0))
            }
        }
        return list
    }

    fun getHiddenImageIdsForCollection(collectionId: String): List<Long> {
        val query = """
            SELECT DISTINCT i.id FROM images i
            LEFT JOIN image_collections ic ON i.id = ic.image_id
            WHERE (i.hidden_by_folder_id = ? OR ic.collection_id = ?)
              AND i.is_hidden = 1 AND i.vault_file_path IS NOT NULL
        """.trimIndent()
        val list = mutableListOf<Long>()
        val cursor = db.rawQuery(query, arrayOf(collectionId, collectionId))
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getLong(0))
            }
        }
        return list
    }

    open fun moveToRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("is_recycled", 1)
            put("recycled_at", now)
        }
        db.beginTransaction()
        try {
            ids.forEach { id ->
                db.update("images", cv, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun restoreFromRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val cv = ContentValues().apply {
            put("is_recycled", 0)
            putNull("recycled_at")
        }
        db.beginTransaction()
        try {
            ids.forEach { id ->
                db.update("images", cv, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun permanentlyDelete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        db.beginTransaction()
        try {
            ids.forEach { id ->
                try {
                    db.delete("search_fts", "image_id = ?", arrayOf(id.toString()))
                } catch (_: Exception) {}
                db.delete("images", "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun emptyRecycleBin() {
        try {
            db.execSQL("DELETE FROM search_fts WHERE image_id IN (SELECT id FROM images WHERE is_recycled = 1);")
        } catch (_: Exception) {}
        db.delete("images", "is_recycled = 1", null)
    }

    fun getAllExistingIds(): Set<Long> {
        val ids = mutableSetOf<Long>()
        val cursor = db.rawQuery("SELECT id FROM images", null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) {
                ids.add(c.getLong(idCol))
            }
        }
        return ids
    }

    fun getActiveExistingIds(): Set<Long> {
        val ids = mutableSetOf<Long>()
        val cursor = db.rawQuery("SELECT id FROM images WHERE is_recycled = 0 AND is_hidden = 0", null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) {
                ids.add(c.getLong(idCol))
            }
        }
        return ids
    }

    open fun getRecycledExistingIds(): Set<Long> {
        val ids = mutableSetOf<Long>()
        val cursor = db.rawQuery("SELECT id FROM images WHERE is_recycled = 1", null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) {
                ids.add(c.getLong(idCol))
            }
        }
        return ids
    }

    fun updateFingerprints(id: Long, sha256: String?, dhash: String?, phash: String?) {
        val cv = ContentValues().apply {
            sha256?.let { put("sha256_hash", it) }
            dhash?.let { put("dhash", it) }
            phash?.let { put("phash", it) }
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    fun getExistingFingerprints(): List<Triple<Long, String?, String?>> {
        val list = mutableListOf<Triple<Long, String?, String?>>()
        val cursor = db.rawQuery("SELECT id, sha256_hash, dhash FROM images WHERE is_recycled = 0 AND is_hidden = 0", null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val shaCol = c.getColumnIndexOrThrow("sha256_hash")
            val dhashCol = c.getColumnIndexOrThrow("dhash")
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val sha = if (!c.isNull(shaCol)) c.getString(shaCol) else null
                val dhash = if (!c.isNull(dhashCol)) c.getString(dhashCol) else null
                list.add(Triple(id, sha, dhash))
            }
        }
        return list
    }

    open fun getExistingMetadataMap(): Map<Long, ExistingImageMeta> {
        val map = mutableMapOf<Long, ExistingImageMeta>()
        val cursor = db.rawQuery(
            """
            SELECT id, uri, date_modified, size_bytes, dhash, is_hidden, is_recycled, status,
                   analysis_timestamp, thumbnail_path, cached_source_modified, cached_source_size
            FROM images
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val uriCol = c.getColumnIndexOrThrow("uri")
            val modCol = c.getColumnIndexOrThrow("date_modified")
            val sizeCol = c.getColumnIndexOrThrow("size_bytes")
            val dhashCol = c.getColumnIndexOrThrow("dhash")
            val hidCol = c.getColumnIndex("is_hidden")
            val recCol = c.getColumnIndexOrThrow("is_recycled")
            val statusCol = c.getColumnIndexOrThrow("status")
            val tsCol = c.getColumnIndexOrThrow("analysis_timestamp")
            val thumbPathCol = c.getColumnIndex("thumbnail_path")
            val cachedModCol = c.getColumnIndex("cached_source_modified")
            val cachedSizeCol = c.getColumnIndex("cached_source_size")
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                map[id] = ExistingImageMeta(
                    id = id,
                    uriString = c.getString(uriCol),
                    dateModified = c.getLong(modCol),
                    sizeBytes = c.getLong(sizeCol),
                    dhash = if (!c.isNull(dhashCol)) c.getString(dhashCol) else null,
                    isHidden = if (hidCol != -1 && !c.isNull(hidCol)) c.getInt(hidCol) == 1 else false,
                    isRecycled = c.getInt(recCol) == 1,
                    status = c.getString(statusCol),
                    analysisTimestamp = if (!c.isNull(tsCol)) c.getLong(tsCol) else null,
                    thumbnailPath = if (thumbPathCol != -1 && !c.isNull(thumbPathCol)) c.getString(thumbPathCol) else null,
                    cachedSourceModified = if (cachedModCol != -1 && !c.isNull(cachedModCol)) c.getLong(cachedModCol) else 0L,
                    cachedSourceSize = if (cachedSizeCol != -1 && !c.isNull(cachedSizeCol)) c.getLong(cachedSizeCol) else 0L
                )
            }
        }
        return map
    }

    open fun updateThumbnailCacheInfo(
        id: Long,
        thumbnailPath: String?,
        cachedSourceModified: Long,
        cachedSourceSize: Long
    ) {
        val cv = ContentValues().apply {
            put("thumbnail_path", thumbnailPath)
            put("cached_source_modified", cachedSourceModified)
            put("cached_source_size", cachedSourceSize)
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    fun invalidateAnalysis(id: Long) {
        val cv = ContentValues().apply {
            put("status", "PENDING")
            putNull("analysis_version")
            putNull("analysis_timestamp")
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
        try {
            db.delete("analysis_metadata", "image_id = ?", arrayOf(id.toString()))
            db.delete("embeddings", "image_id = ?", arrayOf(id.toString()))
            db.delete("search_fts", "image_id = ?", arrayOf(id.toString()))
        } catch (_: Exception) {}
    }

    fun updateMetadata(id: Long, dateModified: Long, sizeBytes: Long, width: Int, height: Int) {
        val cv = ContentValues().apply {
            put("date_modified", dateModified)
            put("size_bytes", sizeBytes)
            put("width", width)
            put("height", height)
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    fun markImageAnalyzed(id: Long, analysisVersion: String, timestamp: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("status", "ANALYZED")
            put("analysis_version", analysisVersion)
            put("analysis_timestamp", timestamp)
        }
        db.update("images", cv, "id = ?", arrayOf(id.toString()))
    }

    private fun parseCursorToScreenshots(
        cursor: Cursor,
        additionalCatsByImage: Map<Long, List<String>>? = null,
        collectionsByImage: Map<Long, List<String>>? = null
    ): List<ScreenshotItem> {
        val list = mutableListOf<ScreenshotItem>()
        val idCol = cursor.getColumnIndexOrThrow("id")
        val uriCol = cursor.getColumnIndexOrThrow("uri")
        val pathCol = cursor.getColumnIndexOrThrow("file_path")
        val nameCol = cursor.getColumnIndexOrThrow("filename")
        val sizeCol = cursor.getColumnIndexOrThrow("size_bytes")
        val widthCol = cursor.getColumnIndexOrThrow("width")
        val heightCol = cursor.getColumnIndexOrThrow("height")
        val addedCol = cursor.getColumnIndexOrThrow("date_added")
        val modCol = cursor.getColumnIndexOrThrow("date_modified")
        val screenshotCol = cursor.getColumnIndexOrThrow("is_screenshot")
        val favCol = cursor.getColumnIndexOrThrow("is_favorite")
        val hiddenCol = cursor.getColumnIndex("is_hidden")
        val recycledCol = cursor.getColumnIndexOrThrow("is_recycled")
        val recAtCol = cursor.getColumnIndexOrThrow("recycled_at")
        val catCol = cursor.getColumnIndex("category_id")
        val provCol = cursor.getColumnIndex("category_provenance")
        val addCatCol = cursor.getColumnIndex("additional_cat_ids")
        val titleCol = cursor.getColumnIndex("ai_title")
        val descCol = cursor.getColumnIndex("ai_description")
        val topicCol = cursor.getColumnIndex("topic")
        val subtopicCol = cursor.getColumnIndex("subtopic")
        val typeCol = cursor.getColumnIndex("content_type")
        val purposeCol = cursor.getColumnIndex("purpose")
        val platformCol = cursor.getColumnIndex("source_platform")
        val tagsCol = cursor.getColumnIndex("tags_csv")
        val conceptsCol = cursor.getColumnIndex("concepts_csv")
        val confCol = cursor.getColumnIndex("confidence")
        val confLevelCol = cursor.getColumnIndex("confidence_level")
        val uncertCol = cursor.getColumnIndex("uncertainty_reasons_csv")
        val explCol = cursor.getColumnIndex("explanation")
        val timeCol = cursor.getColumnIndex("analysis_timestamp")
        val collCol = cursor.getColumnIndex("collection_ids")
        val modelVerCol = cursor.getColumnIndex("model_version")
        val ocrCol = cursor.getColumnIndex("ocr_text")
        val ocrQualCol = cursor.getColumnIndex("ocr_quality")
        val shaCol = cursor.getColumnIndex("sha256_hash")
        val dhashCol = cursor.getColumnIndex("dhash")
        val phashCol = cursor.getColumnIndex("phash")
        val vaultCol = cursor.getColumnIndex("vault_file_path")
        val origRelCol = cursor.getColumnIndex("original_relative_path")
        val origDispCol = cursor.getColumnIndex("original_display_name")
        val origMimeCol = cursor.getColumnIndex("original_mime_type")
        val origDateCol = cursor.getColumnIndex("original_date_taken")
        val folderCol = cursor.getColumnIndex("hidden_by_folder_id")
        val thumbPathCol = cursor.getColumnIndex("thumbnail_path")
        val cachedModCol = cursor.getColumnIndex("cached_source_modified")
        val cachedSizeCol = cursor.getColumnIndex("cached_source_size")

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val uriStr = cursor.getString(uriCol)
            val tags = if (tagsCol != -1 && !cursor.isNull(tagsCol)) cursor.getString(tagsCol).split(",").filter { it.isNotBlank() } else emptyList()
            val concepts = if (conceptsCol != -1 && !cursor.isNull(conceptsCol)) cursor.getString(conceptsCol).split(",").filter { it.isNotBlank() } else emptyList()
            val collectionIds = collectionsByImage?.get(id)
                ?: if (collCol != -1 && !cursor.isNull(collCol)) {
                    cursor.getString(collCol).split(",").filter { it.isNotBlank() }
                } else emptyList()
            val additionalCategoryIds = additionalCatsByImage?.get(id)
                ?: if (addCatCol != -1 && !cursor.isNull(addCatCol)) {
                    cursor.getString(addCatCol).split(",").filter { it.isNotBlank() }
                } else emptyList()
            val analysisTimestamp = if (timeCol != -1 && !cursor.isNull(timeCol)) cursor.getLong(timeCol) else null
            val provStr = if (provCol != -1 && !cursor.isNull(provCol)) cursor.getString(provCol) else null
            val confLevelStr = if (confLevelCol != -1 && !cursor.isNull(confLevelCol)) cursor.getString(confLevelCol) else null
            val uncertList = if (uncertCol != -1 && !cursor.isNull(uncertCol)) {
                cursor.getString(uncertCol).split(";").filter { it.isNotBlank() }
            } else emptyList()
            val explStr = if (explCol != -1 && !cursor.isNull(explCol)) cursor.getString(explCol) else null

            list.add(
                ScreenshotItem(
                    id = id,
                    uri = Uri.parse(uriStr),
                    filePath = cursor.getString(pathCol),
                    filename = cursor.getString(nameCol),
                    sizeBytes = cursor.getLong(sizeCol),
                    width = cursor.getInt(widthCol),
                    height = cursor.getInt(heightCol),
                    dateAdded = cursor.getLong(addedCol),
                    dateModified = cursor.getLong(modCol),
                    isScreenshot = cursor.getInt(screenshotCol) == 1,
                    isFavorite = cursor.getInt(favCol) == 1,
                    isHidden = if (hiddenCol != -1 && !cursor.isNull(hiddenCol)) cursor.getInt(hiddenCol) == 1 else false,
                    isRecycled = cursor.getInt(recycledCol) == 1,
                    recycledAt = if (!cursor.isNull(recAtCol)) cursor.getLong(recAtCol) else null,
                    categoryId = if (catCol != -1 && !cursor.isNull(catCol)) cursor.getString(catCol) else null,
                    additionalCategoryIds = additionalCategoryIds,
                    tags = tags,
                    collectionIds = collectionIds,
                    relatedConcepts = concepts,
                    aiTitle = if (titleCol != -1 && !cursor.isNull(titleCol)) cursor.getString(titleCol) else null,
                    aiDescription = if (descCol != -1 && !cursor.isNull(descCol)) cursor.getString(descCol) else null,
                    topic = if (topicCol != -1 && !cursor.isNull(topicCol)) cursor.getString(topicCol) else null,
                    subtopic = if (subtopicCol != -1 && !cursor.isNull(subtopicCol)) cursor.getString(subtopicCol) else null,
                    contentType = if (typeCol != -1 && !cursor.isNull(typeCol)) cursor.getString(typeCol) else null,
                    purpose = if (purposeCol != -1 && !cursor.isNull(purposeCol)) cursor.getString(purposeCol) else null,
                    sourcePlatform = if (platformCol != -1 && !cursor.isNull(platformCol)) cursor.getString(platformCol) else null,
                    confidence = if (confCol != -1 && !cursor.isNull(confCol)) cursor.getFloat(confCol) else null,
                    confidenceLevel = confLevelStr,
                    uncertaintyReasons = uncertList,
                    explanation = explStr,
                    categoryProvenance = provStr,
                    analysisVersion = if (modelVerCol != -1 && !cursor.isNull(modelVerCol)) cursor.getString(modelVerCol) else null,
                    analysisTimestamp = analysisTimestamp,
                    ocrText = if (ocrCol != -1 && !cursor.isNull(ocrCol)) cursor.getString(ocrCol) else null,
                    ocrQuality = if (ocrQualCol != -1 && !cursor.isNull(ocrQualCol)) cursor.getFloat(ocrQualCol) else null,
                    sha256Hash = if (shaCol != -1 && !cursor.isNull(shaCol)) cursor.getString(shaCol) else null,
                    dhash = if (dhashCol != -1 && !cursor.isNull(dhashCol)) cursor.getString(dhashCol) else null,
                    phash = if (phashCol != -1 && !cursor.isNull(phashCol)) cursor.getString(phashCol) else null,
                    vaultFilePath = if (vaultCol != -1 && !cursor.isNull(vaultCol)) cursor.getString(vaultCol) else null,
                    originalRelativePath = if (origRelCol != -1 && !cursor.isNull(origRelCol)) cursor.getString(origRelCol) else null,
                    originalDisplayName = if (origDispCol != -1 && !cursor.isNull(origDispCol)) cursor.getString(origDispCol) else null,
                    originalMimeType = if (origMimeCol != -1 && !cursor.isNull(origMimeCol)) cursor.getString(origMimeCol) else null,
                    originalDateTaken = if (origDateCol != -1 && !cursor.isNull(origDateCol)) cursor.getLong(origDateCol) else null,
                    hiddenByFolderId = if (folderCol != -1 && !cursor.isNull(folderCol)) cursor.getString(folderCol) else null,
                    thumbnailPath = if (thumbPathCol != -1 && !cursor.isNull(thumbPathCol)) cursor.getString(thumbPathCol) else null,
                    cachedSourceModified = if (cachedModCol != -1 && !cursor.isNull(cachedModCol)) cursor.getLong(cachedModCol) else 0L,
                    cachedSourceSize = if (cachedSizeCol != -1 && !cursor.isNull(cachedSizeCol)) cursor.getLong(cachedSizeCol) else 0L
                )
            )
        }
        return list
    }
}
