package com.example.photo.engine.features

import com.example.photo.engine.ocr.NormalizedOcrResult
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

/**
 * Structured entities detected from OCR text.
 */
data class ExtractedEntities(
    val urls: List<String> = emptyList(),
    val domains: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val upiIds: List<String> = emptyList(),
    val phoneNumbers: List<String> = emptyList(),
    val errorCodes: List<String> = emptyList(),
    val httpStatusCodes: List<Int> = emptyList(),
    val filePaths: List<String> = emptyList(),
    val currencies: List<String> = emptyList(),
    val detectedDateStrings: List<String> = emptyList()
)

/**
 * Indicators evaluating whether the text represents programming source code or stack traces.
 */
data class CodeIndicators(
    val isCodeLikely: Boolean = false,
    val languageHint: String? = null,
    val detectedKeywords: List<String> = emptyList(),
    val hasStackTrace: Boolean = false
)

/**
 * Lightweight visual and geometrical signals extracted from image metadata.
 */
data class VisualSignals(
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val isPortrait: Boolean,
    val isStandardScreenRatio: Boolean,
    val textDensity: Float // Words per megapixels
)

/**
 * Temporal context for screenshot discovery and clustering.
 */
data class TemporalContext(
    val timestamp: Long,
    val hourOfDay: Int,
    val dayOfWeek: Int,
    val isWeekend: Boolean
)

/**
 * Comprehensive feature set extracted from an image, its OCR text, and metadata.
 */
data class ExtractedFeatures(
    val imageId: Long,
    val keywords: List<String>,
    val entities: ExtractedEntities,
    val codeIndicators: CodeIndicators,
    val visualSignals: VisualSignals,
    val temporalContext: TemporalContext,
    val sanitizedSearchTerms: List<String>
)

/**
 * Offline feature extraction engine that analyzes normalized OCR tokens,
 * detects entities, code syntax, technical terms, and extracts visual geometry.
 */
class FeatureExtractionEngine {

    companion object {
        // Entity regular expressions
        private val URL_REGEX = Pattern.compile(
            "\\b(?:https?://|www\\.)[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(?:/[^\\s]*)?",
            Pattern.CASE_INSENSITIVE
        )
        private val DOMAIN_REGEX = Pattern.compile(
            "\\b[a-zA-Z0-9.-]+\\.(?:com|org|net|edu|gov|io|in|dev|ai|app|co|tech|me)\\b",
            Pattern.CASE_INSENSITIVE
        )
        private val EMAIL_REGEX = Pattern.compile(
            "\\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\\b"
        )
        // Common Indian and global UPI handles (e.g., username@okaxis, user@paytm, user@upi)
        private val UPI_REGEX = Pattern.compile(
            "\\b[a-zA-Z0-9.\\-_]{2,64}@(okaxis|okhdfcbank|okicici|oksbi|paytm|upi|gpay|ybl|axl|apl|barodampay|federal)\\b",
            Pattern.CASE_INSENSITIVE
        )
        private val PHONE_REGEX = Pattern.compile(
            "\\b(?:\\+?91[\\-\\s]?)?[6-9]\\d{4}[\\-\\s]?\\d{5}\\b|\\b\\(?\\d{3}\\)?[\\-\\s]?\\d{3}[\\-\\s]?\\d{4}\\b"
        )
        private val ERROR_PATTERN = Pattern.compile(
            "\\b([A-Za-z]+Exception|[A-Za-z]+Error|ERR_[A-Z0-9_]+|FATAL|NullPointerException|OutOfMemory|SyntaxError|TypeError|ReferenceError)\\b"
        )
        private val HTTP_STATUS_PATTERN = Pattern.compile(
            "\\b(?:HTTP\\s*)?(400|401|403|404|405|408|409|429|500|502|503|504)\\b"
        )
        private val FILE_PATH_PATTERN = Pattern.compile(
            "(?:/[a-zA-Z0-9._\\-]+){2,}|(?:[a-zA-Z]:\\\\[a-zA-Z0-9._\\-]+(?:\\\\[a-zA-Z0-9._\\-]+)*)"
        )
        private val CURRENCY_PATTERN = Pattern.compile(
            "(?:₹|Rs\\.?|INR|\\$|€|£)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE
        )
        private val DATE_PATTERN = Pattern.compile(
            "\\b(?:\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2},?\\s+\\d{4})\\b",
            Pattern.CASE_INSENSITIVE
        )

        // Privacy sensitive patterns to sanitize / redact
        private val CREDIT_CARD_PATTERN = Pattern.compile("\\b(?:\\d{4}[-\\s]?){3}\\d{4}\\b")
        private val OTP_PATTERN = Pattern.compile("\\b(?:OTP|code|pin|verification)\\s*(?:is|:)?\\s*(\\d{4,8})\\b", Pattern.CASE_INSENSITIVE)

        // Programming languages syntax patterns
        private val KOTLIN_KEYWORDS = setOf("val", "var", "fun", "class", "override", "suspend", "coroutine", "flow", "compose", "composable")
        private val JAVA_KEYWORDS = setOf("public", "private", "protected", "void", "static", "implements", "extends", "throws", "new")
        private val PYTHON_KEYWORDS = setOf("def", "import", "elif", "except", "lambda", "self", "yield", "async", "await", "__init__")
        private val JS_TS_KEYWORDS = setOf("const", "let", "function", "export", "console.log", "interface", "type", "async", "await", "promise")
        private val SQL_KEYWORDS = setOf("select", "insert", "update", "delete", "create", "alter", "table", "from", "where", "group by", "order by")

        // Stopwords for keyword extraction
        private val STOPWORDS = setOf(
            "the", "and", "is", "in", "to", "of", "it", "with", "as", "for", "on", "at", "by", "this",
            "that", "from", "or", "an", "be", "are", "from", "was", "we", "you", "they", "he", "she",
            "but", "not", "what", "all", "were", "when", "your", "can", "said", "there", "use", "each",
            "which", "she", "do", "how", "their", "if", "will", "up", "other", "about", "out", "many",
            "then", "them", "these", "so", "some", "her", "would", "make", "like", "him", "into", "time",
            "has", "look", "two", "more", "go", "see", "no", "way", "could", "my", "than", "first", "water",
            "been", "call", "who", "oil", "its", "now", "find", "am", "pm", "today", "yesterday"
        )
    }

    /**
     * Extracts features combining OCR results, image metadata, and temporal information.
     */
    fun extractFeatures(
        imageId: Long,
        ocrResult: NormalizedOcrResult,
        width: Int,
        height: Int,
        dateAddedTimestamp: Long
    ): ExtractedFeatures {
        val rawText = ocrResult.fullText

        // 1. Sanitize text for privacy (redact credit cards and OTPs)
        val sanitizedText = sanitizeSensitiveData(rawText)

        // 2. Extract entities
        val entities = extractEntities(sanitizedText)

        // 3. Extract keywords
        val keywords = extractSignificantKeywords(sanitizedText, ocrResult.wordCount)

        // 4. Code & stack trace indicators
        val codeIndicators = detectCodeIndicators(sanitizedText)

        // 5. Visual geometry signals
        val visualSignals = computeVisualSignals(width, height, ocrResult.wordCount)

        // 6. Temporal context
        val temporalContext = computeTemporalContext(dateAddedTimestamp)

        // 7. Sanitize search terms for FTS indexing
        val searchTerms = (keywords + entities.domains + entities.errorCodes + entities.urls)
            .map { it.lowercase(Locale.ROOT).trim() }
            .filter { it.length >= 2 }
            .distinct()

        return ExtractedFeatures(
            imageId = imageId,
            keywords = keywords,
            entities = entities,
            codeIndicators = codeIndicators,
            visualSignals = visualSignals,
            temporalContext = temporalContext,
            sanitizedSearchTerms = searchTerms
        )
    }

    private fun sanitizeSensitiveData(text: String): String {
        var clean = CREDIT_CARD_PATTERN.matcher(text).replaceAll("[REDACTED_CARD]")
        clean = OTP_PATTERN.matcher(clean).replaceAll("[REDACTED_OTP]")
        return clean
    }

    private fun extractEntities(text: String): ExtractedEntities {
        val urls = mutableListOf<String>()
        val urlMatcher = URL_REGEX.matcher(text)
        while (urlMatcher.find()) {
            urls.add(urlMatcher.group())
        }

        val domains = mutableListOf<String>()
        val domainMatcher = DOMAIN_REGEX.matcher(text)
        while (domainMatcher.find()) {
            domains.add(domainMatcher.group().lowercase(Locale.ROOT))
        }

        val emails = mutableListOf<String>()
        val emailMatcher = EMAIL_REGEX.matcher(text)
        while (emailMatcher.find()) {
            emails.add(emailMatcher.group().lowercase(Locale.ROOT))
        }

        val upiIds = mutableListOf<String>()
        val upiMatcher = UPI_REGEX.matcher(text)
        while (upiMatcher.find()) {
            upiIds.add(upiMatcher.group().lowercase(Locale.ROOT))
        }

        val phones = mutableListOf<String>()
        val phoneMatcher = PHONE_REGEX.matcher(text)
        while (phoneMatcher.find()) {
            phones.add(phoneMatcher.group())
        }

        val errorCodes = mutableListOf<String>()
        val errMatcher = ERROR_PATTERN.matcher(text)
        while (errMatcher.find()) {
            errorCodes.add(errMatcher.group())
        }

        val httpCodes = mutableListOf<Int>()
        val httpMatcher = HTTP_STATUS_PATTERN.matcher(text)
        while (httpMatcher.find()) {
            val codeStr = httpMatcher.group(1) ?: httpMatcher.group()
            codeStr.toIntOrNull()?.let { httpCodes.add(it) }
        }

        val filePaths = mutableListOf<String>()
        val pathMatcher = FILE_PATH_PATTERN.matcher(text)
        while (pathMatcher.find()) {
            filePaths.add(pathMatcher.group())
        }

        val currencies = mutableListOf<String>()
        val currMatcher = CURRENCY_PATTERN.matcher(text)
        while (currMatcher.find()) {
            currencies.add(currMatcher.group())
        }

        val dates = mutableListOf<String>()
        val dateMatcher = DATE_PATTERN.matcher(text)
        while (dateMatcher.find()) {
            dates.add(dateMatcher.group())
        }

        return ExtractedEntities(
            urls = urls.distinct(),
            domains = domains.distinct(),
            emails = emails.distinct(),
            upiIds = upiIds.distinct(),
            phoneNumbers = phones.distinct(),
            errorCodes = errorCodes.distinct(),
            httpStatusCodes = httpCodes.distinct(),
            filePaths = filePaths.distinct(),
            currencies = currencies.distinct(),
            detectedDateStrings = dates.distinct()
        )
    }

    private fun extractSignificantKeywords(text: String, wordCount: Int): List<String> {
        if (text.isBlank()) return emptyList()

        // Clean punctuation and tokenize, filtering non-lexical OCR gibberish
        val tokens = text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-zA-Z0-9_\\-\\s]"), " ")
            .split(Regex("\\s+"))
            .filter {
                it.length > 2 &&
                    !STOPWORDS.contains(it) &&
                    !it.matches(Regex("\\d+")) &&
                    com.example.photo.engine.intelligence.OcrTagCleaner.isPlausibleSingleToken(it)
            }

        // Frequency mapping
        val freqMap = mutableMapOf<String, Int>()
        for (token in tokens) {
            freqMap[token] = freqMap.getOrDefault(token, 0) + 1
        }

        // Rank by TF score
        return freqMap.entries
            .sortedByDescending { it.value }
            .take(25)
            .map { it.key }
    }

    private fun detectCodeIndicators(text: String): CodeIndicators {
        val lowerText = text.lowercase(Locale.ROOT)
        val tokens = lowerText.split(Regex("\\s+|\\(|\\)|\\[|\\]|\\{|\\}|;|,|\\.")).toSet()

        val matchedKotlin = tokens.intersect(KOTLIN_KEYWORDS)
        val matchedJava = tokens.intersect(JAVA_KEYWORDS)
        val matchedPython = tokens.intersect(PYTHON_KEYWORDS)
        val matchedJs = tokens.intersect(JS_TS_KEYWORDS)
        val matchedSql = tokens.intersect(SQL_KEYWORDS)

        val hasStackTrace = lowerText.contains("at ") && (
            lowerText.contains("exception") ||
            lowerText.contains("fatal exception") ||
            lowerText.contains("caused by:") ||
            lowerText.contains("stack trace")
        )

        val langHints = mutableListOf<Pair<String, Int>>()
        if (matchedKotlin.isNotEmpty()) langHints.add("Kotlin" to matchedKotlin.size)
        if (matchedJava.isNotEmpty()) langHints.add("Java" to matchedJava.size)
        if (matchedPython.isNotEmpty()) langHints.add("Python" to matchedPython.size)
        if (matchedJs.isNotEmpty()) langHints.add("JavaScript/TypeScript" to matchedJs.size)
        if (matchedSql.isNotEmpty()) langHints.add("SQL" to matchedSql.size)

        val topLang = langHints.maxByOrNull { it.second }
        val totalKeywords = (matchedKotlin + matchedJava + matchedPython + matchedJs + matchedSql).toList()

        val isCode = totalKeywords.size >= 2 || hasStackTrace || text.contains("fun ") || text.contains("class ")

        return CodeIndicators(
            isCodeLikely = isCode,
            languageHint = if (isCode) topLang?.first else null,
            detectedKeywords = totalKeywords,
            hasStackTrace = hasStackTrace
        )
    }

    private fun computeVisualSignals(width: Int, height: Int, wordCount: Int): VisualSignals {
        val safeW = if (width > 0) width else 1080
        val safeH = if (height > 0) height else 2400
        val aspect = safeH.toFloat() / safeW.toFloat()
        val isPortrait = safeH >= safeW

        // Standard mobile screenshot aspect ratios: 16:9 (1.77), 18:9 (2.0), 19.5:9 (2.16), 20:9 (2.22), 21:9 (2.33)
        val isStandardScreen = (aspect in 1.70f..2.40f) || (1f / aspect in 1.70f..2.40f)

        val megaPixels = (safeW.toLong() * safeH) / 1_000_000.0f
        val textDensity = if (megaPixels > 0.1f) wordCount / megaPixels else wordCount.toFloat()

        return VisualSignals(
            width = safeW,
            height = safeH,
            aspectRatio = aspect,
            isPortrait = isPortrait,
            isStandardScreenRatio = isStandardScreen,
            textDensity = textDensity
        )
    }

    private fun computeTemporalContext(timestampMs: Long): TemporalContext {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (timestampMs > 0) timestampMs else System.currentTimeMillis()
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY

        return TemporalContext(
            timestamp = cal.timeInMillis,
            hourOfDay = hour,
            dayOfWeek = dayOfWeek,
            isWeekend = isWeekend
        )
    }
}
