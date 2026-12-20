package com.example.photo.engine.player

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

/**
 * Single timestamp-synchronized caption cue supporting both original and translated text.
 */
data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String? = null
) {
    fun displayText(preferTranslated: Boolean): String {
        return if (preferTranslated && !translatedText.isNullOrBlank()) {
            translatedText
        } else {
            originalText
        }
    }
}

enum class CaptionSpeechLanguage(
    val mlKitCode: String,
    val speechLocaleTag: String,
    val label: String,
    val shortLabel: String
) {
    ENGLISH("en", "en-IN", "English", "English"),
    HINDI("hi", "hi-IN", "Hindi (हिन्दी)", "Hindi")
}

data class CaptionLanguageOption(
    val mlKitCode: String,
    val displayName: String,
    val nativeName: String
)

enum class CaptionPipelineStage {
    IDLE,
    EXTRACTING_AUDIO,
    TRANSCRIBING,
    DOWNLOADING_MODEL,
    TRANSLATING,
    READY,
    ERROR
}

data class CaptionProgressState(
    val stage: CaptionPipelineStage = CaptionPipelineStage.IDLE,
    val progressFraction: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val isUsingCachedTrack: Boolean = false
) {
    val isActive: Boolean
        get() = stage == CaptionPipelineStage.EXTRACTING_AUDIO ||
            stage == CaptionPipelineStage.TRANSCRIBING ||
            stage == CaptionPipelineStage.DOWNLOADING_MODEL ||
            stage == CaptionPipelineStage.TRANSLATING
}

/**
 * Shared pure-Kotlin subtitle parser, serializer, cache resolver, and frame-accurate cue lookup.
 */
object SubtitleCueUtils {

    private val SRT_OR_VTT_TIMING_LINE = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})"""
    )

    val SUPPORTED_TRANSLATION_LANGUAGES: List<CaptionLanguageOption> = listOf(
        CaptionLanguageOption("ja", "Japanese", "日本語"),
        CaptionLanguageOption("hi", "Hindi", "हिन्दी"),
        CaptionLanguageOption("en", "English", "English"),
        CaptionLanguageOption("ko", "Korean", "한국어"),
        CaptionLanguageOption("es", "Spanish", "Español"),
        CaptionLanguageOption("fr", "French", "Français"),
        CaptionLanguageOption("de", "German", "Deutsch"),
        CaptionLanguageOption("ar", "Arabic", "العربية"),
        CaptionLanguageOption("bn", "Bengali", "বাংলা"),
        CaptionLanguageOption("ta", "Tamil", "தமிழ்"),
        CaptionLanguageOption("te", "Telugu", "తెలుగు"),
        CaptionLanguageOption("mr", "Marathi", "मराठी"),
        CaptionLanguageOption("gu", "Gujarati", "ગુજરાતી"),
        CaptionLanguageOption("kn", "Kannada", "ಕನ್ನಡ"),
        CaptionLanguageOption("ur", "Urdu", "اردو"),
        CaptionLanguageOption("pt", "Portuguese", "Português"),
        CaptionLanguageOption("ru", "Russian", "Русский"),
        CaptionLanguageOption("zh", "Chinese", "中文"),
        CaptionLanguageOption("id", "Indonesian", "Bahasa Indonesia"),
        CaptionLanguageOption("it", "Italian", "Italiano"),
        CaptionLanguageOption("tr", "Turkish", "Türkçe"),
        CaptionLanguageOption("vi", "Vietnamese", "Tiếng Việt"),
        CaptionLanguageOption("th", "Thai", "ไทย"),
        CaptionLanguageOption("nl", "Dutch", "Nederlands"),
        CaptionLanguageOption("pl", "Polish", "Polski"),
        CaptionLanguageOption("uk", "Ukrainian", "Українська"),
        CaptionLanguageOption("fa", "Persian", "فارسی"),
        CaptionLanguageOption("ms", "Malay", "Bahasa Melayu"),
        CaptionLanguageOption("sv", "Swedish", "Svenska"),
        CaptionLanguageOption("no", "Norwegian", "Norsk"),
        CaptionLanguageOption("da", "Danish", "Dansk"),
        CaptionLanguageOption("fi", "Finnish", "Suomi"),
        CaptionLanguageOption("el", "Greek", "Ελληνικά"),
        CaptionLanguageOption("he", "Hebrew", "עברית"),
        CaptionLanguageOption("ro", "Romanian", "Română"),
        CaptionLanguageOption("hu", "Hungarian", "Magyar"),
        CaptionLanguageOption("cs", "Czech", "Čeština"),
        CaptionLanguageOption("bg", "Bulgarian", "Български"),
        CaptionLanguageOption("hr", "Croatian", "Hrvatski"),
        CaptionLanguageOption("sk", "Slovak", "Slovenčina"),
        CaptionLanguageOption("sl", "Slovenian", "Slovenščina"),
        CaptionLanguageOption("et", "Estonian", "Eesti"),
        CaptionLanguageOption("lt", "Lithuanian", "Lietuvių"),
        CaptionLanguageOption("lv", "Latvian", "Latviešu"),
        CaptionLanguageOption("tl", "Filipino (Tagalog)", "Tagalog"),
        CaptionLanguageOption("sw", "Swahili", "Kiswahili"),
        CaptionLanguageOption("af", "Afrikaans", "Afrikaans"),
        CaptionLanguageOption("ca", "Catalan", "Català"),
        CaptionLanguageOption("cy", "Welsh", "Cymraeg"),
        CaptionLanguageOption("ga", "Irish", "Gaeilge"),
        CaptionLanguageOption("is", "Icelandic", "Íslenska"),
        CaptionLanguageOption("ka", "Georgian", "ქართული"),
        CaptionLanguageOption("sq", "Albanian", "Shqip"),
        CaptionLanguageOption("be", "Belarusian", "Беларуская"),
        CaptionLanguageOption("mk", "Macedonian", "Македонски"),
        CaptionLanguageOption("eo", "Esperanto", "Esperanto")
    )

    fun findLanguageOption(code: String?): CaptionLanguageOption? {
        if (code.isNullOrBlank()) return null
        val norm = code.trim().lowercase(Locale.ROOT)
        return SUPPORTED_TRANSLATION_LANGUAGES.firstOrNull { it.mlKitCode == norm }
    }

    /**
     * Fast binary-search / linear active cue lookup using `effectivePositionMs = positionMs + delayMs`.
     */
    fun findActiveCueText(
        cues: List<SubtitleCue>,
        positionMs: Long,
        delayMs: Long = 0L,
        preferTranslated: Boolean = false
    ): String? {
        if (cues.isEmpty()) return null
        val effectiveMs = positionMs + delayMs
        // Binary search on sorted cues (fallback scan handles out-of-order edge cases safely)
        var lo = 0
        var hi = cues.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val cue = cues[mid]
            if (effectiveMs < cue.startMs) {
                hi = mid - 1
            } else if (effectiveMs > cue.endMs) {
                lo = mid + 1
            } else {
                val txt = cue.displayText(preferTranslated).trim()
                if (txt.isNotEmpty()) return txt
                break
            }
        }
        return cues.firstOrNull { effectiveMs in it.startMs..it.endMs }
            ?.displayText(preferTranslated)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * Parses standard `.srt` or WebVTT (`.vtt`) text into sorted [SubtitleCue] items.
     */
    fun parseSrtOrVttCues(rawText: String): List<SubtitleCue> {
        if (rawText.isBlank()) return emptyList()
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("\n\\s*\n"))
        val cues = mutableListOf<SubtitleCue>()
        var nextIdx = 1

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            if (lines[0].startsWith("WEBVTT", ignoreCase = true) ||
                lines[0].startsWith("NOTE", ignoreCase = true) ||
                lines[0].startsWith("STYLE", ignoreCase = true)
            ) {
                continue
            }

            val timingLineIdx = lines.indexOfFirst { SRT_OR_VTT_TIMING_LINE.containsMatchIn(it) }
            if (timingLineIdx < 0) continue

            val match = SRT_OR_VTT_TIMING_LINE.find(lines[timingLineIdx]) ?: continue
            val startH = match.groupValues[1].toLongOrNull() ?: 0L
            val startM = match.groupValues[2].toLongOrNull() ?: 0L
            val startS = match.groupValues[3].toLongOrNull() ?: 0L
            val startMsPart = match.groupValues[4].toLongOrNull() ?: 0L

            val endH = match.groupValues[5].toLongOrNull() ?: 0L
            val endM = match.groupValues[6].toLongOrNull() ?: 0L
            val endS = match.groupValues[7].toLongOrNull() ?: 0L
            val endMsPart = match.groupValues[8].toLongOrNull() ?: 0L

            val startMs = ((startH * 3600L + startM * 60L + startS) * 1000L) + startMsPart
            val endMs = ((endH * 3600L + endM * 60L + endS) * 1000L) + endMsPart

            val textLines = lines.drop(timingLineIdx + 1)
                .map { it.replace(Regex("<[^>]+>"), "").trim() }
                .filter { it.isNotEmpty() }
            if (textLines.isEmpty()) continue

            val parsedIndex = if (timingLineIdx > 0) lines[timingLineIdx - 1].toIntOrNull() ?: nextIdx else nextIdx
            cues += SubtitleCue(
                index = parsedIndex,
                startMs = startMs,
                endMs = maxOf(endMs, startMs + 200L),
                originalText = textLines.joinToString("\n")
            )
            nextIdx++
        }
        return cues.sortedBy { it.startMs }
    }

    /**
     * Serializes cues to standard SubRip (`.srt`) format preserving exact `[startMs, endMs]` timestamps.
     */
    fun serializeToSrt(cues: List<SubtitleCue>, useTranslated: Boolean = false): String {
        if (cues.isEmpty()) return ""
        val sb = StringBuilder()
        var lineNum = 1
        for (cue in cues.sortedBy { it.startMs }) {
            val text = cue.displayText(useTranslated).trim()
            if (text.isEmpty()) continue
            sb.append(lineNum++).append('\n')
            sb.append(formatSrtTimestamp(cue.startMs))
                .append(" --> ")
                .append(formatSrtTimestamp(maxOf(cue.endMs, cue.startMs + 200L)))
                .append('\n')
            sb.append(text).append("\n\n")
        }
        return sb.toString()
    }

    fun formatSrtTimestamp(totalMs: Long): String {
        val clamped = totalMs.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val mins = (clamped % 3_600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1000L
        val millis = clamped % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, millis)
    }

    fun computeSubtitleCacheFile(cacheDir: File, mediaKey: String, suffix: String): File {
        val subsDir = File(cacheDir, "glimpse_subs").apply { if (!exists()) mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(mediaKey.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        val safeSuffix = suffix.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
        return File(subsDir, "${digest}_${safeSuffix}.srt")
    }

    /**
     * Offline script-based source language detector covering Devanagari (hi), Japanese (ja),
     * Korean (ko), Arabic/Urdu (ar), Bengali (bn), Tamil (ta), Telugu (te), Marathi, Chinese (zh),
     * Russian/Ukrainian (ru), and Latin fallback (en).
     */
    fun detectSourceLanguageFromText(sampleText: String): String {
        var devanagari = 0
        var hiraganaKatakana = 0
        var cjk = 0
        var hangul = 0
        var arabic = 0
        var bengali = 0
        var tamil = 0
        var telugu = 0
        var gujarati = 0
        var kannada = 0
        var cyrillic = 0
        var latin = 0

        for (ch in sampleText) {
            val cp = ch.code
            when {
                cp in 0x0900..0x097F -> devanagari++
                cp in 0x3040..0x30FF -> hiraganaKatakana++
                cp in 0x4E00..0x9FFF -> cjk++
                cp in 0xAC00..0xD7AF -> hangul++
                cp in 0x0600..0x06FF -> arabic++
                cp in 0x0980..0x09FF -> bengali++
                cp in 0x0B80..0x0BFF -> tamil++
                cp in 0x0C00..0x0C7F -> telugu++
                cp in 0x0A80..0x0AFF -> gujarati++
                cp in 0x0C80..0x0CFF -> kannada++
                cp in 0x0400..0x04FF -> cyrillic++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
            }
        }
        return when {
            hiraganaKatakana > 0 -> "ja"
            devanagari >= maxOf(2, latin / 2) -> "hi"
            hangul >= 2 -> "ko"
            cjk >= 2 -> "zh"
            tamil >= 2 -> "ta"
            telugu >= 2 -> "te"
            bengali >= 2 -> "bn"
            gujarati >= 2 -> "gu"
            kannada >= 2 -> "kn"
            arabic >= 2 -> "ar"
            cyrillic >= 2 -> "ru"
            else -> "en"
        }
    }
}
