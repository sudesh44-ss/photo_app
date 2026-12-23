package com.example.photo.engine.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.data.BadgeMode
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.model.CategoryItem

data class LauncherBadgeSpec(
    val showChannelBadge: Boolean,
    val notificationNumber: Int,
    val badgeIconType: Int
)

/**
 * Centralized Android Notification Channel & Smart Organization Notification Dispatcher.
 *
 * Channels:
 * 1. [CHANNEL_SMART_ORGANIZATION] ("Smart Organization & New Images", IMPORTANCE_DEFAULT)
 * 2. [CHANNEL_NEW_CATEGORIES] ("New Categories & Folders", IMPORTANCE_DEFAULT)
 * 3. [CHANNEL_APP_UPDATES] ("App Updates", IMPORTANCE_HIGH)
 */
object NotificationHelper {

    const val CHANNEL_SMART_ORGANIZATION = "smart_organization"
    const val CHANNEL_SMART_ORGANIZATION_NAME = "Smart Organization & New Images"

    const val CHANNEL_NEW_CATEGORIES = "new_categories"
    const val CHANNEL_NEW_CATEGORIES_NAME = "New Categories & Folders"

    const val CHANNEL_APP_UPDATES = UpdateConfig.UPDATE_NOTIFICATION_CHANNEL_ID
    const val CHANNEL_APP_UPDATES_NAME = UpdateConfig.UPDATE_NOTIFICATION_CHANNEL_NAME

    // Deep-link Intent Extras
    const val EXTRA_OPEN_CATEGORY_ID = "OPEN_CATEGORY_ID"
    const val EXTRA_OPEN_RECENTLY_ADDED = "OPEN_RECENTLY_ADDED"
    const val EXTRA_OPEN_UPDATE_DIALOG = UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG

    const val NOTIFICATION_ID_NEW_CATEGORY_BASE = 4100
    const val NOTIFICATION_ID_ORGANIZED_BATCH = 4200

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun resolveLauncherBadgeSpec(
        badgeMode: BadgeMode,
        unreadCount: Int
    ): LauncherBadgeSpec = when (badgeMode) {
        BadgeMode.DOT -> LauncherBadgeSpec(
            showChannelBadge = true,
            notificationNumber = 0,
            badgeIconType = NotificationCompat.BADGE_ICON_SMALL
        )
        BadgeMode.COUNT -> LauncherBadgeSpec(
            showChannelBadge = true,
            notificationNumber = unreadCount.coerceAtLeast(1),
            badgeIconType = NotificationCompat.BADGE_ICON_SMALL
        )
        BadgeMode.OFF -> LauncherBadgeSpec(
            showChannelBadge = false,
            notificationNumber = 0,
            badgeIconType = NotificationCompat.BADGE_ICON_NONE
        )
    }

    fun applyLauncherBadge(
        builder: NotificationCompat.Builder,
        badgeMode: BadgeMode,
        unreadCount: Int
    ): NotificationCompat.Builder {
        val spec = resolveLauncherBadgeSpec(badgeMode, unreadCount)
        return builder
            .setBadgeIconType(spec.badgeIconType)
            .setNumber(spec.notificationNumber)
    }

    fun syncChannelBadges(context: Context, badgeMode: BadgeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val showBadge = badgeMode != BadgeMode.OFF
        listOf(
            CHANNEL_SMART_ORGANIZATION,
            CHANNEL_NEW_CATEGORIES,
            CHANNEL_APP_UPDATES,
            AppNotificationRouter.CHANNEL_GLIMPSE_ACTIVITY
        ).forEach { channelId ->
            val existing = manager.getNotificationChannel(channelId)
            if (existing != null && existing.canShowBadge() != showBadge) {
                existing.setShowBadge(showBadge)
                manager.createNotificationChannel(existing)
            }
        }
        if (!showBadge) {
            // Suppress active launcher icon badges immediately when set to Off
            runCatching { manager.cancel(NOTIFICATION_ID_ORGANIZED_BATCH) }
        }
    }

    fun ensureAllChannels(context: Context, badgeMode: BadgeMode = BadgeMode.DOT) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val showBadge = badgeMode != BadgeMode.OFF

        val organizationChannel = NotificationChannel(
            CHANNEL_SMART_ORGANIZATION,
            CHANNEL_SMART_ORGANIZATION_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when new screenshots are indexed and assigned to categories"
            setShowBadge(showBadge)
        }

        val categoriesChannel = NotificationChannel(
            CHANNEL_NEW_CATEGORIES,
            CHANNEL_NEW_CATEGORIES_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Highlights newly auto-discovered smart categories and folders"
            setShowBadge(showBadge)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_APP_UPDATES,
            CHANNEL_APP_UPDATES_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when a new Glimpse release is published on GitHub"
            setShowBadge(showBadge)
        }

        manager.createNotificationChannels(
            listOf(organizationChannel, categoriesChannel, updatesChannel)
        )
        AppNotificationRouter.ensureActivityChannel(context, showBadge = showBadge)
        ScanNotificationHelper.createNotificationChannel(context)
        com.example.photo.engine.security.MediaSecurityScanner.ensureSecurityChannel(context)
    }

    /**
     * Pure helper formatting a concise grouped summary for newly indexed images/screenshots.
     */
    fun formatOrganizedSummary(
        newlyIndexedCount: Int,
        updatedCategoryCounts: Map<String, Int>,
        screenshotCount: Int = newlyIndexedCount
    ): Pair<String, String> {
        val plural = if (newlyIndexedCount == 1) "" else "s"
        val noun = if (screenshotCount == newlyIndexedCount && screenshotCount > 0) "screenshot" else "image"
        val title = "$newlyIndexedCount new $noun$plural organized"
        val sortedCats = updatedCategoryCounts.entries
            .filter { it.key.isNotBlank() && it.value > 0 }
            .sortedByDescending { it.value }

        val body = when {
            sortedCats.size == 1 -> {
                val (catName, count) = sortedCats.first()
                val catPlural = if (count == 1) "" else "s"
                "$count new $noun$catPlural added to $catName"
            }
            sortedCats.size >= 2 -> {
                val topTwo = sortedCats.take(2)
                "Added to ${topTwo[0].key} (${topTwo[0].value}) & ${topTwo[1].key} (${topTwo[1].value})"
            }
            else -> "$newlyIndexedCount new $noun$plural indexed and organized"
        }
        return title to body
    }

    fun notifyNewCategoryDiscovered(
        context: Context,
        categoryId: String,
        categoryName: String,
        itemCount: Int,
        badgeMode: BadgeMode = BadgeMode.DOT,
        unreadCount: Int = 1
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureAllChannels(context, badgeMode)

        val plural = if (itemCount == 1) "" else "s"
        val title = "New Category Discovered"
        val body = "Created \"$categoryName\" with $itemCount screenshot$plural"

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CATEGORY_ID, categoryId)
        }
        val requestCode = NOTIFICATION_ID_NEW_CATEGORY_BASE + (categoryId.hashCode() and 0x0FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = applyLauncherBadge(
            NotificationCompat.Builder(context, CHANNEL_NEW_CATEGORIES)
                .setSmallIcon(R.drawable.ic_scan_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent),
            badgeMode = badgeMode,
            unreadCount = unreadCount
        ).build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        manager.notify(requestCode, notification)
        return true
    }

    fun notifyIndexedScreenshots(
        context: Context,
        newlyIndexedCount: Int,
        updatedCategoryCounts: Map<String, Int>,
        badgeMode: BadgeMode = BadgeMode.DOT,
        unreadCount: Int = 1
    ): Boolean {
        if (newlyIndexedCount <= 0) return false
        if (!hasNotificationPermission(context)) return false
        ensureAllChannels(context, badgeMode)

        val (title, body) = formatOrganizedSummary(newlyIndexedCount, updatedCategoryCounts)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_RECENTLY_ADDED, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_ORGANIZED_BATCH,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = applyLauncherBadge(
            NotificationCompat.Builder(context, CHANNEL_SMART_ORGANIZATION)
                .setSmallIcon(R.drawable.ic_scan_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent),
            badgeMode = badgeMode,
            unreadCount = unreadCount
        ).build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        manager.notify(NOTIFICATION_ID_ORGANIZED_BATCH, notification)
        return true
    }

    fun dispatchAutoIndexNotifications(
        context: Context,
        newlyIndexedCount: Int,
        newlyCreatedCategories: List<CategoryItem>,
        updatedCategoryCounts: Map<String, Int>,
        masterEnabled: Boolean,
        notifyCategoriesEnabled: Boolean,
        notifyScreenshotsEnabled: Boolean
    ): Boolean {
        if (!masterEnabled) return false
        if (newlyCreatedCategories.isEmpty() && newlyIndexedCount <= 0) return false

        if (newlyCreatedCategories.isNotEmpty() && notifyCategoriesEnabled) {
            val topCategory = newlyCreatedCategories.maxByOrNull { it.imageCount }
                ?: newlyCreatedCategories.first()
            return notifyNewCategoryDiscovered(
                context = context,
                categoryId = topCategory.id,
                categoryName = topCategory.name,
                itemCount = topCategory.imageCount
            )
        }

        if (newlyIndexedCount > 0 && notifyScreenshotsEnabled) {
            return notifyIndexedScreenshots(
                context = context,
                newlyIndexedCount = newlyIndexedCount,
                updatedCategoryCounts = updatedCategoryCounts
            )
        }

        return false
    }
}
