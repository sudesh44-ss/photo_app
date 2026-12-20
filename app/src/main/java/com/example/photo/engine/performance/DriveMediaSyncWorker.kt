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
 * Unlimited Zero-Selection Google Drive (`pageSize = 1000` pagination) & App Library sync worker.
 * Optionally backs up new Camera/Screenshot media to the user's `Glimpse Cloud` Drive folder
 * when auto-backup is enabled, then clusters faces via [CloudFaceClusteringEngine].
 */
class DriveMediaSyncWorker(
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

            val tokenVault = repository.googleAccountManager.tokenVault
            if (tokenVault.isDriveSyncEnabled()) {
                repository.googleDriveCloudSyncEngine.syncAllDriveMedia(targetSubId)
            }
            if (tokenVault.isDriveAutoBackupEnabled()) {
                val deviceItems = repository.items.value + repository.getAllDevicePhotosForLocations()
                repository.googleDriveCloudSyncEngine.backupDeviceMediaToDriveFolder(
                    ownerSubId = targetSubId,
                    deviceItems = deviceItems.distinctBy { it.id }
                )
            }
            repository.googlePhotosPickerRepository.syncCloudLibraryAndDriveForAccount(
                ownerSubId = targetSubId,
                includeDrive = false
            )
            val token = repository.googleAccountManager.getValidAccessToken(targetSubId)
            repository.cloudFaceClusteringEngine.clusterUnscannedCloudMedia(
                ownerSubId = targetSubId,
                bearerToken = token
            )
            Result.success()
        } catch (t: Throwable) {
            android.util.Log.w("DriveMediaSyncWorker", "Drive sync worker error: ${t.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "unlimited_drive_media_sync"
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

            val request = OneTimeWorkRequestBuilder<DriveMediaSyncWorker>()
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
