package com.example.photo.engine.performance

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.AppPreferences
import com.example.photo.data.MediaRepository
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.ingestion.ImageIngestionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager worker responsible for periodic screenshot scanning
 * respecting battery, charging, and network constraints.
 */
class ScreenshotScanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "periodic_screenshot_scan_work"

        /**
         * Enqueues periodic background scan work with appropriate hardware constraints.
         */
        fun schedulePeriodicScan(
            context: Context,
            intervalHours: Long = 6,
            requireCharging: Boolean = false,
            requireBatteryNotLow: Boolean = true
        ) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(requireCharging)
                .setRequiresBatteryNotLow(requireBatteryNotLow)
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED) // Completely offline
                .build()

            val workRequest = PeriodicWorkRequestBuilder<ScreenshotScanWorker>(
                intervalHours, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        }

        fun cancelPeriodicScan(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repository = MediaRepository.getInstance(applicationContext)
            val preferences = AppPreferences(applicationContext)

            val ingestionEngine = ImageIngestionEngine(
                context = applicationContext,
                imageRecordDao = repository.imageRecordDao,
                queueDao = repository.queueDao
            )

            val delta = ingestionEngine.syncDelta(
                includeNonScreenshots = preferences.includeNonScreenshots.value,
                emitProgress = false
            )

            if (delta.hasChanges) {
                repository.reloadItemsAndRecycleBin()
            }

            if (preferences.autoDetectScreenshots.value &&
                (delta.newImages.isNotEmpty() || delta.modifiedCount > 0 || repository.queueDao.getQueueCounts().activeCount > 0)
            ) {
                repository.analyzePendingScreenshots(
                    analysisMode = preferences.analysisDepth.value
                )
            }

            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }
}
