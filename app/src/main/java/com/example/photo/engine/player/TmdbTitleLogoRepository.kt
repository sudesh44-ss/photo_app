package com.example.photo.engine.player

import android.content.Context
import com.example.photo.BuildConfig
import com.example.photo.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class TmdbSeriesLookupOutcome(
    val cachedLogoFile: File? = null,
    val remoteRating: Float? = null,
    val releaseYear: Int? = null,
    val genresLabel: String? = null,
    val synopsis: String? = null,
    val episodeTitleOverride: String? = null,
    val hitCache: Boolean = false,
    val skippedByQuotaOrNegativeCache: Boolean = false
)

/**
 * Quota-Guarded Built-In TMDB ClearLogo Repository:
 * - Series-keyed disk cache (`cacheDir/title_logos/{normalizedSeriesKey}.png` + `.json`)
 *   so every episode in a series shares 1 lookup offline with zero duplicate calls.
 * - 7-day negative cache (`{normalizedSeriesKey}.notfound`) for unmatched titles.
 * - Strict 16 unique lookups/day ceiling (`tmdb_quota_date` / `tmdb_quota_used`).
 */
object TmdbTitleLogoRepository {

    const val LOGO_CACHE_SUBDIR = "title_logos"
    const val DAILY_QUOTA_LIMIT = 16
    const val NEGATIVE_CACHE_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L

    private const val TMDB_BASE_URL = "https://api.themoviedb.org/3"
    private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500"

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun getLogoCacheDir(context: Context): File =
        File(context.cacheDir, LOGO_CACHE_SUBDIR).apply { mkdirs() }

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

    fun resolveEffectiveToken(userOverrideToken: String?): String =
        userOverrideToken?.trim()?.takeIf { it.isNotBlank() }
            ?: BuildConfig.TMDB_READ_TOKEN.trim()

    fun isNegativeCacheValid(negativeFile: File, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!negativeFile.exists()) return false
        val stampedAt = negativeFile.readText().trim().toLongOrNull() ?: negativeFile.lastModified()
        return (nowMs - stampedAt) < NEGATIVE_CACHE_TTL_MS
    }

    fun writeNegativeCacheMarker(negativeFile: File, nowMs: Long = System.currentTimeMillis()) {
        runCatching { negativeFile.writeText(nowMs.toString()) }
    }

    fun selectBestClearLogoPath(logosArray: JSONArray?): String? {
        if (logosArray == null || logosArray.length() == 0) return null
        var bestPath: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in 0 until logosArray.length()) {
            val obj = logosArray.optJSONObject(i) ?: continue
            val path = obj.optString("file_path", "").trim()
            if (path.isBlank() || path.endsWith(".svg", ignoreCase = true)) continue
            val lang = obj.optString("iso_639_1", "")
            val langBonus = when {
                lang.equals("en", ignoreCase = true) -> 100.0
                lang.equals("hi", ignoreCase = true) -> 85.0
                lang.isBlank() || lang.equals("null", ignoreCase = true) -> 60.0
                else -> 0.0
            }
            val votes = obj.optDouble("vote_average", 0.0) * 5.0
            val widthBonus = (obj.optInt("width", 0).coerceAtMost(1000)) / 100.0
            val score = langBonus + votes + widthBonus
            if (score > bestScore) {
                bestScore = score
                bestPath = path
            }
        }
        return bestPath
    }

    suspend fun lookupOrLoadSeriesArt(
        context: Context,
        parsed: ParsedMediaTitle,
        appPrefs: AppPreferences,
        userOverrideToken: String?
    ): TmdbSeriesLookupOutcome = withContext(Dispatchers.IO) {
        val cacheDir = getLogoCacheDir(context)
        val seriesKey = parsed.normalizedSeriesKey.ifBlank { parsed.cacheSlug }
        val logoFile = File(cacheDir, "$seriesKey.png")
        val metaFile = File(cacheDir, "$seriesKey.json")
        val negativeFile = File(cacheDir, "$seriesKey.notfound")

        val existingLogo = logoFile.takeIf { it.exists() && it.length() > 128L }
        val cachedMeta = readCachedMeta(metaFile)

        // 1. Series-level offline cache hit (0ms, zero quota consumed across episodes)
        if (existingLogo != null || cachedMeta != null) {
            return@withContext TmdbSeriesLookupOutcome(
                cachedLogoFile = existingLogo,
                remoteRating = cachedMeta?.optDouble("rating", -1.0)?.toFloat()?.takeIf { it > 0f },
                releaseYear = cachedMeta?.optInt("releaseYear", 0)?.takeIf { it > 1900 } ?: parsed.releaseYear,
                genresLabel = cachedMeta?.optString("genres", "")?.takeIf { it.isNotBlank() },
                synopsis = cachedMeta?.optString("synopsis", "")?.takeIf { it.isNotBlank() },
                episodeTitleOverride = cachedMeta?.optString("episodeTitle", "")?.takeIf { it.isNotBlank() },
                hitCache = true
            )
        }

        // 2. Skip network completely for personal / camera shoots or 7-day negative cache hits
        if (!parsed.isLikelyCommercialMedia || isNegativeCacheValid(negativeFile)) {
            return@withContext TmdbSeriesLookupOutcome(skippedByQuotaOrNegativeCache = true)
        }

        // 3. Enforce strict 16 lookups/day ceiling
        val token = resolveEffectiveToken(userOverrideToken)
        if (token.isNotBlank()) {
            val today = todayDateKey()
            if (!appPrefs.tryConsumeTmdbLookupQuota(today, DAILY_QUOTA_LIMIT)) {
                return@withContext TmdbSeriesLookupOutcome(skippedByQuotaOrNegativeCache = true)
            }
            val fetched = runCatching {
                fetchFromTmdb(parsed, token, logoFile, metaFile)
            }.getOrNull()
            if (fetched != null && (fetched.cachedLogoFile != null || fetched.synopsis != null || fetched.remoteRating != null)) {
                return@withContext fetched
            }
            writeNegativeCacheMarker(negativeFile)
            return@withContext TmdbSeriesLookupOutcome()
        }

        // Keyless public fallback strictly for episodic shows (without touching TMDB quota)
        if (parsed.isEpisodic) {
            val tvMaze = runCatching { fetchFromTvMazePublic(parsed, metaFile) }.getOrNull()
            if (tvMaze != null) return@withContext tvMaze
            writeNegativeCacheMarker(negativeFile)
        }
        TmdbSeriesLookupOutcome()
    }

    private fun readCachedMeta(metaFile: File): JSONObject? {
        if (!metaFile.exists() || metaFile.length() == 0L) return null
        return runCatching { JSONObject(metaFile.readText()) }.getOrNull()
    }

    private fun fetchFromTmdb(
        parsed: ParsedMediaTitle,
        token: String,
        logoFile: File,
        metaFile: File
    ): TmdbSeriesLookupOutcome? {
        val isBearer = token.length > 40 || token.contains(".")
        val queryEnc = URLEncoder.encode(parsed.cleanTitle, "UTF-8")
        val searchUrl = buildString {
            append("$TMDB_BASE_URL/search/multi?query=$queryEnc&include_adult=false")
            if (!isBearer) append("&api_key=${URLEncoder.encode(token, "UTF-8")}")
        }
        val searchJson = httpGetJson(searchUrl, if (isBearer) token else null) ?: return null
        val results = searchJson.optJSONArray("results") ?: return null
        var bestEntry: JSONObject? = null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val mediaType = item.optString("media_type", "")
            if (mediaType != "tv" && mediaType != "movie") continue
            if (parsed.isEpisodic && mediaType == "tv") {
                bestEntry = item
                break
            }
            if (bestEntry == null) bestEntry = item
        }
        val match = bestEntry ?: return null
        val id = match.optLong("id", 0L)
        if (id <= 0L) return null
        val mediaType = match.optString("media_type", "movie")
        var rating = match.optDouble("vote_average", -1.0).toFloat().takeIf { it > 0f }
        var overview = match.optString("overview", "").trim().takeIf { it.isNotBlank() }
        var epTitle = parsed.episodeTitle
        val dateStr = match.optString("first_air_date", match.optString("release_date", ""))
        val year = dateStr.take(4).toIntOrNull() ?: parsed.releaseYear

        val imagesUrl = buildString {
            append("$TMDB_BASE_URL/$mediaType/$id/images?include_image_language=en,hi,null")
            if (!isBearer) append("&api_key=${URLEncoder.encode(token, "UTF-8")}")
        }
        val imagesJson = httpGetJson(imagesUrl, if (isBearer) token else null)
        val bestLogoPath = selectBestClearLogoPath(imagesJson?.optJSONArray("logos"))
        if (!bestLogoPath.isNullOrBlank()) {
            downloadFile("$TMDB_IMAGE_BASE$bestLogoPath", logoFile)
        }

        if (mediaType == "tv" && parsed.seasonNumber != null && parsed.episodeNumber != null) {
            val epUrl = buildString {
                append("$TMDB_BASE_URL/tv/$id/season/${parsed.seasonNumber}/episode/${parsed.episodeNumber}")
                if (!isBearer) append("?api_key=${URLEncoder.encode(token, "UTF-8")}")
            }
            httpGetJson(epUrl, if (isBearer) token else null)?.let { epJson ->
                epJson.optString("name", "").trim().takeIf { it.isNotBlank() }?.let { epTitle = it }
                epJson.optString("overview", "").trim().takeIf { it.isNotBlank() }?.let { overview = it }
                epJson.optDouble("vote_average", -1.0).toFloat().takeIf { it > 0f }?.let { rating = it }
            }
        }

        runCatching {
            val cached = JSONObject().apply {
                rating?.let { put("rating", it.toDouble()) }
                year?.let { put("releaseYear", it) }
                epTitle?.let { put("episodeTitle", it) }
                overview?.let { put("synopsis", it) }
            }
            metaFile.writeText(cached.toString())
        }

        return TmdbSeriesLookupOutcome(
            cachedLogoFile = logoFile.takeIf { it.exists() && it.length() > 128L },
            remoteRating = rating,
            releaseYear = year,
            synopsis = overview,
            episodeTitleOverride = epTitle
        )
    }

    private fun fetchFromTvMazePublic(
        parsed: ParsedMediaTitle,
        metaFile: File
    ): TmdbSeriesLookupOutcome? {
        val queryEnc = URLEncoder.encode(parsed.cleanTitle, "UTF-8")
        val showJson = httpGetJson("https://api.tvmaze.com/singlesearch/shows?q=$queryEnc", null) ?: return null
        val showId = showJson.optLong("id", 0L)
        if (showId <= 0L) return null
        val rating = showJson.optJSONObject("rating")?.optDouble("average", -1.0)?.toFloat()?.takeIf { it > 0f }
        val premieredYear = showJson.optString("premiered", "").take(4).toIntOrNull() ?: parsed.releaseYear
        val genresArr = showJson.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    genresArr.optString(i, "").trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.take(2).joinToString(" · ").takeIf { it.isNotBlank() }
        var epTitle = parsed.episodeTitle
        var synopsis = MediaTitleArtResolver.stripHtmlTags(showJson.optString("summary", ""))

        if (parsed.seasonNumber != null && parsed.episodeNumber != null) {
            val epUrl = "https://api.tvmaze.com/shows/$showId/episodebynumber?season=${parsed.seasonNumber}&number=${parsed.episodeNumber}"
            httpGetJson(epUrl, null)?.let { epJson ->
                epJson.optString("name", "").trim().takeIf { it.isNotBlank() }?.let { epTitle = it }
                val epSum = MediaTitleArtResolver.stripHtmlTags(epJson.optString("summary", ""))
                if (epSum.isNotBlank()) synopsis = epSum
            }
        }

        runCatching {
            val cached = JSONObject().apply {
                rating?.let { put("rating", it.toDouble()) }
                premieredYear?.let { put("releaseYear", it) }
                genres?.let { put("genres", it) }
                epTitle?.let { put("episodeTitle", it) }
                if (synopsis.isNotBlank()) put("synopsis", synopsis)
            }
            metaFile.writeText(cached.toString())
        }

        return TmdbSeriesLookupOutcome(
            remoteRating = rating,
            releaseYear = premieredYear,
            genresLabel = genres,
            synopsis = synopsis.takeIf { it.isNotBlank() },
            episodeTitleOverride = epTitle
        )
    }

    private fun httpGetJson(urlString: String, bearerToken: String?): JSONObject? = try {
        val builder = Request.Builder()
            .url(urlString)
            .header("Accept", "application/json")
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $bearerToken")
        }
        okHttpClient.newCall(builder.build()).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                if (body.isNotBlank()) JSONObject(body) else null
            } else null
        }
    } catch (_: Throwable) {
        null
    }

    private fun downloadFile(urlString: String, dest: File): Boolean = try {
        val req = Request.Builder().url(urlString).build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val stream = resp.body?.byteStream() ?: return false
            val tmp = File(dest.parentFile, "${dest.name}.tmp")
            stream.use { input ->
                FileOutputStream(tmp).use { out -> input.copyTo(out) }
            }
            if (tmp.exists() && tmp.length() > 128L) {
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
            } else {
                tmp.delete()
                false
            }
        }
    } catch (_: Throwable) {
        false
    }
}
