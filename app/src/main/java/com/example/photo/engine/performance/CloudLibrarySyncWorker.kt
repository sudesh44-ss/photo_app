package com.example.photo.engine.performance

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Automatic zero-picker Google Cloud Library & Drive background sync worker.
 * Enqueued immediately after Gmail OAuth consent or account refresh so accessible
 * Photos Library & Drive media populate in Glimpse's `Photos` tab without opening a browser picker.
 */
class CloudLibrarySyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repository = MediaRepository.getInstance(applicationContext)
            val targetSubId = inputData.getString(KEY_OWNER_SUB_ID)
                ?.takeIf { it.isNotBlank() }
                ?: repository.googleAccountManager.activeAccount.value?.subId
                ?: return@withContext Result.success()

            val includeDrive = repository.googleAccountManager.tokenVault.isDriveSyncEnabled()
            repository.googlePhotosPickerRepository.syncCloudLibraryAndDriveForAccount(
                ownerSubId = targetSubId,
                includeDrive = includeDrive
            )
            val token = repository.googleAccountManager.getValidAccessToken(targetSubId)
            repository.cloudFaceClusteringEngine.clusterUnscannedCloudMedia(
                ownerSubId = targetSubId,
                bearerToken = token
            )
            Result.success()
        } catch (t: Throwable) {
            android.util.Log.w("CloudLibrarySyncWorker", "Cloud background sync error: ${t.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "cloud_library_zero_picker_sync"
        const val KEY_OWNER_SUB_ID = "owner_sub_id"

        fun enqueue(
            context: Context,
            ownerSubId: String,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val input = Data.Builder()
                .putString(KEY_OWNER_SUB_ID, ownerSubId)
                .build()

            val request = OneTimeWorkRequestBuilder<CloudLibrarySyncWorker>()
                .setConstraints(constraints)
                .setInputData(input)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "${WORK_NAME}_$ownerSubId",
                policy,
                request
            )
        }
    }
}
