package com.example.photo.engine.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.photo.model.ScanState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Android Foreground Service maintaining persistent execution and notification
 * for long-running image scanning and local AI analysis across app lifecycles.
 */
class ScanForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.example.photo.action.SERVICE_START"
        const val ACTION_PAUSE = "com.example.photo.action.SERVICE_PAUSE"
        const val ACTION_RESUME = "com.example.photo.action.SERVICE_RESUME"
        const val ACTION_CANCEL = "com.example.photo.action.SERVICE_CANCEL"

        const val EXTRA_INCLUDE_NON_SCREENSHOTS = "extra_include_non_screenshots"
        const val EXTRA_ANALYSIS_DEPTH = "extra_analysis_depth"

        @Volatile
        var isServiceRunning: Boolean = false
            private set
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var progressCollectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val coordinator = ScanCoordinator.getInstance(this)

        when (action) {
            ACTION_START -> {
                // Must call startForeground immediately to comply with Android 5s startup window
                val initialProgress = coordinator.scanProgress.value
                val notification = ScanNotificationHelper.buildNotification(this, initialProgress)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        ScanNotificationHelper.NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(ScanNotificationHelper.NOTIFICATION_ID, notification)
                }

                // Start observing coordinator progress and update notification
                startProgressObserver()

                val includeNonScreenshots = intent?.getBooleanExtra(EXTRA_INCLUDE_NON_SCREENSHOTS, false) ?: false
                val analysisDepth = intent?.getStringExtra(EXTRA_ANALYSIS_DEPTH) ?: "Balanced"

                // Execute the scan in coordinator
                coordinator.executeScanPipeline(includeNonScreenshots, analysisDepth)
            }
            ACTION_PAUSE -> {
                coordinator.pauseScan()
            }
            ACTION_RESUME -> {
                coordinator.resumeScan()
            }
            ACTION_CANCEL -> {
                coordinator.cancelScan()
                stopForegroundAndSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun startProgressObserver() {
        progressCollectorJob?.cancel()
        val coordinator = ScanCoordinator.getInstance(this)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        progressCollectorJob = serviceScope.launch {
            coordinator.scanProgress.collectLatest { progress ->
                if (progress.state == ScanState.COMPLETED ||
                    progress.state == ScanState.CANCELLED ||
                    progress.state == ScanState.FAILED
                ) {
                    stopForegroundAndSelf()
                } else if (ScanNotificationHelper.shouldUpdateNotification(progress)) {
                    val updatedNotification = ScanNotificationHelper.buildNotification(this@ScanForegroundService, progress)
                    notificationManager?.notify(ScanNotificationHelper.NOTIFICATION_ID, updatedNotification)
                }
            }
        }
    }

    private fun stopForegroundAndSelf() {
        isServiceRunning = false
        progressCollectorJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val coordinator = ScanCoordinator.getInstance(this)
        coordinator.onAppTaskRemoved()
    }

    override fun onDestroy() {
        isServiceRunning = false
        serviceScope.cancel()
        super.onDestroy()
    }
}
