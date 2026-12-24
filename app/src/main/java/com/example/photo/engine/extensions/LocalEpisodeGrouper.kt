package com.example.photo.engine.extensions

import com.example.photo.data.VideoMediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.TreeMap

data class VideoEpisodesExtensionConfig(
    val mode: String = "LOCAL_ONLY",
    val groupByFolderFallback: Boolean = true,
    val hideMissingEpisodes: Boolean = true,
    val showNextPrevControls: Boolean = true,
    val seasonEpisodeRegexes: List<String> = emptyList(),
    val episodeOnlyRegexes: List<String> = emptyList(),
    val defaultSeasonNumber: Int = 1,
    val naturalSort: Boolean = true
) {
    companion object {
        fun fromJson(raw: String): VideoEpisodesExtensionConfig? = runCatching {
            val obj = JSONObject(raw)
            fun readStringList(key: String): List<String> {
                val arr: JSONArray = obj.optJSONArray(key) ?: return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }
            VideoEpisodesExtensionConfig(
                mode = obj.optString("mode", "LOCAL_ONLY").trim(),
                groupByFolderFallback = obj.optBoolean("groupByFolderFallback", true),
                hideMissingEpisodes = obj.optBoolean("hideMissingEpisodes", true),
                showNextPrevControls = obj.optBoolean("showNextPrevControls", true),
                seasonEpisodeRegexes = readStringList("seasonEpisodeRegexes"),
                episodeOnlyRegexes = readStringList("episodeOnlyRegexes"),
                defaultSeasonNumber = obj.optInt("defaultSeasonNumber", 1).coerceAtLeast(1),
                naturalSort = obj.optBoolean("naturalSort", true)
            )
        }.getOrNull()
    }
}

data class LocalEpisodeItem(
    val video: VideoMediaItem,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val displayTitle: String
)

private data class ParsedEpisodeMeta(
    val seriesKey: String,
    val seasonNumber: Int,
    val episodeNumber: Int?,
    val displayTitle: String
)

/**
 * Strictly local-only Season & Episode grouper for `VIDEO_EPISODES` extension packs.
 * - Never fetches missing seasons or episodes from any API.
 * - Omits empty seasons and drops deleted files automatically on refresh.
 * - Supports official (`S01E01`, `Season 1 Episode 2`, `1x03`) and unofficial (`Ep 1`, `Part 2`, folder fallback).
 */
object LocalEpisodeGrouper {

    fun group(
        currentVideo: VideoMediaItem,
        allVideos: List<VideoMediaItem>,
        config: VideoEpisodesExtensionConfig
    ): Map<Int, List<LocalEpisodeItem>> {
        val seasonRegexes = config.seasonEpisodeRegexes.mapNotNull { pattern ->
            runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
        }
        val episodePatterns = (listOf(
            "^(.*?)[._ \\-\u2013\u2014:]+(?:[Cc]hapter|[Cc]h)[._ \\-]*(\\d{1,3})",
            "^(.*?)[._ \\-\u2013\u2014:]+(?:[Ee]p|[Ee]pisode|[Pp]art)[._ \\-]*(\\d{1,3})"
        ) + config.episodeOnlyRegexes).distinct()
        val episodeRegexes = episodePatterns.mapNotNull { pattern ->
            runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
        }

        val currentMeta = parseMeta(currentVideo, config, seasonRegexes, episodeRegexes)
        if (currentMeta == null) {
            android.util.Log.d("LocalEpisodesExt", "No series/folder match for '${currentVideo.filename}'")
            return emptyMap()
        }

        val candidates = allVideos
            .asSequence()
            .filter { video ->
                // Keep live URI entries even if filePath is empty (MediaStore), else verify file exists
                video.filePath.isBlank() || File(video.filePath).exists()
            }
            .distinctBy { it.uri.toString() }
            .toList()

        val matched = buildList {
            for (video in candidates) {
                val meta = parseMeta(video, config, seasonRegexes, episodeRegexes) ?: continue
                if (meta.seriesKey == currentMeta.seriesKey) {
                    android.util.Log.d(
                        "LocalEpisodesExt",
                        "MATCH '${video.filename}' -> series='${meta.seriesKey}' S${meta.seasonNumber}E${meta.episodeNumber}"
                    )
                    add(video to meta)
                }
            }
        }

        if (matched.isEmpty()) return emptyMap()

        val grouped = TreeMap<Int, MutableList<Pair<VideoMediaItem, ParsedEpisodeMeta>>>()
        matched.forEach { pair ->
            grouped.getOrPut(pair.second.seasonNumber) { mutableListOf() }.add(pair)
        }

        val result = linkedMapOf<Int, List<LocalEpisodeItem>>()
        for ((seasonNum, rawList) in grouped) {
            if (rawList.isEmpty()) continue
            val sorted = rawList.sortedWith { a, b ->
                val epA = a.second.episodeNumber ?: Int.MAX_VALUE
                val epB = b.second.episodeNumber ?: Int.MAX_VALUE
                if (epA != epB) {
                    epA.compareTo(epB)
                } else if (config.naturalSort) {
                    compareNatural(a.first.filename, b.first.filename)
                } else {
                    a.first.filename.compareTo(b.first.filename, ignoreCase = true)
                }
            }
            result[seasonNum] = sorted.mapIndexed { idx, (video, meta) ->
                LocalEpisodeItem(
                    video = video,
                    seasonNumber = seasonNum,
                    episodeNumber = meta.episodeNumber ?: (idx + 1),
                    displayTitle = meta.displayTitle
                )
            }
        }

        val finalMap = if (config.hideMissingEpisodes) {
            result.filterValues { it.isNotEmpty() }
        } else {
            result
        }
        android.util.Log.d(
            "LocalEpisodesExt",
            "video='${currentVideo.filename}' seriesKey='${currentMeta.seriesKey}' " +
                "seasons=${finalMap.keys} totalMatched=${finalMap.values.sumOf { it.size }}"
        )
        return finalMap
    }

    fun resolvePrevNext(
        seasonsMap: Map<Int, List<LocalEpisodeItem>>,
        currentUriString: String
    ): Pair<LocalEpisodeItem?, LocalEpisodeItem?> {
        val flat = seasonsMap.values.flatten()
        val idx = flat.indexOfFirst { it.video.uri.toString() == currentUriString }
        if (idx < 0) return null to null
        val prev = flat.getOrNull(idx - 1)
        val next = flat.getOrNull(idx + 1)
        return prev to next
    }

    private fun parseMeta(
        video: VideoMediaItem,
        config: VideoEpisodesExtensionConfig,
        seasonRegexes: List<Regex>,
        episodeRegexes: List<Regex>
    ): ParsedEpisodeMeta? {
        val normalizedName = video.filename
            .substringBeforeLast('.', video.filename)
            .substringBefore('|')
            .substringBefore('｜')
            .replace('：', ':')
            .trim()
        val baseName = normalizedName.ifBlank { video.filename.substringBeforeLast('.', video.filename) }

        for (regex in seasonRegexes) {
            val match = regex.find(baseName) ?: continue
            val prefix = normalizeKey(match.groupValues.getOrNull(1).orEmpty())
            val season = match.groupValues.getOrNull(2)?.toIntOrNull()
            val episode = match.groupValues.getOrNull(3)?.toIntOrNull()
            if (prefix.isNotEmpty() && season != null && episode != null) {
                return ParsedEpisodeMeta(
                    seriesKey = "series:$prefix",
                    seasonNumber = season.coerceAtLeast(1),
                    episodeNumber = episode.coerceAtLeast(1),
                    displayTitle = cleanTitle(baseName)
                )
            }
        }

        for (regex in episodeRegexes) {
            val match = regex.find(baseName) ?: continue
            val prefix = normalizeKey(match.groupValues.getOrNull(1).orEmpty())
            val episode = match.groupValues.getOrNull(2)?.toIntOrNull()
            if (prefix.isNotEmpty() && episode != null) {
                return ParsedEpisodeMeta(
                    seriesKey = "series:$prefix",
                    seasonNumber = config.defaultSeasonNumber,
                    episodeNumber = episode.coerceAtLeast(1),
                    displayTitle = cleanTitle(baseName)
                )
            }
        }

        if (config.groupByFolderFallback) {
            val folderKey = video.filePath
                .replace('\\', '/')
                .substringBeforeLast('/', "")
                .lowercase(Locale.US)
                .ifBlank { video.bucketName.orEmpty().trim().lowercase(Locale.US) }
            if (folderKey.isNotEmpty()) {
                return ParsedEpisodeMeta(
                    seriesKey = "folder:$folderKey",
                    seasonNumber = config.defaultSeasonNumber,
                    episodeNumber = null,
                    displayTitle = cleanTitle(baseName)
                )
            }
        }

        return null
    }

    private fun normalizeKey(raw: String): String =
        raw.replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.US)

    private fun cleanTitle(baseName: String): String =
        baseName.replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { baseName }

    private fun compareNatural(a: String, b: String): Int {
        val tokenRegex = Regex("(\\d+|\\D+)")
        val tokensA = tokenRegex.findAll(a.lowercase(Locale.US)).map { it.value }.toList()
        val tokensB = tokenRegex.findAll(b.lowercase(Locale.US)).map { it.value }.toList()
        val minSize = minOf(tokensA.size, tokensB.size)
        for (i in 0 until minSize) {
            val tA = tokensA[i]
            val tB = tokensB[i]
            if (tA == tB) continue
            val nA = tA.toLongOrNull()
            val nB = tB.toLongOrNull()
            return if (nA != null && nB != null) {
                nA.compareTo(nB)
            } else {
                tA.compareTo(tB)
            }
        }
        return tokensA.size.compareTo(tokensB.size)
    }
}
