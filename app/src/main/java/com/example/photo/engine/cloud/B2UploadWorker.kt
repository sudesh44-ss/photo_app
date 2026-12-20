package com.example.photo.engine.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

enum class B2UploadQualityMode {
    STORAGE_SAVER,
    ORIGINAL_QUALITY
}

data class B2BatchUploadResult(
    val uploadedCount: Int = 0,
    val deduplicatedCount: Int = 0,
    val failedCount: Int = 0,
    val bytesSavedViaWebp: Long = 0L,
    val uploadedSourceUriStrings: List<String> = emptyList(),
    val errorMessage: String? = null
)

/**
 * WorkManager worker & direct suspend pipeline for uploading local photos/videos into an active
 * Backblaze B2 private bucket:
 * - Computes SHA-256 hash to skip duplicates already stored in B2.
 * - Generates mandatory `320px WebP` micro-thumbnail (`thumbs/<mediaItemId>.webp`).
 * - Supports `STORAGE_SAVER` (~82% WebP up to 2048px) vs `ORIGINAL_QUALITY`.
 * - Strips GPS/location EXIF when privacy strip is active and applies `XChaCha20-Poly1305` when
 *   client-side E2EE is enabled for the bucket.
 * - Uses 5 MB S3 Multipart Upload (`CreateMultipartUpload` -> `UploadPart` -> `CompleteMultipartUpload`)
 *   for payloads larger than 5 MB, then syncs `_glimpse_catalog.json.gz`.
 */
class B2UploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val bucketId = inputData.getString(KEY_BUCKET_ID)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val uriStrings = inputData.getStringArray(KEY_MEDIA_URIS)?.toList().orEmpty()
        if (uriStrings.isEmpty()) return Result.success()

        val qualityName = inputData.getString(KEY_QUALITY_MODE) ?: B2UploadQualityMode.STORAGE_SAVER.name
        val qualityMode = runCatching { B2UploadQualityMode.valueOf(qualityName) }
            .getOrDefault(B2UploadQualityMode.STORAGE_SAVER)
        val stripExif = inputData.getBoolean(KEY_STRIP_EXIF, true)
        val passphrase = inputData.getString(KEY_ENCRYPTION_PASSPHRASE)

        val db = PhotoDatabaseHelper.getInstance(applicationContext).writableDatabase
        val vault = GoogleAccountTokenVault(applicationContext)
        val b2Manager = B2VaultManager(db, vault)
        val cloudMediaDao = CloudMediaDao(db)
        val streamRepo = B2StreamRepository(applicationContext, b2Manager, cloudMediaDao, vault)

        val summary = executeBatchUpload(
            context = applicationContext,
            bucketId = bucketId,
            mediaUris = uriStrings.map(Uri::parse),
            qualityMode = qualityMode,
            stripExifLocation = stripExif,
            encryptionPassphrase = passphrase,
            b2Manager = b2Manager,
            cloudMediaDao = cloudMediaDao,
            streamRepository = streamRepo,
            onProgress = { done, total ->
                setProgressAsync(
                    workDataOf(
                        KEY_PROGRESS_DONE to done,
                        KEY_PROGRESS_TOTAL to total
                    )
                )
            }
        )

        val outData = workDataOf(
            KEY_UPLOADED_COUNT to summary.uploadedCount,
            KEY_DEDUP_COUNT to summary.deduplicatedCount,
            KEY_FAILED_COUNT to summary.failedCount,
            KEY_SPACE_SAVED to summary.bytesSavedViaWebp,
            KEY_UPLOADED_URIS to summary.uploadedSourceUriStrings.toTypedArray()
        )
        return if (summary.uploadedCount == 0 && summary.deduplicatedCount == 0 && summary.failedCount > 0) {
            Result.retry()
        } else {
            Result.success(outData)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "glimpse_b2_upload_work"
        const val KEY_BUCKET_ID = "bucket_id"
        const val KEY_MEDIA_URIS = "media_uris"
        const val KEY_QUALITY_MODE = "quality_mode"
        const val KEY_STRIP_EXIF = "strip_exif"
        const val KEY_ENCRYPTION_PASSPHRASE = "encryption_passphrase"
        const val KEY_PROGRESS_DONE = "progress_done"
        const val KEY_PROGRESS_TOTAL = "progress_total"
        const val KEY_UPLOADED_COUNT = "uploaded_count"
        const val KEY_DEDUP_COUNT = "dedup_count"
        const val KEY_FAILED_COUNT = "failed_count"
        const val KEY_SPACE_SAVED = "space_saved_bytes"
        const val KEY_UPLOADED_URIS = "uploaded_uris"

        const val S3_MULTIPART_CHUNK_BYTES = 5 * 1024 * 1024 // 5 MB minimum S3 part size
        const val WEBP_THUMB_MAX_DIM = 320
        const val STORAGE_SAVER_MAX_DIM = 2048

        fun enqueueUpload(
            context: Context,
            bucketId: String,
            mediaUris: List<Uri>,
            qualityMode: B2UploadQualityMode = B2UploadQualityMode.STORAGE_SAVER,
            wifiOnly: Boolean = true,
            stripExifLocation: Boolean = true,
            encryptionPassphrase: String? = null
        ) {
            if (mediaUris.isEmpty()) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val data = Data.Builder()
                .putString(KEY_BUCKET_ID, bucketId)
                .putStringArray(KEY_MEDIA_URIS, mediaUris.map { it.toString() }.toTypedArray())
                .putString(KEY_QUALITY_MODE, qualityMode.name)
                .putBoolean(KEY_STRIP_EXIF, stripExifLocation)
                .apply {
                    if (!encryptionPassphrase.isNullOrBlank()) {
                        putString(KEY_ENCRYPTION_PASSPHRASE, encryptionPassphrase)
                    }
                }
                .build()

            val request = OneTimeWorkRequestBuilder<B2UploadWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }

        /**
         * Prepares Storage-Saver WebP payload & mandatory 320px WebP micro-thumbnail from a source bitmap.
         */
        fun encodeWebpBounded(bitmap: Bitmap, maxDimensionPx: Int, quality: Int): ByteArray {
            val longest = max(bitmap.width, bitmap.height).coerceAtLeast(1)
            val scaled = if (longest > maxDimensionPx) {
                val scale = maxDimensionPx.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val out = ByteArrayOutputStream()
            scaled.compress(format, quality.coerceIn(10, 95), out)
            if (scaled !== bitmap) scaled.recycle()
            return out.toByteArray()
        }

        suspend fun executeBatchUpload(
            context: Context,
            bucketId: String,
            mediaUris: List<Uri>,
            qualityMode: B2UploadQualityMode,
            stripExifLocation: Boolean,
            encryptionPassphrase: String?,
            b2Manager: B2VaultManager,
            cloudMediaDao: CloudMediaDao,
            streamRepository: B2StreamRepository,
            httpClient: OkHttpClient = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build(),
            onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
        ): B2BatchUploadResult = withContext(Dispatchers.IO) {
            val bucket = b2Manager.getBucket(bucketId)
                ?: return@withContext B2BatchUploadResult(errorMessage = "Backblaze B2 bucket missing")

            val effectivePass = if (bucket.encryptionEnabled) {
                encryptionPassphrase?.takeIf { it.isNotBlank() }
                    ?: GoogleAccountTokenVault(context).getB2Passphrase(bucketId)
            } else null

            var uploaded = 0
            var deduped = 0
            var failed = 0
            var spaceSavedTotal = 0L
            val uploadedUris = mutableListOf<String>()
            val yearMonth = SimpleDateFormat("yyyy/MM", Locale.US).format(Date())

            mediaUris.forEachIndexed { index, uri ->
                onProgress(index, mediaUris.size)
                try {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val isVideo = mime.startsWith("video/", ignoreCase = true)
                    val filename = queryDisplayName(context, uri)
                        ?: "glimpse_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}"

                    val sourceBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Unable to read $uri")

                    val rawSha256 = B2S3Signer.sha256Hex(sourceBytes)
                    if (cloudMediaDao.findBySha256(bucketId, rawSha256) != null) {
                        deduped++
                        uploadedUris += uri.toString()
                        return@forEachIndexed
                    }

                    var width = 0
                    var height = 0
                    var finalExt = filename.substringAfterLast('.', if (isVideo) "mp4" else "jpg").lowercase(Locale.US)
                    var finalMime = mime
                    var payloadBytes = sourceBytes

                    val thumbBytes: ByteArray? = if (!isVideo) {
                        val decoded = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size)
                        if (decoded != null) {
                            width = decoded.width
                            height = decoded.height
                            val thumb = encodeWebpBounded(decoded, WEBP_THUMB_MAX_DIM, 78)
                            if (qualityMode == B2UploadQualityMode.STORAGE_SAVER) {
                                val saver = encodeWebpBounded(decoded, STORAGE_SAVER_MAX_DIM, 82)
                                if (saver.size < sourceBytes.size) {
                                    spaceSavedTotal += (sourceBytes.size - saver.size).toLong()
                                    payloadBytes = saver
                                    finalMime = "image/webp"
                                    finalExt = "webp"
                                }
                            } else if (stripExifLocation) {
                                payloadBytes = stripExifGpsFromBytes(context, sourceBytes) ?: sourceBytes
                            }
                            decoded.recycle()
                            thumb
                        } else null
                    } else {
                        extractVideoFrameThumbWebp(context, uri)
                    }

                    val encryptedPayload = if (!effectivePass.isNullOrBlank()) {
                        B2PayloadEncryptor.encrypt(payloadBytes, effectivePass)
                    } else {
                        payloadBytes
                    }
                    val encryptedThumb = if (thumbBytes != null && !effectivePass.isNullOrBlank()) {
                        B2PayloadEncryptor.encrypt(thumbBytes, effectivePass)
                    } else {
                        thumbBytes
                    }

                    val mediaItemId = "b2_${rawSha256.take(16)}_${UUID.randomUUID().toString().take(6)}"
                    val objectKey = "media/$yearMonth/$mediaItemId.$finalExt"
                    val thumbKey = if (encryptedThumb != null) "thumbs/$mediaItemId.webp" else ""

                    if (encryptedThumb != null) {
                        val thumbPutOk = putSmallS3Object(
                            httpClient = httpClient,
                            b2Manager = b2Manager,
                            bucket = bucket,
                            objectKey = thumbKey,
                            bytes = encryptedThumb,
                            contentType = if (effectivePass.isNullOrBlank()) "image/webp" else "application/octet-stream"
                        )
                        if (!thumbPutOk) {
                            failed++
                            return@forEachIndexed
                        }
                    }

                    val mainUploadOk = if (encryptedPayload.size > S3_MULTIPART_CHUNK_BYTES) {
                        putMultipartS3Object(
                            httpClient = httpClient,
                            b2Manager = b2Manager,
                            bucket = bucket,
                            objectKey = objectKey,
                            bytes = encryptedPayload,
                            contentType = if (effectivePass.isNullOrBlank()) finalMime else "application/octet-stream"
                        )
                    } else {
                        putSmallS3Object(
                            httpClient = httpClient,
                            b2Manager = b2Manager,
                            bucket = bucket,
                            objectKey = objectKey,
                            bytes = encryptedPayload,
                            contentType = if (effectivePass.isNullOrBlank()) finalMime else "application/octet-stream"
                        )
                    }

                    if (!mainUploadOk) {
                        failed++
                        return@forEachIndexed
                    }

                    val now = System.currentTimeMillis()
                    val streamKey = thumbKey.ifBlank { objectKey }
                    val entity = CloudMediaEntity(
                        ownerSubId = bucketId,
                        mediaItemId = mediaItemId,
                        sessionId = "backblaze_b2",
                        mimeType = finalMime,
                        filename = filename,
                        createTimeMs = now,
                        width = width,
                        height = height,
                        cachedBaseUrl = "b2://$bucketId/$streamKey",
                        baseUrlFetchedAt = now,
                        albumName = "Backblaze B2 Vault",
                        isScreenshot = filename.lowercase(Locale.ROOT).contains("screenshot"),
                        sourceType = CloudSourceType.BACKBLAZE_B2,
                        localVaultPath = "",
                        b2ObjectKey = objectKey,
                        thumbObjectKey = thumbKey,
                        sha256Hash = rawSha256,
                        isEncrypted = !effectivePass.isNullOrBlank(),
                        sizeBytes = encryptedPayload.size.toLong() + (encryptedThumb?.size?.toLong() ?: 0L)
                    )
                    cloudMediaDao.upsertMediaItems(listOf(entity))
                    uploaded++
                    uploadedUris += uri.toString()
                } catch (_: Throwable) {
                    failed++
                }
            }
            onProgress(mediaUris.size, mediaUris.size)
            if (spaceSavedTotal > 0L) {
                streamRepository.bandwidthGuard.recordSpaceSavedByWebp(spaceSavedTotal)
            }
            if (uploaded > 0) {
                streamRepository.pushCatalogToB2(bucket)
            }

            B2BatchUploadResult(
                uploadedCount = uploaded,
                deduplicatedCount = deduped,
                failedCount = failed,
                bytesSavedViaWebp = spaceSavedTotal,
                uploadedSourceUriStrings = uploadedUris
            )
        }

        private fun putSmallS3Object(
            httpClient: OkHttpClient,
            b2Manager: B2VaultManager,
            bucket: B2VaultAccount,
            objectKey: String,
            bytes: ByteArray,
            contentType: String
        ): Boolean {
            val sha = B2S3Signer.sha256Hex(bytes)
            val req = b2Manager.buildSignedS3Request(
                bucket = bucket,
                method = "PUT",
                objectKey = objectKey,
                payloadSha256 = sha
            )?.put(bytes.toRequestBody(contentType.toMediaType()))?.build() ?: return false
            return try {
                httpClient.newCall(req).execute().use { it.isSuccessful }
            } catch (_: Throwable) {
                false
            }
        }

        private fun putMultipartS3Object(
            httpClient: OkHttpClient,
            b2Manager: B2VaultManager,
            bucket: B2VaultAccount,
            objectKey: String,
            bytes: ByteArray,
            contentType: String
        ): Boolean {
            val initReq = b2Manager.buildSignedS3Request(
                bucket = bucket,
                method = "POST",
                objectKey = objectKey,
                query = "uploads="
            )?.post(ByteArray(0).toRequestBody(contentType.toMediaType()))?.build() ?: return false

            val uploadId = try {
                httpClient.newCall(initReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val xml = resp.body?.string().orEmpty()
                    Regex("<UploadId>([^<]+)</UploadId>").find(xml)?.groupValues?.getOrNull(1)
                }
            } catch (_: Throwable) {
                null
            } ?: return false

            val partEtags = mutableListOf<Pair<Int, String>>()
            var offset = 0
            var partNumber = 1
            while (offset < bytes.size) {
                val end = (offset + S3_MULTIPART_CHUNK_BYTES).coerceAtMost(bytes.size)
                val chunk = bytes.copyOfRange(offset, end)
                val sha = B2S3Signer.sha256Hex(chunk)
                val query = "partNumber=$partNumber&uploadId=$uploadId"
                val partReq = b2Manager.buildSignedS3Request(
                    bucket = bucket,
                    method = "PUT",
                    objectKey = objectKey,
                    query = query,
                    payloadSha256 = sha
                )?.put(chunk.toRequestBody("application/octet-stream".toMediaType()))?.build()
                    ?: return false

                val etag = try {
                    httpClient.newCall(partReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        resp.header("ETag").orEmpty().trim('"').ifBlank { "\"part_$partNumber\"" }
                    }
                } catch (_: Throwable) {
                    null
                } ?: return false

                partEtags += partNumber to etag
                partNumber++
                offset = end
            }

            val completeXml = buildString {
                append("<CompleteMultipartUpload>")
                partEtags.forEach { (num, tag) ->
                    append("<Part><PartNumber>").append(num).append("</Part><ETag>\"")
                        .append(tag.trim('"')).append("\"</ETag></Part>")
                }
                append("</CompleteMultipartUpload>")
            }.toByteArray(Charsets.UTF_8)

            val completeSha = B2S3Signer.sha256Hex(completeXml)
            val completeReq = b2Manager.buildSignedS3Request(
                bucket = bucket,
                method = "POST",
                objectKey = objectKey,
                query = "uploadId=$uploadId",
                payloadSha256 = completeSha
            )?.post(completeXml.toRequestBody("application/xml".toMediaType()))?.build()
                ?: return false

            return try {
                httpClient.newCall(completeReq).execute().use { it.isSuccessful }
            } catch (_: Throwable) {
                false
            }
        }

        private fun stripExifGpsFromBytes(context: Context, rawBytes: ByteArray): ByteArray? {
            return runCatching {
                val tmp = File.createTempFile("b2_exif_strip_", ".jpg", context.cacheDir)
                try {
                    FileOutputStream(tmp).use { it.write(rawBytes) }
                    val exif = ExifInterface(tmp.absolutePath)
                    listOf(
                        ExifInterface.TAG_GPS_LATITUDE,
                        ExifInterface.TAG_GPS_LATITUDE_REF,
                        ExifInterface.TAG_GPS_LONGITUDE,
                        ExifInterface.TAG_GPS_LONGITUDE_REF,
                        ExifInterface.TAG_GPS_ALTITUDE,
                        ExifInterface.TAG_GPS_ALTITUDE_REF,
                        ExifInterface.TAG_GPS_TIMESTAMP,
                        ExifInterface.TAG_GPS_DATESTAMP
                    ).forEach { exif.setAttribute(it, null) }
                    exif.saveAttributes()
                    tmp.readBytes()
                } finally {
                    tmp.delete()
                }
            }.getOrNull()
        }

        private fun extractVideoFrameThumbWebp(context: Context, uri: Uri): ByteArray? {
            return runCatching {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val frame = retriever.getFrameAtTime(500_000L) ?: retriever.frameAtTime ?: return null
                    val thumb = encodeWebpBounded(frame, WEBP_THUMB_MAX_DIM, 76)
                    frame.recycle()
                    thumb
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }

        private fun queryDisplayName(context: Context, uri: Uri): String? {
            return runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
        }
    }
}
