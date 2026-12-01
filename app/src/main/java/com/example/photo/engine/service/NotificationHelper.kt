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
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.model.CategoryItem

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

    fun ensureAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val organizationChannel = NotificationChannel(
            CHANNEL_SMART_ORGANIZATION,
            CHANNEL_SMART_ORGANIZATION_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when new screenshots are indexed and assigned to categories"
        }

        val categoriesChannel = NotificationChannel(
            CHANNEL_NEW_CATEGORIES,
            CHANNEL_NEW_CATEGORIES_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Highlights newly auto-discovered smart categories and folders"
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_APP_UPDATES,
            CHANNEL_APP_UPDATES_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when a new Intelligence release is published on GitHub"
        }

        manager.createNotificationChannels(
            listOf(organizationChannel, categoriesChannel, updatesChannel)
        )
    }

    /**
     * Pure helper formatting a concise grouped summary for newly indexed screenshots.
     */
    fun formatOrganizedSummary(
        newlyIndexedCount: Int,
        updatedCategoryCounts: Map<String, Int>
    ): Pair<String, String> {
        val plural = if (newlyIndexedCount == 1) "" else "s"
        val title = "$newlyIndexedCount new screenshot$plural organized"
        val sortedCats = updatedCategoryCounts.entries
            .filter { it.key.isNotBlank() && it.value > 0 }
            .sortedByDescending { it.value }

        val body = when {
            sortedCats.size == 1 -> {
                val (catName, count) = sortedCats.first()
                val catPlural = if (count == 1) "" else "s"
                "$count new screenshot$catPlural added to $catName"
            }
            sortedCats.size >= 2 -> {
                val topTwo = sortedCats.take(2)
                "Added to ${topTwo[0].key} (${topTwo[0].value}) & ${topTwo[1].key} (${topTwo[1].value})"
            }
            else -> "$newlyIndexedCount new screenshot$plural indexed and organized"
        }
        return title to body
    }

    fun notifyNewCategoryDiscovered(
        context: Context,
        categoryId: String,
        categoryName: String,
        itemCount: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureAllChannels(context)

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

        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_CATEGORIES)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        manager.notify(requestCode, notification)
        return true
    }

    fun notifyIndexedScreenshots(
        context: Context,
        newlyIndexedCount: Int,
        updatedCategoryCounts: Map<String, Int>
    ): Boolean {
        if (newlyIndexedCount <= 0) return false
        if (!hasNotificationPermission(context)) return false
        ensureAllChannels(context)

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

        val notification = NotificationCompat.Builder(context, CHANNEL_SMART_ORGANIZATION)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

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
