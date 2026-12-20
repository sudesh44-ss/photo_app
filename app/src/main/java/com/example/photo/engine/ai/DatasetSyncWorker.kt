package com.example.photo.engine.ai

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.photo.data.AppPreferences
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.PersonDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AnonPairDto(
    val pairHash: String,
    val label: String,
    val rawCosineSimilarity: Float,
    val qualityScoreA: Float,
    val qualityScoreB: Float,
    val reasonTag: String,
    val updatedAt: Long
)

data class AnonDatasetPayload(
    val fileType: String = DatasetSyncWorker.ANON_FILE_TYPE,
    val schemaVersion: Int = FaceBackupManager.SCHEMA_VERSION,
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
    val batchId: String,
    val pairs: List<AnonPairDto>
)

enum class SyncHttpOutcome {
    UPLOADED,
    RETRY,
    FAILED_PERMANENT,
    FAILED_MAX_RETRIES
}

/**
 * Opt-In Monthly Delta Sync Worker for anonymized face feedback pairs (`isSynced = false`).
 *
 * Safeguards:
 * - Strictly OFF unless `help_improve_face_accuracy` is enabled by the user.
 * - One random slot inside the 22nd–28th window per month (`NetworkType.UNMETERED` + battery not low).
 * - Deterministic filename `anon_feedback_<deviceTag>_<YYYY-MM>.json` + `x-upsert: false`.
 * - Pre-upload strict whitelist guard blocking all forbidden PII/backup keys.
 * - Temporary JSON file written to `cacheDir` and deleted immediately after upload attempt.
 * - Exponential backoff (`30m` start), capped at `runAttemptCount >= 4` so unsynced pairs
 *   cleanly roll over to the next month's single delta batch.
 */
class DatasetSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val appPrefs = applicationContext.getSharedPreferences("photo_app_preferences", Context.MODE_PRIVATE)
        if (!appPrefs.getBoolean(AppPreferences.KEY_HELP_IMPROVE_FACE_ACCURACY, false)) {
            return@withContext Result.success()
        }

        val syncPrefs = applicationContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
        val currentMonthKey = formatMonthKey(Calendar.getInstance())
        if (syncPrefs.getString(KEY_LAST_UPLOADED_MONTH, null) == currentMonthKey) {
            return@withContext Result.success()
        }

        val supabaseUrl = syncPrefs.getString(KEY_SUPABASE_URL, "").orEmpty().trim()
        val supabaseAnonKey = syncPrefs.getString(KEY_SUPABASE_ANON_KEY, "").orEmpty().trim()
        if (supabaseUrl.isBlank() || supabaseAnonKey.isBlank()) {
            // Endpoint not configured yet — keep pairs unsynced and avoid noisy retries
            return@withContext Result.success()
        }

        val dbHelper = PhotoDatabaseHelper(applicationContext)
        val personDao = PersonDao(dbHelper.writableDatabase)
        val unsyncedPairs = personDao.getUnsyncedFeedbackPairs()
        if (unsyncedPairs.isEmpty()) return@withContext Result.success()

        val jsonString = buildValidatedAnonJson(
            unsyncedPairs = unsyncedPairs,
            batchId = UUID.randomUUID().toString()
        ) ?: run {
            syncPrefs.edit().putString(KEY_LAST_UPLOAD_STATUS, STATUS_FAILED_VALIDATION).apply()
            return@withContext Result.failure()
        }

        val deviceTag = FaceBackupManager.getOrCreateAnonymousDeviceTag(applicationContext)
        val fileName = buildDeterministicFileName(deviceTag, currentMonthKey)
        val tempFile = File(applicationContext.cacheDir, fileName)

        val statusCode = try {
            tempFile.writeText(jsonString, Charsets.UTF_8)
            uploadToSupabase(supabaseUrl, supabaseAnonKey, fileName, jsonString)
        } finally {
            runCatching { tempFile.delete() }
        }

        when (classifyHttpStatus(statusCode, runAttemptCount)) {
            SyncHttpOutcome.UPLOADED -> {
                personDao.markFeedbackPairsAsSynced(unsyncedPairs.map { it.id })
                syncPrefs.edit()
                    .putString(KEY_LAST_UPLOADED_MONTH, currentMonthKey)
                    .putString(KEY_LAST_UPLOAD_STATUS, STATUS_UPLOADED)
                    .remove(KEY_PENDING_FAILED_MONTH)
                    .apply()
                Result.success()
            }
            SyncHttpOutcome.RETRY -> {
                syncPrefs.edit()
                    .putString(KEY_LAST_UPLOAD_STATUS, STATUS_FAILED)
                    .putString(KEY_PENDING_FAILED_MONTH, currentMonthKey)
                    .apply()
                Result.retry()
            }
            SyncHttpOutcome.FAILED_MAX_RETRIES -> {
                syncPrefs.edit()
                    .putString(KEY_LAST_UPLOAD_STATUS, STATUS_FAILED)
                    .putString(KEY_PENDING_FAILED_MONTH, currentMonthKey)
                    .apply()
                Result.failure()
            }
            SyncHttpOutcome.FAILED_PERMANENT -> {
                syncPrefs.edit()
                    .putString(KEY_LAST_UPLOAD_STATUS, STATUS_FAILED_PERMANENT)
                    .apply()
                Result.failure()
            }
        }
    }

    private fun uploadToSupabase(
        baseUrl: String,
        anonKey: String,
        fileName: String,
        jsonBody: String
    ): Int {
        var conn: HttpURLConnection? = null
        return try {
            val cleanBase = baseUrl.trimEnd('/')
            val url = URL("$cleanBase/storage/v1/object/$SUPABASE_BUCKET/$fileName")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $anonKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-upsert", "false")
            }
            conn.outputStream.use { out ->
                out.write(jsonBody.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            conn.responseCode
        } catch (_: Exception) {
            -1
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "glimpse_monthly_dataset_sync"
        const val ANON_FILE_TYPE = "GLIMPSE_ANON_FEEDBACK"
        const val SUPABASE_BUCKET = "anonymous_face_datasets"
        const val MAX_RETRY_ATTEMPTS = 4
        const val SYNC_PREFS_NAME = "glimpse_sync"

        const val KEY_LAST_UPLOADED_MONTH = "last_uploaded_month"
        const val KEY_LAST_UPLOAD_STATUS = "last_upload_status"
        const val KEY_PENDING_FAILED_MONTH = "pending_failed_month"
        const val KEY_SUPABASE_URL = "supabase_project_url"
        const val KEY_SUPABASE_ANON_KEY = "supabase_anon_key"
        private const val KEY_SLOT_MONTH = "slot_month"
        private const val KEY_SLOT_DAY = "slot_day"
        private const val KEY_SLOT_HOUR = "slot_hour"
        private const val KEY_SLOT_MINUTE = "slot_minute"

        const val STATUS_UPLOADED = "UPLOADED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_FAILED_PERMANENT = "FAILED_PERMANENT"
        const val STATUS_FAILED_VALIDATION = "FAILED_VALIDATION"

        val FORBIDDEN_KEYS = listOf(
            "displayName",
            "prototypes",
            "prototypesJson",
            "faceId",
            "clusterId",
            "uri",
            "filePath",
            "mediaId",
            "sourceDeviceTag"
        )

        fun formatMonthKey(cal: Calendar): String =
            String.format(java.util.Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)

        fun buildDeterministicFileName(deviceTag: String, monthKey: String): String {
            val safeTag = deviceTag.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "anon" }
            val safeMonth = monthKey.replace(Regex("[^0-9-]"), "")
            return "anon_feedback_${safeTag}_${safeMonth}.json"
        }

        fun classifyHttpStatus(statusCode: Int, runAttemptCount: Int): SyncHttpOutcome = when {
            statusCode in 200..299 || statusCode == 409 -> SyncHttpOutcome.UPLOADED
            statusCode == -1 || statusCode == 429 || statusCode in 500..599 ->
                if (runAttemptCount >= MAX_RETRY_ATTEMPTS) SyncHttpOutcome.FAILED_MAX_RETRIES else SyncHttpOutcome.RETRY
            else -> SyncHttpOutcome.FAILED_PERMANENT
        }

        /**
         * Strict pre-upload whitelist validator:
         * blocks upload if ANY forbidden PII/backup key is present or marker is missing.
         */
        fun isValidAnonymousJson(json: String): Boolean {
            if (FORBIDDEN_KEYS.any { json.contains("\"$it\"") }) return false
            return json.contains("\"fileType\":\"$ANON_FILE_TYPE\"")
        }

        /**
         * Builds validated anonymized delta JSON containing ONLY real-human-validated pairs
         * (`min(qualityScoreA, qualityScoreB) >= 0.35f`). Returns `null` if validation fails or empty.
         */
        fun buildValidatedAnonJson(
            unsyncedPairs: List<FaceFeedbackPair>,
            batchId: String,
            minQuality: Float = FaceAdaptiveLearningEngine.MIN_FEEDBACK_QUALITY
        ): String? {
            val cleanPairs = unsyncedPairs
                .filter { minOf(it.qualityScoreA, it.qualityScoreB) >= minQuality }
                .map { p ->
                    val hash = p.pairHash.ifBlank {
                        FaceAdaptiveLearningEngine.computePairHash(p.faceIdA, p.faceIdB)
                    }
                    AnonPairDto(
                        pairHash = hash,
                        label = p.label.name,
                        rawCosineSimilarity = p.rawCosineSimilarity,
                        qualityScoreA = p.qualityScoreA,
                        qualityScoreB = p.qualityScoreB,
                        reasonTag = p.reasonTag,
                        updatedAt = if (p.updatedAt > 0L) p.updatedAt else p.timestamp
                    )
                }
            if (cleanPairs.isEmpty()) return null
            val payload = AnonDatasetPayload(
                batchId = batchId,
                pairs = cleanPairs
            )
            val sb = StringBuilder()
            sb.append("{\"fileType\":\"").append(payload.fileType).append('"')
            sb.append(",\"schemaVersion\":").append(payload.schemaVersion)
            sb.append(",\"modelSignature\":\"").append(escapeJson(payload.modelSignature)).append('"')
            sb.append(",\"batchId\":\"").append(escapeJson(payload.batchId)).append('"')
            sb.append(",\"pairs\":[")
            payload.pairs.forEachIndexed { idx, p ->
                if (idx > 0) sb.append(',')
                sb.append("{\"pairHash\":\"").append(escapeJson(p.pairHash)).append('"')
                sb.append(",\"label\":\"").append(p.label).append('"')
                sb.append(",\"rawCosineSimilarity\":").append(p.rawCosineSimilarity)
                sb.append(",\"qualityScoreA\":").append(p.qualityScoreA)
                sb.append(",\"qualityScoreB\":").append(p.qualityScoreB)
                sb.append(",\"reasonTag\":\"").append(escapeJson(p.reasonTag)).append('"')
                sb.append(",\"updatedAt\":").append(p.updatedAt)
                sb.append('}')
            }
            sb.append("]}")
            val json = sb.toString()
            return if (isValidAnonymousJson(json)) json else null
        }

        /**
         * Assigns one random day (`22..28`), hour (`0..23`), and minute (`0..59`) per month
         * and returns the initial delay in ms until the next upload window.
         */
        fun computeMonthlySlotDelayMs(
            savedMonth: String?,
            savedDay: Int,
            savedHour: Int,
            savedMinute: Int,
            now: Calendar = Calendar.getInstance(),
            randomDay: Int = (22..28).random(),
            randomHour: Int = (0..23).random(),
            randomMinute: Int = (0..59).random()
        ): Triple<Long, String, Triple<Int, Int, Int>> {
            val currentMonthKey = formatMonthKey(now)
            val useSaved = savedMonth == currentMonthKey && savedDay in 22..28 && savedHour in 0..23 && savedMinute in 0..59
            val day = if (useSaved) savedDay else randomDay.coerceIn(22, 28)
            val hour = if (useSaved) savedHour else randomHour.coerceIn(0, 23)
            val minute = if (useSaved) savedMinute else randomMinute.coerceIn(0, 59)

            val target = (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (target.timeInMillis <= now.timeInMillis) {
                target.add(Calendar.MONTH, 1)
                target.set(Calendar.DAY_OF_MONTH, day)
            }
            val delay = (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
            return Triple(delay, currentMonthKey, Triple(day, hour, minute))
        }

        fun getOrScheduleMonthlySlotDelayMs(context: Context): Long {
            val prefs = context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
            val (delay, monthKey, slot) = computeMonthlySlotDelayMs(
                savedMonth = prefs.getString(KEY_SLOT_MONTH, null),
                savedDay = prefs.getInt(KEY_SLOT_DAY, -1),
                savedHour = prefs.getInt(KEY_SLOT_HOUR, -1),
                savedMinute = prefs.getInt(KEY_SLOT_MINUTE, -1)
            )
            prefs.edit()
                .putString(KEY_SLOT_MONTH, monthKey)
                .putInt(KEY_SLOT_DAY, slot.first)
                .putInt(KEY_SLOT_HOUR, slot.second)
                .putInt(KEY_SLOT_MINUTE, slot.third)
                .apply()
            return delay
        }

        fun enqueueMonthlySync(context: Context) {
            val delayMs = getOrScheduleMonthlySlotDelayMs(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<DatasetSyncWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun cancelMonthlySync(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        private fun escapeJson(value: String): String = buildString(value.length + 8) {
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }
    }
}
