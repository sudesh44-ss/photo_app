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

            // Update FTS virtual table
            try {
                db.delete("search_fts", "image_id = ?", arrayOf(record.imageId.toString()))
                val ftsCv = ContentValues().apply {
                    put("image_id", record.imageId)
                    put("content", record.rawText)
                }
                db.insert("search_fts", null, ftsCv)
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
                    csv.split(",").forEach {
                        val trimmed = it.trim()
                        if (trimmed.isNotEmpty()) tags.add(trimmed)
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

    open fun searchImages(
        query: String,
        additionalTerms: List<String> = emptyList(),
        ocrEnabled: Boolean = true,
        topicEnabled: Boolean = true,
        filter: FilterCriteria = FilterCriteria(),
        sort: SortOrder = SortOrder.RECENTLY_ADDED
    ): List<Long> {
        val cleanQuery = query.trim().replace("'", "''")
        if (cleanQuery.isBlank() && additionalTerms.isEmpty()) {
            if (!filter.isActive) return emptyList()

            val sqlBuilder = StringBuilder("SELECT DISTINCT i.id FROM images i WHERE i.is_recycled = 0 AND i.is_hidden = 0")
            val args = mutableListOf<String>()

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
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = ?)")
                args.add(filter.contentType)
            }
            if (filter.tag != null) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.tags_csv LIKE ?)")
                args.add("%${filter.tag}%")
            }
            if (filter.imageType == com.example.photo.model.ImageTypeFilter.SCREENSHOTS) {
                sqlBuilder.append(" AND i.is_screenshot = 1")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.PHOTOS) {
                sqlBuilder.append(" AND i.is_screenshot = 0")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.CODE) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = 'Code')")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.DOCUMENTS) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (a.content_type = 'Document' OR a.topic LIKE '%document%' OR a.topic LIKE '%bill%' OR a.topic LIKE '%receipt%'))")
            }
            if (filter.collectionId != null) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM image_collections col WHERE col.image_id = i.id AND col.collection_id = ?)")
                args.add(filter.collectionId)
            }
            if (filter.contentType != null) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = ?)")
                args.add(filter.contentType)
            }
            if (filter.tag != null) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.tags_csv LIKE ?)")
                args.add("%${filter.tag}%")
            }
            if (filter.imageType == com.example.photo.model.ImageTypeFilter.SCREENSHOTS) {
                sqlBuilder.append(" AND i.is_screenshot = 1")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.PHOTOS) {
                sqlBuilder.append(" AND i.is_screenshot = 0")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.CODE) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = 'Code')")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.DOCUMENTS) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (a.content_type = 'Document' OR a.topic LIKE '%document%' OR a.topic LIKE '%bill%' OR a.topic LIKE '%receipt%'))")
            }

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

        val matchingIds = mutableSetOf<Long>()

        // 1. Direct FTS5 Full-Text Match (Strictly filtering active images: is_recycled = 0)
        val allTerms = (listOf(cleanQuery) + additionalTerms).filter { it.isNotBlank() }
        for (term in allTerms) {
            val ftsTokens = term.split("\\s+".toRegex()).filter { it.isNotBlank() && it.length > 1 }
            if (ftsTokens.isNotEmpty()) {
                val ftsMatchTerms = ftsTokens.joinToString(" ") { "$it*" }
                val ftsSql = """
                    SELECT sf.image_id 
                    FROM search_fts sf
                    JOIN images i ON sf.image_id = i.id
                    WHERE i.is_recycled = 0 AND i.is_hidden = 0
                      AND search_fts MATCH ?;
                """.trimIndent()
                try {
                    val cursor = db.rawQuery(ftsSql, arrayOf(ftsMatchTerms))
                    cursor.use { c ->
                        val idCol = c.getColumnIndexOrThrow("image_id")
                        while (c.moveToNext()) {
                            matchingIds.add(c.getLong(idCol))
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        // 2. Comprehensive LIKE search across images, ocr_data, analysis_metadata, and categories
        val searchTermsList = (listOf(cleanQuery) + additionalTerms).filter { it.isNotBlank() }
        if (searchTermsList.isNotEmpty()) {
            val sqlBuilder = StringBuilder()
            val args = mutableListOf<String>()

            sqlBuilder.append("SELECT DISTINCT i.id FROM images i WHERE i.is_recycled = 0 AND i.is_hidden = 0")

            // Additional filters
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
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = ?)")
                args.add(filter.contentType)
            }
            if (filter.tag != null) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.tags_csv LIKE ?)")
                args.add("%${filter.tag}%")
            }
            if (filter.imageType == com.example.photo.model.ImageTypeFilter.SCREENSHOTS) {
                sqlBuilder.append(" AND i.is_screenshot = 1")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.PHOTOS) {
                sqlBuilder.append(" AND i.is_screenshot = 0")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.CODE) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND a.content_type = 'Code')")
            } else if (filter.imageType == com.example.photo.model.ImageTypeFilter.DOCUMENTS) {
                sqlBuilder.append(" AND EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (a.content_type = 'Document' OR a.topic LIKE '%document%' OR a.topic LIKE '%bill%' OR a.topic LIKE '%receipt%'))")
            }

            // Keyword clauses
            sqlBuilder.append(" AND (")
            var firstTerm = true
            for (term in searchTermsList) {
                if (!firstTerm) sqlBuilder.append(" OR ")
                firstTerm = false

                val likeArg = "%$term%"
                sqlBuilder.append("(i.filename LIKE ?")
                args.add(likeArg)

                if (ocrEnabled) {
                    sqlBuilder.append(" OR EXISTS (SELECT 1 FROM ocr_data o WHERE o.image_id = i.id AND o.raw_text LIKE ?)")
                    args.add(likeArg)
                }
                if (topicEnabled) {
                    sqlBuilder.append(" OR EXISTS (SELECT 1 FROM analysis_metadata a WHERE a.image_id = i.id AND (a.topic LIKE ? OR a.subtopic LIKE ? OR a.tags_csv LIKE ? OR a.concepts_csv LIKE ? OR a.ai_title LIKE ?))")
                    args.add(likeArg)
                    args.add(likeArg)
                    args.add(likeArg)
                    args.add(likeArg)
                    args.add(likeArg)
                }
                // Category match
                sqlBuilder.append(" OR EXISTS (SELECT 1 FROM image_categories ic JOIN categories c ON ic.category_id = c.id WHERE ic.image_id = i.id AND c.name LIKE ?)")
                args.add(likeArg)

                sqlBuilder.append(")")
            }
            sqlBuilder.append(");")

            try {
                val likeCursor = db.rawQuery(sqlBuilder.toString(), args.toTypedArray())
                likeCursor.use { c ->
                    val idCol = c.getColumnIndexOrThrow("id")
                    while (c.moveToNext()) {
                        matchingIds.add(c.getLong(idCol))
                    }
                }
            } catch (_: Exception) {}
        }

        return matchingIds.toList()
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
