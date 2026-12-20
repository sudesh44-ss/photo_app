package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray

data class PromptHistoryEntry(
    val cacheKey: String,
    val mediaStoreId: Long,
    val imageUri: String,
    val imageHash: String,
    val displayName: String,
    val applyToMyPhotoPrompt: String,
    val fullScenePrompt: String,
    val styleTags: List<String>,
    val negativePrompt: String,
    val createdAtMs: Long,
    val outfitPrompt: String = "",
    val backgroundPrompt: String = "",
    val lightingPrompt: String = ""
)

/**
 * SQLite DAO caching extracted **Prompt Studio** style-transfer & scene prompts by `media_store_id`
 * and image SHA-256 hash so revisiting any image loads instantaneously offline without spending quota.
 */
open class PromptHistoryDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getCachedPrompt(
        mediaStoreId: Long = 0L,
        imageHash: String = ""
    ): PromptHistoryEntry? {
        if (!hasLiveDatabase) return null
        if (mediaStoreId <= 0L && imageHash.isBlank()) return null
        return try {
            val where = when {
                mediaStoreId > 0L && imageHash.isNotBlank() ->
                    "media_store_id = ? OR image_hash = ?"
                mediaStoreId > 0L -> "media_store_id = ?"
                else -> "image_hash = ?"
            }
            val args = when {
                mediaStoreId > 0L && imageHash.isNotBlank() ->
                    arrayOf(mediaStoreId.toString(), imageHash)
                mediaStoreId > 0L -> arrayOf(mediaStoreId.toString())
                else -> arrayOf(imageHash)
            }
            db.rawQuery(
                """
                SELECT cache_key, media_store_id, image_uri, image_hash, display_name,
                       apply_to_my_photo_prompt, full_scene_prompt, style_tags_json,
                       negative_prompt, created_at_ms, outfit_prompt, background_prompt, lighting_prompt
                FROM prompt_history
                WHERE $where
                ORDER BY created_at_ms DESC
                LIMIT 1;
                """.trimIndent(),
                args
            ).use { cursor ->
                if (cursor.moveToFirst()) readRow(cursor) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    open fun getRecentHistory(limit: Int = 20): List<PromptHistoryEntry> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<PromptHistoryEntry>()
        try {
            db.rawQuery(
                """
                SELECT cache_key, media_store_id, image_uri, image_hash, display_name,
                       apply_to_my_photo_prompt, full_scene_prompt, style_tags_json,
                       negative_prompt, created_at_ms, outfit_prompt, background_prompt, lighting_prompt
                FROM prompt_history
                ORDER BY created_at_ms DESC
                LIMIT ?;
                """.trimIndent(),
                arrayOf(limit.coerceIn(1, 50).toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(readRow(cursor))
                }
            }
        } catch (_: Exception) {}
        return list
    }

    open fun savePrompt(entry: PromptHistoryEntry) {
        if (!hasLiveDatabase || entry.cacheKey.isBlank()) return
        try {
            val tagsJson = JSONArray().apply {
                entry.styleTags.forEach { put(it) }
            }.toString()
            val cv = ContentValues().apply {
                put("cache_key", entry.cacheKey)
                put("media_store_id", entry.mediaStoreId)
                put("image_uri", entry.imageUri)
                put("image_hash", entry.imageHash)
                put("display_name", entry.displayName)
                put("apply_to_my_photo_prompt", entry.applyToMyPhotoPrompt)
                put("full_scene_prompt", entry.fullScenePrompt)
                put("style_tags_json", tagsJson)
                put("negative_prompt", entry.negativePrompt)
                put("created_at_ms", entry.createdAtMs)
                put("outfit_prompt", entry.outfitPrompt)
                put("background_prompt", entry.backgroundPrompt)
                put("lighting_prompt", entry.lightingPrompt)
            }
            db.insertWithOnConflict("prompt_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (_: Exception) {}
    }

    open fun deletePrompt(cacheKey: String) {
        if (!hasLiveDatabase || cacheKey.isBlank()) return
        try {
            db.delete("prompt_history", "cache_key = ?", arrayOf(cacheKey))
        } catch (_: Exception) {}
    }

    private fun readRow(cursor: android.database.Cursor): PromptHistoryEntry {
        val rawTags = cursor.getString(7).orEmpty()
        val tags = runCatching {
            val arr = JSONArray(rawTags)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        return PromptHistoryEntry(
            cacheKey = cursor.getString(0).orEmpty(),
            mediaStoreId = cursor.getLong(1),
            imageUri = cursor.getString(2).orEmpty(),
            imageHash = cursor.getString(3).orEmpty(),
            displayName = cursor.getString(4).orEmpty(),
            applyToMyPhotoPrompt = cursor.getString(5).orEmpty(),
            fullScenePrompt = cursor.getString(6).orEmpty(),
            styleTags = tags,
            negativePrompt = cursor.getString(8).orEmpty(),
            createdAtMs = cursor.getLong(9),
            outfitPrompt = if (cursor.columnCount > 10 && !cursor.isNull(10)) cursor.getString(10).orEmpty() else "",
            backgroundPrompt = if (cursor.columnCount > 11 && !cursor.isNull(11)) cursor.getString(11).orEmpty() else "",
            lightingPrompt = if (cursor.columnCount > 12 && !cursor.isNull(12)) cursor.getString(12).orEmpty() else ""
        )
    }

    companion object {
        fun buildCacheKey(mediaStoreId: Long, imageHash: String): String = when {
            mediaStoreId > 0L -> "media_$mediaStoreId"
            imageHash.isNotBlank() -> "hash_$imageHash"
            else -> "prompt_${System.currentTimeMillis()}"
        }
    }
}
