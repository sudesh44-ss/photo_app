package com.example.photo.engine.ai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.PersonDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AutoFaceBackupInterval(
    val label: String,
    val repeatValue: Long,
    val unit: TimeUnit
) {
    HOURLY("Hourly", 1L, TimeUnit.HOURS),
    DAILY("Daily", 1L, TimeUnit.DAYS),
    WEEKLY("Weekly", 7L, TimeUnit.DAYS),
    MONTHLY("Monthly", 30L, TimeUnit.DAYS),
    QUARTERLY("3 Months", 90L, TimeUnit.DAYS);

    companion object {
        fun fromRaw(raw: String?): AutoFaceBackupInterval =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: WEEKLY
    }
}

/**
 * 100% Local On-Device Auto-Backup Worker for Face Learning Data.
 *
 * - Reuses [FaceBackupManager.exportLocalBackup] directly (zero schema duplication).
 * - Overwrites a single rolling file (`glimpse_face_backup_auto.json`) in the user-chosen SAF folder.
 * - Smart-skips when no face/feedback changes occurred since the previous backup.
 * - Zero cloud uploads.
 */
class AutoFaceBackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val folderUriStr = prefs.getString(KEY_FOLDER_URI, null)
        if (!enabled || folderUriStr.isNullOrBlank()) {
            return@withContext Result.success()
        }

        val dbHelper = PhotoDatabaseHelper(applicationContext)
        val personDao = PersonDao(dbHelper.readableDatabase)
        val allPeople = personDao.getAllPeopleForMatching()
        val allPairs = personDao.getAllFaceFeedbackPairs()

        val changeHash = computeChangeSignature(
            peopleCount = allPeople.size,
            maxPersonUpdatedAt = allPeople.maxOfOrNull { it.updatedAt } ?: 0L,
            feedbackCount = allPairs.size,
            maxFeedbackUpdatedAt = allPairs.maxOfOrNull { it.updatedAt } ?: 0L
        )
        val lastHash = prefs.getString(KEY_LAST_CHANGE_HASH, null)
        if (lastHash == changeHash) {
            return@withContext Result.success()
        }

        val treeUri = runCatching { Uri.parse(folderUriStr) }.getOrNull()
            ?: return@withContext Result.failure()
        val targetUri = findOrCreateBackupDocument(applicationContext, treeUri, AUTO_BACKUP_FILE_NAME)
            ?: return@withContext Result.retry()

        val ok = FaceBackupManager.exportLocalBackup(
            context = applicationContext,
            uri = targetUri,
            personDao = personDao
        )
        if (ok) {
            prefs.edit()
                .putLong(KEY_LAST_BACKUP_TIME, System.currentTimeMillis())
                .putString(KEY_LAST_CHANGE_HASH, changeHash)
                .apply()
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "glimpse_auto_face_backup"
        const val AUTO_BACKUP_FILE_NAME = "glimpse_face_backup_auto.json"
        const val PREFS_NAME = "glimpse_auto_face_backup_prefs"

        const val KEY_ENABLED = "auto_backup_enabled"
        const val KEY_INTERVAL = "auto_backup_interval"
        const val KEY_FOLDER_URI = "auto_backup_folder_uri"
        const val KEY_LAST_BACKUP_TIME = "last_auto_backup_time"
        const val KEY_LAST_CHANGE_HASH = "last_auto_backup_change_hash"

        fun computeChangeSignature(
            peopleCount: Int,
            maxPersonUpdatedAt: Long,
            feedbackCount: Int,
            maxFeedbackUpdatedAt: Long
        ): String = "$peopleCount|$maxPersonUpdatedAt|$feedbackCount|$maxFeedbackUpdatedAt"

        fun formatStatusSubtitle(enabled: Boolean, lastBackupTimeMs: Long): String {
            if (!enabled) return "Off"
            if (lastBackupTimeMs <= 0L) return "Waiting for first auto-backup"
            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.US)
            return "Last saved: ${fmt.format(Date(lastBackupTimeMs))}"
        }

        fun schedule(context: Context, interval: AutoFaceBackupInterval) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoFaceBackupWorker>(
                interval.repeatValue,
                interval.unit
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        /**
         * Finds an existing rolling backup file inside the SAF tree URI or creates it using
         * built-in [DocumentsContract] (zero extra dependencies).
         */
        private fun findOrCreateBackupDocument(
            context: Context,
            treeUri: Uri,
            fileName: String
        ): Uri? {
            return try {
                val resolver = context.contentResolver
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val existingUri = resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    var found: Uri? = null
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        if (name == fileName) {
                            found = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            break
                        }
                    }
                    found
                }
                if (existingUri != null) return existingUri

                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                DocumentsContract.createDocument(resolver, parentDocUri, "application/json", fileName)
            } catch (_: Exception) {
                null
            }
        }
    }
}
