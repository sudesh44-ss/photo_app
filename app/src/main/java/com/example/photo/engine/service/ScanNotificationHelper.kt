package com.example.photo.engine.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import java.util.Locale

/**
 * Helper responsible for creating the scan notification channel, building dynamic
 * progress notifications, attaching Pause/Resume/Cancel actions, posting completion
 * alerts, and throttling updates cleanly.
 */
object ScanNotificationHelper {

    const val CHANNEL_ID = "scan_progress"
    const val CHANNEL_NAME = "Library Scan Progress"
    const val NOTIFICATION_ID = 2001
    const val COMPLETION_NOTIFICATION_ID = 2002
    private const val THROTTLE_MS = 500L
    private const val THROTTLE_ITEMS = 15

    @Volatile
    private var lastNotifyTime = 0L
    @Volatile
    private var lastState: ScanState? = null
    @Volatile
    private var lastPhase: ScanPhase? = null
    @Volatile
    private var lastProgressPercent: Int = -1
    @Volatile
    private var lastProcessedCount: Int = -1
    @Volatile
    private var lastTotalDiscovered: Int = -1

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val descriptionText = "Live progress and controls for background screenshot scanning and AI organization"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = descriptionText
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.createNotificationChannel(channel)
        }
    }

    fun formatProgressTitle(info: ScanProgressInfo): String {
        val percent = info.progressPercent.coerceIn(0, 100)
        return when {
            info.state.isPaused -> "Scan Paused • ${percent}%"
            info.state.isRunning || info.state.isActive -> "Indexing Screenshots • ${percent}%"
            info.state == ScanState.COMPLETED -> "Scan Complete"
            info.state == ScanState.FAILED -> "Scan Failed"
            info.state == ScanState.CANCELLED -> "Scan Cancelled"
            else -> "Library Scan"
        }
    }

    fun formatProgressBody(info: ScanProgressInfo): String {
        return when {
            info.state == ScanState.COMPLETED -> {
                val total = maxOf(info.totalDiscovered, info.imagesProcessed)
                "${String.format(Locale.US, "%,d", total)} screenshots indexed and organized"
            }
            info.state == ScanState.FAILED ->
                info.errorMessage ?: info.statusMessage
            info.state == ScanState.CANCELLED ->
                "Scan cancelled"
            info.totalDiscovered > 0 -> {
                val formattedProcessed = String.format(Locale.US, "%,d", info.imagesProcessed.coerceIn(0, info.totalDiscovered))
                val formattedTotal = String.format(Locale.US, "%,d", info.totalDiscovered)
                val base = "$formattedProcessed of $formattedTotal scanned"
                val fileName = info.currentFileName?.takeIf { it.isNotBlank() }
                when {
                    fileName != null -> "$base • $fileName"
                    info.state.isPaused -> "$base • Paused"
                    else -> base
                }
            }
            else -> info.statusMessage
        }
    }

    private fun buildScanContentIntent(context: Context): PendingIntent {
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "scan")
        }
        return PendingIntent.getActivity(
            context,
            100,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun formatPassSubtext(info: ScanProgressInfo): String? {
        val total = info.totalDiscovered.coerceAtLeast(0)
        val processed = info.imagesProcessed.coerceIn(0, total.coerceAtLeast(0))
        val pct = info.progressPercent.coerceIn(0, 100)
        val countSuffix = if (total > 0) {
            " (${String.format(Locale.US, "%,d", processed)} / ${String.format(Locale.US, "%,d", total)}) • ${pct}%"
        } else {
            ""
        }
        return when {
            info.phase == ScanPhase.FINALIZING ->
                "Pass 2/2: Real-Human Face Clustering$countSuffix"
            info.isDiscoveringPhase ->
                "Scanning Device Library$countSuffix"
            info.state.isRunning || info.state.isPaused ->
                "Pass 1/2: Smart Categories & OCR$countSuffix"
            else -> null
        }
    }

    private fun buildRepinDeleteIntent(context: Context): PendingIntent {
        val repinIntent = Intent(context, ScanActionReceiver::class.java).apply {
            action = ScanActionReceiver.ACTION_REPIN
        }
        return PendingIntent.getBroadcast(
            context,
            104,
            repinIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildNotification(
        context: Context,
        info: ScanProgressInfo
    ): Notification {
        createNotificationChannel(context)

        val title = formatProgressTitle(info)
        val body = formatProgressBody(info)

        val subtext = formatPassSubtext(info) ?: when {
            info.totalDiscovered > 0 && info.pendingAnalysis > 0 && info.phase != ScanPhase.INDEXING -> {
                val formattedRemaining = String.format(Locale.US, "%,d", info.pendingAnalysis)
                val failureText = if (info.failedImages > 0) " (${info.failedImages} failed)" else ""
                "${info.phase.displayName} • $formattedRemaining remaining$failureText"
            }
            info.phase != ScanPhase.IDLE -> info.phase.displayName
            else -> null
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(buildScanContentIntent(context))
            .setOngoing(info.state.isActive)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        // Android 14+ DeleteIntent guard: re-pins notification immediately if swiped away while RUNNING
        if (info.state.isRunning) {
            builder.setDeleteIntent(buildRepinDeleteIntent(context))
        }

        if (subtext != null) {
            builder.setSubText(subtext)
        }

        // Configure live progress bar in exact lock-step with progressFraction / progressPercent
        if (info.totalDiscovered > 0 && (info.state.isRunning || info.state.isPaused)) {
            val max = 1000
            val progress = (info.progressFraction * max).toInt().coerceIn(0, max)
            builder.setProgress(max, progress, false)
        } else if (info.state == ScanState.DISCOVERING || (info.state.isRunning && info.totalDiscovered == 0)) {
            builder.setProgress(0, 0, true)
        }

        // Actions: Pause / Cancel while running; Resume / Cancel while paused
        if (info.state.isRunning) {
            val pauseIntent = Intent(context, ScanActionReceiver::class.java).apply {
                action = ScanActionReceiver.ACTION_PAUSE
            }
            val pausePendingIntent = PendingIntent.getBroadcast(
                context,
                101,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_scan_pause, "Pause", pausePendingIntent)

            val cancelIntent = Intent(context, ScanActionReceiver::class.java).apply {
                action = ScanActionReceiver.ACTION_CANCEL
            }
            val cancelPendingIntent = PendingIntent.getBroadcast(
                context,
                102,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_scan_cancel, "Cancel", cancelPendingIntent)
        } else if (info.state.isPaused) {
            val resumeIntent = Intent(context, ScanActionReceiver::class.java).apply {
                action = ScanActionReceiver.ACTION_RESUME
            }
            val resumePendingIntent = PendingIntent.getBroadcast(
                context,
                103,
                resumeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_scan_resume, "Resume", resumePendingIntent)

            val cancelIntent = Intent(context, ScanActionReceiver::class.java).apply {
                action = ScanActionReceiver.ACTION_CANCEL
            }
            val cancelPendingIntent = PendingIntent.getBroadcast(
                context,
                102,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_scan_cancel, "Cancel", cancelPendingIntent)
        }

        return builder.build()
    }

    /**
     * Dismisses the ongoing progress notification and posts a clean auto-cancel completion alert.
     */
    fun showScanCompleted(context: Context, info: ScanProgressInfo) {
        createNotificationChannel(context)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        notificationManager.cancel(NOTIFICATION_ID)

        if (!NotificationHelper.hasNotificationPermission(context)) return

        val total = maxOf(info.totalDiscovered, info.imagesProcessed)
        val formattedTotal = String.format(Locale.US, "%,d", total)
        val completedNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle("Scan Complete")
            .setContentText("$formattedTotal screenshots indexed and organized")
            .setContentIntent(buildScanContentIntent(context))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        try {
            notificationManager.notify(COMPLETION_NOTIFICATION_ID, completedNotification)
        } catch (_: SecurityException) {
        }
    }

    /**
     * Determines whether a notification update should be dispatched, throttling to
     * every 15 processed items or 500ms while firing immediately on state/phase transitions.
     */
    fun shouldUpdateNotification(
        info: ScanProgressInfo,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val stateChanged = info.state != lastState
        val phaseChanged = info.phase != lastPhase
        val processedDelta = kotlin.math.abs(info.imagesProcessed - lastProcessedCount)
        val progressChanged = kotlin.math.abs(info.progressPercent - lastProgressPercent) >= 1
        val itemThresholdReached = lastProcessedCount >= 0 && processedDelta >= THROTTLE_ITEMS
        val timeElapsed = (nowMs - lastNotifyTime) >= THROTTLE_MS
        val countChanged = info.imagesProcessed != lastProcessedCount
        val totalChanged = info.totalDiscovered != lastTotalDiscovered

        if (stateChanged ||
            phaseChanged ||
            itemThresholdReached ||
            (timeElapsed && (progressChanged || countChanged || totalChanged))
        ) {
            lastNotifyTime = nowMs
            lastState = info.state
            lastPhase = info.phase
            lastProgressPercent = info.progressPercent
            lastProcessedCount = info.imagesProcessed
            lastTotalDiscovered = info.totalDiscovered
            return true
        }
        return false
    }

    fun resetThrottle() {
        lastNotifyTime = 0L
        lastState = null
        lastPhase = null
        lastProgressPercent = -1
        lastProcessedCount = -1
        lastTotalDiscovered = -1
    }
}
