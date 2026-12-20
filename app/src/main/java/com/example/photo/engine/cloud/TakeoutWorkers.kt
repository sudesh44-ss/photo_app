package com.example.photo.engine.cloud

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.CloudMediaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager Stage 1: Extracts multi-part Google Takeout ZIP archives strictly into
 * `filesDir/google_takeout_vault/<ownerSubId>/` (guarded by `.nomedia`) and upserts `TAKEOUT_VAULT`
 * records into `cloud_media`. Chains seamlessly into [TakeoutClassificationWorker].
 */
class TakeoutImportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uriStrings = inputData.getStringArray(KEY_ZIP_URIS)?.toList().orEmpty()
        if (uriStrings.isEmpty()) return Result.failure()
        val ownerSubId = inputData.getString(KEY_OWNER_SUB_ID)?.takeIf { it.isNotBlank() }
            ?: TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER

        val db = PhotoDatabaseHelper.getInstance(applicationContext).writableDatabase
        val cloudMediaDao = CloudMediaDao(db)
        val importer = TakeoutArchiveImporter(applicationContext, cloudMediaDao)

        val summary = importer.importMultiPartZipArchives(
            zipUris = uriStrings.map(Uri::parse),
            ownerSubId = ownerSubId,
            onProgress = { extracted ->
                setProgressAsync(
                    workDataOf(
                        KEY_STAGE_NAME to "Extracting Private Vault",
                        KEY_PROGRESS_COUNT to extracted
                    )
                )
            }
        )

        return Result.success(
            workDataOf(
                KEY_OWNER_SUB_ID to ownerSubId,
                KEY_EXTRACTED_COUNT to summary.importedCount,
                KEY_SKIPPED_COUNT to summary.skippedCount,
                KEY_ALBUM_COUNT to summary.albumCount,
                KEY_VAULT_BYTES to summary.totalExtractedBytes,
                KEY_ZIP_URIS to uriStrings.toTypedArray()
            )
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "glimpse_takeout_vault_pipeline"
        const val KEY_ZIP_URIS = "zip_uris"
        const val KEY_OWNER_SUB_ID = "owner_sub_id"
        const val KEY_STAGE_NAME = "stage_name"
        const val KEY_PROGRESS_COUNT = "progress_count"
        const val KEY_EXTRACTED_COUNT = "extracted_count"
        const val KEY_SKIPPED_COUNT = "skipped_count"
        const val KEY_ALBUM_COUNT = "album_count"
        const val KEY_VAULT_BYTES = "vault_bytes"

        fun enqueuePipeline(
            context: Context,
            zipUris: List<Uri>,
            ownerSubId: String?
        ) {
            if (zipUris.isEmpty()) return
            val resolvedOwner = ownerSubId?.takeIf { it.isNotBlank() }
                ?: TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER

            val extractWork = OneTimeWorkRequestBuilder<TakeoutImportWorker>()
                .setInputData(
                    workDataOf(
                        KEY_ZIP_URIS to zipUris.map { it.toString() }.toTypedArray(),
                        KEY_OWNER_SUB_ID to resolvedOwner
                    )
                )
                .build()

            val classifyWork = OneTimeWorkRequestBuilder<TakeoutClassificationWorker>()
                .setInputData(
                    workDataOf(KEY_OWNER_SUB_ID to resolvedOwner)
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .beginUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, extractWork)
                .then(classifyWork)
                .enqueue()
        }
    }
}

/**
 * WorkManager Stage 2: Runs on-device face clustering and category indexing on extracted
 * `TAKEOUT_VAULT` files after [TakeoutImportWorker] completes.
 */
class TakeoutClassificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        val ownerSubId = inputData.getString(TakeoutImportWorker.KEY_OWNER_SUB_ID)
            ?.takeIf { it.isNotBlank() } ?: TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER
        val extractedCount = inputData.getInt(TakeoutImportWorker.KEY_EXTRACTED_COUNT, 0)

        val db = PhotoDatabaseHelper.getInstance(applicationContext).writableDatabase
        val cloudMediaDao = CloudMediaDao(db)
        val clusterEngine = CloudFaceClusteringEngine(applicationContext, cloudMediaDao)

        setProgressAsync(
            workDataOf(
                TakeoutImportWorker.KEY_STAGE_NAME to "AI Face & Scene Indexing",
                TakeoutImportWorker.KEY_EXTRACTED_COUNT to extractedCount
            )
        )

        var processedBatches = 0
        while (processedBatches < 12) {
            val changed = clusterEngine.clusterUnscannedCloudMedia(
                ownerSubId = ownerSubId,
                bearerToken = null,
                batchLimit = 50
            )
            processedBatches++
            if (!changed) break
        }

        Result.success(
            workDataOf(
                TakeoutImportWorker.KEY_OWNER_SUB_ID to ownerSubId,
                TakeoutImportWorker.KEY_EXTRACTED_COUNT to extractedCount,
                TakeoutImportWorker.KEY_STAGE_NAME to "Completed"
            )
        )
    }
}
