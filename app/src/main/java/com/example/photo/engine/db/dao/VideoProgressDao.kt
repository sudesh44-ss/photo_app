package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Persisted playback checkpoint for a single video URI (`video_progress` table).
 */
data class VideoProgressEntity(
    val videoUri: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val MIN_RESUME_POSITION_MS = 3_000L
        const val COMPLETION_FRACTION = 0.95f
        const val COMPLETION_TAIL_BUFFER_MS = 3_000L

        fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
            if (durationMs <= 0L) return false
            val threshold95 = (durationMs * COMPLETION_FRACTION).toLong()
            return positionMs >= threshold95 || (durationMs - positionMs) <= COMPLETION_TAIL_BUFFER_MS
        }

        fun normalizePositionForSave(positionMs: Long, durationMs: Long): Long {
            if (positionMs <= 0L || isCompleted(positionMs, durationMs)) return 0L
            return positionMs.coerceAtMost(if (durationMs > 0L) durationMs else positionMs)
        }

        fun shouldAutoResume(entity: VideoProgressEntity?): Boolean {
            if (entity == null) return false
            if (entity.lastPositionMs <= MIN_RESUME_POSITION_MS) return false
            if (entity.durationMs <= 0L) return false
            return !isCompleted(entity.lastPositionMs, entity.durationMs)
        }

        fun watchFraction(entity: VideoProgressEntity?): Float {
            if (entity == null || entity.lastPositionMs <= 0L || entity.durationMs <= 0L) return 0f
            return (entity.lastPositionMs.toFloat() / entity.durationMs.toFloat()).coerceIn(0f, 1f)
        }
    }
}

/**
 * Reactive SQLite DAO managing local video playback resume checkpoints (`video_progress` table).
 */
open class VideoProgressDao(private val db: SQLiteDatabase) {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mapLock = Any()
    private val _progressMap = MutableStateFlow<Map<String, VideoProgressEntity>>(emptyMap())

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    init {
        ioScope.launch {
            loadAllInternal()
        }
    }

    private fun loadAllInternal(): Map<String, VideoProgressEntity> {
        if (!hasLiveDatabase) return emptyMap()
        val loaded = LinkedHashMap<String, VideoProgressEntity>()
        try {
            db.query(
                "video_progress",
                arrayOf("video_uri", "last_position_ms", "duration_ms", "updated_at"),
                null,
                null,
                null,
                null,
                "updated_at DESC"
            ).use { c ->
                while (c.moveToNext()) {
                    val uri = c.getString(0) ?: continue
                    loaded[uri] = VideoProgressEntity(
                        videoUri = uri,
                        lastPositionMs = c.getLong(1),
                        durationMs = c.getLong(2),
                        updatedAt = c.getLong(3)
                    )
                }
            }
            synchronized(mapLock) {
                _progressMap.value = loaded
            }
        } catch (_: Exception) {}
        return loaded
    }

    fun getCachedProgress(uri: String): VideoProgressEntity? = _progressMap.value[uri]

    fun observeProgressMap(): StateFlow<Map<String, VideoProgressEntity>> = _progressMap.asStateFlow()

    fun observeAllProgress(): Flow<List<VideoProgressEntity>> =
        _progressMap.map { map -> map.values.sortedByDescending { it.updatedAt } }

    open suspend fun getProgress(uri: String): VideoProgressEntity? = withContext(Dispatchers.IO) {
        if (!hasLiveDatabase || uri.isBlank()) return@withContext null
        try {
            db.query(
                "video_progress",
                arrayOf("video_uri", "last_position_ms", "duration_ms", "updated_at"),
                "video_uri = ?",
                arrayOf(uri),
                null,
                null,
                null
            ).use { c ->
                if (c.moveToFirst()) {
                    val entity = VideoProgressEntity(
                        videoUri = c.getString(0),
                        lastPositionMs = c.getLong(1),
                        durationMs = c.getLong(2),
                        updatedAt = c.getLong(3)
                    )
                    synchronized(mapLock) {
                        _progressMap.value = _progressMap.value + (uri to entity)
                    }
                    return@withContext entity
                }
            }
        } catch (_: Exception) {}
        null
    }

    open suspend fun upsertProgress(entity: VideoProgressEntity) = withContext(Dispatchers.IO) {
        if (!hasLiveDatabase || entity.videoUri.isBlank()) return@withContext
        val normalizedPos = VideoProgressEntity.normalizePositionForSave(entity.lastPositionMs, entity.durationMs)
        val normalized = entity.copy(
            lastPositionMs = normalizedPos,
            durationMs = entity.durationMs.coerceAtLeast(0L)
        )
        try {
            val cv = ContentValues().apply {
                put("video_uri", normalized.videoUri)
                put("last_position_ms", normalized.lastPositionMs)
                put("duration_ms", normalized.durationMs)
                put("updated_at", normalized.updatedAt)
            }
            db.insertWithOnConflict("video_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            synchronized(mapLock) {
                _progressMap.value = _progressMap.value + (normalized.videoUri to normalized)
            }
        } catch (_: Exception) {}
    }

    open suspend fun clearProgress(uri: String) = withContext(Dispatchers.IO) {
        if (!hasLiveDatabase || uri.isBlank()) return@withContext
        try {
            db.delete("video_progress", "video_uri = ?", arrayOf(uri))
            synchronized(mapLock) {
                _progressMap.value = _progressMap.value - uri
            }
        } catch (_: Exception) {}
    }

    /**
     * App-scoped asynchronous upsert safe to invoke from lifecycle `ON_STOP`, track switch, or `onDispose`.
     */
    fun saveProgressAsync(uri: String, positionMs: Long, durationMs: Long) {
        if (uri.isBlank() || durationMs <= 0L) return
        val normalizedPos = VideoProgressEntity.normalizePositionForSave(positionMs, durationMs)
        ioScope.launch {
            upsertProgress(
                VideoProgressEntity(
                    videoUri = uri,
                    lastPositionMs = normalizedPos,
                    durationMs = durationMs,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearProgressAsync(uri: String) {
        if (uri.isBlank()) return
        ioScope.launch {
            clearProgress(uri)
        }
    }
}
