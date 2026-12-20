package com.example.photo.engine.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * BroadcastReceiver catching user interactions from notification action buttons
 * (Pause, Resume, Cancel) and delegating to the unified ScanCoordinator.
 * Operates reliably even when the UI Activity is not alive or in the background.
 */
class ScanActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_PAUSE = "com.example.photo.action.SCAN_PAUSE"
        const val ACTION_RESUME = "com.example.photo.action.SCAN_RESUME"
        const val ACTION_CANCEL = "com.example.photo.action.SCAN_CANCEL"
        const val ACTION_REPIN = "com.example.photo.action.SCAN_REPIN"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val coordinator = ScanCoordinator.getInstance(context)

        when (action) {
            ACTION_PAUSE -> coordinator.pauseScan()
            ACTION_RESUME -> {
                coordinator.resumeScan()
                if (!ScanForegroundService.isServiceRunning) {
                    val resumeIntent = Intent(context, ScanForegroundService::class.java).apply {
                        this.action = ScanForegroundService.ACTION_RESUME
                    }
                    try {
                        ContextCompat.startForegroundService(context, resumeIntent)
                    } catch (_: Exception) {
                    }
                }
            }
            ACTION_CANCEL -> {
                coordinator.cancelScan()
                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.cancel(ScanNotificationHelper.NOTIFICATION_ID)
                runCatching {
                    context.stopService(Intent(context, ScanForegroundService::class.java))
                }
            }
            ACTION_REPIN -> {
                val progress = coordinator.scanProgress.value
                if (progress.state.isRunning && !coordinator.isPausedByUser()) {
                    val notificationManager =
                        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    val notification = ScanNotificationHelper.buildNotification(context, progress)
                    try {
                        notificationManager?.notify(ScanNotificationHelper.NOTIFICATION_ID, notification)
                    } catch (_: SecurityException) {
                    }
                    if (!ScanForegroundService.isServiceRunning) {
                        val resumeIntent = Intent(context, ScanForegroundService::class.java).apply {
                            this.action = ScanForegroundService.ACTION_RESUME
                        }
                        try {
                            ContextCompat.startForegroundService(context, resumeIntent)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }
}
