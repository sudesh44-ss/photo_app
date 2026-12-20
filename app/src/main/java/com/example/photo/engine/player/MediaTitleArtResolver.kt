package com.example.photo.engine.player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.photo.data.AppPreferences
import com.example.photo.ui.screens.player.CinematicIdlePausePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedMediaTitle(
    val rawTitle: String,
    val cleanTitle: String,
    val normalizedSeriesKey: String = "",
    val creatorOrStudioLine: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val seasonEpisodeLabel: String? = null,
    val releaseYear: Int? = null,
    val isEpisodic: Boolean = false,
    val isCameraOrPersonalShoot: Boolean = false,
    val isLikelyCommercialMedia: Boolean = false,
    val cacheSlug: String = ""
)

data class ResolvedMediaTitleArt(
    val parsed: ParsedMediaTitle,
    val cachedLogoFile: File? = null,
    val embeddedDescription: String? = null,
    val remoteRating: Float? = null,
    val releaseYear: Int? = parsed.releaseYear,
    val genresLabel: String? = null,
    val synopsis: String? = null,
    val episodeTitleOverride: String? = parsed.episodeTitle,
    val eyebrowOverride: String? = parsed.creatorOrStudioLine
) {
        val effectiveSeasonEpisodeLabel: String?
            get() {
                val s = parsed.seasonNumber
                val e = parsed.episodeNumber
                val ep = episodeTitleOverride?.takeIf { it.isNotBlank() } ?: parsed.episodeTitle?.takeIf { it.isNotBlank() }
                return when {
                    s != null && e != null && ep != null -> "S$s • E$e • $ep"
                    s != null && e != null -> "S$s • E$e"
                    e != null && ep != null -> "E$e • $ep"
                    e != null -> "E$e"
                    else -> parsed.seasonEpisodeLabel
                }
            }
}

/**
 * Local-First Embedded/Sidecar Metadata & Smart Title Parser:
 * 1. Reads container tags (`MediaMetadataRetriever`: Title, Artist/Author, Album, Year, Comment)
 *    and adjacent sidecar `.description` / `.info.json` files offline in `0ms`.
 * 2. Distinguishes personal/camera shoots (`VID_`, `PXL_`, `IMG_`, `WIN_`, `Screenrecorder`,
 *    `WhatsApp Video`) to bypass network quota completely.
 * 3. Cleans show/movie/YouTube titles (e.g. `Ekaki - Episode 1 | Ashish Chanchlani | ACV Studios 1080p.mp4`
 *    or `Loki.S01E01.Glorious.Purpose.mkv`) and delegates cached ClearLogo lookup to [TmdbTitleLogoRepository].
 */
object MediaTitleArtResolver {

    const val LOGO_CACHE_SUBDIR = TmdbTitleLogoRepository.LOGO_CACHE_SUBDIR

    private val EPISODE_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[])S(\d{1,2})[\s._-]*E(\d{1,3})(?=$|[\s._\-\]])"""
    )
    private val ALT_EPISODE_REGEX = Regex(
        """(?i)(?:^|[\s._\-])(\d{1,2})x(\d{1,3})(?=$|[\s._\-])"""
    )
    private val VERBOSE_EPISODE_REGEX = Regex(
        """(?i)\b(?:episode|ep)[\s._#-]*(\d{1,3})\b"""
    )
    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val CAMERA_OR_RECORDING_PREFIX = Regex(
        """(?i)^(?:VID|PXL|IMG|MVIMG|DSC|REC|WIN|SCREEN[_\s-]?RECORD(?:ER|ING)?|SCR|CAMERA|WHATSAPP[\s_-]?VIDEO)[_\s\-]?\d*.*$"""
    )
    private val NOISE_TAIL_TOKENS = setOf(
        "2160p", "1080p", "720p", "480p", "360p", "4k", "8k", "uhd", "fhd", "hd",
        "web-dl", "webdl", "webrip", "bluray", "bdrip", "brrip", "hdrip", "dvdrip", "cam",
        "x264", "x265", "h264", "h265", "hevc", "av1", "vp9", "10bit", "hdr", "hdr10", "dv",
        "aac", "ac3", "eac3", "dts", "ddp", "dd5", "atmos", "flac", "mp3",
        "dual", "audio", "hindi", "english", "eng", "multi", "esub", "esubs", "subbed", "dubbed"
    )

    fun sanitizeCacheSlug(cleanTitle: String): String =
        cleanTitle.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "media_title" }

    fun formatPersonalCaptureLine(folderName: String?, dateAdded: Long): String {
        val millis = if (dateAdded > 0L) {
            if (dateAdded < 10_000_000_000L) dateAdded * 1000L else dateAdded
        } else 0L
        val dateStr = if (millis > 0L) {
            runCatching { SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(millis)) }.getOrDefault("")
        } else ""
        val timeStr = if (millis > 0L) {
            runCatching { SimpleDateFormat("h:mm a", Locale.US).format(Date(millis)) }.getOrDefault("")
        } else ""
        return buildList {
            if (dateStr.isNotBlank()) add(dateStr)
            if (timeStr.isNotBlank()) add("Captured at $timeStr")
            if (isEmpty() && !folderName.isNullOrBlank()) add(folderName.trim())
        }.joinToString(" · ")
    }

    fun parseFilenameMetadata(rawInput: String, folderName: String? = null): ParsedMediaTitle {
        val stripped = CinematicIdlePausePolicy.stripVideoExtension(rawInput)
        if (stripped == "Untitled Video") {
            return ParsedMediaTitle(
                rawTitle = rawInput,
                cleanTitle = stripped,
                normalizedSeriesKey = "untitled_video",
                cacheSlug = "untitled_video"
            )
        }

        val isCameraClip = CAMERA_OR_RECORDING_PREFIX.matches(stripped.trim()) ||
            (folderName.equals("Camera", ignoreCase = true) && stripped.contains('_')) ||
            folderName?.contains("WhatsApp", ignoreCase = true) == true

        // Handle YouTube / Pipe-delimited show pattern: "Ekaki - Episode 1 | Ashish Chanchlani | ACV Studios 1080p"
        if (!isCameraClip && stripped.contains('|')) {
            val segments = stripped.split('|').map { cleanMediaTokens(it) }.filter { it.isNotBlank() }
            if (segments.isNotEmpty()) {
                val head = segments.first()
                val studioSegments = segments.drop(1)
                val creatorLine = studioSegments
                    .joinToString(" · ") { it.uppercase(Locale.ROOT) }
                    .takeIf { it.isNotBlank() }
                val epVerbose = VERBOSE_EPISODE_REGEX.find(head)
                val showName = if (epVerbose != null) {
                    head.substring(0, epVerbose.range.first).trim(' ', '-', '–', '—', ':')
                        .ifBlank { head }
                } else {
                    head.substringBefore(" - ").trim().ifBlank { head }
                }
                val epNum = epVerbose?.groupValues?.getOrNull(1)?.toIntOrNull()
                val afterEp = if (epVerbose != null) {
                    head.substring((epVerbose.range.last + 1).coerceAtMost(head.length)).trim(' ', '-', '–', '—', ':')
                } else {
                    head.substringAfter(" - ", "").trim()
                }
                val epLabel = when {
                    epNum != null && afterEp.isNotBlank() -> "S1 · E$epNum · $afterEp"
                    epNum != null -> "S1 · E$epNum"
                    afterEp.isNotBlank() -> afterEp
                    else -> null
                }
                val slug = sanitizeCacheSlug(showName)
                return ParsedMediaTitle(
                    rawTitle = rawInput,
                    cleanTitle = showName,
                    normalizedSeriesKey = slug,
                    creatorOrStudioLine = creatorLine,
                    seasonNumber = if (epNum != null) 1 else null,
                    episodeNumber = epNum,
                    episodeTitle = afterEp.takeIf { it.isNotBlank() },
                    seasonEpisodeLabel = epLabel,
                    isEpisodic = epNum != null,
                    isCameraOrPersonalShoot = false,
                    isLikelyCommercialMedia = showName.length >= 2,
                    cacheSlug = slug
                )
            }
        }

        val epMatch = EPISODE_REGEX.find(stripped) ?: ALT_EPISODE_REGEX.find(stripped)
        if (epMatch != null && !isCameraClip) {
            val season = epMatch.groupValues[1].toIntOrNull()
            val episode = epMatch.groupValues[2].toIntOrNull()
            val rawShow = stripped.substring(0, epMatch.range.first)
            val cleanShow = cleanMediaTokens(rawShow).ifBlank { stripped }
            val afterEp = stripped.substring((epMatch.range.last + 1).coerceAtMost(stripped.length))
            val epTitleClean = cleanEpisodeTitleTokens(afterEp).takeIf { it.isNotBlank() }
            val year = YEAR_REGEX.find(afterEp)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: YEAR_REGEX.find(rawShow)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val label = when {
                season != null && episode != null && epTitleClean != null -> "S$season · E$episode · $epTitleClean"
                season != null && episode != null -> "S$season · E$episode"
                else -> null
            }
            val slug = sanitizeCacheSlug(cleanShow)
            return ParsedMediaTitle(
                rawTitle = rawInput,
                cleanTitle = cleanShow,
                normalizedSeriesKey = slug,
                seasonNumber = season,
                episodeNumber = episode,
                episodeTitle = epTitleClean,
                seasonEpisodeLabel = label,
                releaseYear = year,
                isEpisodic = true,
                isCameraOrPersonalShoot = false,
                isLikelyCommercialMedia = cleanShow.isNotBlank(),
                cacheSlug = slug
            )
        }

        val cleanedWithoutBrackets = stripped
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""\([^\)]*\)"""), " ")
        val yearMatch = YEAR_REGEX.findAll(cleanedWithoutBrackets).lastOrNull()
        val releaseYear = if (!isCameraClip) yearMatch?.groupValues?.getOrNull(1)?.toIntOrNull() else null
        val beforeYear = if (releaseYear != null && yearMatch != null && yearMatch.range.first > 2) {
            cleanedWithoutBrackets.substring(0, yearMatch.range.first)
        } else {
            cleanedWithoutBrackets
        }
        val cleanTitle = cleanMediaTokens(beforeYear).ifBlank { stripped }
        val hasCommercialTokens = !isCameraClip && (
            releaseYear != null ||
                NOISE_TAIL_TOKENS.any { tok -> stripped.lowercase(Locale.ROOT).contains(tok) }
            )
        val slug = sanitizeCacheSlug(cleanTitle)

        return ParsedMediaTitle(
            rawTitle = rawInput,
            cleanTitle = cleanTitle,
            normalizedSeriesKey = slug,
            releaseYear = releaseYear,
            isEpisodic = false,
            isCameraOrPersonalShoot = isCameraClip,
            isLikelyCommercialMedia = hasCommercialTokens && cleanTitle.length >= 2,
            cacheSlug = slug
        )
    }

    private fun cleanMediaTokens(raw: String): String {
        val spaced = raw
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("""\[[^\]]*]"""), " ")
            .trim()
        val tokens = spaced.split(Regex("\\s+")).filter { it.isNotBlank() }
        val kept = mutableListOf<String>()
        for (tok in tokens) {
            val lower = tok.lowercase(Locale.ROOT).trim('-', ':')
            if (lower in NOISE_TAIL_TOKENS) break
            kept += tok.trimEnd('-', ':')
        }
        return kept.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    private fun cleanEpisodeTitleTokens(raw: String): String {
        val cleaned = cleanMediaTokens(raw)
        if (cleaned.length <= 1) return ""
        return cleaned.trim('-', '–', '—', ' ')
    }

    fun selectBestTmdbLogoPath(logosArray: JSONArray?): String? =
        TmdbTitleLogoRepository.selectBestClearLogoPath(logosArray)

    internal fun stripHtmlTags(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

    suspend fun resolveOrFetch(
        context: Context,
        rawTitleOrFilename: String,
        videoUri: Uri? = null,
        filePath: String? = null,
        folderName: String? = null,
        appPrefs: AppPreferences? = null,
        tmdbToken: String? = null,
        fanartApiKey: String? = null
    ): ResolvedMediaTitleArt = withContext(Dispatchers.IO) {
        val localContainer = readLocalContainerAndSidecar(context, videoUri, filePath)
        val effectiveRawTitle = localContainer.embeddedTitle?.takeIf { it.isNotBlank() } ?: rawTitleOrFilename
        val parsedBase = parseFilenameMetadata(effectiveRawTitle, folderName = folderName)
        val parsed = parsedBase.copy(
            creatorOrStudioLine = parsedBase.creatorOrStudioLine
                ?: localContainer.artistOrAuthor?.uppercase(Locale.ROOT)
                ?: folderName?.takeIf { parsedBase.isCameraOrPersonalShoot && it.isNotBlank() }?.uppercase(Locale.ROOT),
            releaseYear = parsedBase.releaseYear ?: localContainer.releaseYear
        )

        if (parsed.isCameraOrPersonalShoot || !parsed.isLikelyCommercialMedia) {
            return@withContext ResolvedMediaTitleArt(
                parsed = parsed,
                embeddedDescription = localContainer.description,
                synopsis = localContainer.description,
                eyebrowOverride = parsed.creatorOrStudioLine
            )
        }

        val prefs = appPrefs ?: AppPreferences(context)
        val remoteOutcome = ClearLogoRepository.lookupOrLoadMediaArt(
            context = context,
            parsed = parsed,
            appPrefs = prefs,
            tmdbTokenOverride = tmdbToken,
            fanartKeyOverride = fanartApiKey
        )

        ResolvedMediaTitleArt(
            parsed = parsed,
            cachedLogoFile = remoteOutcome.cachedLogoFile,
            embeddedDescription = localContainer.description,
            remoteRating = remoteOutcome.remoteRating,
            releaseYear = remoteOutcome.releaseYear ?: parsed.releaseYear,
            genresLabel = remoteOutcome.genresLabel,
            synopsis = localContainer.description?.takeIf { it.isNotBlank() } ?: remoteOutcome.synopsis,
            episodeTitleOverride = remoteOutcome.episodeTitleOverride ?: parsed.episodeTitle,
            eyebrowOverride = parsed.creatorOrStudioLine
        )
    }

    private data class LocalContainerMetadata(
        val embeddedTitle: String? = null,
        val artistOrAuthor: String? = null,
        val releaseYear: Int? = null,
        val description: String? = null
    )

    private fun readLocalContainerAndSidecar(
        context: Context,
        videoUri: Uri?,
        filePath: String?
    ): LocalContainerMetadata {
        var title: String? = null
        var artist: String? = null
        var year: Int? = null
        var description: String? = null

        val mmr = MediaMetadataRetriever()
        runCatching {
            if (!filePath.isNullOrBlank() && File(filePath).exists()) {
                mmr.setDataSource(filePath)
            } else if (videoUri != null) {
                mmr.setDataSource(context, videoUri)
            }
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotBlank() }
            artist = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST))
                ?.trim()?.takeIf { it.isNotBlank() }
            year = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.trim()?.take(4)?.toIntOrNull()
            description = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()?.takeIf { it.isNotBlank() && it != title }
        }
        runCatching { mmr.release() }

        // Check sidecar `.description` or `.info.json` beside video file (`yt-dlp` / offline exports)
        if (!filePath.isNullOrBlank()) {
            val videoFile = File(filePath)
            val parent = videoFile.parentFile
            if (parent != null && parent.exists()) {
                val stem = videoFile.nameWithoutExtension
                val descFile = File(parent, "$stem.description")
                if (descFile.exists() && descFile.length() in 1L..32_768L) {
                    val sidecarDesc = runCatching { descFile.readText().trim() }.getOrNull()
                    if (!sidecarDesc.isNullOrBlank()) {
                        description = sidecarDesc
                    }
                }
                val infoJsonFile = File(parent, "$stem.info.json")
                if (infoJsonFile.exists() && infoJsonFile.length() in 1L..512_000L) {
                    runCatching {
                        val json = JSONObject(infoJsonFile.readText())
                        if (artist.isNullOrBlank()) {
                            artist = json.optString("uploader", json.optString("channel", "")).trim().takeIf { it.isNotBlank() }
                        }
                        if (description.isNullOrBlank()) {
                            description = json.optString("description", "").trim().takeIf { it.isNotBlank() }
                        }
                        if (title.isNullOrBlank()) {
                            title = json.optString("title", "").trim().takeIf { it.isNotBlank() }
                        }
                    }
                }
            }
        }

        return LocalContainerMetadata(
            embeddedTitle = title,
            artistOrAuthor = artist,
            releaseYear = year,
            description = description
        )
    }
}
