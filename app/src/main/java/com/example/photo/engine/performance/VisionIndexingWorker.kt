package com.example.photo.engine.performance

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Battery-safe incremental WorkManager worker that extracts 512D MobileCLIP-S0
 * semantic vision embeddings and contrastive zero-OCR scene tags in batches,
 * updating Glimpse's live activity notification progress.
 */
class VisionIndexingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "semantic_vision_indexing_work"
        const val DEFAULT_BATCH_SIZE = 12

        fun enqueue(
            context: Context,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP
        ) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<VisionIndexingWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                policy,
                request
            )
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        try {
            val repository = MediaRepository.getInstance(applicationContext)
            val hasMore = repository.processNextVisionBatch(DEFAULT_BATCH_SIZE)
            if (hasMore && !isStopped) {
                enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("VisionIndexingWorker", "Vision indexing batch failed: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
