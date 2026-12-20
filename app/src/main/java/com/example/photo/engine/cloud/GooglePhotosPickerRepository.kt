package com.example.photo.engine.cloud

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.Keep
import androidx.browser.customtabs.CustomTabsIntent
import com.example.photo.engine.db.dao.CloudAlbumSummary
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudPersonCluster
import com.example.photo.engine.db.dao.GoogleCloudAccountDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Keep
data class PickerSessionInfo(
    val sessionId: String,
    val pickerUri: String,
    val pollingIntervalMs: Long = 2000L
)

@Keep
sealed class PickerSessionCreationResult {
    data class Created(val session: PickerSessionInfo) : PickerSessionCreationResult()
    data class Failure(
        val httpCode: Int = 0,
        val authExpired: Boolean = false,
        val apiDisabled: Boolean = false,
        val message: String
    ) : PickerSessionCreationResult()
}

@Keep
data class CloudDownloadSummary(
    val savedCount: Int,
    val failedCount: Int,
    val targetFolder: String
)

@Keep
data class CloudLibrarySyncResult(
    val totalSynced: Int = 0,
    val photosLibraryCount: Int = 0,
    val driveCount: Int = 0,
    val pickerSessionRefreshedCount: Int = 0,
    val completedZeroExternalItems: Boolean = false,
    val authExpired: Boolean = false,
    val libraryPermissionDenied: Boolean = false,
    val errorMessage: String? = null
)

@Keep
data class TakeoutImportSummary(
    val importedCount: Int,
    val skippedCount: Int
)

@Keep
data class CloudVideoStreamResolution(
    val uri: Uri,
    val accessToken: String?,
    val refreshedUrl: Boolean = false
)

internal enum class CloudHttpFailureKind {
    NONE,
    AUTH_EXPIRED,
    PERMISSION_DENIED,
    TRANSIENT_ERROR
}

/**
 * Thread-safe token & stream resolution bridge allowing Coil & ExoPlayer interceptors
 * to silently refresh OAuth Bearer tokens and expired `baseUrl` (`=dv`) links on worker threads.
 */
object CloudMediaAuthRegistry {
    @Volatile
    var tokenResolver: ((String) -> String?)? = null

    @Volatile
    var clearAndRefreshTokenResolver: ((String) -> String?)? = null

    @Volatile
    var cloudVideoStreamResolver: ((cloudMediaId: Long, ownerSubId: String, currentUri: Uri, forceRefresh: Boolean) -> CloudVideoStreamResolution)? = null

    fun resolveToken(ownerSubId: String): String? = tokenResolver?.invoke(ownerSubId)

    fun clearAndRefreshToken(ownerSubId: String): String? =
        clearAndRefreshTokenResolver?.invoke(ownerSubId) ?: tokenResolver?.invoke(ownerSubId)

    fun resolveCloudVideoStream(
        cloudMediaId: Long,
        ownerSubId: String,
        currentUri: Uri,
        forceRefresh: Boolean
    ): CloudVideoStreamResolution =
        cloudVideoStreamResolver?.invoke(cloudMediaId, ownerSubId, currentUri, forceRefresh)
            ?: CloudVideoStreamResolution(currentUri, resolveToken(ownerSubId), refreshedUrl = false)
}

/**
 * Google Photos Picker REST API Engine + Zero-Footprint Cloud Stream Repository.
 * Strictly partitions every persisted media item, album, baseUrl refresh, download,
 * and Cloud Recycle Bin action by `ownerSubId`.
 */
class GooglePhotosPickerRepository(
    context: Context,
    private val accountManager: GoogleAccountManager,
    private val accountDao: GoogleCloudAccountDao,
    val cloudMediaDao: CloudMediaDao
) {
    private val appContext = context.applicationContext ?: context
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    init {
        CloudMediaAuthRegistry.tokenResolver = { subId ->
            accountManager.tokenVault.getFreshAccessToken(subId) ?: if (isOnMainThread()) {
                accountManager.tokenVault.getAccessToken(subId)
            } else {
                runBlocking { accountManager.getValidAccessToken(subId) }
            }
        }
        CloudMediaAuthRegistry.clearAndRefreshTokenResolver = { subId ->
            if (isOnMainThread()) {
                accountManager.tokenVault.getAccessToken(subId)
            } else {
                runBlocking { accountManager.clearAndRefreshAccessToken(subId) }
            }
        }
        CloudMediaAuthRegistry.cloudVideoStreamResolver = { mediaId, subId, currentUri, forceRefresh ->
            if (isOnMainThread()) {
                CloudVideoStreamResolution(currentUri, CloudMediaAuthRegistry.resolveToken(subId), false)
            } else {
                runBlocking { resolveCloudVideoStream(mediaId, subId, currentUri, forceRefresh) }
            }
        }
    }

    private fun isOnMainThread(): Boolean =
        runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)

    suspend fun createPickerSession(ownerSubId: String): PickerSessionInfo? =
        (createPickerSessionDetailed(ownerSubId) as? PickerSessionCreationResult.Created)?.session

    suspend fun createPickerSessionDetailed(ownerSubId: String): PickerSessionCreationResult = withContext(Dispatchers.IO) {
        var token = accountManager.getValidAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        if (token == null) {
            token = accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        }
        if (token == null) {
            return@withContext PickerSessionCreationResult.Failure(
                httpCode = 401,
                authExpired = true,
                message = "Google authorization expired. Please reconnect your Gmail account."
            )
        }

        var retriedAuth = false
        while (true) {
            val req = Request.Builder()
                .url(PICKER_SESSIONS_ENDPOINT)
                .addHeader("Authorization", "Bearer $token")
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            try {
                val attemptResult: PickerSessionCreationResult? = httpClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val rawBody = resp.body?.string()
                    if (code == 401 && !retriedAuth) {
                        retriedAuth = true
                        val refreshed = runBlocking {
                            accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
                        }
                        if (refreshed != null) {
                            token = refreshed
                            return@use null
                        }
                        return@use PickerSessionCreationResult.Failure(
                            httpCode = 401,
                            authExpired = true,
                            message = "Google session expired. Tap Reconnect to grant permission again."
                        )
                    }
                    if (!resp.isSuccessful) {
                        val failureKind = classifyHttpSyncFailure(code)
                        return@use when (failureKind) {
                            CloudHttpFailureKind.AUTH_EXPIRED -> PickerSessionCreationResult.Failure(
                                httpCode = code,
                                authExpired = true,
                                message = "Google session expired (HTTP $code). Reconnect your Gmail account."
                            )
                            CloudHttpFailureKind.PERMISSION_DENIED -> PickerSessionCreationResult.Failure(
                                httpCode = code,
                                apiDisabled = true,
                                message = "Google Photos Picker API denied access (HTTP 403). Enable \"Google Photos Picker API\" in Cloud Console and grant Picker permission."
                            )
                            else -> PickerSessionCreationResult.Failure(
                                httpCode = code,
                                message = "Failed to open Google Photos Picker session (HTTP $code)."
                            )
                        }
                    }
                    val parsed = parsePickerSessionJson(rawBody)
                    if (parsed == null) {
                        PickerSessionCreationResult.Failure(
                            httpCode = code,
                            message = "Google Photos Picker returned an invalid session response."
                        )
                    } else {
                        PickerSessionCreationResult.Created(parsed)
                    }
                }
                if (attemptResult != null) return@withContext attemptResult
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                return@withContext PickerSessionCreationResult.Failure(
                    message = "Unable to connect to Google Photos Picker: ${t.localizedMessage ?: "Network error"}"
                )
            }
        }
        PickerSessionCreationResult.Failure(message = "Failed to create Google Photos Picker session.")
    }

    fun launchPickerCustomTab(context: Context, pickerUri: String): Boolean {
        val launchUriString = buildPickerLaunchUriString(pickerUri) ?: return false
        val parsedUri = runCatching { Uri.parse(launchUriString) }.getOrNull() ?: return false
        val launchedCustomTab = try {
            val intent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            intent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.launchUrl(context, parsedUri)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
        if (launchedCustomTab) return true

        // Fallback to standard VIEW browser intent if Custom Tabs is disabled/unavailable on device
        return try {
            val fallback = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun pollSessionUntilReady(
        ownerSubId: String,
        sessionId: String,
        pollIntervalMs: Long = 2000L,
        maxWaitMs: Long = 180_000L
    ): Boolean = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext false
        val safeInterval = pollIntervalMs.coerceIn(1500L, 6000L)
        val encodedSession = urlEncodeUtf8(sessionId)
        val started = System.currentTimeMillis()
        var retriedAuth = false
        while (System.currentTimeMillis() - started < maxWaitMs) {
            var token = accountManager.getValidAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
                ?: return@withContext false
            val req = Request.Builder()
                .url("$PICKER_SESSIONS_ENDPOINT/$encodedSession")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            val done = try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 && !retriedAuth) {
                        retriedAuth = true
                        val refreshed = runBlocking {
                            accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
                        }
                        if (refreshed != null) {
                            token = refreshed
                        }
                        return@use false
                    }
                    if (!resp.isSuccessful) return@use false
                    val body = resp.body?.string() ?: return@use false
                    parseJsonObjectSafe(body)?.optBoolean("mediaItemsSet", false) ?: false
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
            if (done) return@withContext true
            delay(safeInterval)
        }
        false
    }

    suspend fun fetchAndPersistSessionMedia(
        ownerSubId: String,
        sessionId: String,
        albumLabel: String? = null
    ): List<CloudMediaEntity> = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext cloudMediaDao.getActiveMediaForAccount(ownerSubId)
        var token = accountManager.getValidAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
            ?: accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
            ?: return@withContext cloudMediaDao.getActiveMediaForAccount(ownerSubId)
        val fetchedAt = System.currentTimeMillis()
        val collected = mutableListOf<CloudMediaEntity>()
        var pageToken: String? = null
        var retriedAuth = false

        do {
            val url = buildPickerMediaItemsUrl(sessionId = sessionId, pageToken = pageToken, pageSize = 100)
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            var retrySamePage = false
            val rawBody = try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 && !retriedAuth) {
                        retriedAuth = true
                        val refreshed = runBlocking {
                            accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
                        }
                        if (refreshed != null) {
                            token = refreshed
                            retrySamePage = true
                        }
                        null
                    } else if (!resp.isSuccessful) {
                        null
                    } else {
                        resp.body?.string()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (retrySamePage) continue
            if (rawBody.isNullOrBlank()) break

            val (pageItems, nextToken) = parsePickerMediaItemsJson(
                rawBody = rawBody,
                ownerSubId = ownerSubId,
                sessionId = sessionId,
                fetchedAt = fetchedAt,
                albumLabel = albumLabel ?: "Google Photos Picker"
            )
            collected += pageItems
            pageToken = nextToken
        } while (pageToken != null)

        if (collected.isNotEmpty()) {
            runCatching {
                cloudMediaDao.upsertMediaItems(collected)
                accountDao.updateLastSynced(ownerSubId, fetchedAt)
            }
        }
        runCatching { cloudMediaDao.getActiveMediaForAccount(ownerSubId) }.getOrDefault(emptyList())
    }

    /**
     * Zero-selection automatic sync over:
     * 1. Active Google Photos Picker sessions already linked (`photospicker.googleapis.com/v1/mediaItems`)
     * 2. Accessible Photos Library app-created data (`albums` + `mediaItems:search`, handling 2025 403 restrictions safely)
     * 3. Optional Google Drive media query (`drive/v3/files` images & videos)
     * Never throws uncaught HTTP, JSON, or token exceptions.
     */
    suspend fun syncCloudLibraryAndDriveForAccount(
        ownerSubId: String,
        includeDrive: Boolean = accountManager.tokenVault.isDriveSyncEnabled()
    ): CloudLibrarySyncResult = withContext(Dispatchers.IO) {
        val existingActive = runCatching { cloudMediaDao.getActiveMediaForAccount(ownerSubId) }.getOrDefault(emptyList())
        var token = accountManager.getValidAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        if (token == null) {
            token = accountManager.clearAndRefreshAccessToken(ownerSubId)?.takeIf { it.isNotBlank() }
        }
        if (token == null) {
            return@withContext CloudLibrarySyncResult(
                completedZeroExternalItems = existingActive.isEmpty(),
                authExpired = true,
                errorMessage = "Google authorization expired — reconnect your Gmail account to sync."
            )
        }

        val fetchedAt = System.currentTimeMillis()
        val libraryItems = LinkedHashMap<String, CloudMediaEntity>()
        val driveItems = mutableListOf<CloudMediaEntity>()
        var pickerRefreshedCount = 0
        var authExpired = false
        var libraryPermissionDenied = false
        var retriedAuth = false

        try {
            // 0. Refresh any already-linked Google Photos Picker sessions cleanly via official Picker API
            val activePickerSessions = existingActive
                .map { it.sessionId }
                .distinct()
                .filter { it.isNotBlank() && it != "library_api" && it != "drive_api" && it != "takeout_import" }
            for (pickerSessionId in activePickerSessions) {
                val beforeSize = cloudMediaDao.getActiveMediaForAccount(ownerSubId).size
                val afterItems = fetchAndPersistSessionMedia(ownerSubId, pickerSessionId)
                if (afterItems.size >= beforeSize && afterItems.isNotEmpty()) {
                    pickerRefreshedCount += afterItems.count { it.sessionId == pickerSessionId }
                }
            }

            // 1A. Paginate accessible Photos Library API albums (safe against post-March 2025 403 restrictions)
            val albums = mutableListOf<Pair<String, String>>()
            var albumPageToken: String? = null
            do {
                val url = buildString {
                    append("https://photoslibrary.googleapis.com/v1/albums?pageSize=50")
                    if (!albumPageToken.isNullOrBlank()) {
                        append("&pageToken=").append(urlEncodeUtf8(albumPageToken))
                    }
                }
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                var retrySamePage = false
                val albumJson = try {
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
                                }
                                null
                            }
                            resp.code == 401 -> {
                                authExpired = true
                                null
                            }
                            resp.code == 403 -> {
                                libraryPermissionDenied = true
                                null
                            }
                            !resp.isSuccessful -> null
                            else -> parseJsonObjectSafe(resp.body?.string())
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (retrySamePage) continue
                if (albumJson == null) break

                albums += parseLibraryAlbumsJson(albumJson)
                albumPageToken = albumJson.safeOptString("nextPageToken").takeIf { it.isNotBlank() }
            } while (albumPageToken != null && !libraryPermissionDenied && !authExpired)

            // 1B. Search items inside each accessible album
            if (!libraryPermissionDenied && !authExpired) {
                for ((albumId, albumTitle) in albums.take(25)) {
                    var itemPageToken: String? = null
                    do {
                        val payload = JSONObject().apply {
                            put("albumId", albumId)
                            put("pageSize", 100)
                            if (!itemPageToken.isNullOrBlank()) put("pageToken", itemPageToken)
                        }.toString()
                        val req = Request.Builder()
                            .url("https://photoslibrary.googleapis.com/v1/mediaItems:search")
                            .addHeader("Authorization", "Bearer $token")
                            .post(payload.toRequestBody("application/json".toMediaType()))
                            .build()
                        val json = try {
                            httpClient.newCall(req).execute().use { resp ->
                                when {
                                    resp.code == 401 -> {
                                        authExpired = true
                                        null
                                    }
                                    resp.code == 403 -> {
                                        libraryPermissionDenied = true
                                        null
                                    }
                                    !resp.isSuccessful -> null
                                    else -> parseJsonObjectSafe(resp.body?.string())
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        } ?: break

                        parseLibraryMediaItemsJson(
                            json = json,
                            ownerSubId = ownerSubId,
                            fetchedAt = fetchedAt,
                            albumLabel = albumTitle
                        ).forEach { entity ->
                            libraryItems.putIfAbsent(entity.mediaItemId, entity)
                        }
                        itemPageToken = json.safeOptString("nextPageToken").takeIf { it.isNotBlank() }
                    } while (itemPageToken != null && !libraryPermissionDenied && !authExpired)
                    if (libraryPermissionDenied || authExpired) break
                }
            }

            // 1C. Search general Photos Library stream (`pageSize=100`)
            if (!libraryPermissionDenied && !authExpired) {
                var rootPageToken: String? = null
                var pageSafety = 0
                do {
                    val payload = JSONObject().apply {
                        put("pageSize", 100)
                        if (!rootPageToken.isNullOrBlank()) put("pageToken", rootPageToken)
                    }.toString()
                    val req = Request.Builder()
                        .url("https://photoslibrary.googleapis.com/v1/mediaItems:search")
                        .addHeader("Authorization", "Bearer $token")
                        .post(payload.toRequestBody("application/json".toMediaType()))
                        .build()
                    val json = try {
                        httpClient.newCall(req).execute().use { resp ->
                            when {
                                resp.code == 401 -> {
                                    authExpired = true
                                    null
                                }
                                resp.code == 403 -> {
                                    libraryPermissionDenied = true
                                    null
                                }
                                !resp.isSuccessful -> null
                                else -> parseJsonObjectSafe(resp.body?.string())
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    } ?: break

                    parseLibraryMediaItemsJson(
                        json = json,
                        ownerSubId = ownerSubId,
                        fetchedAt = fetchedAt,
                        albumLabel = "Google Photos Library"
                    ).forEach { entity ->
                        libraryItems.putIfAbsent(entity.mediaItemId, entity)
                    }
                    rootPageToken = json.safeOptString("nextPageToken").takeIf { it.isNotBlank() }
                    pageSafety++
                } while (rootPageToken != null && pageSafety < 10 && !libraryPermissionDenied && !authExpired)
            }

            // 2. Optional Google Drive Read-Only Media Auto-Sync
            if (includeDrive && !authExpired && !token.isNullOrBlank()) {
                var drivePageToken: String? = null
                var drivePageCount = 0
                val driveQuery = urlEncodeUtf8("trashed = false and (mimeType contains 'image/' or mimeType contains 'video/')")
                val driveFields = urlEncodeUtf8(
                    "nextPageToken,files(id,name,mimeType,createdTime,thumbnailLink,imageMediaMetadata(width,height),videoMediaMetadata(width,height,durationMillis))"
                )
                do {
                    val url = buildString {
                        append("https://www.googleapis.com/drive/v3/files?q=").append(driveQuery)
                        append("&fields=").append(driveFields)
                        append("&pageSize=100&orderBy=createdTime%20desc")
                        if (!drivePageToken.isNullOrBlank()) {
                            append("&pageToken=").append(urlEncodeUtf8(drivePageToken))
                        }
                    }
                    val req = Request.Builder()
                        .url(url)
                        .addHeader("Authorization", "Bearer $token")
                        .get()
                        .build()
                    val json = try {
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.code == 401) {
                                authExpired = true
                                null
                            } else if (!resp.isSuccessful) {
                                null
                            } else {
                                parseJsonObjectSafe(resp.body?.string())
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    } ?: break

                    driveItems += parseDriveFilesJson(
                        json = json,
                        ownerSubId = ownerSubId,
                        fetchedAt = fetchedAt
                    )
                    drivePageToken = json.safeOptString("nextPageToken").takeIf { it.isNotBlank() }
                    drivePageCount++
                } while (drivePageToken != null && drivePageCount < 5 && !authExpired)
            }

            val allNew = libraryItems.values.toList() + driveItems
            if (allNew.isNotEmpty()) {
                cloudMediaDao.upsertMediaItems(allNew)
                accountDao.updateLastSynced(ownerSubId, fetchedAt)
            }

            val activeAfter = cloudMediaDao.getActiveMediaForAccount(ownerSubId)
            val errMsg = when {
                authExpired -> "Google authorization expired — reconnect your Gmail account."
                else -> null
            }
            CloudLibrarySyncResult(
                totalSynced = allNew.size + pickerRefreshedCount,
                photosLibraryCount = libraryItems.size,
                driveCount = driveItems.size,
                pickerSessionRefreshedCount = pickerRefreshedCount,
                completedZeroExternalItems = activeAfter.isEmpty(),
                authExpired = authExpired,
                libraryPermissionDenied = libraryPermissionDenied,
                errorMessage = errMsg
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            CloudLibrarySyncResult(
                completedZeroExternalItems = existingActive.isEmpty(),
                errorMessage = t.localizedMessage ?: "Cloud sync encountered an unexpected error."
            )
        }
    }

    /**
     * Imports all photos & videos inside a Google Takeout ZIP archive selected via SAF
     * directly into `Pictures/Glimpse Takeout` / `Movies/Glimpse Takeout` with zero manual picking.
     */
    suspend fun importGoogleTakeoutZip(zipUri: Uri): TakeoutImportSummary = withContext(Dispatchers.IO) {
        var imported = 0
        var skipped = 0
        val resolver = appContext.contentResolver
        try {
            resolver.openInputStream(zipUri)?.use { rawIn ->
                java.util.zip.ZipInputStream(rawIn.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val cleanName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                            val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val mime = when (ext) {
                                "jpg", "jpeg" -> "image/jpeg"
                                "png" -> "image/png"
                                "webp" -> "image/webp"
                                "heic" -> "image/heic"
                                "mp4" -> "video/mp4"
                                "mov" -> "video/quicktime"
                                "mkv" -> "video/x-matroska"
                                else -> null
                            }
                            if (mime != null && !cleanName.startsWith(".")) {
                                val isVid = mime.startsWith("video/")
                                val collection = if (isVid) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                                    } else {
                                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                    }
                                } else {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                                    } else {
                                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                    }
                                }
                                val rootDir = if (isVid) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                                val values = ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        put(MediaStore.MediaColumns.RELATIVE_PATH, "$rootDir/Glimpse Takeout")
                                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                                    }
                                }
                                val outUri = resolver.insert(collection, values)
                                if (outUri != null) {
                                    resolver.openOutputStream(outUri)?.use { out ->
                                        zis.copyTo(out)
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                                        resolver.update(outUri, done, null, null)
                                    }
                                    imported++
                                } else {
                                    skipped++
                                }
                            } else {
                                skipped++
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (_: Throwable) {}
        TakeoutImportSummary(importedCount = imported, skippedCount = skipped)
    }

    /**
     * Automatically refreshes Google Photos `baseUrl` links older than 55 minutes (`BASE_URL_TTL_MS`).
     */
    suspend fun refreshExpiredBaseUrls(ownerSubId: String): Int = withContext(Dispatchers.IO) {
        val staleCutoff = System.currentTimeMillis() - BASE_URL_TTL_MS
        val staleItems = cloudMediaDao.getStaleBaseUrlItems(ownerSubId, staleCutoff)
        if (staleItems.isEmpty()) return@withContext 0
        val token = accountManager.getValidAccessToken(ownerSubId) ?: return@withContext 0

        var refreshed = 0
        for (item in staleItems) {
            if (item.sessionId.isBlank() ||
                item.sessionId == "drive_api" ||
                item.sessionId == "takeout_import" ||
                item.sessionId == "backblaze_b2"
            ) continue
            val isLibrary = item.sessionId == "library_api"
            val refreshEndpoint = if (isLibrary) {
                "https://photoslibrary.googleapis.com/v1/mediaItems/${Uri.encode(item.mediaItemId)}"
            } else {
                "https://photospicker.googleapis.com/v1/mediaItems/${Uri.encode(item.mediaItemId)}?sessionId=${Uri.encode(item.sessionId)}"
            }
            val req = Request.Builder()
                .url(refreshEndpoint)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    val json = JSONObject(body)
                    val freshUrl = if (isLibrary) {
                        json.optString("baseUrl").takeIf { it.isNotBlank() }
                    } else {
                        json.optJSONObject("mediaFile")?.optString("baseUrl")
                    }
                    if (!freshUrl.isNullOrBlank()) {
                        cloudMediaDao.updateCachedBaseUrl(ownerSubId, item.mediaItemId, freshUrl)
                        refreshed++
                    }
                }
            } catch (_: Throwable) {}
        }
        refreshed
    }

    suspend fun resolveCloudVideoStream(
        cloudMediaId: Long,
        ownerSubId: String,
        currentUri: Uri,
        forceRefresh: Boolean = false
    ): CloudVideoStreamResolution = withContext(Dispatchers.IO) {
        val media = (if (cloudMediaId > 0L) cloudMediaDao.getMediaById(ownerSubId, cloudMediaId) else null)
            ?: cloudMediaDao.getActiveMediaForAccount(ownerSubId).find {
                it.fullResolutionUrl() == currentUri.toString() || it.cachedBaseUrl == currentUri.toString()
            }

        val token = accountManager.getValidAccessToken(ownerSubId, forceRefresh = forceRefresh)
        if (media == null) {
            return@withContext CloudVideoStreamResolution(currentUri, token, refreshedUrl = false)
        }
        if (media.sessionId == "takeout_import" ||
            media.cachedBaseUrl.startsWith("content://") ||
            media.cachedBaseUrl.startsWith("file://")
        ) {
            return@withContext CloudVideoStreamResolution(Uri.parse(media.cachedBaseUrl), null, refreshedUrl = false)
        }
        if (media.sessionId == "drive_api") {
            return@withContext CloudVideoStreamResolution(
                Uri.parse(media.fullResolutionUrl()),
                token,
                refreshedUrl = false
            )
        }

        val ageMs = System.currentTimeMillis() - media.baseUrlFetchedAt
        val needsBaseUrlRefresh = forceRefresh || ageMs >= PROACTIVE_VIDEO_BASE_URL_REFRESH_MS
        val requestedUrl = currentUri.toString()
        if (needsBaseUrlRefresh) {
            val freshBaseUrl = refreshSingleMediaUrl(media, forceTokenRefresh = forceRefresh)
            if (!freshBaseUrl.isNullOrBlank()) {
                val updated = cloudMediaDao.getMediaById(ownerSubId, media.id)
                val baseResolved = updated?.fullResolutionUrl() ?: buildVideoStreamUrl(freshBaseUrl, media.isVideo)
                val targetUri = Uri.parse(
                    com.example.photo.engine.player.VideoQualityController.preserveRequestedQualityTag(
                        refreshedDvUrl = baseResolved,
                        requestedUrl = requestedUrl
                    )
                )
                val refreshedToken = accountManager.getValidAccessToken(ownerSubId) ?: token
                return@withContext CloudVideoStreamResolution(targetUri, refreshedToken, refreshedUrl = true)
            }
        }
        val resolvedWithQuality = com.example.photo.engine.player.VideoQualityController.preserveRequestedQualityTag(
            refreshedDvUrl = media.fullResolutionUrl(),
            requestedUrl = requestedUrl
        )
        CloudVideoStreamResolution(Uri.parse(resolvedWithQuality), token, refreshedUrl = false)
    }

    suspend fun refreshSingleMediaUrl(
        media: CloudMediaEntity,
        forceTokenRefresh: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        if (media.sessionId.isBlank() || media.sessionId == "drive_api" || media.sessionId == "takeout_import") {
            return@withContext media.cachedBaseUrl
        }
        var token = accountManager.getValidAccessToken(media.ownerSubId, forceRefresh = forceTokenRefresh)
            ?: return@withContext null

        val isLibrary = media.sessionId == "library_api"
        if (isLibrary) {
            val endpoint = "https://photoslibrary.googleapis.com/v1/mediaItems/${Uri.encode(media.mediaItemId)}"
            return@withContext fetchLibraryItemBaseUrlWithRetry(
                ownerSubId = media.ownerSubId,
                mediaItemId = media.mediaItemId,
                endpoint = endpoint,
                initialToken = token
            )
        }

        // Google Photos Picker API refreshes baseUrls via `GET /v1/mediaItems?sessionId=...`
        val pickerFound = refreshPickerSessionAndFindItem(
            ownerSubId = media.ownerSubId,
            sessionId = media.sessionId,
            targetMediaItemId = media.mediaItemId,
            initialToken = token
        )
        if (!pickerFound.isNullOrBlank()) return@withContext pickerFound

        // Fallback to Library API single-item endpoint in case item is accessible there
        token = accountManager.getValidAccessToken(media.ownerSubId) ?: token
        val libraryEndpoint = "https://photoslibrary.googleapis.com/v1/mediaItems/${Uri.encode(media.mediaItemId)}"
        fetchLibraryItemBaseUrlWithRetry(
            ownerSubId = media.ownerSubId,
            mediaItemId = media.mediaItemId,
            endpoint = libraryEndpoint,
            initialToken = token
        )
    }

    private suspend fun fetchLibraryItemBaseUrlWithRetry(
        ownerSubId: String,
        mediaItemId: String,
        endpoint: String,
        initialToken: String
    ): String? {
        var token = initialToken
        repeat(2) { attempt ->
            val req = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if ((resp.code == 401 || resp.code == 403) && attempt == 0) {
                        val nextToken = accountManager.clearAndRefreshAccessToken(ownerSubId)
                        if (!nextToken.isNullOrBlank()) {
                            token = nextToken
                            return@use
                        }
                        return null
                    }
                    if (!resp.isSuccessful) return null
                    val body = resp.body?.string() ?: return null
                    val freshUrl = JSONObject(body).optString("baseUrl").takeIf { it.isNotBlank() }
                    if (!freshUrl.isNullOrBlank()) {
                        cloudMediaDao.updateCachedBaseUrl(ownerSubId, mediaItemId, freshUrl)
                    }
                    return freshUrl
                }
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private suspend fun refreshPickerSessionAndFindItem(
        ownerSubId: String,
        sessionId: String,
        targetMediaItemId: String,
        initialToken: String
    ): String? {
        var token = initialToken
        var pageToken: String? = null
        var matchedBaseUrl: String? = null
        var retriedAuth = false

        do {
            val urlBuilder = StringBuilder("https://photospicker.googleapis.com/v1/mediaItems?sessionId=")
                .append(Uri.encode(sessionId))
                .append("&pageSize=100")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.append("&pageToken=").append(Uri.encode(pageToken))
            }
            val req = Request.Builder()
                .url(urlBuilder.toString())
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            var retrySamePage = false
            val pageJson = try {
                httpClient.newCall(req).execute().use { resp ->
                    if ((resp.code == 401 || resp.code == 403) && !retriedAuth) {
                        retriedAuth = true
                        val nextToken = accountManager.clearAndRefreshAccessToken(ownerSubId)
                        if (!nextToken.isNullOrBlank()) {
                            token = nextToken
                            retrySamePage = true
                        }
                        null
                    } else if (!resp.isSuccessful) {
                        null
                    } else {
                        resp.body?.string()?.let { JSONObject(it) }
                    }
                }
            } catch (_: Throwable) {
                null
            }
            if (retrySamePage) continue
            if (pageJson == null) break

            val arr = pageJson.optJSONArray("mediaItems")
            if (arr != null) {
                val nowMs = System.currentTimeMillis()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val freshUrl = obj.optJSONObject("mediaFile")?.optString("baseUrl").orEmpty()
                    if (id.isNotBlank() && freshUrl.isNotBlank()) {
                        cloudMediaDao.updateCachedBaseUrl(ownerSubId, id, freshUrl, nowMs)
                        if (id == targetMediaItemId) {
                            matchedBaseUrl = freshUrl
                        }
                    }
                }
            }
            pageToken = pageJson.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)

        return matchedBaseUrl
    }

    suspend fun prepareShareTempFile(media: CloudMediaEntity): java.io.File? = withContext(Dispatchers.IO) {
        if (media.cachedBaseUrl.startsWith("content://") || media.cachedBaseUrl.startsWith("file://")) {
            return@withContext null
        }
        val token = accountManager.getValidAccessToken(media.ownerSubId)
        val shareDir = java.io.File(appContext.cacheDir, "cloud_share").apply { if (!exists()) mkdirs() }
        val ext = media.filename.substringAfterLast('.', if (media.isVideo) "mp4" else "jpg")
        val outFile = java.io.File(shareDir, "share_${media.id}.$ext")
        val req = Request.Builder()
            .url(media.viewerStreamUrl(2048))
            .apply { if (!token.isNullOrBlank()) addHeader("Authorization", "Bearer $token") }
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val stream = resp.body?.byteStream() ?: return@use null
                java.io.FileOutputStream(outFile).use { out -> stream.copyTo(out) }
                outFile
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Downloads up to 10 selected cloud items into `Pictures/Glimpse Cloud/<gmail>/`
     * (or `Movies/Glimpse Cloud/<gmail>/` for videos) via `MediaStore`.
     */
    suspend fun downloadCloudMediaToDevice(
        ownerSubId: String,
        accountEmail: String,
        items: List<CloudMediaEntity>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): CloudDownloadSummary = withContext(Dispatchers.IO) {
        val safeEmail = accountEmail.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
        val subFolder = "Glimpse Cloud/$safeEmail"
        val token = accountManager.getValidAccessToken(ownerSubId)
        val batch = items.take(MAX_MULTI_SELECT_LIMIT)
        var saved = 0
        var failed = 0

        batch.forEachIndexed { idx, item ->
            onProgress(idx, batch.size)
            val downloadUrl = item.fullResolutionUrl()
            val reqBuilder = Request.Builder().url(downloadUrl)
            if (!token.isNullOrBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $token")
            }
            val ok = try {
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val bodyStream = resp.body?.byteStream() ?: return@use false
                    val collection = if (item.isVideo) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        } else {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        }
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        } else {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        }
                    }
                    val rootDir = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, item.filename)
                        put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "$rootDir/$subFolder")
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }
                    val resolver = appContext.contentResolver
                    val outUri = resolver.insert(collection, values) ?: return@use false
                    resolver.openOutputStream(outUri)?.use { out ->
                        bodyStream.copyTo(out)
                    } ?: return@use false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val doneValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                        resolver.update(outUri, doneValues, null, null)
                    }
                    true
                }
            } catch (_: Throwable) {
                false
            }
            if (ok) saved++ else failed++
            onProgress(idx + 1, batch.size)
        }
        CloudDownloadSummary(savedCount = saved, failedCount = failed, targetFolder = "Pictures/$subFolder")
    }

    fun getAlbumsForAccount(ownerSubId: String): List<CloudAlbumSummary> =
        cloudMediaDao.getAlbumsForAccount(ownerSubId)

    fun getPeopleForAccount(ownerSubId: String, includeHidden: Boolean = false): List<CloudPersonCluster> =
        cloudMediaDao.getAllPeopleForAccount(ownerSubId, includeHidden)

    companion object {
        const val PICKER_SESSIONS_ENDPOINT = "https://photospicker.googleapis.com/v1/sessions"
        const val PICKER_MEDIA_ITEMS_ENDPOINT = "https://photospicker.googleapis.com/v1/mediaItems"
        const val PROACTIVE_VIDEO_BASE_URL_REFRESH_MS = 45L * 60L * 1000L
        const val BASE_URL_TTL_MS = 55L * 60L * 1000L
        const val MAX_MULTI_SELECT_LIMIT = 10

        internal fun urlEncodeUtf8(raw: String): String =
            runCatching { URLEncoder.encode(raw, "UTF-8") }.getOrDefault(raw)

        internal fun isValidHttpsPickerUri(raw: String?): Boolean {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return false
            return try {
                val parsed = URI(clean)
                parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
            } catch (_: Throwable) {
                false
            }
        }

        internal fun buildPickerLaunchUriString(pickerUri: String?): String? {
            if (!isValidHttpsPickerUri(pickerUri)) return null
            val trimmed = pickerUri!!.trim().trimEnd('/')
            return if (trimmed.endsWith("/autoclose", ignoreCase = true)) {
                trimmed
            } else {
                "$trimmed/autoclose"
            }
        }

        internal fun buildPickerMediaItemsUrl(
            sessionId: String,
            pageToken: String? = null,
            pageSize: Int = 100
        ): String {
            val safeSize = pageSize.coerceIn(1, 100)
            return buildString {
                append(PICKER_MEDIA_ITEMS_ENDPOINT)
                append("?sessionId=").append(urlEncodeUtf8(sessionId.trim()))
                append("&pageSize=").append(safeSize)
                if (!pageToken.isNullOrBlank()) {
                    append("&pageToken=").append(urlEncodeUtf8(pageToken.trim()))
                }
            }
        }

        internal fun classifyHttpSyncFailure(httpCode: Int): CloudHttpFailureKind = when (httpCode) {
            in 200..299 -> CloudHttpFailureKind.NONE
            401 -> CloudHttpFailureKind.AUTH_EXPIRED
            403 -> CloudHttpFailureKind.PERMISSION_DENIED
            else -> CloudHttpFailureKind.TRANSIENT_ERROR
        }

        internal fun parseJsonObjectSafe(raw: String?): JSONObject? {
            if (raw.isNullOrBlank()) return null
            return try {
                JSONObject(raw)
            } catch (_: Throwable) {
                null
            }
        }

        internal fun JSONObject.safeOptString(key: String): String {
            if (!has(key) || isNull(key)) return ""
            return optString(key, "").trim()
        }

        internal fun parsePickerSessionJson(rawBody: String?): PickerSessionInfo? {
            val json = parseJsonObjectSafe(rawBody) ?: return null
            val id = json.safeOptString("id")
            val uri = json.safeOptString("pickerUri")
            if (id.isBlank() || !isValidHttpsPickerUri(uri)) return null
            val pollConfig = json.optJSONObject("pollingConfig")
            val pollSec = parseDurationSeconds(pollConfig?.safeOptString("pollInterval")) ?: 2.0
            return PickerSessionInfo(
                sessionId = id,
                pickerUri = uri,
                pollingIntervalMs = (pollSec * 1000.0).toLong().coerceIn(1500L, 6000L)
            )
        }

        internal fun parsePickerMediaItemsJson(
            rawBody: String?,
            ownerSubId: String,
            sessionId: String,
            fetchedAt: Long,
            albumLabel: String? = null
        ): Pair<List<CloudMediaEntity>, String?> {
            val pageJson = parseJsonObjectSafe(rawBody) ?: return emptyList<CloudMediaEntity>() to null
            val arr = pageJson.optJSONArray("mediaItems")
            val collected = ArrayList<CloudMediaEntity>(arr?.length() ?: 0)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val itemId = obj.safeOptString("id")
                    val mediaFile = obj.optJSONObject("mediaFile") ?: continue
                    val baseUrl = mediaFile.safeOptString("baseUrl")
                    if (itemId.isBlank() || baseUrl.isBlank()) continue
                    val mimeType = mediaFile.safeOptString("mimeType").ifBlank { "image/jpeg" }
                    val filename = mediaFile.safeOptString("filename").ifBlank {
                        if (mimeType.startsWith("video/", ignoreCase = true)) "VID_$itemId.mp4" else "IMG_$itemId.jpg"
                    }
                    val meta = mediaFile.optJSONObject("mediaFileMetadata")
                    val width = meta?.optInt("width", 0) ?: 0
                    val height = meta?.optInt("height", 0) ?: 0
                    val createMs = parseIsoTimestampMs(obj.safeOptString("createTime")) ?: fetchedAt
                    collected += CloudMediaEntity(
                        ownerSubId = ownerSubId,
                        mediaItemId = itemId,
                        sessionId = sessionId,
                        mimeType = mimeType,
                        filename = filename,
                        createTimeMs = createMs,
                        width = width,
                        height = height,
                        cachedBaseUrl = baseUrl,
                        baseUrlFetchedAt = fetchedAt,
                        albumName = albumLabel?.takeIf { it.isNotBlank() } ?: "Google Photos Picker",
                        isScreenshot = filename.lowercase(Locale.ROOT).contains("screenshot")
                    )
                }
            }
            val nextToken = pageJson.safeOptString("nextPageToken").takeIf { it.isNotBlank() }
            return collected to nextToken
        }

        internal fun buildVideoStreamUrl(baseUrl: String, isVideo: Boolean): String {
            val trimmed = baseUrl.trimEnd('/')
            return if (isVideo) {
                if (trimmed.contains("=dv")) trimmed else "$trimmed=dv"
            } else {
                if (trimmed.contains("=d")) trimmed else "$trimmed=d"
            }
        }

        internal fun parseIsoTimestampMs(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
            for (pattern in patterns) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    sdf.parse(raw)?.time?.let { return it }
                } catch (_: Throwable) {}
            }
            return null
        }

        private fun parseDurationSeconds(raw: String?): Double? {
            if (raw.isNullOrBlank()) return null
            return raw.trim().removeSuffix("s").toDoubleOrNull()
        }

        internal fun parseLibraryAlbumsJson(json: JSONObject): List<Pair<String, String>> {
            val arr = json.optJSONArray("albums") ?: return emptyList()
            val list = ArrayList<Pair<String, String>>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.safeOptString("id")
                val title = obj.safeOptString("title").ifBlank { "Google Photos Album" }
                if (id.isNotBlank()) list += id to title
            }
            return list
        }

        internal fun parseLibraryMediaItemsJson(
            json: JSONObject,
            ownerSubId: String,
            fetchedAt: Long,
            albumLabel: String
        ): List<CloudMediaEntity> {
            val arr = json.optJSONArray("mediaItems") ?: return emptyList()
            val list = ArrayList<CloudMediaEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.safeOptString("id")
                val baseUrl = obj.safeOptString("baseUrl")
                if (id.isBlank() || baseUrl.isBlank()) continue
                val mimeType = obj.safeOptString("mimeType").ifBlank { "image/jpeg" }
                val filename = obj.safeOptString("filename").ifBlank {
                    if (mimeType.startsWith("video/", ignoreCase = true)) "VID_$id.mp4" else "IMG_$id.jpg"
                }
                val meta = obj.optJSONObject("mediaMetadata")
                val width = meta?.optInt("width", 0) ?: 0
                val height = meta?.optInt("height", 0) ?: 0
                val createMs = parseIsoTimestampMs(meta?.safeOptString("creationTime")) ?: fetchedAt
                list += CloudMediaEntity(
                    ownerSubId = ownerSubId,
                    mediaItemId = id,
                    sessionId = "library_api",
                    mimeType = mimeType,
                    filename = filename,
                    createTimeMs = createMs,
                    width = width,
                    height = height,
                    cachedBaseUrl = baseUrl,
                    baseUrlFetchedAt = fetchedAt,
                    albumName = albumLabel,
                    isScreenshot = filename.lowercase(Locale.ROOT).contains("screenshot")
                )
            }
            return list
        }

        internal fun parseDriveFilesJson(
            json: JSONObject,
            ownerSubId: String,
            fetchedAt: Long,
            folderNamesById: Map<String, String> = emptyMap()
        ): List<CloudMediaEntity> {
            val arr = json.optJSONArray("files") ?: return emptyList()
            val list = ArrayList<CloudMediaEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileId = obj.safeOptString("id")
                if (fileId.isBlank()) continue
                val mimeType = obj.safeOptString("mimeType").ifBlank { "image/jpeg" }
                val filename = obj.safeOptString("name").ifBlank { "DRIVE_$fileId" }
                val imgMeta = obj.optJSONObject("imageMediaMetadata")
                val vidMeta = obj.optJSONObject("videoMediaMetadata")
                val width = imgMeta?.optInt("width", 0)?.takeIf { it > 0 } ?: (vidMeta?.optInt("width", 0) ?: 0)
                val height = imgMeta?.optInt("height", 0)?.takeIf { it > 0 } ?: (vidMeta?.optInt("height", 0) ?: 0)
                val durationMs = vidMeta?.optLong("durationMillis", 0L) ?: 0L
                val createMs = parseIsoTimestampMs(obj.safeOptString("createdTime"))
                    ?: parseIsoTimestampMs(obj.safeOptString("modifiedTime"))
                    ?: fetchedAt
                val parentsArr = obj.optJSONArray("parents")
                val firstParentId = if (parentsArr != null && !parentsArr.isNull(0)) {
                    parentsArr.optString(0, "").trim().takeIf { it.isNotBlank() }
                } else null
                val resolvedAlbumName = firstParentId?.let { folderNamesById[it] }?.takeIf { it.isNotBlank() }
                    ?: "Google Drive"
                val thumbOrMedia = obj.safeOptString("thumbnailLink").takeIf { it.isNotBlank() }
                    ?: "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
                list += CloudMediaEntity(
                    ownerSubId = ownerSubId,
                    mediaItemId = "drive_$fileId",
                    sessionId = "drive_api",
                    mimeType = mimeType,
                    filename = filename,
                    createTimeMs = createMs,
                    width = width,
                    height = height,
                    durationMs = durationMs,
                    cachedBaseUrl = thumbOrMedia,
                    baseUrlFetchedAt = fetchedAt,
                    albumName = resolvedAlbumName,
                    isScreenshot = filename.lowercase(Locale.ROOT).contains("screenshot")
                )
            }
            return list
        }
    }
}
