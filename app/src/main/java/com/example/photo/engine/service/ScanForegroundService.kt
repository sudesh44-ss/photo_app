package com.example.photo.engine.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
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

    @Volatile
    private var scanWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val coordinator = ScanCoordinator.getInstance(this)
        val action = intent?.action ?: if (coordinator.shouldAutoResumeSticky()) {
            ACTION_RESUME
        } else {
            stopSelf()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_START -> {
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.cancel(ScanNotificationHelper.COMPLETION_NOTIFICATION_ID)

                acquireWakeLock()

                // Must call startForeground immediately to comply with Android 5s startup window
                promoteToForeground(coordinator.scanProgress.value)

                // Start observing coordinator progress and update notification
                startProgressObserver()

                val includeNonScreenshots = intent?.getBooleanExtra(EXTRA_INCLUDE_NON_SCREENSHOTS, true) ?: true
                val analysisDepth = intent?.getStringExtra(EXTRA_ANALYSIS_DEPTH) ?: com.example.photo.data.AppPreferences.DEFAULT_ANALYSIS_DEPTH

                // Execute the scan in coordinator
                coordinator.executeScanPipeline(includeNonScreenshots, analysisDepth)
            }
            ACTION_PAUSE -> {
                releaseWakeLock()
                promoteToForeground(coordinator.scanProgress.value)
                coordinator.pauseScan()
                startProgressObserver()
            }
            ACTION_RESUME -> {
                acquireWakeLock()
                promoteToForeground(coordinator.scanProgress.value)
                coordinator.resumeScan()
                startProgressObserver()
            }
            ACTION_CANCEL -> {
                releaseWakeLock()
                coordinator.cancelScan()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        return if (action == ACTION_START || action == ACTION_RESUME) {
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    private fun promoteToForeground(progress: com.example.photo.model.ScanProgressInfo) {
        val notification = ScanNotificationHelper.buildNotification(this, progress)
        try {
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
        } catch (se: SecurityException) {
            android.util.Log.w("ScanForegroundSvc", "SecurityException promoting dataSync FGS", se)
        } catch (t: Throwable) {
            android.util.Log.w("ScanForegroundSvc", "Failed promoting dataSync FGS", t)
        }
    }

    private fun startProgressObserver() {
        progressCollectorJob?.cancel()
        val coordinator = ScanCoordinator.getInstance(this)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        progressCollectorJob = serviceScope.launch {
            coordinator.scanProgress.collectLatest { progress ->
                when (progress.state) {
                    ScanState.COMPLETED -> {
                        releaseWakeLock()
                        stopForegroundAndSelf()
                        val repo = com.example.photo.data.MediaRepository.getInstance(this@ScanForegroundService)
                        if (repo.isScanCompletionNotificationAllowed()) {
                            ScanNotificationHelper.showScanCompleted(this@ScanForegroundService, progress)
                        }
                    }
                    ScanState.CANCELLED,
                    ScanState.FAILED,
                    ScanState.NO_IMAGES_FOUND,
                    ScanState.PERMISSION_MISSING -> {
                        releaseWakeLock()
                        notificationManager?.cancel(ScanNotificationHelper.NOTIFICATION_ID)
                        stopForegroundAndSelf()
                    }
                    ScanState.PAUSED -> {
                        releaseWakeLock()
                        if (ScanNotificationHelper.shouldUpdateNotification(progress)) {
                            val updatedNotification = ScanNotificationHelper.buildNotification(this@ScanForegroundService, progress)
                            try {
                                notificationManager?.notify(ScanNotificationHelper.NOTIFICATION_ID, updatedNotification)
                            } catch (_: SecurityException) {
                            }
                        }
                    }
                    else -> {
                        if (progress.state.isRunning) {
                            acquireWakeLock()
                        }
                        if (ScanNotificationHelper.shouldUpdateNotification(progress)) {
                            val updatedNotification = ScanNotificationHelper.buildNotification(this@ScanForegroundService, progress)
                            try {
                                notificationManager?.notify(ScanNotificationHelper.NOTIFICATION_ID, updatedNotification)
                            } catch (_: SecurityException) {
                            }
                        }
                    }
                }
            }
        }
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = scanWakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Glimpse:LibraryScanLock"
            ).apply {
                setReferenceCounted(false)
            }.also { scanWakeLock = it }
            if (!lock.isHeld) {
                lock.acquire(10L * 60L * 1000L) // 10-minute finite safety timeout
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            scanWakeLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun stopForegroundAndSelf() {
        isServiceRunning = false
        releaseWakeLock()
        progressCollectorJob?.cancel()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(ScanNotificationHelper.NOTIFICATION_ID)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ dataSync FGS timeout: persist checkpoint cleanly before stopping.
        val coordinator = ScanCoordinator.getInstance(this)
        coordinator.persistCurrentState()
        stopForegroundAndSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val coordinator = ScanCoordinator.getInstance(this)
        coordinator.onAppTaskRemoved()
    }

    override fun onDestroy() {
        isServiceRunning = false
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }
}
