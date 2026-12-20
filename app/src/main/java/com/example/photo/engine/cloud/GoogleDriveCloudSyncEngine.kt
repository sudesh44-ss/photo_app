package com.example.photo.engine.cloud

import android.content.Context
import android.net.Uri
import androidx.annotation.Keep
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.GoogleCloudAccountDao
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

@Keep
data class DriveSyncStatusResult(
    val syncedCount: Int = 0,
    val authExpired: Boolean = false,
    val permissionDenied: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Zero-Selection Unlimited Google Drive Cloud Sync Engine (`drive.readonly` + `drive.file`).
 *
 * - Paginates `GET https://www.googleapis.com/drive/v3/files` (`pageSize = 1000`, unlimited `nextPageToken`)
 *   to load 10,000+ cloud photos and videos automatically with ZERO 2,000-item Picker restrictions.
 * - Optional user-controlled Auto-Backup uploads device Camera/Screenshots into a dedicated
 *   `Glimpse Cloud` folder inside the user's own Google Drive.
 */
class GoogleDriveCloudSyncEngine(
    context: Context,
    private val accountManager: GoogleAccountManager,
    private val accountDao: GoogleCloudAccountDao,
    private val cloudMediaDao: CloudMediaDao
) {
    private val appContext = context.applicationContext ?: context
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Unlimited `pageSize = 1000` Drive pagination across `nextPageToken`.
     * Returns total cloud image/video items synced for [ownerSubId].
     */
    suspend fun syncAllDriveMedia(ownerSubId: String): Int =
        syncAllDriveMediaWithStatus(ownerSubId).syncedCount

    suspend fun syncAllDriveMediaWithStatus(ownerSubId: String): DriveSyncStatusResult = withContext(Dispatchers.IO) {
        var token = accountManager.getValidAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        if (token == null) {
            token = accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        }
        if (token == null) {
            return@withContext DriveSyncStatusResult(
                authExpired = true,
                errorMessage = "Google session expired — reconnect your Gmail account."
            )
        }

        val fetchedAt = System.currentTimeMillis()
        val folderNamesById = runCatching { loadDriveFolderNamesMap(token) }.getOrDefault(emptyMap())
        val query = Uri.encode(DRIVE_MEDIA_QUERY)
        val fields = Uri.encode(
            "nextPageToken,files(id,name,mimeType,size,createdTime,modifiedTime,thumbnailLink,parents,imageMediaMetadata(width,height),videoMediaMetadata(width,height,durationMillis))"
        )
        var pageToken: String? = null
        var totalSynced = 0
        var retriedAuth = false
        var authExpired = false
        var permissionDenied = false
        var lastError: String? = null

        try {
            do {
                val url = buildString {
                    append("https://www.googleapis.com/drive/v3/files?q=").append(query)
                    append("&fields=").append(fields)
                    append("&pageSize=").append(DRIVE_PAGE_SIZE)
                    append("&orderBy=createdTime%20desc")
                    if (!pageToken.isNullOrBlank()) {
                        append("&pageToken=").append(Uri.encode(pageToken))
                    }
                }
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                var retrySamePage = false
                val json = try {
                    httpClient.newCall(req).execute().use { resp ->
                        when {
                            resp.code == 401 && !retriedAuth -> {
                                retriedAuth = true
                                val refreshed = runBlocking {
                                    accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
                                }
                                if (refreshed != null) {
                                    token = refreshed
                                    retrySamePage = true
                                } else {
                                    authExpired = true
                                    lastError = "Google Drive authorization expired."
                                }
                                null
                            }
                            resp.code == 401 -> {
                                authExpired = true
                                lastError = "Google Drive authorization expired."
                                null
                            }
                            resp.code == 403 -> {
                                permissionDenied = true
                                lastError = "Google Drive API access denied (HTTP 403)."
                                null
                            }
                            !resp.isSuccessful -> null
                            else -> GooglePhotosPickerRepository.parseJsonObjectSafe(resp.body?.string())
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (retrySamePage) continue
                if (json == null) break

                val batch = GooglePhotosPickerRepository.parseDriveFilesJson(
                    json = json,
                    ownerSubId = ownerSubId,
                    fetchedAt = fetchedAt,
                    folderNamesById = folderNamesById
                )
                if (batch.isNotEmpty()) {
                    cloudMediaDao.upsertMediaItems(batch)
                    totalSynced += batch.size
                }
                pageToken = GooglePhotosPickerRepository.run { json.safeOptString("nextPageToken") }.takeIf { it.isNotBlank() }
            } while (pageToken != null && !authExpired && !permissionDenied)

            if (totalSynced > 0) {
                runCatching { accountDao.updateLastSynced(ownerSubId, fetchedAt) }
            }
            DriveSyncStatusResult(
                syncedCount = totalSynced,
                authExpired = authExpired,
                permissionDenied = permissionDenied,
                errorMessage = lastError
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            DriveSyncStatusResult(
                syncedCount = totalSynced,
                errorMessage = t.localizedMessage ?: "Google Drive sync error."
            )
        }
    }

    private fun loadDriveFolderNamesMap(token: String): Map<String, String> {
        val map = HashMap<String, String>()
        val q = Uri.encode("mimeType = 'application/vnd.google-apps.folder' and trashed = false")
        var pageToken: String? = null
        var safety = 0
        do {
            val url = buildString {
                append("https://www.googleapis.com/drive/v3/files?q=").append(q)
                append("&fields=nextPageToken,files(id,name)&pageSize=500")
                if (!pageToken.isNullOrBlank()) append("&pageToken=").append(Uri.encode(pageToken))
            }
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            val json = try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()?.let(::JSONObject)
                }
            } catch (_: Throwable) {
                null
            } ?: break
            val arr = json.optJSONArray("files")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        map[id] = name
                    }
                }
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
            safety++
        } while (pageToken != null && safety < 5)
        return map
    }

    /**
     * Optionally backs up device Camera & Screenshot photos into the user's private
     * `Glimpse Cloud` Drive folder (`drive.file` scope) so other signed-in devices see them automatically.
     */
    suspend fun backupDeviceMediaToDriveFolder(
        ownerSubId: String,
        deviceItems: List<ScreenshotItem>,
        maxBatchUpload: Int = 25
    ): Int = withContext(Dispatchers.IO) {
        if (deviceItems.isEmpty()) return@withContext 0
        val token = accountManager.getValidAccessToken(ownerSubId) ?: return@withContext 0
        val folderId = findOrCreateGlimpseCloudFolder(token) ?: return@withContext 0
        val existingNames = listExistingFileNamesInFolder(token, folderId)

        val candidates = deviceItems
            .filter { !it.isRecycled && !it.isHidden && it.filename.isNotBlank() && it.filename !in existingNames }
            .take(maxBatchUpload)

        var uploadedCount = 0
        val uploadedEntities = mutableListOf<CloudMediaEntity>()
        val now = System.currentTimeMillis()

        for (item in candidates) {
            val mime = inferMimeType(item.filename, item.isVideo)
            val metaJson = JSONObject().apply {
                put("name", item.filename)
                put("parents", JSONArray(listOf(folderId)))
            }.toString()

            val streamBody = object : RequestBody() {
                override fun contentType() = mime.toMediaType()
                override fun writeTo(sink: BufferedSink) {
                    appContext.contentResolver.openInputStream(item.uri)?.use { input ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            sink.write(buf, 0, read)
                        }
                    }
                }
            }

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(
                    okhttp3.Headers.headersOf("Content-Disposition", "form-data; name=\"metadata\""),
                    metaJson.toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addFormDataPart("file", item.filename, streamBody)
                .build()

            val uploadReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,createdTime,thumbnailLink")
                .addHeader("Authorization", "Bearer $token")
                .post(multipart)
                .build()

            try {
                httpClient.newCall(uploadReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    val obj = JSONObject(body)
                    val fileId = obj.optString("id")
                    if (fileId.isNotBlank()) {
                        val link = obj.optString("thumbnailLink").takeIf { it.isNotBlank() }
                            ?: "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
                        uploadedEntities += CloudMediaEntity(
                            ownerSubId = ownerSubId,
                            mediaItemId = "drive_$fileId",
                            sessionId = "drive_api",
                            mimeType = mime,
                            filename = item.filename,
                            createTimeMs = item.dateAdded.takeIf { it > 0L } ?: now,
                            width = item.width,
                            height = item.height,
                            durationMs = item.durationMs,
                            cachedBaseUrl = link,
                            baseUrlFetchedAt = now,
                            albumName = GLIMPSE_DRIVE_FOLDER_NAME,
                            isScreenshot = item.isScreenshot
                        )
                        uploadedCount++
                    }
                }
            } catch (_: Throwable) {}
        }

        if (uploadedEntities.isNotEmpty()) {
            cloudMediaDao.upsertMediaItems(uploadedEntities)
            accountDao.updateLastSynced(ownerSubId, now)
        }
        uploadedCount
    }

    private fun findOrCreateGlimpseCloudFolder(token: String): String? {
        val findQuery = Uri.encode("name = '$GLIMPSE_DRIVE_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false")
        val findReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$findQuery&fields=files(id)&pageSize=1")
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()
        try {
            httpClient.newCall(findReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val files = resp.body?.string()?.let(::JSONObject)?.optJSONArray("files")
                    val existingId = files?.optJSONObject(0)?.optString("id")
                    if (!existingId.isNullOrBlank()) return existingId
                }
            }
        } catch (_: Throwable) {}

        val createPayload = JSONObject().apply {
            put("name", GLIMPSE_DRIVE_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val createReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .addHeader("Authorization", "Bearer $token")
            .post(createPayload.toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            httpClient.newCall(createReq).execute().use { resp ->
                if (!resp.isSuccessful) null
                else resp.body?.string()?.let(::JSONObject)?.optString("id")?.takeIf { it.isNotBlank() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun listExistingFileNamesInFolder(token: String, folderId: String): Set<String> {
        val names = HashSet<String>()
        val q = Uri.encode("'$folderId' in parents and trashed = false")
        var pageToken: String? = null
        do {
            val url = buildString {
                append("https://www.googleapis.com/drive/v3/files?q=").append(q)
                append("&fields=nextPageToken,files(name)&pageSize=500")
                if (!pageToken.isNullOrBlank()) append("&pageToken=").append(Uri.encode(pageToken))
            }
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            val json = try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()?.let(::JSONObject)
                }
            } catch (_: Throwable) {
                null
            } ?: break
            val arr = json.optJSONArray("files")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let(names::add)
                }
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)
        return names
    }

    companion object {
        const val DRIVE_PAGE_SIZE = 1000
        const val DRIVE_MEDIA_QUERY = "(mimeType contains 'image/' or mimeType contains 'video/') and trashed = false"
        const val GLIMPSE_DRIVE_FOLDER_NAME = "Glimpse Cloud"

        internal fun inferMimeType(filename: String, isVideo: Boolean): String {
            val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "heic" -> "image/heic"
                "mp4" -> "video/mp4"
                "mov" -> "video/quicktime"
                "mkv" -> "video/x-matroska"
                else -> if (isVideo) "video/mp4" else "image/jpeg"
            }
        }
    }
}
