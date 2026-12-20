package com.example.photo.engine.player

import com.example.photo.ui.screens.player.CinematicIdlePausePolicy
import java.util.Locale

/**
 * Smart filename filter and show/movie parser for background ClearLogo prefetching
 * and one-time Videos folder clean-title onboarding hints.
 */
object SeriesMetadataParser {

    private const val MIN_COMMERCIAL_DURATION_MS = 120_000L // 2 minutes

    private val PERSONAL_PREFIX_REGEX = Regex(
        """(?i)^(?:VID|IMG|PXL|MVIMG|DSC|REC|WIN|SCREEN[_\s-]?RECORD(?:ER|ING)?|SCR|SCREENSHOT|CAMERA|WA|WHATSAPP|SNAPCHAT|GEMINI[_\s-]?GENERATED)[_\s.\-]?\d*.*$"""
    )

    private val SERIES_SIGNAL_REGEX = Regex(
        """(?i)(?:\bS\d{1,2}\s*[-_.\s]*E(?:P|PISODE)?\s*\d{1,3}\b|\b\d{1,2}x\d{2,3}\b|\b(?:Season|Ep|Episode)\s*[-_.\s]*\d{1,3}\b)"""
    )

    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

    private val MEDIA_RELEASE_TAG_REGEX = Regex(
        """(?i)\b(2160p|1080p|720p|480p|4k|uhd|fhd|web[-\s]?dl|webrip|bluray|bdrip|brrip|hdrip|hevc|x264|x265|h264|h265|av1|dual\s*audio|hindi|esub|esubs)\b"""
    )

    private val HEX_HASH_REGEX = Regex("""^[0-9a-fA-F_-]{8,}$""")
    private val TIMESTAMP_OR_DIGITS_REGEX = Regex("""^[\d_\-\s]{6,}$""")

    fun parse(filename: String, folderName: String? = null): ParsedMediaTitle {
        return MediaTitleArtResolver.parseFilenameMetadata(filename, folderName)
    }

    /**
     * Returns true ONLY when a newly downloaded video looks like a commercial Movie or TV/Web Series
     * (`>= 2 min`, not a personal/camera/WhatsApp/screenrecording/gibberish filename, and has series,
     * release year, or media-rip tags).
     */
    fun isLikelyMediaTitle(displayName: String, durationMs: Long): Boolean {
        val stem = CinematicIdlePausePolicy.stripVideoExtension(displayName).trim()
        if (stem.isBlank() || stem == "Untitled Video") return false
        if (durationMs in 1L until MIN_COMMERCIAL_DURATION_MS) return false
        if (durationMs <= 0L) return false
        if (isPersonalOrCameraFilename(stem)) return false
        if (isGibberishFilename(displayName)) return false

        val hasSeriesSignal = SERIES_SIGNAL_REGEX.containsMatchIn(stem)
        val hasYearSignal = YEAR_REGEX.containsMatchIn(stem)
        val hasMediaTag = MEDIA_RELEASE_TAG_REGEX.containsMatchIn(stem)
        return hasSeriesSignal || hasYearSignal || hasMediaTag
    }

    fun isPersonalOrCameraFilename(stemOrFilename: String): Boolean {
        val stem = CinematicIdlePausePolicy.stripVideoExtension(stemOrFilename).trim()
        if (stem.isBlank()) return true
        return PERSONAL_PREFIX_REGEX.matches(stem) || TIMESTAMP_OR_DIGITS_REGEX.matches(stem)
    }

    /**
     * Detects unreadable downloader/random filenames (e.g., `djdjfkkrkejd.mkv`, `xkqptzmwvr.mp4`,
     * or hex/hash strings) while never flagging readable movie/series titles or camera/screenrecording files.
     */
    fun isGibberishFilename(displayName: String): Boolean {
        val stem = CinematicIdlePausePolicy.stripVideoExtension(displayName).trim()
        if (stem.length < 6) return false
        if (isPersonalOrCameraFilename(stem)) return false
        if (SERIES_SIGNAL_REGEX.containsMatchIn(stem) || MEDIA_RELEASE_TAG_REGEX.containsMatchIn(stem)) {
            return false
        }
        if (HEX_HASH_REGEX.matches(stem)) return true

        val tokens = stem.split(Regex("""[\s._\-]+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false

        // Multi-word readable filenames are almost never gibberish unless most long tokens are unreadable
        val significantTokens = tokens.filter { it.length >= 5 }
        if (significantTokens.isEmpty()) return false

        if (tokens.size == 1) {
            return isGibberishToken(tokens.first())
        }

        val gibberishCount = significantTokens.count { isGibberishToken(it) }
        return gibberishCount == significantTokens.size && significantTokens.any { it.length >= 8 }
    }

    private fun isGibberishToken(token: String): Boolean {
        val lower = token.lowercase(Locale.ROOT)
        if (lower.length < 7) return false
        val letters = lower.filter { it in 'a'..'z' }
        val digits = lower.count { it.isDigit() }
        if (letters.length < 4 && digits >= 4) return true
        if (digits.toFloat() / lower.length.toFloat() >= 0.45f && !YEAR_REGEX.matches(lower)) {
            return true
        }

        val vowels = letters.count { it in "aeiouy" }
        val vowelRatio = if (letters.isNotEmpty()) vowels.toFloat() / letters.length.toFloat() else 0f
        if (letters.length >= 7 && vowelRatio < 0.18f) return true

        var maxConsonantRun = 0
        var curRun = 0
        for (ch in letters) {
            if (ch in "aeiouy") {
                curRun = 0
            } else {
                curRun++
                if (curRun > maxConsonantRun) maxConsonantRun = curRun
            }
        }
        if (maxConsonantRun >= 5) return true

        // Single unbroken random token with frequent rare consonant bigrams / repeated pairs
        if (letters.length >= 10 && vowelRatio < 0.25f) return true
        return false
    }
}
