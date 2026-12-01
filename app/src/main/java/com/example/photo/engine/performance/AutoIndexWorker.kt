package com.example.photo.engine.performance

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.AppPreferences
import com.example.photo.data.MediaRepository
import com.example.photo.engine.service.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Battery-safe real-time MediaStore ContentUriTrigger worker.
 *
 * Automatically coalesces bursts of screenshots within 4–15 seconds into a single
 * delta-index + intelligence classification batch, generates missing persistent_thumbs,
 * dispatches grouped smart notifications, and re-enqueues itself for continuous monitoring.
 */
class AutoIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "auto_index_media_trigger_work"

        fun scheduleContentTrigger(
            context: Context,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP
        ) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(4, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(15, TimeUnit.SECONDS)
                .build()

            val request = OneTimeWorkRequestBuilder<AutoIndexWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                policy,
                request
            )
        }

        fun cancelContentTrigger(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = AppPreferences(applicationContext)
        try {
            if (!prefs.autoDetectScreenshots.value) {
                return@withContext Result.success()
            }

            val repository = MediaRepository.getInstance(applicationContext)
            val summary = repository.runIncrementalAutoIndex(
                includeNonScreenshots = prefs.includeNonScreenshots.value,
                analysisMode = prefs.analysisDepth.value
            )

            NotificationHelper.dispatchAutoIndexNotifications(
                context = applicationContext,
                newlyIndexedCount = summary.newlyIndexedImages.size,
                newlyCreatedCategories = summary.newlyCreatedCategories,
                updatedCategoryCounts = summary.updatedCategoryCounts,
                masterEnabled = prefs.autoIndexNotifications.value,
                notifyCategoriesEnabled = prefs.notifyOnNewCategories.value,
                notifyScreenshotsEnabled = prefs.notifyOnNewScreenshots.value
            )

            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("AutoIndexWorker", "Background auto-index failed", e)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        } finally {
            // Re-enqueue so MediaStore monitoring persists even after app process termination
            if (prefs.autoDetectScreenshots.value) {
                try {
                    scheduleContentTrigger(
                        context = applicationContext,
                        policy = ExistingWorkPolicy.APPEND_OR_REPLACE
                    )
                } catch (_: Exception) {}
            }
        }
    }
}
