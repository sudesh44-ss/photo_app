package com.example.photo.engine.performance

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Periodic 6-hour WorkManager worker enforcing Smart Intent Expiry self-destruct rules.
 * Handles both globally armed temporary screenshots and individually toggled captures.
 */
class EphemeralExpiryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val PERIODIC_WORK_NAME = "ephemeral_intent_expiry_periodic"
        const val IMMEDIATE_WORK_NAME = "ephemeral_intent_expiry_immediate"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<EphemeralExpiryWorker>(
                6L, TimeUnit.HOURS,
                30L, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runImmediateSweep(context: Context) {
            val request = OneTimeWorkRequestBuilder<EphemeralExpiryWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repository = MediaRepository.getInstance(applicationContext)
            repository.processDueEphemeralExpiries(System.currentTimeMillis())
            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("EphemeralExpiryWorker", "Failed processing ephemeral expiry", e)
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
