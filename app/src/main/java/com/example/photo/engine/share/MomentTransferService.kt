package com.example.photo.engine.share

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * ForegroundService keeping temporary P2P Moment transfers alive with a live progress
 * notification even when the user minimizes Glimpse or locks the screen.
 */
class MomentTransferService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val notification = buildNotification("Preparing Moment transfer...", 0, 100)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val pendingPayload = pendingReceivePayload
        val pendingManifest = pendingReceiveManifest
        if (pendingPayload != null && pendingManifest != null) {
            pendingReceivePayload = null
            pendingReceiveManifest = null
            scope.launch {
                try {
                    MomentShareClient.receiveAllMedia(
                        context = applicationContext,
                        payload = pendingPayload,
                        manifest = pendingManifest
                    ) { p ->
                        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        val label = "Receiving ${p.currentIndex} / ${p.totalCount} • ${p.percent}%"
                        mgr.notify(NOTIFICATION_ID, buildNotification(label, p.percent, 100))
                    }
                } finally {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = mgr.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Moment P2P Transfer",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
    }

    private fun buildNotification(text: String, progress: Int, max: Int) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Glimpse Moment Share")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress.coerceIn(0, max), false)
            .build()

    companion object {
        private const val CHANNEL_ID = "glimpse_moment_transfer"
        private const val NOTIFICATION_ID = 4109

        @Volatile
        private var pendingReceivePayload: MomentShareQrPayload? = null

        @Volatile
        private var pendingReceiveManifest: MomentShareManifest? = null

        fun startReceive(
            context: Context,
            payload: MomentShareQrPayload,
            manifest: MomentShareManifest
        ) {
            pendingReceivePayload = payload
            pendingReceiveManifest = manifest
            val intent = Intent(context, MomentTransferService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
