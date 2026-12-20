package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class NotificationCategory(
    val title: String,
    val subtitle: String
) {
    AUTO_ORGANIZATION(
        title = "Auto-Organization",
        subtitle = "New screenshots, library scans, smart categories & failed items"
    ),
    PEOPLE_AND_MOMENTS(
        title = "People & Moments",
        subtitle = "New face clusters & auto-curated daily Moments"
    ),
    DUPLICATES_AND_CLEANUP(
        title = "Duplicates & Cleanup",
        subtitle = "Duplicate detection, recycle bin cleanups, vault & backups"
    ),
    IMPORTS_AND_EXPORTS(
        title = "Imports & Exports",
        subtitle = "Google Photos imports, editor saves, collages, GIFs & PDFs"
    )
}

enum class NotificationType(
    val category: NotificationCategory,
    val defaultShowPopup: Boolean
) {
    SCREENSHOT_ORGANIZED(NotificationCategory.AUTO_ORGANIZATION, true),
    CATEGORY_CREATED(NotificationCategory.AUTO_ORGANIZATION, true),
    SCAN_COMPLETE(NotificationCategory.AUTO_ORGANIZATION, true),
    SCAN_FAILED(NotificationCategory.AUTO_ORGANIZATION, true),
    FACES_CLUSTERED(NotificationCategory.PEOPLE_AND_MOMENTS, true),
    MOMENT_CURATED(NotificationCategory.PEOPLE_AND_MOMENTS, true),
    DUPLICATES_FOUND(NotificationCategory.DUPLICATES_AND_CLEANUP, true),
    VAULT_PRIVACY(NotificationCategory.DUPLICATES_AND_CLEANUP, false),
    RECYCLE_CLEANUP(NotificationCategory.DUPLICATES_AND_CLEANUP, false),
    CLOUD_IMPORT(NotificationCategory.IMPORTS_AND_EXPORTS, true),
    EDITOR_EXPORT(NotificationCategory.IMPORTS_AND_EXPORTS, true),
    CREATIVE_EXPORT(NotificationCategory.IMPORTS_AND_EXPORTS, true),
    ALBUM_CREATED(NotificationCategory.AUTO_ORGANIZATION, false),
    APP_UPDATE(NotificationCategory.AUTO_ORGANIZATION, true),
    SYSTEM(NotificationCategory.AUTO_ORGANIZATION, false);

    companion object {
        fun fromStored(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class NotificationDayBucket(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    EARLIER("Earlier")
}

data class NotificationEntity(
    val id: Long = 0L,
    val title: String,
    val message: String,
    val type: NotificationType = NotificationType.SYSTEM,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val targetRoute: String? = null,
    val itemCount: Int = 1
) {
    companion object {
        private const val MAX_STORED_NOTIFICATIONS = 200

        internal fun maxStoredCount(): Int = MAX_STORED_NOTIFICATIONS

        fun groupNotificationsByDay(
            items: List<NotificationEntity>,
            nowMs: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): Map<NotificationDayBucket, List<NotificationEntity>> {
            if (items.isEmpty()) return emptyMap()

            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfTodayMs = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val startOfYesterdayMs = cal.timeInMillis

            val grouped = linkedMapOf<NotificationDayBucket, MutableList<NotificationEntity>>()
            items.sortedByDescending { it.timestamp }.forEach { entity ->
                val bucket = when {
                    entity.timestamp >= startOfTodayMs -> NotificationDayBucket.TODAY
                    entity.timestamp >= startOfYesterdayMs -> NotificationDayBucket.YESTERDAY
                    else -> NotificationDayBucket.EARLIER
                }
                grouped.getOrPut(bucket) { mutableListOf() }.add(entity)
            }
            return grouped
        }

        fun formatRelativeTime(
            timestampMs: Long,
            nowMs: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): String {
            val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
            val minuteMs = 60_000L
            val hourMs = 60 * minuteMs
            val dayMs = 24 * hourMs

            return when {
                diffMs < minuteMs -> "Just now"
                diffMs < hourMs -> "${diffMs / minuteMs}m ago"
                diffMs < dayMs -> {
                    val calNow = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
                    val calTs = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
                    val sameDay = calNow.get(Calendar.YEAR) == calTs.get(Calendar.YEAR) &&
                        calNow.get(Calendar.DAY_OF_YEAR) == calTs.get(Calendar.DAY_OF_YEAR)
                    if (sameDay) "${diffMs / hourMs}h ago" else "Yesterday"
                }
                diffMs < 2 * dayMs -> "Yesterday"
                diffMs < 7 * dayMs -> "${diffMs / dayMs}d ago"
                else -> SimpleDateFormat("MMM d", Locale.getDefault()).apply {
                    this.timeZone = timeZone
                }.format(Date(timestampMs))
            }
        }
    }
}

/**
 * Reactive SQLite DAO managing local Glimpse activity notifications (`app_notifications` table).
 */
open class NotificationDao(private val db: SQLiteDatabase) {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _notifications = MutableStateFlow<List<NotificationEntity>>(emptyList())
    val notifications: StateFlow<List<NotificationEntity>> = _notifications.asStateFlow()

    val unreadCount: Flow<Int> = notifications.map { list -> list.count { !it.isRead } }

    private val _latestPopupNotification = MutableStateFlow<NotificationEntity?>(null)
    val latestPopupNotification: StateFlow<NotificationEntity?> = _latestPopupNotification.asStateFlow()

    private val _bannerEvents = MutableSharedFlow<NotificationEntity>(extraBufferCapacity = 10)
    val bannerEvents: SharedFlow<NotificationEntity> = _bannerEvents.asSharedFlow()

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    init {
        ioScope.launch {
            reloadFromDbLocked()
        }
    }

    private fun reloadFromDbLocked(): List<NotificationEntity> {
        if (!hasLiveDatabase) return emptyList()
        val loaded = mutableListOf<NotificationEntity>()
        synchronized(lock) {
            try {
                db.rawQuery(
                    """
                    SELECT id, title, message, type, timestamp, is_read, target_route, item_count
                    FROM app_notifications
                    ORDER BY timestamp DESC, id DESC
                    LIMIT ${NotificationEntity.maxStoredCount()}
                    """.trimIndent(),
                    null
                ).use { cursor ->
                    val idxId = cursor.getColumnIndexOrThrow("id")
                    val idxTitle = cursor.getColumnIndexOrThrow("title")
                    val idxMsg = cursor.getColumnIndexOrThrow("message")
                    val idxType = cursor.getColumnIndexOrThrow("type")
                    val idxTs = cursor.getColumnIndexOrThrow("timestamp")
                    val idxRead = cursor.getColumnIndexOrThrow("is_read")
                    val idxRoute = cursor.getColumnIndexOrThrow("target_route")
                    val idxCount = cursor.getColumnIndexOrThrow("item_count")
                    while (cursor.moveToNext()) {
                        loaded.add(
                            NotificationEntity(
                                id = cursor.getLong(idxId),
                                title = cursor.getString(idxTitle),
                                message = cursor.getString(idxMsg),
                                type = NotificationType.fromStored(cursor.getString(idxType)),
                                timestamp = cursor.getLong(idxTs),
                                isRead = cursor.getInt(idxRead) != 0,
                                targetRoute = cursor.getString(idxRoute),
                                itemCount = cursor.getInt(idxCount)
                            )
                        )
                    }
                }
                _notifications.value = loaded
            } catch (_: Throwable) {}
        }
        return loaded
    }

    fun logNotification(
        title: String,
        message: String,
        type: NotificationType,
        targetRoute: String? = null,
        itemCount: Int = 1,
        showPopup: Boolean = true,
        timestamp: Long = System.currentTimeMillis(),
        emitBannerOnInsert: Boolean = true,
        onInserted: ((NotificationEntity) -> Unit)? = null
    ) {
        if (title.isBlank()) return
        ioScope.launch {
            if (!hasLiveDatabase) return@launch
            var inserted: NotificationEntity? = null
            synchronized(lock) {
                try {
                    val values = ContentValues().apply {
                        put("title", title)
                        put("message", message)
                        put("type", type.name)
                        put("timestamp", timestamp)
                        put("is_read", 0)
                        put("target_route", targetRoute)
                        put("item_count", itemCount.coerceAtLeast(1))
                    }
                    val rowId = db.insert("app_notifications", null, values)
                    if (rowId > 0L) {
                        db.execSQL(
                            """
                            DELETE FROM app_notifications
                            WHERE id NOT IN (
                                SELECT id FROM app_notifications
                                ORDER BY timestamp DESC, id DESC
                                LIMIT ${NotificationEntity.maxStoredCount()}
                            )
                            """.trimIndent()
                        )
                        inserted = NotificationEntity(
                            id = rowId,
                            title = title,
                            message = message,
                            type = type,
                            timestamp = timestamp,
                            isRead = false,
                            targetRoute = targetRoute,
                            itemCount = itemCount.coerceAtLeast(1)
                        )
                    }
                } catch (_: Throwable) {}
            }
            reloadFromDbLocked()
            val entity = inserted
            if (entity != null) {
                if (onInserted != null) {
                    onInserted(entity)
                } else if (showPopup && emitBannerOnInsert) {
                    emitInAppBanner(entity)
                }
            }
        }
    }

    fun emitInAppBanner(entity: NotificationEntity) {
        _latestPopupNotification.value = entity
        _bannerEvents.tryEmit(entity)
    }

    fun dismissPopup() {
        _latestPopupNotification.value = null
    }

    fun markRead(id: Long) {
        if (_latestPopupNotification.value?.id == id) {
            _latestPopupNotification.value = null
        }
        ioScope.launch {
            if (!hasLiveDatabase) return@launch
            synchronized(lock) {
                try {
                    val values = ContentValues().apply { put("is_read", 1) }
                    db.update("app_notifications", values, "id = ?", arrayOf(id.toString()))
                } catch (_: Throwable) {}
            }
            reloadFromDbLocked()
        }
    }

    fun markAllRead() {
        _latestPopupNotification.value = null
        ioScope.launch {
            if (!hasLiveDatabase) return@launch
            synchronized(lock) {
                try {
                    db.execSQL("UPDATE app_notifications SET is_read = 1 WHERE is_read = 0;")
                } catch (_: Throwable) {}
            }
            reloadFromDbLocked()
        }
    }

    fun deleteById(id: Long) {
        if (_latestPopupNotification.value?.id == id) {
            _latestPopupNotification.value = null
        }
        ioScope.launch {
            if (!hasLiveDatabase) return@launch
            synchronized(lock) {
                try {
                    db.delete("app_notifications", "id = ?", arrayOf(id.toString()))
                } catch (_: Throwable) {}
            }
            reloadFromDbLocked()
        }
    }

    fun clearAll() {
        _latestPopupNotification.value = null
        ioScope.launch {
            if (!hasLiveDatabase) return@launch
            synchronized(lock) {
                try {
                    db.delete("app_notifications", null, null)
                } catch (_: Throwable) {}
            }
            reloadFromDbLocked()
        }
    }
}
