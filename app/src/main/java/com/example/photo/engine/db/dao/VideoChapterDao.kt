package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterSource

/**
 * SQLite DAO persisting embedded and AI-generated video chapters (`video_chapters` table).
 */
open class VideoChapterDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getChaptersForVideo(videoUri: String): List<VideoChapter> {
        if (!hasLiveDatabase || videoUri.isBlank()) return emptyList()
        val chapters = mutableListOf<VideoChapter>()
        try {
            db.rawQuery(
                """
                SELECT chapter_index, title, start_ms, end_ms, source, thumbnail_path
                FROM video_chapters
                WHERE video_uri = ?
                ORDER BY chapter_index ASC;
                """.trimIndent(),
                arrayOf(videoUri)
            ).use { c ->
                while (c.moveToNext()) {
                    chapters.add(
                        VideoChapter(
                            index = c.getInt(0),
                            title = c.getString(1).orEmpty(),
                            startMs = c.getLong(2),
                            endMs = c.getLong(3),
                            source = VideoChapterSource.fromRaw(c.getString(4)),
                            thumbnailPath = if (!c.isNull(5)) c.getString(5) else null
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return chapters
    }

    open fun saveChaptersForVideo(videoUri: String, chapters: List<VideoChapter>) {
        if (!hasLiveDatabase || videoUri.isBlank()) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("video_chapters", "video_uri = ?", arrayOf(videoUri))
            for (ch in chapters) {
                val cv = ContentValues().apply {
                    put("video_uri", videoUri)
                    put("chapter_index", ch.index)
                    put("title", ch.title)
                    put("start_ms", ch.startMs)
                    put("end_ms", ch.endMs)
                    put("source", ch.source.name)
                    if (!ch.thumbnailPath.isNullOrBlank()) {
                        put("thumbnail_path", ch.thumbnailPath)
                    } else {
                        putNull("thumbnail_path")
                    }
                    put("updated_at", now)
                }
                db.insertWithOnConflict("video_chapters", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }
    }

    open fun updateChapterThumbnail(
        videoUri: String,
        chapterIndex: Int,
        thumbnailPath: String
    ) {
        if (!hasLiveDatabase || videoUri.isBlank() || thumbnailPath.isBlank()) return
        try {
            val cv = ContentValues().apply {
                put("thumbnail_path", thumbnailPath)
                put("updated_at", System.currentTimeMillis())
            }
            db.update(
                "video_chapters",
                cv,
                "video_uri = ? AND chapter_index = ?",
                arrayOf(videoUri, chapterIndex.toString())
            )
        } catch (_: Exception) {}
    }
}
