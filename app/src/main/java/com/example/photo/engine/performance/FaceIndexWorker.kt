package com.example.photo.engine.performance

import android.content.Context
import android.os.PowerManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Battery-safe incremental WorkManager worker that processes un-scanned images
 * for on-device face detection & People clustering in batches of 8, yielding
 * between batches so the device can enter Deep Sleep (Doze).
 */
class FaceIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "incremental_face_index_work"
        const val DEFAULT_BATCH_SIZE = 8
        private const val CHAIN_DELAY_MINUTES = 15L

        fun enqueue(
            context: Context,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP,
            initialDelayMinutes: Long = 0L,
            requireCharging: Boolean = false
        ) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresCharging(requireCharging)
                .build()

            val builder = OneTimeWorkRequestBuilder<FaceIndexWorker>()
                .setConstraints(constraints)
            if (initialDelayMinutes > 0L) {
                builder.setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                policy,
                builder.build()
            )
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        try {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true) {
                // Respect system Battery Saver for heavy backlog ML work.
                return@withContext Result.success()
            }
            if (com.example.photo.engine.ai.AiResourceLifecycleCoordinator.shouldDeferBackgroundAi()) {
                enqueue(
                    context = applicationContext,
                    policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
                    initialDelayMinutes = CHAIN_DELAY_MINUTES,
                    requireCharging = false
                )
                return@withContext Result.success()
            }

            val repository = MediaRepository.getInstance(applicationContext)
            val hasMore = repository.processNextFaceBatch(DEFAULT_BATCH_SIZE)
            if (hasMore && !isStopped) {
                enqueue(
                    context = applicationContext,
                    policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
                    initialDelayMinutes = CHAIN_DELAY_MINUTES,
                    requireCharging = false
                )
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("FaceIndexWorker", "Incremental face batch failed: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
