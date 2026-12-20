package com.example.photo.engine.update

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.data.AppPreferences
import com.example.photo.engine.service.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Periodic background WorkManager worker checking GitHub Releases every 6 hours
 * and posting a notification when a newer version is published.
 */
class UpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        fun schedulePeriodicCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UpdateConfig.WORK_NAME_UPDATE_CHECK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun ensureNotificationChannel(context: Context) {
            NotificationHelper.ensureAllChannels(context)
        }

        fun postUpdateNotification(context: Context, release: GitHubReleaseInfo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            ensureNotificationChannel(context)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                UpdateConfig.UPDATE_NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(
                context,
                UpdateConfig.UPDATE_NOTIFICATION_CHANNEL_ID
            )
                .setSmallIcon(R.drawable.ic_scan_notification)
                .setContentTitle("New Update Available (v${release.versionName})")
                .setContentText("Tap to view release notes and update Glimpse.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(UpdateConfig.UPDATE_NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val prefs = AppPreferences(applicationContext)
            if (!prefs.isAutoCheckUpdatesEnabled()) {
                return@withContext Result.success()
            }
            val result = GitHubUpdateManager.checkLatestRelease(
                currentVersion = UpdateConfig.currentVersionName,
                includePreRelease = prefs.isIncludePreReleaseUpdatesEnabled()
            )
            prefs.setLastUpdateCheckAt(System.currentTimeMillis())

            val release = result.release
            if (result.hasUpdate && release != null) {
                val lastNotified = prefs.getLastNotifiedUpdateVersion()
                if (!release.versionName.equals(lastNotified, ignoreCase = true)) {
                    postUpdateNotification(applicationContext, release)
                    runCatching {
                        com.example.photo.data.MediaRepository.getInstance(applicationContext).logActivityNotification(
                            title = "Update available (v${release.versionName})",
                            message = "Tap to view release notes and update Glimpse",
                            type = com.example.photo.engine.db.dao.NotificationType.APP_UPDATE,
                            targetRoute = "update"
                        )
                    }
                    prefs.setLastNotifiedUpdateVersion(release.versionName)
                }
            }
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
