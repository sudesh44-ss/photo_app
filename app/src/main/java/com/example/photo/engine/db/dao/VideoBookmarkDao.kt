package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

data class VideoBookmarkEntity(
    val id: Long = 0L,
    val mediaStoreId: Long,
    val videoUri: String,
    val timestampMs: Long,
    val noteText: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * SQLite DAO persisting user timestamp bookmarks (`video_bookmarks` table) for Video Player study notes.
 */
open class VideoBookmarkDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getBookmarksForVideo(videoUri: String, mediaStoreId: Long = 0L): List<VideoBookmarkEntity> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<VideoBookmarkEntity>()
        try {
            val selection = if (mediaStoreId > 0L) {
                "(video_uri = ? OR media_store_id = ?)"
            } else {
                "video_uri = ?"
            }
            val args = if (mediaStoreId > 0L) {
                arrayOf(videoUri, mediaStoreId.toString())
            } else {
                arrayOf(videoUri)
            }
            db.rawQuery(
                """
                SELECT id, media_store_id, video_uri, timestamp_ms, note_text, created_at
                FROM video_bookmarks
                WHERE $selection
                ORDER BY timestamp_ms ASC;
                """.trimIndent(),
                args
            ).use { c ->
                while (c.moveToNext()) {
                    list += VideoBookmarkEntity(
                        id = c.getLong(0),
                        mediaStoreId = c.getLong(1),
                        videoUri = c.getString(2).orEmpty(),
                        timestampMs = c.getLong(3),
                        noteText = c.getString(4).orEmpty(),
                        createdAt = c.getLong(5)
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    open fun insertBookmark(
        mediaStoreId: Long,
        videoUri: String,
        timestampMs: Long,
        noteText: String
    ): Long {
        if (!hasLiveDatabase || videoUri.isBlank()) return -1L
        val cv = ContentValues().apply {
            put("media_store_id", mediaStoreId)
            put("video_uri", videoUri)
            put("timestamp_ms", timestampMs.coerceAtLeast(0L))
            put("note_text", noteText.trim().ifBlank { "Bookmark" })
            put("created_at", System.currentTimeMillis())
        }
        return try {
            db.insert("video_bookmarks", null, cv)
        } catch (_: Exception) {
            -1L
        }
    }

    open fun deleteBookmark(id: Long): Boolean {
        if (!hasLiveDatabase || id <= 0L) return false
        return try {
            db.delete("video_bookmarks", "id = ?", arrayOf(id.toString())) > 0
        } catch (_: Exception) {
            false
        }
    }
}
