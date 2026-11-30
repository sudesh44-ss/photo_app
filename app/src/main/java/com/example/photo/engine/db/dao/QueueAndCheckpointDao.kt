package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.Locale

/**
 * Lifecycle states of an item in the persistent processing queue.
 */
enum class QueueState {
    PENDING,
    QUEUED,
    PROCESSING,
    COMPLETED,
    RETRY_WAIT,
    FAILED,
    CANCELLED,
    SKIPPED;

    companion object {
        fun fromString(value: String): QueueState {
            return try {
                valueOf(value.uppercase(Locale.ROOT))
            } catch (_: Exception) {
                PENDING
            }
        }
    }
}

/**
 * Processing stages through the intelligence pipeline.
 */
object ProcessingStage {
    const val PENDING = "PENDING"
    const val VALIDATION = "VALIDATION"
    const val OCR = "OCR"
    const val VISION_AI = "VISION_AI"
    const val UNIFIED_INTELLIGENCE = "UNIFIED_INTELLIGENCE"
    const val CATEGORIZATION = "CATEGORIZATION"
    const val SEARCH_INDEXING = "SEARCH_INDEXING"
    const val COMPLETED = "COMPLETED"
}

/**
 * Priorities for scheduling queue execution.
 */
object QueuePriority {
    const val CRITICAL = 100 // Foreground active image viewing
    const val HIGH = 80     // Newly captured/added image
    const val NORMAL = 50   // User-initiated or periodic batch scan
    const val LOW = 20      // Background retry / reconciliation
}

/**
 * Structured model of an entry in the persistent processing queue.
 */
data class QueueItem(
    val imageId: Long,
    val uriString: String,
    val stage: String = ProcessingStage.PENDING,
    val priority: Int = QueuePriority.NORMAL,
    val state: QueueState = QueueState.PENDING,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val lastAttemptTimestamp: Long? = null,
    val nextRetryTimestamp: Long? = null,
    val errorDetails: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val requiredAnalysisVersion: String = "Unified-v2:mobilenet_v3_small-v1"
)

/**
 * Persistent scan checkpoint metadata for incremental discovery.
 */
data class ScanCheckpoint(
    val checkpointKey: String,
    val lastScanTimestamp: Long,
    val lastMediaId: Long,
    val lastGeneration: Long = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Aggregate counts of queue statuses.
 */
data class QueueCounts(
    val pending: Int,
    val queued: Int,
    val processing: Int,
    val completed: Int,
    val retryWait: Int,
    val failed: Int,
    val cancelled: Int,
    val skipped: Int,
    val total: Int
) {
    val activeCount: Int get() = pending + queued + processing + retryWait
}

/**
 * Thread-safe DAO managing the persistent SQLite processing queue and scan checkpoints.
 * Survives process death, recovers interrupted work, and tracks retry backoffs.
 */
open class QueueAndCheckpointDao(private val db: SQLiteDatabase) {

    /**
     * Enqueues a single item. If the item already exists in a terminal state (COMPLETED),
     * it is not overwritten unless forceReenqueue is true.
     */
    fun enqueue(item: QueueItem, forceReenqueue: Boolean = false): Boolean {
        if (!forceReenqueue) {
            val existingState = getItemState(item.imageId)
            if (existingState == QueueState.COMPLETED) {
                return false
            }
        }

        val values = ContentValues().apply {
            put("image_id", item.imageId)
            put("uri", item.uriString)
            put("stage", item.stage)
            put("priority", item.priority)
            put("state", item.state.name)
            put("retry_count", item.retryCount)
            put("max_retries", item.maxRetries)
            put("last_attempt_timestamp", item.lastAttemptTimestamp)
            put("next_retry_timestamp", item.nextRetryTimestamp)
            put("error_details", item.errorDetails)
            put("created_at", item.createdAt)
            put("updated_at", item.updatedAt)
            put("required_analysis_version", item.requiredAnalysisVersion)
        }

        val result = db.insertWithOnConflict("processing_queue", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return result != -1L
    }

    /**
     * Batch enqueue of new or updated items within an explicit SQLite transaction.
     */
    fun enqueueBatch(items: List<QueueItem>, forceReenqueue: Boolean = false): Int {
        if (items.isEmpty()) return 0
        var enqueuedCount = 0
        db.beginTransaction()
        try {
            items.forEach { item ->
                if (enqueue(item, forceReenqueue)) {
                    enqueuedCount++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return enqueuedCount
    }

    /**
     * Retrieves the state of an item by image ID.
     */
    fun getItemState(imageId: Long): QueueState? {
        val cursor = db.rawQuery(
            "SELECT state FROM processing_queue WHERE image_id = ?",
            arrayOf(imageId.toString())
        )
        return cursor.use {
            if (it.moveToFirst()) {
                QueueState.fromString(it.getString(0))
            } else {
                null
            }
        }
    }

    /**
     * Retrieves an item by image ID.
     */
    fun getItem(imageId: Long): QueueItem? {
        val cursor = db.rawQuery(
            "SELECT * FROM processing_queue WHERE image_id = ?",
            arrayOf(imageId.toString())
        )
        return cursor.use {
            if (it.moveToFirst()) parseQueueItem(it) else null
        }
    }

    /**
     * Polls the next batch of eligible items ordered by priority (DESC) and creation time (ASC).
     * Eligible items are in state PENDING or RETRY_WAIT (with next_retry_timestamp <= now).
     */
    fun getNextPendingItems(limit: Int = 10, now: Long = System.currentTimeMillis()): List<QueueItem> {
        val query = """
            SELECT * FROM processing_queue
            WHERE state = 'PENDING'
               OR (state = 'RETRY_WAIT' AND (next_retry_timestamp IS NULL OR next_retry_timestamp <= ?))
            ORDER BY priority DESC, created_at ASC
            LIMIT ?
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(now.toString(), limit.toString()))
        return cursor.use { c ->
            val list = mutableListOf<QueueItem>()
            while (c.moveToNext()) {
                list.add(parseQueueItem(c))
            }
            list
        }
    }

    /**
     * Transitions an item to PROCESSING state with updated timestamp.
     */
    fun markProcessing(imageId: Long, stage: String = ProcessingStage.VALIDATION): Boolean {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.PROCESSING.name)
            put("stage", stage)
            put("last_attempt_timestamp", now)
            put("updated_at", now)
        }
        val rows = db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
        return rows > 0
    }

    /**
     * Updates the current processing stage of an active item.
     */
    fun updateStage(imageId: Long, stage: String) {
        val values = ContentValues().apply {
            put("stage", stage)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
    }

    /**
     * Marks an item as COMPLETED.
     */
    fun markCompleted(imageId: Long) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.COMPLETED.name)
            put("stage", ProcessingStage.COMPLETED)
            put("error_details", null as String?)
            put("updated_at", now)
        }
        db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
    }

    /**
     * Marks an item as SKIPPED (e.g. invalid URI or non-image).
     */
    fun markSkipped(imageId: Long, reason: String? = null) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.SKIPPED.name)
            put("error_details", reason)
            put("updated_at", now)
        }
        db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
    }

    /**
     * Handles an execution failure.
     * If retryCount < maxRetries and canRetry is true, transitions to RETRY_WAIT with exponential backoff.
     * Otherwise transitions to FAILED.
     */
    fun markFailed(imageId: Long, error: String, canRetry: Boolean = true): QueueState {
        val item = getItem(imageId) ?: return QueueState.FAILED
        val now = System.currentTimeMillis()
        val newRetryCount = item.retryCount + 1

        val newState = if (canRetry && newRetryCount < item.maxRetries) {
            QueueState.RETRY_WAIT
        } else {
            QueueState.FAILED
        }

        // Exponential backoff: 2s, 8s, 32s
        val backoffMs = if (newState == QueueState.RETRY_WAIT) {
            (1L shl (newRetryCount * 2)) * 1000L // 4s, 16s, 64s
        } else {
            null
        }

        val values = ContentValues().apply {
            put("state", newState.name)
            put("retry_count", newRetryCount)
            put("last_attempt_timestamp", now)
            put("next_retry_timestamp", backoffMs?.let { now + it })
            put("error_details", error)
            put("updated_at", now)
        }
        db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
        return newState
    }

    /**
     * Marks an item as CANCELLED.
     */
    fun markCancelled(imageId: Long) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.CANCELLED.name)
            put("updated_at", now)
        }
        db.update("processing_queue", values, "image_id = ?", arrayOf(imageId.toString()))
    }

    /**
     * Cancels all currently queued or running items.
     */
    fun cancelAllActive(): Int {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.CANCELLED.name)
            put("updated_at", now)
        }
        return db.update(
            "processing_queue",
            values,
            "state IN ('PENDING', 'QUEUED', 'PROCESSING', 'RETRY_WAIT')",
            null
        )
    }

    /**
     * Pauses all currently active items (PENDING, QUEUED, PROCESSING) by keeping them in PENDING.
     */
    fun pauseAllActive(): Int {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.PENDING.name)
            put("updated_at", now)
        }
        return db.update(
            "processing_queue",
            values,
            "state = 'PROCESSING'",
            null
        )
    }

    /**
     * Resets tasks stuck in PROCESSING or CANCELLED back to PENDING.
     * Call on app startup or worker initialization to recover from process death.
     */
    fun resetStaleProcessing(timeoutMs: Long = 60_000L): Int {
        val staleThreshold = System.currentTimeMillis() - timeoutMs
        val values = ContentValues().apply {
            put("state", QueueState.PENDING.name)
            put("updated_at", System.currentTimeMillis())
        }
        return db.update(
            "processing_queue",
            values,
            "state = 'PROCESSING' AND updated_at < ?",
            arrayOf(staleThreshold.toString())
        )
    }

    /**
     * Resets all CANCELLED or FAILED items back to PENDING for user-initiated retry.
     */
    fun resetFailedAndCancelled(): Int {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("state", QueueState.PENDING.name)
            put("retry_count", 0)
            put("next_retry_timestamp", null as Long?)
            put("error_details", null as String?)
            put("updated_at", now)
        }
        return db.update(
            "processing_queue",
            values,
            "state IN ('FAILED', 'CANCELLED')",
            null
        )
    }

    /**
     * Returns aggregate count statistics of the queue.
     */
    fun getQueueCounts(): QueueCounts {
        val counts = mutableMapOf<QueueState, Int>()
        val cursor = db.rawQuery("SELECT state, COUNT(*) FROM processing_queue GROUP BY state", null)
        cursor.use { c ->
            while (c.moveToNext()) {
                val state = QueueState.fromString(c.getString(0))
                val count = c.getInt(1)
                counts[state] = count
            }
        }

        val pending = counts[QueueState.PENDING] ?: 0
        val queued = counts[QueueState.QUEUED] ?: 0
        val processing = counts[QueueState.PROCESSING] ?: 0
        val completed = counts[QueueState.COMPLETED] ?: 0
        val retryWait = counts[QueueState.RETRY_WAIT] ?: 0
        val failed = counts[QueueState.FAILED] ?: 0
        val cancelled = counts[QueueState.CANCELLED] ?: 0
        val skipped = counts[QueueState.SKIPPED] ?: 0
        val total = pending + queued + processing + completed + retryWait + failed + cancelled + skipped

        return QueueCounts(
            pending = pending,
            queued = queued,
            processing = processing,
            completed = completed,
            retryWait = retryWait,
            failed = failed,
            cancelled = cancelled,
            skipped = skipped,
            total = total
        )
    }

    /**
     * Deletes a queue item (e.g. when image is deleted from database).
     */
    fun deleteItem(imageId: Long): Int {
        return db.delete("processing_queue", "image_id = ?", arrayOf(imageId.toString()))
    }

    /**
     * Cleans up completed items older than the retention threshold.
     */
    fun purgeCompleted(olderThanMs: Long = 7 * 24 * 3600 * 1000L): Int {
        val threshold = System.currentTimeMillis() - olderThanMs
        return db.delete("processing_queue", "state = 'COMPLETED' AND updated_at < ?", arrayOf(threshold.toString()))
    }

    // --- Scan Checkpoints ---

    /**
     * Gets a saved checkpoint by key.
     */
    fun getCheckpoint(key: String): ScanCheckpoint? {
        val cursor = db.rawQuery(
            "SELECT * FROM scan_checkpoints WHERE checkpoint_key = ?",
            arrayOf(key)
        )
        return cursor.use { c ->
            if (c.moveToFirst()) {
                ScanCheckpoint(
                    checkpointKey = c.getString(c.getColumnIndexOrThrow("checkpoint_key")),
                    lastScanTimestamp = c.getLong(c.getColumnIndexOrThrow("last_scan_timestamp")),
                    lastMediaId = c.getLong(c.getColumnIndexOrThrow("last_media_id")),
                    lastGeneration = c.getLong(c.getColumnIndexOrThrow("last_generation")),
                    updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                )
            } else {
                null
            }
        }
    }

    /**
     * Saves or updates a scan checkpoint atomically.
     */
    fun saveCheckpoint(
        key: String,
        lastScanTimestamp: Long,
        lastMediaId: Long,
        lastGeneration: Long = 0
    ) {
        val values = ContentValues().apply {
            put("checkpoint_key", key)
            put("last_scan_timestamp", lastScanTimestamp)
            put("last_media_id", lastMediaId)
            put("last_generation", lastGeneration)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("scan_checkpoints", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun parseQueueItem(cursor: Cursor): QueueItem {
        val imageId = cursor.getLong(cursor.getColumnIndexOrThrow("image_id"))
        val uriStr = cursor.getString(cursor.getColumnIndexOrThrow("uri"))
        val stage = cursor.getString(cursor.getColumnIndexOrThrow("stage"))
        val priority = cursor.getInt(cursor.getColumnIndexOrThrow("priority"))
        val stateStr = cursor.getString(cursor.getColumnIndexOrThrow("state"))
        val retryCount = cursor.getInt(cursor.getColumnIndexOrThrow("retry_count"))
        val maxRetries = cursor.getInt(cursor.getColumnIndexOrThrow("max_retries"))

        val lastAttCol = cursor.getColumnIndexOrThrow("last_attempt_timestamp")
        val lastAttempt = if (!cursor.isNull(lastAttCol)) cursor.getLong(lastAttCol) else null

        val nextRetCol = cursor.getColumnIndexOrThrow("next_retry_timestamp")
        val nextRetry = if (!cursor.isNull(nextRetCol)) cursor.getLong(nextRetCol) else null

        val errCol = cursor.getColumnIndexOrThrow("error_details")
        val errorDetails = if (!cursor.isNull(errCol)) cursor.getString(errCol) else null

        val createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
        val updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
        val reqVer = cursor.getString(cursor.getColumnIndexOrThrow("required_analysis_version"))

        return QueueItem(
            imageId = imageId,
            uriString = uriStr,
            stage = stage,
            priority = priority,
            state = QueueState.fromString(stateStr),
            retryCount = retryCount,
            maxRetries = maxRetries,
            lastAttemptTimestamp = lastAttempt,
            nextRetryTimestamp = nextRetry,
            errorDetails = errorDetails,
            createdAt = createdAt,
            updatedAt = updatedAt,
            requiredAnalysisVersion = reqVer
        )
    }
}
