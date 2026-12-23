package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder

data class OcrRecord(
    val imageId: Long,
    val rawText: String,
    val normalizedText: String,
    val blocksJson: String? = null,
    val detectedLanguage: String? = null,
    val confidence: Float = 1.0f,
    val ocrQuality: Float = 1.0f,
    val extractedAt: Long = System.currentTimeMillis()
)

data class AnalysisRecord(
    val imageId: Long,
    val aiTitle: String? = null,
    val aiDescription: String? = null,
    val topic: String? = null,
    val subtopic: String? = null,
    val contentType: String? = null,
    val purpose: String? = null,
    val sourcePlatform: String? = null,
    val tags: List<String> = emptyList(),
    val concepts: List<String> = emptyList(),
    val confidence: Float = 1.0f,
    val confidenceLevel: String = "MEDIUM",
    val uncertaintyReasons: List<String> = emptyList(),
    val explanation: String? = null,
    val modelVersion: String = "1.0",
    val analyzedAt: Long = System.currentTimeMillis(),
    val understandingJson: String? = null
)

class OcrDao(private val db: SQLiteDatabase) {

    fun saveOcrResult(record: OcrRecord) {
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("image_id", record.imageId)
                put("raw_text", record.rawText)
                put("normalized_text", record.normalizedText)
                put("blocks_json", record.blocksJson)
                put("detected_language", record.detectedLanguage)
                put("confidence", record.confidence)
                put("ocr_quality", record.ocrQuality)
                put("extracted_at", record.extractedAt)
            }
            db.insertWithOnConflict("ocr_data", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            // Update FTS virtual table without erasing existing analysis fields
            try {
                val existingCursor = db.rawQuery(
                    "SELECT image_id FROM search_fts WHERE image_id = ?",
                    arrayOf(record.imageId.toString())
                )
                val exists = existingCursor.use { it.moveToNext() }
                if (exists) {
                    db.execSQL(
                        "UPDATE search_fts SET content = ? WHERE image_id = ?;",
                        arrayOf(record.rawText, record.imageId.toString())
                    )
                } else {
                    val ftsCv = ContentValues().apply {
                        put("image_id", record.imageId)
                        put("content", record.rawText)
                    }
                    db.insert("search_fts", null, ftsCv)
                }
            } catch (_: Exception) {
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearAllOcrData() {
        db.beginTransaction()
        try {
            db.delete("ocr_data", null, null)
            db.delete("search_fts", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveSensitiveStatus(
        imageId: Long,
        scanResult: com.example.photo.engine.security.SensitiveDocScanResult
    ) {
        if (imageId <= 0L) return
        runCatching {
            val cv = ContentValues().apply {
                put("is_sensitive_doc", if (scanResult.isSensitiveDoc) 1 else 0)
                put("sensitive_doc_reasons", scanResult.reasonsSummary)
                put(
                    "sensitive_boxes_json",
                    com.example.photo.engine.security.SensitiveDocShieldScanner.serializeRegionsJson(scanResult.boundingRegions)
                )
            }
            db.update("images", cv, "id = ?", arrayOf(imageId.toString()))
        }
    }

    fun getSensitiveStatus(
        imageId: Long
    ): com.example.photo.engine.security.SensitiveDocScanResult? {
        if (imageId <= 0L) return null
        return runCatching {
            db.rawQuery(
                "SELECT is_sensitive_doc, sensitive_doc_reasons, sensitive_boxes_json FROM images WHERE id = ? LIMIT 1",
                arrayOf(imageId.toString())
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                val flagged = c.getInt(0) == 1
                val reasons = c.getString(1).orEmpty()
                val regions = com.example.photo.engine.security.SensitiveDocShieldScanner.parseRegionsJson(c.getString(2))
                com.example.photo.engine.security.SensitiveDocScanResult(
                    isSensitiveDoc = flagged,
                    categories = regions.map { it.category }.distinct(),
                    reasonsSummary = reasons,
                    boundingRegions = regions
                )
            }
        }.getOrNull()
    }
}

open class AnalysisDao(private val db: SQLiteDatabase) {

    fun saveAnalysisResult(record: AnalysisRecord) {
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("image_id", record.imageId)
                put("ai_title", record.aiTitle)
                put("ai_description", record.aiDescription)
                put("topic", record.topic)
                put("subtopic", record.subtopic)
                put("content_type", record.contentType)
                put("purpose", record.purpose)
                put("source_platform", record.sourcePlatform)
                put("tags_csv", record.tags.joinToString(","))
                put("concepts_csv", record.concepts.joinToString(","))
                put("confidence", record.confidence)
                put("confidence_level", record.confidenceLevel)
                put("uncertainty_reasons_csv", record.uncertaintyReasons.joinToString(";"))
                if (record.explanation != null) {
                    put("explanation", record.explanation)
                }
                put("model_version", record.modelVersion)
                put("analyzed_at", record.analyzedAt)
                if (record.understandingJson != null) {
                    put("understanding_json", record.understandingJson)
                }
            }
            db.insertWithOnConflict("analysis_metadata", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            // Update search_fts with title, tags, topics, concepts
            try {
                val ftsCursor = db.rawQuery("SELECT image_id FROM search_fts WHERE image_id = ?", arrayOf(record.imageId.toString()))
                val exists = ftsCursor.use { it.moveToNext() }
                if (exists) {
                    db.execSQL(
                        """
                        UPDATE search_fts 
                        SET title = ?, topics = ?, tags = ?, concepts = ?
                        WHERE image_id = ?;
                        """.trimIndent(),
                        arrayOf(
                            record.aiTitle ?: "",
                            "${record.topic ?: ""} ${record.subtopic ?: ""}",
                            record.tags.joinToString(" "),
                            record.concepts.joinToString(" "),
                            record.imageId.toString()
                        )
                    )
                } else {
                    val ftsCv = ContentValues().apply {
                        put("image_id", record.imageId)
                        put("title", record.aiTitle ?: "")
                        put("content", "")
                        put("topics", "${record.topic ?: ""} ${record.subtopic ?: ""}")
                        put("tags", record.tags.joinToString(" "))
                        put("concepts", record.concepts.joinToString(" "))
                    }
                    db.insert("search_fts", null, ftsCv)
                }
            } catch (_: Exception) {
            }

            // Update status on image record
            val imgCv = ContentValues().apply {
                put("status", "ANALYZED")
                put("analysis_version", record.modelVersion)
                put("analysis_timestamp", record.analyzedAt)
            }
            db.update("images", imgCv, "id = ?", arrayOf(record.imageId.toString()))

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveEmbedding(imageId: Long, embedding: FloatArray) {
        val buffer = java.nio.ByteBuffer.allocate(embedding.size * 4)
        buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN)
        embedding.forEach { buffer.putFloat(it) }

        val cv = ContentValues().apply {
            put("image_id", imageId)
            put("dimension", embedding.size)
            put("vector_blob", buffer.array())
            put("created_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("embeddings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun getAllEmbeddings(): List<Pair<Long, FloatArray>> {
        val list = mutableListOf<Pair<Long, FloatArray>>()
        val cursor = db.rawQuery("SELECT image_id, dimension, vector_blob FROM embeddings", null)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("image_id")
            val dimCol = c.getColumnIndexOrThrow("dimension")
            val blobCol = c.getColumnIndexOrThrow("vector_blob")
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val dim = c.getInt(dimCol)
                val bytes = c.getBlob(blobCol)
                val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                val floats = FloatArray(dim)
                for (i in 0 until dim) {
                    floats[i] = buffer.float
                }
                list.add(Pair(id, floats))
            }
        }
        return list
    }

    fun updateTags(imageId: Long, tags: List<String>) {
        val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val tagsCsv = cleanTags.joinToString(",")
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("tags_csv", tagsCsv)
            }
            val cursor = db.rawQuery("SELECT image_id FROM analysis_metadata WHERE image_id = ?", arrayOf(imageId.toString()))
            val exists = cursor.use { it.moveToNext() }
            if (exists) {
                db.update("analysis_metadata", cv, "image_id = ?", arrayOf(imageId.toString()))
            } else {
                cv.put("image_id", imageId)
                cv.put("analyzed_at", System.currentTimeMillis())
                db.insertWithOnConflict("analysis_metadata", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            // Sync with search_fts
            try {
                val ftsCursor = db.rawQuery("SELECT image_id FROM search_fts WHERE image_id = ?", arrayOf(imageId.toString()))
                val ftsExists = ftsCursor.use { it.moveToNext() }
                if (ftsExists) {
                    db.execSQL(
                        "UPDATE search_fts SET tags = ? WHERE image_id = ?",
                        arrayOf(cleanTags.joinToString(" "), imageId.toString())
                    )
                } else {
                    val ftsCv = ContentValues().apply {
                        put("image_id", imageId)
                        put("tags", cleanTags.joinToString(" "))
                    }
                    db.insert("search_fts", null, ftsCv)
                }
            } catch (_: Exception) {}

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getAllUniqueTags(): List<String> {
        val tags = mutableSetOf<String>()
        val cursor = db.rawQuery("SELECT tags_csv FROM analysis_metadata WHERE tags_csv IS NOT NULL AND tags_csv != ''", null)
        cursor.use { c ->
            while (c.moveToNext()) {
                val csv = c.getString(0)
                if (!csv.isNullOrBlank()) {
                    csv.split(",").forEach { raw ->
                        val cleaned = raw.trim().trimStart('#').trim()
                        if (cleaned.isNotEmpty() && com.example.photo.engine.intelligence.OcrTagCleaner.isPlausibleTag(cleaned)) {
                            tags.add(cleaned)
                        }
                    }
                }
            }
        }
        return tags.sorted()
    }

    fun getAnalysisResult(imageId: Long): AnalysisRecord? {
        val cursor = db.rawQuery(
            """
            SELECT ai_title, ai_description, topic, subtopic, content_type, purpose, source_platform, 
                   tags_csv, concepts_csv, confidence, model_version, analyzed_at, understanding_json,
                   confidence_level, uncertainty_reasons_csv, explanation
            FROM analysis_metadata 
            WHERE image_id = ?
            """.trimIndent(),
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            if (c.moveToFirst()) {
                val tagsStr = c.getString(7) ?: ""
                val conceptsStr = c.getString(8) ?: ""
                val uncertStr = if (c.columnCount > 14 && !c.isNull(14)) c.getString(14) else ""
                return AnalysisRecord(
                    imageId = imageId,
                    aiTitle = c.getString(0),
                    aiDescription = c.getString(1),
                    topic = c.getString(2),
                    subtopic = c.getString(3),
                    contentType = c.getString(4),
                    purpose = c.getString(5),
                    sourcePlatform = c.getString(6),
                    tags = if (tagsStr.isNotBlank()) tagsStr.split(",") else emptyList(),
                    concepts = if (conceptsStr.isNotBlank()) conceptsStr.split(",") else emptyList(),
                    confidence = c.getFloat(9),
                    modelVersion = c.getString(10) ?: "1.0",
                    analyzedAt = c.getLong(11),
                    understandingJson = if (c.columnCount > 12 && !c.isNull(12)) c.getString(12) else null,
                    confidenceLevel = if (c.columnCount > 13 && !c.isNull(13)) c.getString(13) else "MEDIUM",
                    uncertaintyReasons = if (uncertStr.isNotBlank()) uncertStr.split(";").filter { it.isNotBlank() } else emptyList(),
                    explanation = if (c.columnCount > 15 && !c.isNull(15)) c.getString(15) else null
                )
            }
        }
        return null
    }

    fun clearAllAnalysisData() {
        db.beginTransaction()
        try {
            db.delete("analysis_metadata", null, null)
            db.delete("embeddings", null, null)
            val cv = ContentValues().apply {
                put("status", "PENDING")
                putNull("analysis_version")
                putNull("analysis_timestamp")
            }
            db.update("images", cv, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

open class SearchDao(private val db: SQLiteDatabase) {

    private fun appendFilterClauses(
        sqlBuilder: StringBuilder,
        args: MutableList<String>,
        filter: FilterCriteria
    ) {
        if (filter.onlyFavorites) {
            sqlBuilder.append(" AND i.is_favorite = 1")
        }
        if (filter.startDate != null) {
            sqlBuilder.append(" AND i.date_added >= ?")
            args.add(filter.startDate.toString())
        }
        if (filter.endDate != null) {
            sqlBuilder.append(" AND i.date_added <= ?")
            args.add(filter.endDate.toString())
        }
        if (filter.categoryId != null) {
            sqlBuilder.append(" AND EXISTS (SELECT 1 FROM image_categories ic WHERE ic.image_id = i.id AND ic.category_id = ?)")
            args.add(filter.categoryId)
        }
        if (filter.collectionId != null) {
            sqlBuilder.append(" AND EXISTS (SELECT 1 FROM image_collections col WHERE col.image_id = i.id AND col.collection_id = ?)")
            args.add(filter.collectionId)
        }
        if (filter.contentType != null) {
            sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND LOWER(a.content_type) = LOWER(?))")
            args.add(filter.contentType)
        }
        if (filter.tag != null) {
            sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND LOWER(a.tags_csv) LIKE ?)")
            args.add("%${filter.tag.lowercase()}%")
        }
        when (filter.imageType) {
            com.example.photo.model.ImageTypeFilter.SCREENSHOTS -> sqlBuilder.append(" AND i.is_screenshot = 1")
            com.example.photo.model.ImageTypeFilter.PHOTOS -> sqlBuilder.append(" AND i.is_screenshot = 0")
            com.example.photo.model.ImageTypeFilter.CODE -> sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = 'Code')")
            com.example.photo.model.ImageTypeFilter.DOCUMENTS -> sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (a.content_type = 'Document' OR a.topic LIKE '%document%' OR a.topic LIKE '%bill%' OR a.topic LIKE '%receipt%'))")
            else -> Unit
        }
    }

    private fun appendMultiFieldTermClause(
        sqlBuilder: StringBuilder,
        args: MutableList<String>,
        term: String,
        ocrEnabled: Boolean,
        topicEnabled: Boolean
    ) {
        val likeArg = "%${term.lowercase()}%"
        sqlBuilder.append("(LOWER(i.filename) LIKE ?")
        args.add(likeArg)

        if (ocrEnabled) {
            sqlBuilder.append(" OR EXISTS (SELECT 1 FROM ocr_data o WHERE o.image_id = i.id AND LOWER(o.raw_text) LIKE ?)")
            args.add(likeArg)
        }
        // Always include user/extracted tags; include full AI analysis fields when topicEnabled
        if (topicEnabled) {
            sqlBuilder.append(
                " OR EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (" +
                    "LOWER(a.topic) LIKE ? OR LOWER(a.subtopic) LIKE ? OR LOWER(a.tags_csv) LIKE ? OR " +
                    "LOWER(a.concepts_csv) LIKE ? OR LOWER(a.ai_title) LIKE ? OR LOWER(a.ai_description) LIKE ? OR " +
                    "LOWER(a.content_type) LIKE ? OR LOWER(a.explanation) LIKE ? OR " +
                    "LOWER(a.purpose) LIKE ? OR LOWER(a.source_platform) LIKE ?))"
            )
            repeat(10) { args.add(likeArg) }
        } else {
            sqlBuilder.append(" OR EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND LOWER(a.tags_csv) LIKE ?)")
            args.add(likeArg)
        }
        // Match image_categories join table (excluding hidden categories)
        sqlBuilder.append(
            " OR EXISTS (SELECT 1 FROM image_categories ic JOIN categories c ON ic.category_id = c.id " +
                "WHERE ic.image_id = i.id AND c.is_hidden = 0 AND LOWER(c.name) LIKE ?)"
        )
        args.add(likeArg)
        sqlBuilder.append(")")
    }

    companion object {
        private const val FTS_CHECKPOINT_KEY = "fts_backfill_generation"
        private const val CURRENT_FTS_GENERATION = 2L
    }

    /**
     * Verifies FTS index coverage against active images on startup/migration and performs
     * a full FTS rebuild/backfill whenever counts mismatch or the FTS sync generation is behind.
     */
    fun ensureFtsIndexed(forceRebuild: Boolean = false) {
        try {
            val activeCount = db.rawQuery(
                "SELECT COUNT(*) FROM images WHERE is_recycled = 0 AND is_hidden = 0;",
                null
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

            val ftsCount = try {
                db.rawQuery("SELECT COUNT(*) FROM search_fts;", null)
                    .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            } catch (_: Exception) {
                0L
            }

            val recordedGen = try {
                db.rawQuery(
                    "SELECT last_generation FROM scan_checkpoints WHERE checkpoint_key = ?;",
                    arrayOf(FTS_CHECKPOINT_KEY)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            } catch (_: Exception) {
                0L
            }

            val needsFullRebuild = forceRebuild ||
                recordedGen < CURRENT_FTS_GENERATION ||
                (activeCount > 0L && ftsCount != activeCount)

            val querySql = if (needsFullRebuild) {
                """
                SELECT i.id, i.filename,
                       COALESCE(o.raw_text, '') AS raw_text,
                       COALESCE(a.ai_title, '') AS ai_title,
                       COALESCE(a.ai_description, '') AS ai_description,
                       COALESCE(a.topic, '') AS topic,
                       COALESCE(a.subtopic, '') AS subtopic,
                       COALESCE(a.content_type, '') AS content_type,
                       COALESCE(a.tags_csv, '') AS tags_csv,
                       COALESCE(a.concepts_csv, '') AS concepts_csv,
                       COALESCE((
                           SELECT GROUP_CONCAT(c.name, ' ')
                           FROM image_categories ic
                           JOIN categories c ON ic.category_id = c.id
                           WHERE ic.image_id = i.id AND c.is_hidden = 0
                       ), '') AS cat_names
                FROM images i
                LEFT JOIN ocr_data o ON i.id = o.image_id
                LEFT JOIN analysis_metadata a ON i.id = a.image_id
                WHERE i.is_recycled = 0 AND i.is_hidden = 0;
                """.trimIndent()
            } else {
                """
                SELECT i.id, i.filename,
                       COALESCE(o.raw_text, '') AS raw_text,
                       COALESCE(a.ai_title, '') AS ai_title,
                       COALESCE(a.ai_description, '') AS ai_description,
                       COALESCE(a.topic, '') AS topic,
                       COALESCE(a.subtopic, '') AS subtopic,
                       COALESCE(a.content_type, '') AS content_type,
                       COALESCE(a.tags_csv, '') AS tags_csv,
                       COALESCE(a.concepts_csv, '') AS concepts_csv,
                       COALESCE((
                           SELECT GROUP_CONCAT(c.name, ' ')
                           FROM image_categories ic
                           JOIN categories c ON ic.category_id = c.id
                           WHERE ic.image_id = i.id AND c.is_hidden = 0
                       ), '') AS cat_names
                FROM images i
                LEFT JOIN ocr_data o ON i.id = o.image_id
                LEFT JOIN analysis_metadata a ON i.id = a.image_id
                WHERE i.is_recycled = 0 AND i.is_hidden = 0
                  AND NOT EXISTS (SELECT 1 FROM search_fts sf WHERE sf.image_id = i.id);
                """.trimIndent()
            }

            val rows = mutableListOf<ContentValues>()
            db.rawQuery(querySql, null).use { c ->
                while (c.moveToNext()) {
                    val cv = ContentValues().apply {
                        put("image_id", c.getLong(0))
                        put("title", "${c.getString(1)} ${c.getString(3)}".trim())
                        put("content", c.getString(2))
                        put("tags", c.getString(8).replace(',', ' '))
                        put("topics", "${c.getString(5)} ${c.getString(6)} ${c.getString(7)}".trim())
                        put("concepts", "${c.getString(10)} ${c.getString(9).replace(',', ' ')} ${c.getString(4)}".trim())
                    }
                    rows.add(cv)
                }
            }

            if (needsFullRebuild || rows.isNotEmpty()) {
                db.beginTransaction()
                try {
                    if (needsFullRebuild) {
                        db.delete("search_fts", null, null)
                    }
                    for (cv in rows) {
                        db.insert("search_fts", null, cv)
                    }
                    try {
                        db.execSQL("INSERT INTO search_fts(search_fts) VALUES('rebuild');")
                    } catch (_: Exception) {}

                    val cpCv = ContentValues().apply {
                        put("checkpoint_key", FTS_CHECKPOINT_KEY)
                        put("last_scan_timestamp", System.currentTimeMillis())
                        put("last_media_id", activeCount)
                        put("last_generation", CURRENT_FTS_GENERATION)
                        put("updated_at", System.currentTimeMillis())
                    }
                    db.insertWithOnConflict("scan_checkpoints", null, cpCv, SQLiteDatabase.CONFLICT_REPLACE)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            try {
                android.util.Log.i(
                    "SearchDao",
                    "ensureFtsIndexed(rebuild=$needsFullRebuild) synced ${rows.size} rows (active=$activeCount, prevFts=$ftsCount)"
                )
            } catch (_: Throwable) {}
        } catch (e: Exception) {
            try { android.util.Log.e("SearchDao", "ensureFtsIndexed failed", e) } catch (_: Throwable) {}
        }
    }

    /**
     * Syncs a single active image's full metadata + category names into search_fts.
     */
    fun syncImageToFts(imageId: Long) {
        try {
            val sql = """
                SELECT i.id, i.filename, i.is_recycled, i.is_hidden,
                       COALESCE(o.raw_text, '') AS raw_text,
                       COALESCE(a.ai_title, '') AS ai_title,
                       COALESCE(a.ai_description, '') AS ai_description,
                       COALESCE(a.topic, '') AS topic,
                       COALESCE(a.subtopic, '') AS subtopic,
                       COALESCE(a.content_type, '') AS content_type,
                       COALESCE(a.tags_csv, '') AS tags_csv,
                       COALESCE(a.concepts_csv, '') AS concepts_csv,
                       COALESCE((
                           SELECT GROUP_CONCAT(c.name, ' ')
                           FROM image_categories ic
                           JOIN categories c ON ic.category_id = c.id
                           WHERE ic.image_id = i.id AND c.is_hidden = 0
                       ), '') AS cat_names
                FROM images i
                LEFT JOIN ocr_data o ON i.id = o.image_id
                LEFT JOIN analysis_metadata a ON i.id = a.image_id
                WHERE i.id = ? LIMIT 1;
            """.trimIndent()

            db.rawQuery(sql, arrayOf(imageId.toString())).use { c ->
                db.delete("search_fts", "image_id = ?", arrayOf(imageId.toString()))
                if (c.moveToFirst()) {
                    val isRecycled = c.getInt(2) == 1
                    val isHidden = c.getInt(3) == 1
                    if (!isRecycled && !isHidden) {
                        val cv = ContentValues().apply {
                            put("image_id", c.getLong(0))
                            put("title", "${c.getString(1)} ${c.getString(5)}".trim())
                            put("content", c.getString(4))
                            put("tags", c.getString(10).replace(',', ' '))
                            put("topics", "${c.getString(7)} ${c.getString(8)} ${c.getString(9)}".trim())
                            put("concepts", "${c.getString(12)} ${c.getString(11).replace(',', ' ')} ${c.getString(6)}".trim())
                        }
                        db.insert("search_fts", null, cv)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    open fun searchImages(
        query: String,
        additionalTerms: List<String> = emptyList(),
        ocrEnabled: Boolean = true,
        topicEnabled: Boolean = true,
        filter: FilterCriteria = FilterCriteria(),
        sort: SortOrder = SortOrder.RECENTLY_ADDED
    ): List<Long> {
        return searchImagesLimited(
            query = query,
            additionalTerms = additionalTerms,
            ocrEnabled = ocrEnabled,
            topicEnabled = topicEnabled,
            filter = filter,
            sort = sort,
            limit = 200
        )
    }

    fun searchImagesLimited(
        query: String,
        additionalTerms: List<String> = emptyList(),
        ocrEnabled: Boolean = true,
        topicEnabled: Boolean = true,
        filter: FilterCriteria = FilterCriteria(),
        sort: SortOrder = SortOrder.RECENTLY_ADDED,
        limit: Int = 200
    ): List<Long> {
        val cleanQuery = query.trim()
        val safeLimit = limit.coerceIn(1, 500)
        if (cleanQuery.isBlank() && additionalTerms.isEmpty()) {
            if (!filter.isActive) return emptyList()

            val sqlBuilder = StringBuilder("SELECT DISTINCT i.id FROM images i WHERE i.is_recycled = 0 AND i.is_hidden = 0")
            val args = mutableListOf<String>()
            appendFilterClauses(sqlBuilder, args, filter)
            sqlBuilder.append(" ORDER BY i.date_added DESC LIMIT ?")
            args.add(safeLimit.toString())

            val matchingFilterIds = mutableListOf<Long>()
            try {
                val cursor = db.rawQuery(sqlBuilder.toString(), args.toTypedArray())
                cursor.use { c ->
                    val idCol = c.getColumnIndexOrThrow("id")
                    while (c.moveToNext()) {
                        matchingFilterIds.add(c.getLong(idCol))
                    }
                }
            } catch (_: Exception) {}
            return matchingFilterIds
        }

        val t0 = System.currentTimeMillis()
        val matchingIds = linkedSetOf<Long>()
        val queryTokens = cleanQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
        val fastTerms = if (queryTokens.size > 1) listOf(cleanQuery) + queryTokens else listOf(cleanQuery)
        val distinctFastTerms = fastTerms.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

        fun queryFtsStandalone(ftsQuery: String, maxTake: Int): List<Long> {
            val rawIds = mutableListOf<Long>()
            db.rawQuery(
                "SELECT image_id FROM search_fts WHERE search_fts MATCH ?",
                arrayOf(ftsQuery)
            ).use { c ->
                val col = c.getColumnIndexOrThrow("image_id")
                while (c.moveToNext()) {
                    rawIds.add(c.getLong(col))
                }
            }
            if (rawIds.isEmpty()) return emptyList()

            val datedIds = ArrayList<Pair<Long, Long>>(minOf(rawIds.size, 2000))
            for (chunk in rawIds.distinct().chunked(450)) {
                val placeholders = chunk.joinToString(",") { "?" }
                val sql = StringBuilder(
                    "SELECT i.id, i.date_added FROM images i WHERE i.id IN ($placeholders) AND i.is_recycled = 0 AND i.is_hidden = 0"
                )
                val args = chunk.map { it.toString() }.toMutableList()
                appendFilterClauses(sql, args, filter)
                db.rawQuery(sql.toString(), args.toTypedArray()).use { fc ->
                    val idCol = fc.getColumnIndexOrThrow("id")
                    val dateCol = fc.getColumnIndexOrThrow("date_added")
                    while (fc.moveToNext()) {
                        datedIds.add(fc.getLong(idCol) to fc.getLong(dateCol))
                    }
                }
            }
            return datedIds
                .sortedByDescending { it.second }
                .take(maxTake)
                .map { it.first }
        }

        // Priority 0 & 1: Two-Step Exact & Partial Category Lookup (<3ms, primary + secondary image_categories)
        val tCatStart = System.currentTimeMillis()
        if (distinctFastTerms.isNotEmpty()) {
            try {
                val exactCatIds = mutableListOf<String>()
                val partialCatIds = mutableListOf<String>()
                val lowerClean = cleanQuery.lowercase()
                db.rawQuery("SELECT id, name FROM categories WHERE is_hidden = 0", null).use { cc ->
                    while (cc.moveToNext()) {
                        val cid = cc.getString(0)
                        val cnameLower = cc.getString(1).trim().lowercase()
                        if (cnameLower == lowerClean) {
                            exactCatIds.add(cid)
                        } else if (distinctFastTerms.any { term ->
                                val tl = term.lowercase()
                                cnameLower.contains(tl) || (cnameLower.length >= 2 && lowerClean.contains(cnameLower))
                            }
                        ) {
                            partialCatIds.add(cid)
                        }
                    }
                }

                fun fetchIdsForCategoryBucket(catIds: List<String>, bucketLimit: Int) {
                    if (catIds.isEmpty()) return
                    val placeholders = catIds.joinToString(",") { "?" }
                    val catSql = StringBuilder(
                        """
                        SELECT DISTINCT i.id
                        FROM image_categories ic
                        JOIN images i ON i.id = ic.image_id
                        WHERE ic.category_id IN ($placeholders)
                          AND i.is_recycled = 0 AND i.is_hidden = 0
                        """.trimIndent()
                    )
                    val catArgs = catIds.toMutableList()
                    appendFilterClauses(catSql, catArgs, filter)
                    catSql.append(" ORDER BY ic.is_primary DESC, i.date_added DESC LIMIT ?")
                    catArgs.add(bucketLimit.toString())
                    db.rawQuery(catSql.toString(), catArgs.toTypedArray()).use { c ->
                        val idCol = c.getColumnIndexOrThrow("id")
                        while (c.moveToNext()) {
                            matchingIds.add(c.getLong(idCol))
                        }
                    }
                }

                fetchIdsForCategoryBucket(exactCatIds, safeLimit.coerceAtMost(140))
                fetchIdsForCategoryBucket(partialCatIds, safeLimit.coerceAtMost(100))
            } catch (e: Exception) {
                try { android.util.Log.e("SearchPerf", "catSql failed", e) } catch (_: Throwable) {}
            }
        }
        val catMs = System.currentTimeMillis() - tCatStart

        // Priority 2 & 3: Tags, Subtopic, Topic & Filename LIKE match (always runs, fast without reading OCR blobs)
        val tFastStart = System.currentTimeMillis()
        if (distinctFastTerms.isNotEmpty()) {
            val fastSql = StringBuilder(
                """
                SELECT DISTINCT i.id
                FROM images i
                LEFT JOIN analysis_metadata a ON a.image_id = i.id
                WHERE i.is_recycled = 0 AND i.is_hidden = 0
                """.trimIndent()
            )
            val fastArgs = mutableListOf<String>()
            appendFilterClauses(fastSql, fastArgs, filter)
            fastSql.append(" AND (")
            distinctFastTerms.forEachIndexed { idx, term ->
                if (idx > 0) fastSql.append(" OR ")
                val lowerLike = "%${term.lowercase()}%"
                fastSql.append("(LOWER(i.filename) LIKE ? OR LOWER(a.tags_csv) LIKE ?")
                fastArgs.add(lowerLike)
                fastArgs.add(lowerLike)
                if (topicEnabled) {
                    fastSql.append(" OR LOWER(a.subtopic) LIKE ? OR LOWER(a.topic) LIKE ?")
                    fastArgs.add(lowerLike)
                    fastArgs.add(lowerLike)
                }
                fastSql.append(")")
            }
            fastSql.append(") ORDER BY i.date_added DESC LIMIT ?")
            fastArgs.add(100.toString())

            try {
                db.rawQuery(fastSql.toString(), fastArgs.toTypedArray()).use { c ->
                    val idCol = c.getColumnIndexOrThrow("id")
                    while (c.moveToNext()) {
                        matchingIds.add(c.getLong(idCol))
                    }
                }
            } catch (e: Exception) {
                try { android.util.Log.e("SearchPerf", "fastSql failed", e) } catch (_: Throwable) {}
            }
        }
        val fastMs = System.currentTimeMillis() - tFastStart

        // Priority 4A: Standalone Literal FTS Virtual Table Query across ALL rows (no 400-row FTS cutoff!)
        val tFtsStart = System.currentTimeMillis()
        var primaryFtsHitCount = 0
        val primaryFtsClauses = cleanQuery
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }
            .map { "$it*" }
        if (primaryFtsClauses.isNotEmpty()) {
            val primaryFtsQuery = primaryFtsClauses.joinToString(" OR ")
            try {
                val ftsHits = queryFtsStandalone(primaryFtsQuery, 120)
                primaryFtsHitCount = ftsHits.size
                matchingIds.addAll(ftsHits)
            } catch (e: Exception) {
                try { android.util.Log.e("SearchPerf", "primaryFts failed: $primaryFtsQuery", e) } catch (_: Throwable) {}
            }
        }

        // Priority 5: Synonym/concept FTS expansion (>= 3 chars to prevent generic 'ok'/'id' noise)
        if (matchingIds.size < safeLimit && additionalTerms.isNotEmpty()) {
            val expClauses = additionalTerms
                .flatMap { it.split(Regex("[^\\p{L}\\p{Nd}]+")) }
                .filter { it.length >= 3 }
                .map { "$it*" }
                .filter { it !in primaryFtsClauses }
                .distinctBy { it.lowercase() }
                .take(12)
            if (expClauses.isNotEmpty()) {
                val expFtsQuery = expClauses.joinToString(" OR ")
                try {
                    val remaining = (safeLimit - matchingIds.size).coerceAtLeast(20)
                    matchingIds.addAll(queryFtsStandalone(expFtsQuery, remaining))
                } catch (e: Exception) {
                    try { android.util.Log.e("SearchPerf", "expFts failed: $expFtsQuery", e) } catch (_: Throwable) {}
                }
            }
        }
        val ftsMs = System.currentTimeMillis() - tFtsStart

        // Priority 4B: Bounded OCR & AI Substring LIKE Fallback (catches infixes like 'MySQL' for 'sql', or non-ASCII text)
        val tLikeStart = System.currentTimeMillis()
        if ((primaryFtsHitCount < 25 || matchingIds.size < 25) && cleanQuery.length >= 2) {
            val sqlBuilder = StringBuilder("SELECT DISTINCT i.id FROM images i WHERE i.is_recycled = 0 AND i.is_hidden = 0")
            val args = mutableListOf<String>()
            appendFilterClauses(sqlBuilder, args, filter)

            sqlBuilder.append(" AND (")
            appendMultiFieldTermClause(sqlBuilder, args, cleanQuery, ocrEnabled, topicEnabled)
            if (queryTokens.size > 1) {
                sqlBuilder.append(" OR (")
                queryTokens.forEachIndexed { idx, tok ->
                    if (idx > 0) sqlBuilder.append(" AND ")
                    appendMultiFieldTermClause(sqlBuilder, args, tok, ocrEnabled, topicEnabled)
                }
                sqlBuilder.append(")")
            }
            sqlBuilder.append(") ORDER BY i.date_added DESC LIMIT ?")
            args.add(80.toString())

            try {
                db.rawQuery(sqlBuilder.toString(), args.toTypedArray()).use { c ->
                    val idCol = c.getColumnIndexOrThrow("id")
                    while (c.moveToNext()) {
                        matchingIds.add(c.getLong(idCol))
                    }
                }
            } catch (e: Exception) {
                try { android.util.Log.e("SearchPerf", "likeFallback failed", e) } catch (_: Throwable) {}
            }
        }
        val likeMs = System.currentTimeMillis() - tLikeStart

        // Priority 4C: Lightweight OCR Homoglyph Fallback (0<->o, 1<->i<->l, 5<->s) when few/no hits found
        if (matchingIds.size < 5 && queryTokens.size == 1 && cleanQuery.length >= 3 && ocrEnabled) {
            val base = cleanQuery.lowercase()
            val homoglyphVariants = linkedSetOf<String>()
            for (i in base.indices) {
                if (homoglyphVariants.size >= 6) break
                val repls = when (base[i]) {
                    'o' -> charArrayOf('0')
                    '0' -> charArrayOf('o')
                    'i' -> charArrayOf('1', 'l')
                    'l' -> charArrayOf('1', 'i')
                    '1' -> charArrayOf('i', 'l')
                    's' -> charArrayOf('5')
                    '5' -> charArrayOf('s')
                    else -> null
                } ?: continue
                for (r in repls) {
                    if (homoglyphVariants.size >= 6) break
                    val variant = base.substring(0, i) + r + base.substring(i + 1)
                    if (variant != base) homoglyphVariants.add(variant)
                }
            }
            if (homoglyphVariants.isNotEmpty()) {
                val fuzzyFts = homoglyphVariants.joinToString(" OR ") { "$it*" }
                try {
                    matchingIds.addAll(queryFtsStandalone(fuzzyFts, 40))
                } catch (_: Exception) {}
                if (matchingIds.size < 5) {
                    val sqlFuzzy = StringBuilder("SELECT DISTINCT i.id FROM images i WHERE i.is_recycled = 0 AND i.is_hidden = 0")
                    val fuzzyArgs = mutableListOf<String>()
                    appendFilterClauses(sqlFuzzy, fuzzyArgs, filter)
                    sqlFuzzy.append(" AND (")
                    homoglyphVariants.forEachIndexed { idx, v ->
                        if (idx > 0) sqlFuzzy.append(" OR ")
                        appendMultiFieldTermClause(sqlFuzzy, fuzzyArgs, v, ocrEnabled, topicEnabled)
                    }
                    sqlFuzzy.append(") ORDER BY i.date_added DESC LIMIT 40")
                    try {
                        db.rawQuery(sqlFuzzy.toString(), fuzzyArgs.toTypedArray()).use { c ->
                            val idCol = c.getColumnIndexOrThrow("id")
                            while (c.moveToNext()) matchingIds.add(c.getLong(idCol))
                        }
                    } catch (_: Exception) {}
                }
            }
        }

        try {
            android.util.Log.i(
                "SearchPerf",
                "searchImagesLimited('$cleanQuery') -> ${matchingIds.size} IDs in ${System.currentTimeMillis() - t0}ms (cat=${catMs}ms, fast=${fastMs}ms, fts=${ftsMs}ms, like=${likeMs}ms)"
            )
        } catch (_: Throwable) {}
        return matchingIds.take(safeLimit)
    }

    // Overload for backward compatibility
    open fun searchImages(
        query: String,
        ocrEnabled: Boolean,
        topicEnabled: Boolean,
        filter: FilterCriteria,
        sort: SortOrder
    ): List<Long> {
        return searchImages(
            query = query,
            additionalTerms = emptyList(),
            ocrEnabled = ocrEnabled,
            topicEnabled = topicEnabled,
            filter = filter,
            sort = sort
        )
    }
}
