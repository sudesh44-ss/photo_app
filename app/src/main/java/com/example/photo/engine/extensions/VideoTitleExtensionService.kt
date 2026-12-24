package com.example.photo.engine.extensions

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Offline-first video title resolver backed by installed `VIDEO_TITLE` extension packs.
 * - Makes **zero network calls** when no `VIDEO_TITLE` pack is installed and enabled.
 * - Persists resolved titles locally keyed by `extensionId + mediaUri + fileName`.
 * - Fails silently (`null`) on offline / timeout / 404 / parse errors.
 */
object VideoTitleExtensionService {

    private const val TAG = "VideoTitleExt"
    private const val CACHE_PREFS = "glimpse_video_title_cache_prefs"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000

    private fun cacheKey(extensionId: String, mediaUri: String, fileName: String): String =
        "${extensionId}::${mediaUri}::${fileName}"

    suspend fun resolveTitle(
        context: Context,
        mediaUri: String,
        fileName: String
    ): String? = withContext(Dispatchers.IO) {
        val packManager = ExtensionPackManager.getInstance(context)
        val installedCount = packManager.getInstalledExtensions().size
        val activePack = packManager.getActiveVideoTitlePack()
        if (activePack == null) {
            Log.d(TAG, "No enabled VIDEO_TITLE pack (installed=$installedCount); skipping network")
            return@withContext null
        }

        val prefs = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val key = cacheKey(activePack.id, mediaUri, fileName)
        prefs.getString(key, null)?.takeIf { it.isNotBlank() }?.let { cached ->
            Log.d(TAG, "Cache hit for raw='$fileName' -> '$cached'")
            return@withContext cached
        }

        val config = packManager.readVideoTitleConfig(activePack) ?: return@withContext null
        val candidates = buildQueryCandidates(fileName, config.filenameCleanRegex)
        if (candidates.isEmpty()) return@withContext null

        var fetchedTitle: String? = null
        for (query in candidates) {
            val endpoint = config.searchUrl.replace("{query}", Uri.encode(query))
            val result = runCatching {
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        Log.d(TAG, "raw='$fileName' query='$query' url='$endpoint' http=$code")
                        return@runCatching null
                    }
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = extractJsonString(body, config.titleJsonPath)
                    Log.d(TAG, "raw='$fileName' query='$query' url='$endpoint' http=$code parsed='$parsed'")
                    parsed
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

            if (result != null) {
                fetchedTitle = result
                break
            }
        }

        if (fetchedTitle != null) {
            prefs.edit().putString(key, fetchedTitle).apply()
            return@withContext fetchedTitle
        }

        // Fallback to clean local display title when TVMaze misses (e.g., YouTube series)
        val localCleaned = formatCleanLocalTitle(fileName)
        Log.d(TAG, "TVMaze miss for raw='$fileName'; using local cleaned='$localCleaned'")
        localCleaned
    }

    internal fun formatCleanLocalTitle(rawFileName: String): String? {
        val withoutExt = rawFileName.substringBeforeLast('.', rawFileName)
        val cleaned = withoutExt
            .substringBefore('|')
            .substringBefore('｜') // fullwidth pipe used by YTDLnis
            .replace(Regex("\\[[^\\]]*]"), " ")
            .replace(Regex("(?i)\\b(?:480p|720p|1080p|1440p|2160p|4k|8k|hdr|hdr10|hevc|x264|x265|av1|vp9|bluray|webrip|web-dl|hdrip)\\b"), " ")
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('：', ':')
            .replace(Regex("\\s*:\\s*"), " : ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd(':', '-', ' ')
        return cleaned.takeIf { it.isNotBlank() && it != withoutExt.trim() } ?: cleaned.takeIf { it.isNotBlank() }
    }

    internal fun buildQueryCandidates(rawFileName: String, regexPattern: String): List<String> {
        val base = cleanFilenameQuery(rawFileName, regexPattern)
        if (base.isBlank()) return emptyList()
        val results = linkedSetOf(base)

        val beforeChapterOrColon = rawFileName
            .substringBeforeLast('.', rawFileName)
            .replace(Regex("(?i)\\b(?:chapter|part|ep|episode|vol|volume)\\s*\\d+.*$"), "")
            .substringBefore(':')
            .substringBefore('|')
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

        if (beforeChapterOrColon.isNotBlank()) {
            results.add(beforeChapterOrColon)
            val words = beforeChapterOrColon.split(' ').filter { it.length >= 2 }
            if (words.size >= 2) {
                results.add(words.takeLast(2).joinToString(" "))
                results.add(words.last())
            }
        }
        return results.toList()
    }

    fun clearCacheForExtension(context: Context, extensionId: String) {
        val prefs = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val prefix = "${extensionId}::"
        val editor = prefs.edit()
        var removed = false
        prefs.all.keys.forEach { key ->
            if (key.startsWith(prefix)) {
                editor.remove(key)
                removed = true
            }
        }
        if (removed) {
            editor.apply()
        }
    }

    internal fun cleanFilenameQuery(rawFileName: String, regexPattern: String): String {
        val withoutExt = rawFileName.substringBeforeLast('.', rawFileName)
        val extracted = if (regexPattern.isNotBlank()) {
            runCatching {
                val match = Regex(regexPattern, RegexOption.IGNORE_CASE).find(withoutExt)
                match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: withoutExt
            }.getOrDefault(withoutExt)
        } else {
            withoutExt
        }
        return extracted
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractJsonString(jsonBody: String, jsonPath: String): String? {
        return runCatching {
            val parts = jsonPath.split('.').filter { it.isNotBlank() }
            if (parts.isEmpty()) return null
            var current: Any = JSONObject(jsonBody)
            for (i in 0 until parts.lastIndex) {
                current = (current as? JSONObject)?.opt(parts[i]) ?: return null
            }
            (current as? JSONObject)?.optString(parts.last())?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
