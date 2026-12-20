package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.player.SkipSegmentType
import com.example.photo.engine.player.VideoSkipSegment

/**
 * SQLite DAO caching on-device detected Intro, Outro, and Music-only skip segments
 * (`video_skip_segments` table) keyed by [mediaKey] so repeat plays resolve in `0ms`.
 */
open class VideoSkipSegmentDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getSegmentsForVideo(mediaKey: String): List<VideoSkipSegment> {
        if (!hasLiveDatabase || mediaKey.isBlank()) return emptyList()
        val list = mutableListOf<VideoSkipSegment>()
        try {
            db.rawQuery(
                """
                SELECT segment_type, start_ms, end_ms, confidence, source
                FROM video_skip_segments
                WHERE media_key = ?
                ORDER BY start_ms ASC;
                """.trimIndent(),
                arrayOf(mediaKey)
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(
                        VideoSkipSegment(
                            type = SkipSegmentType.fromRaw(c.getString(0)),
                            startMs = c.getLong(1),
                            endMs = c.getLong(2),
                            confidence = c.getFloat(3),
                            source = c.getString(4).orEmpty()
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    open fun saveSegmentsForVideo(mediaKey: String, segments: List<VideoSkipSegment>) {
        if (!hasLiveDatabase || mediaKey.isBlank()) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("video_skip_segments", "media_key = ?", arrayOf(mediaKey))
            for (seg in segments) {
                val cv = ContentValues().apply {
                    put("media_key", mediaKey)
                    put("segment_type", seg.type.name)
                    put("start_ms", seg.startMs)
                    put("end_ms", seg.endMs)
                    put("confidence", seg.confidence)
                    put("source", seg.source)
                    put("updated_at", now)
                }
                db.insertWithOnConflict(
                    "video_skip_segments",
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }
    }
}
