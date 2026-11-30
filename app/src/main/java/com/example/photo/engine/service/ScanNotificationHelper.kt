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
 * progress notifications, attaching Pause/Resume/Cancel actions, and throttling updates.
 */
object ScanNotificationHelper {

    const val CHANNEL_ID = "photo_scan_channel"
    const val NOTIFICATION_ID = 2001
    private const val THROTTLE_MS = 500L

    private var lastNotifyTime = 0L
    private var lastState: ScanState? = null
    private var lastPhase: ScanPhase? = null
    private var lastProgressPercent: Int = -1

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Image Library Scan"
            val descriptionText = "Real-time progress and controls for background image library scanning and AI intelligence"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.createNotificationChannel(channel)
        }
    }

    fun buildNotification(
        context: Context,
        info: ScanProgressInfo
    ): Notification {
        createNotificationChannel(context)

        val isPaused = info.state.isPaused
        val title = if (isPaused) "Image Library Scan [Paused]" else "Image Library Scan"

        val body = when {
            info.state == ScanState.COMPLETED ->
                "Library scan complete (${String.format(Locale.US, "%,d", info.imagesProcessed)} images indexed)"
            info.state == ScanState.FAILED ->
                "Scan failed: ${info.errorMessage ?: info.statusMessage}"
            info.state == ScanState.CANCELLED ->
                "Scan cancelled"
            info.totalDiscovered > 0 -> {
                val actionWord = when (info.phase) {
                    ScanPhase.OCR_PROCESSING,
                    ScanPhase.AI_IMAGE_ANALYSIS,
                    ScanPhase.CLASSIFICATION,
                    ScanPhase.SEARCH_INDEXING -> "analyzed"
                    else -> "processed"
                }
                val pauseSuffix = if (isPaused) " (Paused)" else ""
                val formattedProcessed = String.format(Locale.US, "%,d", info.imagesProcessed)
                val formattedTotal = String.format(Locale.US, "%,d", info.totalDiscovered)
                "$formattedProcessed / $formattedTotal images $actionWord$pauseSuffix"
            }
            else -> info.statusMessage
        }

        val subtext = when {
            info.totalDiscovered > 0 && info.pendingAnalysis > 0 -> {
                val formattedRemaining = String.format(Locale.US, "%,d", info.pendingAnalysis)
                val failureText = if (info.failedImages > 0) " (${info.failedImages} failed)" else ""
                "${info.phase.displayName} • $formattedRemaining remaining$failureText"
            }
            info.phase != ScanPhase.IDLE -> info.phase.displayName
            else -> null
        }

        // Tap notification to open MainActivity directly into ScanScreen
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "scan")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            100,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPendingIntent)
            .setOngoing(info.state.isActive)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        if (subtext != null) {
            builder.setSubText(subtext)
        }

        // Configure real progress bar
        if (info.totalDiscovered > 0 && (info.state.isRunning || info.state.isPaused)) {
            builder.setProgress(100, info.progressPercent, false)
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
     * Determines whether a notification update should be dispatched, preventing Binder
     * transaction floods while maintaining responsive updates on state, phase, or progress changes.
     */
    fun shouldUpdateNotification(info: ScanProgressInfo): Boolean {
        val now = System.currentTimeMillis()
        val stateChanged = info.state != lastState
        val phaseChanged = info.phase != lastPhase
        val progressChanged = Math.abs(info.progressPercent - lastProgressPercent) >= 1
        val timeElapsed = (now - lastNotifyTime) >= THROTTLE_MS

        if (stateChanged || phaseChanged || (progressChanged && timeElapsed)) {
            lastNotifyTime = now
            lastState = info.state
            lastPhase = info.phase
            lastProgressPercent = info.progressPercent
            return true
        }
        return false
    }

    fun resetThrottle() {
        lastNotifyTime = 0L
        lastState = null
        lastPhase = null
        lastProgressPercent = -1
    }
}
