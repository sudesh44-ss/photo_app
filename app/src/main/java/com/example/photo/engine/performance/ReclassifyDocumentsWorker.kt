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
 * Background WorkManager pass that re-evaluates active images against the strict multi-signal
 * [com.example.photo.engine.intelligence.DocumentClassifier] (`>= 0.72f` threshold) and any
 * user-created visual Smart Folders so built-in counts immediately purge false positives.
 */
class ReclassifyDocumentsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "reclassify_smart_documents_v2"

        fun enqueue(
            context: Context,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP
        ) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<ReclassifyDocumentsWorker>()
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
            repository.reclassifySmartDocuments()
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("ReclassifyDocuments", "Document reclassification failed: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
