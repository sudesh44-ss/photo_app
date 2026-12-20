package com.example.photo.engine.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.data.BadgeMode
import com.example.photo.engine.db.dao.NotificationDao
import com.example.photo.engine.db.dao.NotificationEntity

enum class NotificationDeliveryChannel {
    IN_APP_BANNER,
    SYSTEM_NOTIFICATION_PANEL,
    INBOX_ONLY
}

/**
 * Context-Aware Dual-Channel Notification Router:
 * - Room / SQLite persistence always happens first so `NotificationsScreen` & unread badge stay complete.
 * - Foreground (`isAppInForeground == true`): emits strictly to `inAppBannerFlow` (5s glass pill -> Bell).
 * - Background / Closed (`isAppInForeground == false`): posts via [NotificationManagerCompat] on
 *   `"glimpse_activity_channel"` without re-triggering a stale in-app popup banner.
 */
object AppNotificationRouter {

    const val CHANNEL_GLIMPSE_ACTIVITY = "glimpse_activity_channel"
    const val CHANNEL_GLIMPSE_ACTIVITY_NAME = "Glimpse Organization & Activity"

    const val EXTRA_OPEN_NOTIFICATIONS = "EXTRA_OPEN_NOTIFICATIONS"
    const val EXTRA_TARGET_ROUTE = "EXTRA_TARGET_ROUTE"
    const val EXTRA_NOTIFICATION_ID = "EXTRA_NOTIFICATION_ID"

    private const val SYSTEM_NOTIFICATION_ID_BASE = 5200

    fun resolveDeliveryChannel(
        isAppInForeground: Boolean,
        showPopup: Boolean
    ): NotificationDeliveryChannel {
        if (!showPopup) return NotificationDeliveryChannel.INBOX_ONLY
        return if (isAppInForeground) {
            NotificationDeliveryChannel.IN_APP_BANNER
        } else {
            NotificationDeliveryChannel.SYSTEM_NOTIFICATION_PANEL
        }
    }

    fun ensureActivityChannel(context: Context, showBadge: Boolean = true) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_GLIMPSE_ACTIVITY)
        if (existing != null) {
            if (existing.canShowBadge() != showBadge) {
                existing.setShowBadge(showBadge)
                manager.createNotificationChannel(existing)
            }
            return
        }
        val channel = NotificationChannel(
            CHANNEL_GLIMPSE_ACTIVITY,
            CHANNEL_GLIMPSE_ACTIVITY_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Smart photo organization, face indexing, and activity updates when Glimpse is in the background"
            setShowBadge(showBadge)
        }
        manager.createNotificationChannel(channel)
    }

    fun routeNotification(
        context: Context?,
        dao: NotificationDao,
        entity: NotificationEntity,
        showPopup: Boolean,
        isForeground: Boolean = AppForegroundTracker.isAppInForeground.value,
        badgeMode: BadgeMode = BadgeMode.DOT,
        unreadCount: Int = 1
    ): NotificationDeliveryChannel {
        val channel = resolveDeliveryChannel(
            isAppInForeground = isForeground,
            showPopup = showPopup
        )
        when (channel) {
            NotificationDeliveryChannel.IN_APP_BANNER -> {
                dao.emitInAppBanner(entity)
            }
            NotificationDeliveryChannel.SYSTEM_NOTIFICATION_PANEL -> {
                if (context != null) {
                    postSystemNotification(context, entity, badgeMode = badgeMode, unreadCount = unreadCount)
                }
            }
            NotificationDeliveryChannel.INBOX_ONLY -> Unit
        }
        return channel
    }

    @SuppressLint("MissingPermission")
    fun postSystemNotification(
        context: Context,
        entity: NotificationEntity,
        badgeMode: BadgeMode = BadgeMode.DOT,
        unreadCount: Int = 1
    ): Boolean {
        if (!NotificationHelper.hasNotificationPermission(context)) return false
        ensureActivityChannel(context, showBadge = badgeMode != BadgeMode.OFF)

        val notificationId = SYSTEM_NOTIFICATION_ID_BASE + ((entity.id.toInt()) and 0x0FFF)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
            if (entity.id > 0L) {
                putExtra(EXTRA_NOTIFICATION_ID, entity.id)
            }
            if (!entity.targetRoute.isNullOrBlank()) {
                putExtra(EXTRA_TARGET_ROUTE, entity.targetRoute)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationHelper.applyLauncherBadge(
            NotificationCompat.Builder(context, CHANNEL_GLIMPSE_ACTIVITY)
                .setSmallIcon(R.drawable.ic_scan_notification)
                .setContentTitle(entity.title)
                .setContentText(entity.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(entity.message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent),
            badgeMode = badgeMode,
            unreadCount = unreadCount
        )

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }
}
