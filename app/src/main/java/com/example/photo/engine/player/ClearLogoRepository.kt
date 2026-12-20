package com.example.photo.engine.player

import android.content.Context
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
import java.util.concurrent.TimeUnit

/**
 * Zero-TMDB-first ClearLogo & Series/Movie Metadata Repository (`1797516040472.png`):
 * 1. Primary zero-key source: TVmaze (`api.tvmaze.com`) for Show/Episode titles, rating, year,
 *    genres, synopsis, and external `thetvdb` / `imdb` IDs.
 * 2. Optional PNG ClearLogo provider: Fanart.tv (`webservice.fanart.tv/v3/...`) using the TVDB/IMDb ID
 *    and user's optional Fanart.tv personal key (no address/phone required).
 * 3. Optional fallback: preserves any configured TMDB Read Token via [TmdbTitleLogoRepository] when
 *    Fanart/TVmaze cannot supply a match (e.g., standalone movies without a TVDB entry).
 * 4. Offline-first disk cache in `context.filesDir/clearlogo_cache/` (plus reads legacy `title_logos/`).
 */
object ClearLogoRepository {

    const val CACHE_SUBDIR = "clearlogo_cache"

    private const val TVMAZE_BASE = "https://api.tvmaze.com"
    private const val FANART_BASE = "https://webservice.fanart.tv/v3"

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun getCacheDir(context: Context): File =
        File(context.filesDir, CACHE_SUBDIR).apply { mkdirs() }

    fun hasCachedEntry(context: Context, seriesKeyOrTitle: String): Boolean {
        val slug = MediaTitleArtResolver.sanitizeCacheSlug(seriesKeyOrTitle)
        if (slug.isBlank()) return false
        val primaryDir = getCacheDir(context)
        val primaryMeta = File(primaryDir, "$slug.json")
        val primaryLogo = File(primaryDir, "$slug.png")
        if ((primaryMeta.exists() && primaryMeta.length() > 0L) ||
            (primaryLogo.exists() && primaryLogo.length() > 128L)
        ) {
            return true
        }
        val legacyDir = TmdbTitleLogoRepository.getLogoCacheDir(context)
        val legacyMeta = File(legacyDir, "$slug.json")
        val legacyLogo = File(legacyDir, "$slug.png")
        return (legacyMeta.exists() && legacyMeta.length() > 0L) ||
            (legacyLogo.exists() && legacyLogo.length() > 128L)
    }

    suspend fun fetchAndCache(
        context: Context,
        title: String,
        season: Int? = null,
        episode: Int? = null,
        appPrefs: AppPreferences? = null
    ): TmdbSeriesLookupOutcome {
        val baseParsed = SeriesMetadataParser.parse(title)
        val resolvedParsed = baseParsed.copy(
            seasonNumber = season ?: baseParsed.seasonNumber,
            episodeNumber = episode ?: baseParsed.episodeNumber,
            isEpisodic = (season != null || episode != null || baseParsed.isEpisodic),
            isLikelyCommercialMedia = true
        )
        val prefs = appPrefs ?: AppPreferences(context)
        return lookupOrLoadMediaArt(
            context = context,
            parsed = resolvedParsed,
            appPrefs = prefs,
            tmdbTokenOverride = prefs.tmdbReadToken.value,
            fanartKeyOverride = prefs.fanartApiKey.value
        )
    }

    suspend fun lookupOrLoadMediaArt(
        context: Context,
        parsed: ParsedMediaTitle,
        appPrefs: AppPreferences,
        tmdbTokenOverride: String? = null,
        fanartKeyOverride: String? = null
    ): TmdbSeriesLookupOutcome = withContext(Dispatchers.IO) {
        val cacheDir = getCacheDir(context)
        val seriesKey = parsed.normalizedSeriesKey.ifBlank { parsed.cacheSlug }
        val logoFile = File(cacheDir, "$seriesKey.png")
        val metaFile = File(cacheDir, "$seriesKey.json")
        val negativeFile = File(cacheDir, "$seriesKey.notfound")

        val fanartKey = (fanartKeyOverride ?: appPrefs.fanartApiKey.value).trim()
        val cachedLogo = logoFile.takeIf { it.exists() && it.length() > 128L }
        val cachedMeta = readJsonFile(metaFile)

        // Check episode-specific metadata if episodic
        val episodeMetaFile = if (parsed.seasonNumber != null && parsed.episodeNumber != null) {
            File(cacheDir, "${seriesKey}_s${parsed.seasonNumber}_e${parsed.episodeNumber}.json")
        } else null
        val cachedEpMeta = episodeMetaFile?.let { readJsonFile(it) }

        if (cachedMeta != null && (cachedLogo != null || fanartKey.isBlank())) {
            return@withContext outcomeFromCache(cachedLogo, cachedMeta, cachedEpMeta, parsed)
        }

        // If metadata was cached from TVmaze earlier and user just added a Fanart.tv key, upgrade PNG ClearLogo now
        if (cachedMeta != null && cachedLogo == null && fanartKey.isNotBlank()) {
            val tvdbId = cachedMeta.optLong("tvdbId", 0L).takeIf { it > 0L }
            val imdbId = cachedMeta.optString("imdbId", "").trim().takeIf { it.isNotBlank() }
            if (tvdbId != null || imdbId != null) {
                fetchFanartClearLogo(tvdbId, imdbId, isEpisodic = parsed.isEpisodic, fanartKey, logoFile)
                val upgradedLogo = logoFile.takeIf { it.exists() && it.length() > 128L }
                if (upgradedLogo != null) {
                    return@withContext outcomeFromCache(upgradedLogo, cachedMeta, cachedEpMeta, parsed)
                }
            }
        }

        if (!parsed.isLikelyCommercialMedia || TmdbTitleLogoRepository.isNegativeCacheValid(negativeFile)) {
            return@withContext if (cachedMeta != null || cachedLogo != null) {
                outcomeFromCache(cachedLogo, cachedMeta, cachedEpMeta, parsed)
            } else {
                TmdbSeriesLookupOutcome(skippedByQuotaOrNegativeCache = true)
            }
        }

        // 1. Primary Zero-Key Metadata Source: TVmaze
        val tvMazeOutcome = runCatching {
            fetchFromTvMazeAndFanart(
                parsed = parsed,
                fanartKey = fanartKey,
                logoFile = logoFile,
                metaFile = metaFile,
                episodeMetaFile = episodeMetaFile
            )
        }.getOrNull()

        if (tvMazeOutcome != null && (tvMazeOutcome.cachedLogoFile != null || tvMazeOutcome.synopsis != null || tvMazeOutcome.remoteRating != null)) {
            return@withContext tvMazeOutcome
        }

        // 2. Fallback to optional TMDB key (or existing cache) for movies / unmatched shows
        val tmdbFallback = runCatching {
            TmdbTitleLogoRepository.lookupOrLoadSeriesArt(
                context = context,
                parsed = parsed,
                appPrefs = appPrefs,
                userOverrideToken = tmdbTokenOverride
            )
        }.getOrNull()

        if (tmdbFallback != null && (tmdbFallback.cachedLogoFile != null || tmdbFallback.synopsis != null || tmdbFallback.remoteRating != null)) {
            // Also mirror TMDB logo into clearlogo_cache if downloaded so offline hits share one dir
            tmdbFallback.cachedLogoFile?.let { srcLogo ->
                if (!logoFile.exists() && srcLogo.exists() && srcLogo.length() > 128L) {
                    runCatching { srcLogo.copyTo(logoFile, overwrite = true) }
                }
            }
            return@withContext tmdbFallback
        }

        TmdbTitleLogoRepository.writeNegativeCacheMarker(negativeFile)
        TmdbSeriesLookupOutcome()
    }

    private fun outcomeFromCache(
        logoFile: File?,
        showMeta: JSONObject?,
        epMeta: JSONObject?,
        parsed: ParsedMediaTitle
    ): TmdbSeriesLookupOutcome {
        return TmdbSeriesLookupOutcome(
            cachedLogoFile = logoFile,
            remoteRating = (epMeta?.optDouble("rating", -1.0)?.takeIf { it > 0.0 }
                ?: showMeta?.optDouble("rating", -1.0)?.takeIf { it > 0.0 })?.toFloat(),
            releaseYear = showMeta?.optInt("releaseYear", 0)?.takeIf { it > 1900 } ?: parsed.releaseYear,
            genresLabel = showMeta?.optString("genres", "")?.takeIf { it.isNotBlank() },
            synopsis = (epMeta?.optString("synopsis", "")?.takeIf { it.isNotBlank() }
                ?: showMeta?.optString("synopsis", "")?.takeIf { it.isNotBlank() }),
            episodeTitleOverride = epMeta?.optString("episodeTitle", "")?.takeIf { it.isNotBlank() }
                ?: showMeta?.optString("episodeTitle", "")?.takeIf { it.isNotBlank() },
            hitCache = true
        )
    }

    private fun fetchFromTvMazeAndFanart(
        parsed: ParsedMediaTitle,
        fanartKey: String,
        logoFile: File,
        metaFile: File,
        episodeMetaFile: File?
    ): TmdbSeriesLookupOutcome? {
        val query = parsed.cleanTitle.trim()
        if (query.isBlank()) return null
        val queryEnc = URLEncoder.encode(query, "UTF-8")
        val showJson = httpGetJson("$TVMAZE_BASE/singlesearch/shows?q=$queryEnc") ?: return null
        val showId = showJson.optLong("id", 0L)
        if (showId <= 0L) return null

        val rating = showJson.optJSONObject("rating")
            ?.optDouble("average", -1.0)
            ?.toFloat()
            ?.takeIf { it > 0f }
        val premieredYear = showJson.optString("premiered", "")
            .take(4)
            .toIntOrNull()
            ?: parsed.releaseYear
        val genres = parseTvMazeGenres(showJson.optJSONArray("genres"))
        val externals = showJson.optJSONObject("externals")
        val tvdbId = externals?.optLong("thetvdb", 0L)?.takeIf { it > 0L }
        val imdbId = externals?.optString("imdb", "")?.trim()?.takeIf { it.isNotBlank() }

        var epTitle = parsed.episodeTitle
        var synopsis = MediaTitleArtResolver.stripHtmlTags(showJson.optString("summary", ""))
        var epRating: Float? = null

        if (parsed.seasonNumber != null && parsed.episodeNumber != null) {
            val epUrl = "$TVMAZE_BASE/shows/$showId/episodebynumber?season=${parsed.seasonNumber}&number=${parsed.episodeNumber}"
            httpGetJson(epUrl)?.let { epJson ->
                epJson.optString("name", "").trim().takeIf { it.isNotBlank() }?.let { epTitle = it }
                val epSum = MediaTitleArtResolver.stripHtmlTags(epJson.optString("summary", ""))
                if (epSum.isNotBlank()) synopsis = epSum
                epRating = epJson.optJSONObject("rating")
                    ?.optDouble("average", -1.0)
                    ?.toFloat()
                    ?.takeIf { it > 0f }
            }
        }

        if (fanartKey.isNotBlank() && (!logoFile.exists() || logoFile.length() <= 128L)) {
            fetchFanartClearLogo(tvdbId, imdbId, isEpisodic = true, fanartKey, logoFile)
        }

        runCatching {
            val showObj = JSONObject().apply {
                rating?.let { put("rating", it.toDouble()) }
                premieredYear?.let { put("releaseYear", it) }
                genres?.let { put("genres", it) }
                tvdbId?.let { put("tvdbId", it) }
                imdbId?.let { put("imdbId", it) }
                if (synopsis.isNotBlank()) put("synopsis", synopsis)
            }
            metaFile.writeText(showObj.toString())

            if (episodeMetaFile != null && (epTitle != null || synopsis.isNotBlank() || epRating != null)) {
                val epObj = JSONObject().apply {
                    epTitle?.let { put("episodeTitle", it) }
                    epRating?.let { put("rating", it.toDouble()) }
                    if (synopsis.isNotBlank()) put("synopsis", synopsis)
                }
                episodeMetaFile.writeText(epObj.toString())
            }
        }

        return TmdbSeriesLookupOutcome(
            cachedLogoFile = logoFile.takeIf { it.exists() && it.length() > 128L },
            remoteRating = epRating ?: rating,
            releaseYear = premieredYear,
            genresLabel = genres,
            synopsis = synopsis.takeIf { it.isNotBlank() },
            episodeTitleOverride = epTitle
        )
    }

    internal fun selectBestFanartLogoUrl(json: JSONObject, isEpisodic: Boolean): String? {
        val candidateArrays = if (isEpisodic) {
            listOf("hdtvlogo", "clearlogo", "hdmovielogo", "movielogo")
        } else {
            listOf("hdmovielogo", "movielogo", "hdtvlogo", "clearlogo")
        }

        var bestUrl: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for ((bucketIdx, key) in candidateArrays.withIndex()) {
            val arr = json.optJSONArray(key) ?: continue
            val hdBonus = (candidateArrays.size - bucketIdx) * 30.0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url", "").trim()
                if (!url.endsWith(".png", ignoreCase = true) && !url.contains(".png", ignoreCase = true)) {
                    continue
                }
                val lang = obj.optString("lang", "").trim()
                val langBonus = when {
                    lang.equals("en", ignoreCase = true) -> 100.0
                    lang.equals("hi", ignoreCase = true) -> 85.0
                    lang.isBlank() || lang == "00" -> 60.0
                    else -> 0.0
                }
                val likes = obj.optString("likes", "0").toDoubleOrNull() ?: 0.0
                val score = hdBonus + langBonus + likes * 3.0
                if (score > bestScore) {
                    bestScore = score
                    bestUrl = url
                }
            }
            if (bestUrl != null) break
        }
        return bestUrl
    }

    private fun fetchFanartClearLogo(
        tvdbId: Long?,
        imdbId: String?,
        isEpisodic: Boolean,
        fanartKey: String,
        destFile: File
    ): Boolean {
        val urls = buildList {
            if (tvdbId != null) {
                add("$FANART_BASE/tv/$tvdbId?api_key=${URLEncoder.encode(fanartKey, "UTF-8")}")
            }
            if (!imdbId.isNullOrBlank()) {
                val encImdb = URLEncoder.encode(imdbId, "UTF-8")
                if (isEpisodic) {
                    add("$FANART_BASE/tv/$encImdb?api_key=${URLEncoder.encode(fanartKey, "UTF-8")}")
                }
                add("$FANART_BASE/movies/$encImdb?api_key=${URLEncoder.encode(fanartKey, "UTF-8")}")
            }
        }
        for (url in urls) {
            val json = httpGetJson(url) ?: continue
            val logoUrl = selectBestFanartLogoUrl(json, isEpisodic = isEpisodic) ?: continue
            if (downloadFile(logoUrl, destFile)) return true
        }
        return false
    }

    private fun parseTvMazeGenres(genresArr: JSONArray?): String? {
        if (genresArr == null || genresArr.length() == 0) return null
        return buildList {
            for (i in 0 until genresArr.length()) {
                genresArr.optString(i, "").trim().takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }.take(2).joinToString(" • ").takeIf { it.isNotBlank() }
    }

    private fun readJsonFile(file: File): JSONObject? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching { JSONObject(file.readText()) }.getOrNull()
    }

    private fun httpGetJson(urlString: String): JSONObject? = try {
        val req = Request.Builder()
            .url(urlString)
            .header("Accept", "application/json")
            .header("User-Agent", "Glimpse-Android-Media")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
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
