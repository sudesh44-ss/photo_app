package com.example.photo.engine.service

import android.content.Context
import com.example.photo.data.NotificationPreferences
import com.example.photo.engine.db.dao.NotificationDao
import com.example.photo.engine.db.dao.NotificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class NotificationEventPayload(
    val title: String,
    val message: String,
    val type: NotificationType,
    val targetRoute: String? = null,
    val itemCount: Int = 1,
    val showPopup: Boolean = type.defaultShowPopup,
    val coalesceKey: String? = null
)

/**
 * Unified local-first Glimpse Notification Coordinator:
 * - Honors per-category DataStore preferences
 * - Coalesces burst events (e.g. multiple screenshots in 1500ms) cleanly without popup spam
 * - Separates high-priority discoveries (Inbox + Spring Popup) from routine events (Inbox-only)
 */
class GlimpseNotificationCenter(
    private val dao: NotificationDao,
    private val appContext: Context? = null,
    private val preferencesProvider: () -> NotificationPreferences = { NotificationPreferences() },
    private val isForegroundProvider: () -> Boolean = { AppForegroundTracker.isAppInForeground.value },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val coalesceWindowMs: Long = DEFAULT_COALESCE_WINDOW_MS
) {
    private val lock = Any()
    private val pendingByKey = LinkedHashMap<String, PendingBurst>()

    private data class PendingBurst(
        var payload: NotificationEventPayload,
        var job: Job? = null
    )

    val notifications = dao.notifications
    val unreadCount = dao.unreadCount
    val latestPopupNotification = dao.latestPopupNotification
    val bannerEvents = dao.bannerEvents

    fun postNotification(
        title: String,
        subtitle: String,
        type: NotificationType,
        targetRoute: String? = null,
        itemCount: Int = 1,
        showPopup: Boolean = type.defaultShowPopup
    ) = emit(
        title = title,
        message = subtitle,
        type = type,
        targetRoute = targetRoute,
        itemCount = itemCount,
        showPopup = showPopup
    )

    fun emit(
        title: String,
        message: String,
        type: NotificationType,
        targetRoute: String? = null,
        itemCount: Int = 1,
        showPopup: Boolean = type.defaultShowPopup,
        coalesceKey: String? = defaultCoalesceKey(type, targetRoute)
    ) {
        val prefs = preferencesProvider()
        if (!shouldDispatch(type, prefs)) return

        val payload = NotificationEventPayload(
            title = title,
            message = message,
            type = type,
            targetRoute = targetRoute,
            itemCount = itemCount.coerceAtLeast(1),
            showPopup = showPopup,
            coalesceKey = coalesceKey
        )

        val key = payload.coalesceKey
        if (key == null || coalesceWindowMs <= 0L) {
            dispatchImmediate(payload)
            return
        }

        synchronized(lock) {
            val existing = pendingByKey[key]
            if (existing != null) {
                existing.job?.cancel()
                existing.payload = mergePayloads(existing.payload, payload)
                existing.job = scheduleFlushLocked(key)
            } else {
                val burst = PendingBurst(payload = payload)
                pendingByKey[key] = burst
                burst.job = scheduleFlushLocked(key)
            }
        }
    }

    private fun scheduleFlushLocked(key: String): Job {
        return scope.launch {
            delay(coalesceWindowMs)
            val flushed = synchronized(lock) {
                pendingByKey.remove(key)?.payload
            }
            if (flushed != null) {
                dispatchImmediate(flushed)
            }
        }
    }

    fun dispatchNotification(
        title: String,
        subtitle: String,
        type: NotificationType,
        targetRoute: String? = null,
        itemCount: Int = 1,
        showPopup: Boolean = type.defaultShowPopup
    ) = emit(
        title = title,
        message = subtitle,
        type = type,
        targetRoute = targetRoute,
        itemCount = itemCount,
        showPopup = showPopup
    )

    private fun dispatchImmediate(payload: NotificationEventPayload) {
        val inForegroundNow = isForegroundProvider()
        dao.logNotification(
            title = payload.title,
            message = payload.message,
            type = payload.type,
            targetRoute = payload.targetRoute,
            itemCount = payload.itemCount,
            showPopup = payload.showPopup,
            emitBannerOnInsert = false,
            onInserted = { inserted ->
                val badgeMode = preferencesProvider().badgeMode
                val liveUnreadCount = dao.notifications.value.count { !it.isRead }.coerceAtLeast(1)
                AppNotificationRouter.routeNotification(
                    context = appContext,
                    dao = dao,
                    entity = inserted,
                    showPopup = payload.showPopup,
                    isForeground = inForegroundNow,
                    badgeMode = badgeMode,
                    unreadCount = liveUnreadCount
                )
            }
        )
    }

    fun dismissPopup() = dao.dismissPopup()
    fun markRead(id: Long) = dao.markRead(id)
    fun markAllRead() = dao.markAllRead()
    fun deleteById(id: Long) = dao.deleteById(id)
    fun clearAll() = dao.clearAll()

    companion object {
        const val DEFAULT_COALESCE_WINDOW_MS = 1500L

        fun shouldDispatch(type: NotificationType, prefs: NotificationPreferences): Boolean =
            prefs.isTypeEnabled(type)

        fun defaultCoalesceKey(type: NotificationType, targetRoute: String?): String? = when (type) {
            NotificationType.SCREENSHOT_ORGANIZED,
            NotificationType.FACES_CLUSTERED,
            NotificationType.DUPLICATES_FOUND,
            NotificationType.VAULT_PRIVACY,
            NotificationType.RECYCLE_CLEANUP,
            NotificationType.SCAN_FAILED -> "${type.name}:${targetRoute.orEmpty()}"
            NotificationType.APP_UPDATE -> "APP_UPDATE"
            NotificationType.SCAN_COMPLETE,
            NotificationType.CATEGORY_CREATED,
            NotificationType.MOMENT_CURATED,
            NotificationType.CLOUD_IMPORT,
            NotificationType.EDITOR_EXPORT,
            NotificationType.CREATIVE_EXPORT,
            NotificationType.ALBUM_CREATED,
            NotificationType.SYSTEM -> null
        }

        /**
         * Pure helper merging two burst payloads within the 1500ms coalescing window.
         */
        fun mergePayloads(
            previous: NotificationEventPayload,
            incoming: NotificationEventPayload
        ): NotificationEventPayload {
            val totalCount = (previous.itemCount + incoming.itemCount).coerceAtLeast(1)
            val plural = if (totalCount == 1) "" else "s"
            val (mergedTitle, mergedMessage) = when (incoming.type) {
                NotificationType.SCREENSHOT_ORGANIZED -> {
                    "$totalCount new screenshot$plural organized" to incoming.message
                }
                NotificationType.FACES_CLUSTERED -> {
                    "$totalCount new face cluster$plural ready" to "Tap to browse recognized people & photos"
                }
                NotificationType.DUPLICATES_FOUND -> {
                    "$totalCount duplicate item$plural found" to "Tap to review & free up storage"
                }
                NotificationType.SCAN_FAILED -> {
                    "$totalCount item$plural couldn't be processed" to "Tap to inspect in Failed folder"
                }
                NotificationType.VAULT_PRIVACY -> {
                    val verb = if (incoming.targetRoute == "archive") "archived" else "moved to Locked Vault"
                    "$totalCount item$plural $verb" to incoming.message
                }
                NotificationType.RECYCLE_CLEANUP -> {
                    incoming.title to incoming.message
                }
                else -> incoming.title to incoming.message
            }
            return incoming.copy(
                title = mergedTitle,
                message = mergedMessage,
                itemCount = totalCount,
                showPopup = previous.showPopup || incoming.showPopup
            )
        }
    }
}
