package com.example.photo.engine.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.photo.MainActivity
import com.example.photo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

data class VideoExportQueueState(
    val isExporting: Boolean = false,
    val activeTitle: String = "",
    val progress: Float = 0f,
    val queuedCount: Int = 0,
    val thermalHint: String? = null
)

/**
 * Lightweight Foreground Service (`foregroundServiceType="mediaProcessing"`) with a strict
 * **Single-Active-Export Queue**, enabling screen-off GPU video watermark export while keeping
 * battery and SoC temperature low.
 */
class VideoExportForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val state = _queueState.value
                promoteToForeground(buildNotification(this, state))
                return START_NOT_STICKY
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 35) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "video_export_progress"
        const val CHANNEL_NAME = "Video Export & Watermark Cleanup"
        const val NOTIFICATION_ID = 2041

        private const val ACTION_START = "com.example.photo.action.VIDEO_EXPORT_START"
        private const val ACTION_UPDATE = "com.example.photo.action.VIDEO_EXPORT_UPDATE"
        private const val ACTION_STOP = "com.example.photo.action.VIDEO_EXPORT_STOP"

        private val exportMutex = Mutex()
        private val pendingCounter = AtomicInteger(0)

        private val _queueState = MutableStateFlow(VideoExportQueueState())
        val queueState: StateFlow<VideoExportQueueState> = _queueState.asStateFlow()

        @Volatile
        private var lastNotifyMs: Long = 0L

        /**
         * Enforces a **single-active-export lock** so only one Media3 hardware export runs at a time,
         * wrapped in a `mediaProcessing` foreground notification so the user can turn off the screen.
         */
        suspend fun <T> runWithSingleExportLock(
            context: Context,
            title: String,
            block: suspend (updateStatus: (progress: Float, thermalHint: String?) -> Unit) -> T
        ): T {
            val appContext = context.applicationContext ?: context
            val waitingCount = pendingCounter.incrementAndGet()
            _queueState.value = _queueState.value.copy(queuedCount = waitingCount)
            return try {
                exportMutex.withLock {
                    _queueState.value = VideoExportQueueState(
                        isExporting = true,
                        activeTitle = title,
                        progress = 0f,
                        queuedCount = pendingCounter.get().coerceAtLeast(1),
                        thermalHint = null
                    )
                    startOrUpdateService(appContext, ACTION_START)
                    try {
                        block { progress, thermalHint ->
                            val clamped = progress.coerceIn(0f, 1f)
                            val updated = VideoExportQueueState(
                                isExporting = true,
                                activeTitle = title,
                                progress = clamped,
                                queuedCount = pendingCounter.get().coerceAtLeast(1),
                                thermalHint = thermalHint
                            )
                            _queueState.value = updated
                            val now = System.currentTimeMillis()
                            if (now - lastNotifyMs >= 350L || clamped >= 0.99f) {
                                lastNotifyMs = now
                                postProgressNotification(appContext, updated)
                            }
                        }
                    } finally {
                        _queueState.value = VideoExportQueueState(
                            isExporting = false,
                            queuedCount = (pendingCounter.get() - 1).coerceAtLeast(0)
                        )
                        stopServiceSafely(appContext)
                    }
                }
            } finally {
                val rem = pendingCounter.decrementAndGet().coerceAtLeast(0)
                if (!_queueState.value.isExporting) {
                    _queueState.value = _queueState.value.copy(queuedCount = rem)
                }
            }
        }

        private fun startOrUpdateService(context: Context, action: String) {
            runCatching {
                ensureChannel(context)
                val intent = Intent(context, VideoExportForegroundService::class.java).apply {
                    this.action = action
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        private fun stopServiceSafely(context: Context) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_ID)
                context.stopService(Intent(context, VideoExportForegroundService::class.java))
            }
        }

        private fun postProgressNotification(context: Context, state: VideoExportQueueState) {
            runCatching {
                ensureChannel(context)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, buildNotification(context, state))
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progress for hardware-accelerated video watermark cleanup"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        private fun buildNotification(context: Context, state: VideoExportQueueState): Notification {
            ensureChannel(context)
            val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
            val title = if (state.activeTitle.isNotBlank()) {
                "Cleaning ${state.activeTitle} • $pct%"
            } else {
                "Cleaning Video Watermark • $pct%"
            }
            val body = buildString {
                if (!state.thermalHint.isNullOrBlank()) {
                    append(state.thermalHint)
                } else {
                    append("Zero-copy GPU shader active • You can lock screen")
                }
                if (state.queuedCount > 1) {
                    append(" (${state.queuedCount - 1} queued)")
                }
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setProgress(100, pct, pct == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .build()
        }
    }
}
