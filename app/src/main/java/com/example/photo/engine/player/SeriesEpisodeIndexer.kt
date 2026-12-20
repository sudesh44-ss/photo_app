package com.example.photo.engine.player

import android.content.Context
import android.media.MediaMetadataRetriever
import com.example.photo.data.VideoMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

data class ParsedSeriesEpisode(
    val seriesKey: String,
    val seriesTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String
)

data class SeriesEpisodeItem(
    val video: VideoMediaItem,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String,
    val folderLabel: String
)

data class SeriesGroup(
    val seriesKey: String,
    val seriesTitle: String,
    val episodesBySeason: Map<Int, List<SeriesEpisodeItem>>,
    val flatOrderedEpisodes: List<SeriesEpisodeItem>,
    val isCrossFolder: Boolean
) {
    val seasons: List<Int> get() = episodesBySeason.keys.toList()

    fun findEpisode(uriString: String): SeriesEpisodeItem? {
        return flatOrderedEpisodes.firstOrNull { it.video.uri.toString() == uriString }
    }

    fun indexOfUri(uriString: String): Int {
        return flatOrderedEpisodes.indexOfFirst { it.video.uri.toString() == uriString }
    }

    fun nextEpisodeAfter(uriString: String): SeriesEpisodeItem? {
        val idx = indexOfUri(uriString)
        return if (idx in 0 until flatOrderedEpisodes.lastIndex) {
            flatOrderedEpisodes[idx + 1]
        } else {
            null
        }
    }

    fun previousEpisodeBefore(uriString: String): SeriesEpisodeItem? {
        val idx = indexOfUri(uriString)
        return if (idx > 0) {
            flatOrderedEpisodes[idx - 1]
        } else {
            null
        }
    }
}

/**
 * Folder-agnostic series, season & episode parser and cross-folder grouper (`v8.49.0`).
 * Automatically discovers and orders episodes across Downloads, Telegram, WhatsApp Video,
 * Movies, DCIM, Takeout Vault, etc., strictly activating only when >= 2 episodes match.
 */
object SeriesEpisodeIndexer {

    private val FILE_EXTENSION_REGEX = Regex("""\.[A-Za-z0-9]{2,5}$""")
    private val BRACKET_TAG_REGEX = Regex("""[\[\(\{][^\]\)\}]*[\]\)\}]""")

    // Ordered matching patterns: explicit S/E, verbose Season/Episode, compact NxM, Episode/Part only
    private val S_E_REGEX = Regex(
        """(?i)(?:^|[\s._\-\(\[])S(\d{1,2})\s*[-_.\s]*E(?:P|PISODE)?\s*(\d{1,4})(?=$|[\s._\-\)\]])"""
    )
    private val SEASON_EPISODE_REGEX = Regex(
        """(?i)(?:^|[\s._\-])SEASON\s*[-_.\s]*(\d{1,2})\s*[-_,.\s]*(?:EPISODE|EP|E)\s*[-_.\s]*(\d{1,4})(?=$|[\s._\-])"""
    )
    private val NX_M_REGEX = Regex(
        """(?i)(?:^|[\s._\-\(\[])(\d{1,2})x(\d{2,4})(?=$|[\s._\-\)\]])"""
    )
    private val EPISODE_ONLY_REGEX = Regex(
        """(?i)(?:^|[\s._\-])(?:EPISODE|EP|PART)\s*[-_.\s]*(\d{1,4})(?=$|[\s._\-])"""
    )

    private val JUNK_TOKENS = setOf(
        "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p",
        "4k", "8k", "uhd", "fhd", "hd", "sd",
        "hevc", "x265", "x264", "h265", "h264", "av1", "vp9", "10bit", "8bit",
        "web", "dl", "webdl", "webrip", "bluray", "bdrip", "hdrip", "dvdrip", "hdtv", "cam",
        "hdr", "hdr10", "dv", "dolby", "vision", "atmos", "aac", "ac3", "eac3", "dts", "ddp5", "dd5",
        "dual", "audio", "esub", "esubs", "sub", "subs", "hindi", "eng", "english", "multi",
        "nf", "amzn", "dsnp", "hotstar", "jiocinema", "uncut", "repack", "proper", "extended"
    )

    private val GENERIC_FOLDER_NAMES = setOf(
        "downloads", "download", "telegram", "telegram video", "telegram videos",
        "whatsapp", "whatsapp video", "whatsapp videos", "whatsapp animated gifs",
        "movies", "movie", "video", "videos", "camera", "dcim", "screen recordings",
        "screenrecorder", "screenshots", "documents", "device", "media", "storage",
        "0", "emulated", "takeout", "restored", "instagram", "snapchat", "youtube"
    )

    private val FOLDER_SEASON_STRIP_REGEX = Regex("""(?i)\b(?:season|s)\s*\d{1,2}\b""")

    fun parseEpisodeInfo(
        filename: String,
        bucketName: String? = null,
        metadataTitle: String? = null
    ): ParsedSeriesEpisode? {
        val baseName = filename.trim().replace(FILE_EXTENSION_REGEX, "")
        val metaCandidate = metadataTitle?.trim()?.takeIf { it.isNotBlank() && it != baseName }

        val candidates = listOfNotNull(baseName, metaCandidate)
        for (candidate in candidates) {
            val matchResult = matchSeasonEpisode(candidate) ?: continue
            val (seasonNum, epNum, matchRange) = matchResult
            if (seasonNum !in 1..50 || epNum !in 1..999) continue

            val rawPrefix = candidate.substring(0, matchRange.first)
            val rawSuffix = candidate.substring((matchRange.last + 1).coerceAtMost(candidate.length))

            val prefixTitle = cleanHumanTitle(rawPrefix)
            val fallbackFolderTitle = extractShowFromFolder(bucketName)
            val resolvedSeriesTitle = when {
                prefixTitle.isNotBlank() -> prefixTitle
                metaCandidate != null && candidate != metaCandidate -> {
                    val metaMatch = matchSeasonEpisode(metaCandidate)
                    val metaPrefix = if (metaMatch != null) {
                        cleanHumanTitle(metaCandidate.substring(0, metaMatch.range.first))
                    } else {
                        cleanHumanTitle(metaCandidate)
                    }
                    metaPrefix.ifBlank { fallbackFolderTitle }
                }
                else -> fallbackFolderTitle
            }

            if (resolvedSeriesTitle.isBlank()) continue
            val key = canonicalSeriesKey(resolvedSeriesTitle)
            if (key.length < 2) continue

            val cleanedEpisodeName = cleanEpisodeDisplayTitle(rawSuffix)
            val epTitle = if (cleanedEpisodeName.isNotBlank()) {
                cleanedEpisodeName
            } else {
                "Episode $epNum"
            }

            return ParsedSeriesEpisode(
                seriesKey = key,
                seriesTitle = resolvedSeriesTitle,
                seasonNumber = seasonNum,
                episodeNumber = epNum,
                episodeTitle = epTitle
            )
        }
        return null
    }

    private val embeddedTitleCache = ConcurrentHashMap<String, String>()

    /**
     * Strictly 100% offline local metadata title reader (`MediaMetadataRetriever.METADATA_KEY_TITLE` / `ALBUM`).
     * Never queries the internet. Only probes local files whose filename has a season/episode token
     * without an explicit series prefix (e.g. `S01E01.mp4`) so folder-agnostic grouping works cleanly.
     */
    suspend fun extractEmbeddedTitlesForAnonymousEpisodes(
        context: Context,
        videos: List<VideoMediaItem>
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val result = HashMap<String, String>()
        for (video in videos) {
            val uriStr = video.uri.toString()
            val cached = embeddedTitleCache[uriStr]
            if (cached != null) {
                if (cached.isNotBlank()) result[uriStr] = cached
                continue
            }
            val parsedDirect = parseEpisodeInfo(video.filename, video.bucketName, metadataTitle = null)
            if (parsedDirect != null) continue
            val base = video.filename.trim().replace(FILE_EXTENSION_REGEX, "")
            if (matchSeasonEpisode(base) == null) continue

            val extracted = runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, video.uri)
                    val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                    val album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                    when {
                        !title.isNullOrBlank() && title != base -> title
                        !album.isNullOrBlank() -> "$album $base"
                        else -> ""
                    }
                } finally {
                    runCatching { mmr.release() }
                }
            }.getOrDefault("")

            if (embeddedTitleCache.size > 500) {
                embeddedTitleCache.clear()
            }
            embeddedTitleCache[uriStr] = extracted
            if (extracted.isNotBlank()) {
                result[uriStr] = extracted
            }
        }
        result
    }

    /**
     * Scans [allDeviceVideos] across all local folders and returns a chronologically sorted
     * [SeriesGroup] for [activeVideo] if and only if at least 2 real local episodes match.
     * Never synthesizes phantom seasons or queries remote APIs.
     */
    fun buildSeriesForVideo(
        activeVideo: VideoMediaItem,
        allDeviceVideos: List<VideoMediaItem>,
        metadataTitlesByUri: Map<String, String> = emptyMap()
    ): SeriesGroup? {
        val activeUriStr = activeVideo.uri.toString()
        val activeParsed = parseEpisodeInfo(
            filename = activeVideo.filename,
            bucketName = activeVideo.bucketName,
            metadataTitle = metadataTitlesByUri[activeUriStr]
        ) ?: return null

        val pool = LinkedHashMap<String, VideoMediaItem>(allDeviceVideos.size + 1)
        allDeviceVideos.forEach { pool[it.uri.toString()] = it }
        pool[activeUriStr] = activeVideo

        val matchedItems = ArrayList<SeriesEpisodeItem>()
        for ((uriKey, item) in pool) {
            val parsed = parseEpisodeInfo(
                filename = item.filename,
                bucketName = item.bucketName,
                metadataTitle = metadataTitlesByUri[uriKey]
            ) ?: continue
            if (seriesKeysMatchFuzzy(parsed.seriesKey, activeParsed.seriesKey)) {
                matchedItems.add(
                    SeriesEpisodeItem(
                        video = item,
                        seasonNumber = parsed.seasonNumber,
                        episodeNumber = parsed.episodeNumber,
                        episodeTitle = parsed.episodeTitle,
                        folderLabel = item.bucketName?.takeIf { it.isNotBlank() } ?: "Device"
                    )
                )
            }
        }

        if (matchedItems.size < 2) return null

        val sorted = matchedItems.sortedWith(
            compareBy<SeriesEpisodeItem> { it.seasonNumber }
                .thenBy { it.episodeNumber }
                .thenBy { it.video.dateAdded }
                .thenBy { it.video.filename.lowercase(Locale.ROOT) }
        )

        val bySeason = TreeMap<Int, MutableList<SeriesEpisodeItem>>()
        sorted.forEach { ep ->
            bySeason.getOrPut(ep.seasonNumber) { mutableListOf() }.add(ep)
        }
        val distinctFolders = sorted.map { it.folderLabel.lowercase(Locale.ROOT) }.distinct()

        return SeriesGroup(
            seriesKey = activeParsed.seriesKey,
            seriesTitle = activeParsed.seriesTitle,
            episodesBySeason = bySeason,
            flatOrderedEpisodes = sorted,
            isCrossFolder = distinctFolders.size >= 2
        )
    }

    private data class EpisodeMatch(
        val season: Int,
        val episode: Int,
        val range: IntRange
    )

    private fun matchSeasonEpisode(text: String): EpisodeMatch? {
        S_E_REGEX.find(text)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return EpisodeMatch(s, e, m.range)
        }
        SEASON_EPISODE_REGEX.find(text)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return EpisodeMatch(s, e, m.range)
        }
        NX_M_REGEX.find(text)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            // Avoid accidentally treating resolution or aspect like 1920x1080 or 16x09?
            // Here group 1 is max 2 digits (1..50). Skip 16x09 / 16x9 aspect tags if suffix has ratio words,
            // otherwise valid 1x02, 2x14 etc.
            return EpisodeMatch(s, e, m.range)
        }
        EPISODE_ONLY_REGEX.find(text)?.let { m ->
            val e = m.groupValues[1].toIntOrNull() ?: return@let
            return EpisodeMatch(1, e, m.range)
        }
        return null
    }

    private fun extractShowFromFolder(bucketName: String?): String {
        val raw = bucketName?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val lower = raw.lowercase(Locale.ROOT)
        if (lower in GENERIC_FOLDER_NAMES) return ""
        val withoutSeason = raw.replace(FOLDER_SEASON_STRIP_REGEX, "")
        val cleaned = cleanHumanTitle(withoutSeason)
        return if (cleaned.lowercase(Locale.ROOT) in GENERIC_FOLDER_NAMES) "" else cleaned
    }

    private fun cleanHumanTitle(raw: String): String {
        val stripped = raw
            .replace(BRACKET_TAG_REGEX, " ")
            .replace('_', ' ')
            .replace('.', ' ')
            .replace('-', ' ')
        val words = stripped.trim().split(Regex("""\s+""")).filter { word ->
            val lower = word.lowercase(Locale.ROOT).trim(',', ';', ':', '(', ')')
            lower.isNotBlank() && lower !in JUNK_TOKENS
        }
        if (words.isEmpty()) return ""
        return words.joinToString(" ") { w ->
            if (w.length <= 3 && w.all { it.isUpperCase() }) w
            else w.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
            }
        }
    }

    private fun cleanEpisodeDisplayTitle(rawSuffix: String): String {
        val stripped = rawSuffix
            .replace(BRACKET_TAG_REGEX, " ")
            .replace('_', ' ')
            .replace('.', ' ')
            .replace(Regex("""^\s*[-:|]+\s*"""), "")
        val words = stripped.trim().split(Regex("""\s+"""))
            .takeWhile { word ->
                val lower = word.lowercase(Locale.ROOT).trim(',', ';', ':', '(', ')')
                lower.isNotBlank() && lower !in JUNK_TOKENS && !Regex("""^(19|20)\d{2}$""").matches(lower)
            }
        return words.joinToString(" ").trim(' ', '-', ':', '|')
    }

    private fun canonicalSeriesKey(displayTitle: String): String {
        return displayTitle
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Fuzzy local series-key matcher (Levenshtein similarity >= 0.85) handling minor spelling
     * or punctuation differences across folders (e.g. `Money Heist` vs `Money-Heist`), while
     * guarding distinct numbered titles (`Show 1` vs `Show 2`).
     */
    fun seriesKeysMatchFuzzy(keyA: String, keyB: String, minSimilarity: Float = 0.85f): Boolean {
        if (keyA == keyB) return true
        val maxLen = max(keyA.length, keyB.length)
        if (maxLen < 4 || min(keyA.length, keyB.length) < 4) return false

        // Do not fuzzily merge distinct numbered titles like "Avatar 1" vs "Avatar 2"
        val digitsA = keyA.filter { it.isDigit() }
        val digitsB = keyB.filter { it.isDigit() }
        if (digitsA != digitsB) return false

        val dist = levenshteinDistance(keyA, keyB)
        val similarity = 1f - (dist.toFloat() / maxLen.toFloat())
        return similarity >= minSimilarity
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        // Optimal String Alignment (Damerau-Levenshtein) so adjacent transposition typos count as distance 1
        var prev2 = IntArray(b.length + 1)
        var prev1 = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    curr[j - 1] + 1,
                    prev1[j] + 1,
                    prev1[j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, prev2[j - 2] + 1)
                }
                curr[j] = best
            }
            val tmp = prev2
            prev2 = prev1
            prev1 = curr
            curr = tmp
        }
        return prev1[b.length]
    }
}
