package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Persisted 512D L2-normalized MobileCLIP vision vector (`embeddingBlob` as little-endian float bytes)
 * plus optional margin-validated zero-OCR semantic scene label.
 */
data class ImageEmbeddingEntity(
    val imageId: Long,
    val dimension: Int,
    val embeddingBlob: ByteArray,
    val topSceneLabel: String? = null,
    val topSceneScore: Float = 0f,
    val secondSceneScore: Float = 0f,
    val sceneMargin: Float = 0f,
    val modelVersion: String = "MobileCLIP-S0-INT8",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toFloatArray(): FloatArray = SemanticEmbeddingDao.bytesToFloatArray(embeddingBlob)
}

/**
 * SQLite DAO managing `image_semantic_embeddings` for 100% offline semantic search,
 * zero-OCR scene classification, and Custom Smart Folder visual matching.
 */
open class SemanticEmbeddingDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun upsertEmbedding(entity: ImageEmbeddingEntity) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("image_id", entity.imageId)
            put("dimension", entity.dimension)
            put("embedding_blob", entity.embeddingBlob)
            if (!entity.topSceneLabel.isNullOrBlank()) {
                put("top_scene", entity.topSceneLabel)
            } else {
                putNull("top_scene")
            }
            put("top_score", entity.topSceneScore)
            put("second_score", entity.secondSceneScore)
            put("scene_margin", entity.sceneMargin)
            put("model_version", entity.modelVersion)
            put("updated_at", entity.updatedAt)
        }
        db.insertWithOnConflict("image_semantic_embeddings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun getEmbeddingForImage(imageId: Long): ImageEmbeddingEntity? {
        if (!hasLiveDatabase) return null
        val cursor = db.rawQuery(
            """
            SELECT image_id, dimension, embedding_blob, top_scene, top_score, second_score, scene_margin, model_version, updated_at
            FROM image_semantic_embeddings
            WHERE image_id = ?
            LIMIT 1;
            """.trimIndent(),
            arrayOf(imageId.toString())
        )
        return cursor.use { c ->
            if (!c.moveToFirst()) return@use null
            ImageEmbeddingEntity(
                imageId = c.getLong(0),
                dimension = c.getInt(1),
                embeddingBlob = c.getBlob(2),
                topSceneLabel = if (!c.isNull(3)) c.getString(3) else null,
                topSceneScore = c.getFloat(4),
                secondSceneScore = c.getFloat(5),
                sceneMargin = c.getFloat(6),
                modelVersion = c.getString(7) ?: "MobileCLIP-S0-INT8",
                updatedAt = c.getLong(8)
            )
        }
    }

    open fun getAllEmbeddings(expectedDim: Int = 512): Map<Long, FloatArray> {
        if (!hasLiveDatabase) return emptyMap()
        val map = LinkedHashMap<Long, FloatArray>()
        val cursor = db.rawQuery(
            "SELECT image_id, embedding_blob FROM image_semantic_embeddings WHERE dimension = ?;",
            arrayOf(expectedDim.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val vec = bytesToFloatArray(c.getBlob(1))
                if (vec.size == expectedDim) {
                    map[id] = vec
                }
            }
        }
        return map
    }

    open fun getIndexedImageIds(modelVersion: String? = null): Set<Long> {
        if (!hasLiveDatabase) return emptySet()
        val ids = HashSet<Long>()
        val sql = if (modelVersion.isNullOrBlank()) {
            "SELECT image_id FROM image_semantic_embeddings;"
        } else {
            "SELECT image_id FROM image_semantic_embeddings WHERE model_version = ?;"
        }
        val args = if (modelVersion.isNullOrBlank()) null else arrayOf(modelVersion)
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                ids.add(c.getLong(0))
            }
        }
        return ids
    }

    open fun countIndexedEmbeddings(modelVersion: String? = null): Int {
        if (!hasLiveDatabase) return 0
        val sql = if (modelVersion.isNullOrBlank()) {
            "SELECT COUNT(*) FROM image_semantic_embeddings;"
        } else {
            "SELECT COUNT(*) FROM image_semantic_embeddings WHERE model_version = ?;"
        }
        val args = if (modelVersion.isNullOrBlank()) null else arrayOf(modelVersion)
        return db.rawQuery(sql, args).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    companion object {
        fun floatArrayToBytes(values: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in values) buffer.putFloat(v)
            return buffer.array()
        }

        fun bytesToFloatArray(bytes: ByteArray?): FloatArray {
            if (bytes == null || bytes.size < 4 || bytes.size % 4 != 0) return FloatArray(0)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bytes.size / 4) { buffer.getFloat() }
        }
    }
}
