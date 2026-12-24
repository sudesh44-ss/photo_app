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
 * Battery-safe incremental WorkManager worker that extracts 512D MobileCLIP-S0
 * semantic vision embeddings and contrastive zero-OCR scene tags in batches,
 * yielding between batches so the device can enter Deep Sleep (Doze).
 */
class VisionIndexingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "semantic_vision_indexing_work"
        const val DEFAULT_BATCH_SIZE = 12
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

            val builder = OneTimeWorkRequestBuilder<VisionIndexingWorker>()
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
            val hasMore = repository.processNextVisionBatch(DEFAULT_BATCH_SIZE)
            if (hasMore && !isStopped) {
                // Wait between backlog batches (charging-preferred) so the device can Deep Sleep.
                enqueue(
                    context = applicationContext,
                    policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
                    initialDelayMinutes = CHAIN_DELAY_MINUTES,
                    requireCharging = false
                )
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("VisionIndexingWorker", "Vision indexing batch failed: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
