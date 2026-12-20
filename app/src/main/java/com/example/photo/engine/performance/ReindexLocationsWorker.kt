package com.example.photo.engine.performance

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Background backfill & network-retry WorkManager worker that extracts unredacted GPS coordinates
 * across all device Camera/Gallery photos & videos via `MediaStore.setRequireOriginal(uri)`,
 * caches neighborhood buckets in `place_cache`, and resolves pending offline coordinates once connected.
 */
class ReindexLocationsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_BACKFILL = "reindex_media_locations_backfill"
        const val WORK_NETWORK_RETRY = "retry_pending_geocode_buckets"

        fun enqueueBackfill(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val req = OneTimeWorkRequestBuilder<ReindexLocationsWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_BACKFILL, policy, req)
        }

        fun enqueueNetworkRetry(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ReindexLocationsWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NETWORK_RETRY, ExistingWorkPolicy.KEEP, req)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repository = MediaRepository.getInstance(applicationContext)
            repository.backfillMediaLocationsAndPlaces(batchLimit = 250)
            repository.placeGeocoderRepository.retryPendingBuckets()
            Result.success()
        } catch (_: Throwable) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
