package com.example.photo.engine.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkAssetName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String? = null,
    val isPreRelease: Boolean = false
)

data class UpdateCheckResult(
    val currentVersion: String,
    val release: GitHubReleaseInfo?,
    val hasUpdate: Boolean,
    val errorMessage: String? = null,
    val noPublishedReleases: Boolean = false
)

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Checking(val currentVersion: String) : UpdateUiState()
    data class UpToDate(
        val currentVersion: String,
        val release: GitHubReleaseInfo? = null,
        val noPublishedReleases: Boolean = false
    ) : UpdateUiState()
    data class UpdateAvailable(
        val currentVersion: String,
        val release: GitHubReleaseInfo
    ) : UpdateUiState()
    data class Downloading(
        val currentVersion: String,
        val release: GitHubReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long = 0L
    ) : UpdateUiState()
    data class ReadyToInstall(
        val currentVersion: String,
        val release: GitHubReleaseInfo,
        val apkFile: File,
        val needsInstallPermission: Boolean = false
    ) : UpdateUiState()
    data class Error(
        val currentVersion: String,
        val message: String,
        val release: GitHubReleaseInfo? = null
    ) : UpdateUiState()
}

/**
 * Handles checking GitHub Releases API for newer versions, parsing APK assets,
 * downloading APKs to external app downloads storage with progress, and triggering PackageInstaller.
 */
object GitHubUpdateManager {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5

    fun stripVersionPrefix(rawVersion: String): String {
        return rawVersion.trim().removePrefix("v").removePrefix("V").trim()
    }

    /**
     * Compares two semantic version strings (e.g., "1.2.0" vs "1.0", or "1.2.0-rc1" vs "1.2.0").
     * Returns > 0 if [latest] is newer than [current], 0 if equal, < 0 if older.
     */
    fun compareSemanticVersions(latest: String, current: String): Int {
        val cleanLatest = stripVersionPrefix(latest)
        val cleanCurrent = stripVersionPrefix(current)
        if (cleanLatest.isBlank() || cleanCurrent.isBlank()) {
            return cleanLatest.compareTo(cleanCurrent)
        }

        val (latestCore, latestPre) = splitVersionAndPreRelease(cleanLatest)
        val (currentCore, currentPre) = splitVersionAndPreRelease(cleanCurrent)

        val maxLen = maxOf(latestCore.size, currentCore.size, 3)
        for (i in 0 until maxLen) {
            val l = latestCore.getOrElse(i) { 0 }
            val c = currentCore.getOrElse(i) { 0 }
            if (l != c) return l.compareTo(c)
        }

        // Stable release beats pre-release with the same numeric core
        return when {
            latestPre == null && currentPre == null -> 0
            latestPre == null -> 1
            currentPre == null -> -1
            else -> latestPre.compareTo(currentPre, ignoreCase = true)
        }
    }

    private fun splitVersionAndPreRelease(version: String): Pair<List<Int>, String?> {
        val withoutBuildMeta = version.substringBefore('+')
        val dashIdx = withoutBuildMeta.indexOf('-')
        val corePart = if (dashIdx >= 0) withoutBuildMeta.substring(0, dashIdx) else withoutBuildMeta
        val prePart = if (dashIdx >= 0) withoutBuildMeta.substring(dashIdx + 1).ifBlank { null } else null
        val numericSegments = corePart.split('.').map { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        return numericSegments to prePart
    }

    /**
     * Parses a GitHub Releases API JSON payload and locates the first `.apk` asset.
     */
    fun parseReleaseJson(jsonString: String): GitHubReleaseInfo? {
        if (jsonString.isBlank()) return null
        val json = JSONObject(jsonString)
        return parseReleaseObject(json)
    }

    fun parseFirstEligibleReleaseFromList(
        jsonArrayString: String,
        includePreRelease: Boolean
    ): GitHubReleaseInfo? {
        if (jsonArrayString.isBlank()) return null
        val arr = JSONArray(jsonArrayString)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val isPre = obj.optBoolean("prerelease", false)
            if (!includePreRelease && isPre) continue
            val parsed = parseReleaseObject(obj)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseReleaseObject(json: JSONObject): GitHubReleaseInfo? {
        if (json.optBoolean("draft", false)) return null

        val rawTag = json.optString("tag_name", "").trim()
        if (rawTag.isBlank()) return null
        val cleanVersion = stripVersionPrefix(rawTag)

        val releaseName = json.optString("name", "").trim().ifBlank { "v$cleanVersion" }
        val rawBody = json.optString("body", "").trim()
        val releaseNotes = if (rawBody.isBlank()) {
            "Performance improvements and bug fixes."
        } else {
            rawBody
        }
        val htmlUrl = json.optString("html_url", UpdateConfig.RELEASES_PAGE_URL)
        val publishedAt = json.optString("published_at", "").ifBlank { null }
        val isPreRelease = json.optBoolean("prerelease", false)

        var apkUrl = ""
        var apkName = UpdateConfig.UPDATE_APK_FILENAME
        var apkSize = 0L

        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    apkUrl = downloadUrl
                    apkName = name
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }

        return GitHubReleaseInfo(
            tagName = rawTag,
            versionName = cleanVersion,
            releaseName = releaseName,
            releaseNotes = releaseNotes,
            apkDownloadUrl = apkUrl,
            apkAssetName = apkName,
            apkSizeBytes = apkSize,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            isPreRelease = isPreRelease
        )
    }

    suspend fun checkLatestRelease(
        currentVersion: String = UpdateConfig.currentVersionName,
        apiUrl: String = UpdateConfig.LATEST_RELEASE_API_URL,
        includePreRelease: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val targetUrl = if (includePreRelease && apiUrl == UpdateConfig.LATEST_RELEASE_API_URL) {
            UpdateConfig.ALL_RELEASES_API_URL
        } else {
            apiUrl
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Glimpse-Android-Updater")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult(
                    currentVersion = stripVersionPrefix(currentVersion),
                    release = null,
                    hasUpdate = false,
                    errorMessage = null,
                    noPublishedReleases = true
                )
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult(
                    currentVersion = stripVersionPrefix(currentVersion),
                    release = null,
                    hasUpdate = false,
                    errorMessage = "GitHub returned HTTP $code"
                )
            }

            val responseBody = conn.inputStream.bufferedReader().use { it.readText() }
            val trimmed = responseBody.trim()
            val release = if (trimmed.startsWith("[")) {
                parseFirstEligibleReleaseFromList(trimmed, includePreRelease = includePreRelease)
                    ?: return@withContext UpdateCheckResult(
                        currentVersion = stripVersionPrefix(currentVersion),
                        release = null,
                        hasUpdate = false,
                        errorMessage = null,
                        noPublishedReleases = true
                    )
            } else {
                parseReleaseJson(trimmed)
                    ?: return@withContext UpdateCheckResult(
                        currentVersion = stripVersionPrefix(currentVersion),
                        release = null,
                        hasUpdate = false,
                        errorMessage = null,
                        noPublishedReleases = true
                    )
            }

            val hasUpdate = compareSemanticVersions(release.versionName, currentVersion) > 0 &&
                release.apkDownloadUrl.isNotBlank()

            UpdateCheckResult(
                currentVersion = stripVersionPrefix(currentVersion),
                release = release,
                hasUpdate = hasUpdate,
                errorMessage = if (compareSemanticVersions(release.versionName, currentVersion) > 0 && release.apkDownloadUrl.isBlank()) {
                    "Release v${release.versionName} does not contain an APK asset yet."
                } else null
            )
        } catch (e: Exception) {
            UpdateCheckResult(
                currentVersion = stripVersionPrefix(currentVersion),
                release = null,
                hasUpdate = false,
                errorMessage = e.localizedMessage ?: "Unable to reach GitHub Releases."
            )
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads").apply { mkdirs() }
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        val targetFile = File(downloadsDir, UpdateConfig.UPDATE_APK_FILENAME)
        val tempFile = File(downloadsDir, "${UpdateConfig.UPDATE_APK_FILENAME}.part")
        if (tempFile.exists()) tempFile.delete()

        val connection = openConnectionFollowingRedirects(release.apkDownloadUrl)
        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("APK download failed with HTTP $responseCode")
            }

            val headerLength = connection.contentLengthLong
            val totalBytes = if (headerLength > 0L) headerLength else release.apkSizeBytes

            var downloaded = 0L
            var lastReportedPercent = -1
            var lastSpeedWindowMs = System.currentTimeMillis()
            var lastSpeedWindowBytes = 0L
            var currentSpeedBytesPerSec = 0L
            onProgress(0, 0L, totalBytes, 0L)

            BufferedInputStream(connection.inputStream, 8192).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val nowMs = System.currentTimeMillis()
                        val elapsedMs = nowMs - lastSpeedWindowMs
                        if (elapsedMs >= 300L) {
                            val deltaBytes = (downloaded - lastSpeedWindowBytes).coerceAtLeast(0L)
                            currentSpeedBytesPerSec = (deltaBytes * 1000L) / elapsedMs.coerceAtLeast(1L)
                            lastSpeedWindowMs = nowMs
                            lastSpeedWindowBytes = downloaded
                        }
                        val percent = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (percent != lastReportedPercent || downloaded == totalBytes) {
                            lastReportedPercent = percent
                            onProgress(percent, downloaded, totalBytes, currentSpeedBytesPerSec)
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(100, downloaded, if (totalBytes > 0L) totalBytes else downloaded, currentSpeedBytesPerSec)
            targetFile
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "Glimpse-Android-Updater")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK")
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun createInstallApkIntent(context: Context, apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun formatSizeMb(sizeBytes: Long): String {
        if (sizeBytes <= 0L) return "Unknown size"
        val mb = sizeBytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
