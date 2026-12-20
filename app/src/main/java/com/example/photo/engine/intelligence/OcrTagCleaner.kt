package com.example.photo.engine.intelligence

import java.util.Locale

/**
 * Filters out garbled/non-lexical ML Kit OCR noise tokens (such as `"teiiwa"`, `"aatw"`,
 * `"sretrifeise"`, `"scarrirg"`, `"lterary"`, `"setes"`) while preserving legitimate English/Hindi
 * words, technical acronyms, domains, concept labels, and user-created tags.
 */
object OcrTagCleaner {

    private val KNOWN_SHORT_OR_ACRONYMS = setOf(
        "ai", "ui", "ux", "id", "qr", "pc", "tv", "hd", "4k", "8k", "5g",
        "pdf", "png", "jpg", "jpeg", "svg", "apk", "adb", "sql", "xml", "css", "html",
        "php", "otp", "upi", "ifsc", "gst", "pnr", "rgb", "hdr", "fps", "cpu", "gpu",
        "ram", "ssd", "usb", "url", "api", "sdk", "cli", "git", "ssh", "vpn", "dns",
        "tcp", "udp", "sms", "mms", "ice", "doc", "docs", "ppt", "app", "tax", "pan"
    )

    private val IMPOSSIBLE_INITIAL_BIGRAMS = setOf(
        "lt", "rt", "rk", "rp", "rb", "rd", "rg", "rl", "rm", "rn", "rw",
        "np", "nt", "nd", "nk", "ng", "mb", "mp", "bt", "sr", "dl", "dn", "dp",
        "tl", "bn", "cn", "fm", "fn", "gd", "gm", "gp", "hb", "hl", "hm",
        "hn", "hp", "hr", "ht", "kb", "kd", "kf", "kg", "km", "kp", "kt",
        "lb", "lc", "ld", "lf", "lg", "lh", "lk", "lm", "ln", "lp", "lq",
        "lr", "ls", "lv", "lw", "lx", "lz", "pw", "tw" // keep "tw" only in known words handled below
    ) - setOf("tw")

    private val KNOWN_GARBLED_OCR_NOISE = setOf(
        "setes", "teiiwa", "aatw", "sretrifeise", "scarrirg", "lterary",
        "crasen", "derndeit", "dprompts", "hixawm", "iscering", "rhwsttdere", "v585vevo"
    )

    private val IMPOSSIBLE_FINAL_BIGRAMS = setOf(
        "tw", "dw", "bw", "cw", "fw", "gw", "hw", "jw", "kw", "lw", "mw",
        "nw", "pw", "rw", "sw", "vw", "xw", "zw", "tq", "bq", "dq", "fq",
        "gq", "hq", "jq", "kq", "lq", "mq", "nq", "pq", "rq", "sq", "vq",
        "rg" // block rare OCR endings like "scarrirg"; legitimate exceptions (org/berg) handled explicitly
    )

    private val LEGITIMATE_RG_SUFFIXES = setOf("org", "berg", "burg", "borg")
    private val RARE_OCR_VOWEL_ARTIFACTS = Regex("(?:ii|uu|iw|iy|uw|eii|aae|uoo|aa[bcdfghjklmnpqrstvwxyz]{2}$)")
    private val THREE_REPEAT_CHARS = Regex("(.)\\1\\1")
    private val FOUR_CONSONANTS = Regex("[bcdfghjklmnpqrstvwxyz]{4,}")
    private val THREE_VOWELS = Regex("[aeiouy]{3,}")
    private val ALLOWED_THREE_VOWELS = listOf("eau", "iou", "oue", "uai", "uay", "eou", "ieu", "ioa", "aud", "vid")

    /**
     * Returns `true` if a single token or multi-word tag appears linguistically clean and meaningful.
     */
    fun isPlausibleTag(rawTag: String): Boolean {
        val trimmed = rawTag.trim().trimStart('#').trim()
        if (trimmed.isBlank() || trimmed.length > 48) return false
        // Reject leading/trailing hyphens or double hyphens (classic broken OCR list/bullet noise like "#--t", "#-ath")
        if (trimmed.startsWith('-') || trimmed.endsWith('-') || trimmed.contains("--")) return false

        // Domain names or URLs (e.g., amazon.in, github.com)
        if (trimmed.contains('.') && Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+$").matches(trimmed)) {
            return true
        }

        // Preserve clean multi-word concept labels & phrases (e.g. "Study & Notes", "Dark Mode", "study-notes")
        if (trimmed.contains(' ') || trimmed.contains('&') || trimmed.contains('-')) {
            val words = trimmed.split(Regex("[\\s&/\\-]+")).filter { it.isNotBlank() }
            return words.isNotEmpty() && words.all { part ->
                val pLower = part.lowercase(Locale.ROOT)
                (pLower.length >= 3 || pLower in KNOWN_SHORT_OR_ACRONYMS) && isPlausibleSingleToken(part)
            }
        }

        return isPlausibleSingleToken(trimmed)
    }

    fun isPlausibleSingleToken(token: String): Boolean {
        val clean = token.trim().trimStart('#').trim(',', '.', ':', ';', '!', '?')
        if (clean.isBlank()) return false
        if (clean.startsWith('-') || clean.endsWith('-') || clean.contains("--")) return false
        val lower = clean.lowercase(Locale.ROOT)

        if (lower in KNOWN_GARBLED_OCR_NOISE) return false
        if (lower in KNOWN_SHORT_OR_ACRONYMS) return true

        // Allow valid non-ASCII (e.g., Devanagari/Hindi) words >= 2 letters without ASCII garbage mixed in
        if (clean.any { it.code > 127 }) {
            val letterCount = clean.count { it.isLetter() }
            return letterCount >= 2 && letterCount * 2 >= clean.length
        }

        // Reject mixed symbol garbage
        if (!Regex("^[a-zA-Z0-9_-]+$").matches(lower)) return false

        // Structured alphanumeric codes like "2026", "v8", "1080p", "s01e01", "ERR_404"
        if (Regex("^(?:20\\d{2}|19\\d{2})$").matches(lower)) return true
        if (Regex("^[a-z]+[_-]\\d+$|^s\\d{2}e\\d{2}$|^\\d{3,4}p$", RegexOption.IGNORE_CASE).matches(lower)) return true

        // Pure ASCII alphabetic word plausibility checks
        if (!Regex("^[a-z]+$").matches(lower)) {
            // Digits mixed randomly with short letters (e.g. OCR "l0g1n" / "a2w" / "v585vevo") -> reject
            return lower.contains('_') &&
                !lower.startsWith('_') &&
                !lower.endsWith('_') &&
                lower.length >= 4 &&
                !THREE_REPEAT_CHARS.containsMatchIn(lower)
        }

        if (lower.length < 3 || lower.length > 22) return false
        if (THREE_REPEAT_CHARS.containsMatchIn(lower)) return false
        if (RARE_OCR_VOWEL_ARTIFACTS.containsMatchIn(lower)) return false
        if (lower.startsWith("aa") || lower.startsWith("isc")) return false

        val vowels = lower.count { it in "aeiouy" }
        if (vowels == 0) return false

        val ratio = vowels.toFloat() / lower.length.toFloat()
        if (lower.length >= 5 && (ratio < 0.22f || ratio > 0.65f)) return false

        val firstTwo = lower.take(2)
        if (firstTwo in IMPOSSIBLE_INITIAL_BIGRAMS) return false

        val lastTwo = lower.takeLast(2)
        if (lastTwo in IMPOSSIBLE_FINAL_BIGRAMS && LEGITIMATE_RG_SUFFIXES.none { lower.endsWith(it) }) {
            return false
        }

        if (FOUR_CONSONANTS.containsMatchIn(lower)) return false
        if (Regex("rnd[a-z]{0,2}[ei]{2}").containsMatchIn(lower)) return false

        if (THREE_VOWELS.containsMatchIn(lower) &&
            ALLOWED_THREE_VOWELS.none { lower.contains(it) } &&
            !lower.contains("queue") &&
            !lower.contains("view")
        ) {
            return false
        }

        // Guard common OCR garbled suffix fragments like "setes"
        if (lower.endsWith("irg") || lower.endsWith("tw")) return false

        // Reject 2+ double-consonant sequences typical of garbled OCR
        val doubleConsonants = Regex("([bcdfghjklmnpqrstvwxyz])\\1").findAll(lower).count()
        if (doubleConsonants >= 2 && lower.length <= 10) return false

        return true
    }

    fun sanitizeTags(
        rawTags: List<String>,
        limit: Int = 10
    ): List<String> {
        return rawTags
            .map { it.trim().trimStart('#').trim() }
            .filter { isPlausibleTag(it) }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(limit)
    }
}
