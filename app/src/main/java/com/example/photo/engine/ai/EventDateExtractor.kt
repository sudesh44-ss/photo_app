package com.example.photo.engine.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DetectedCalendarEvent(
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val isAllDay: Boolean,
    val description: String,
    val shortBadgeLabel: String
)

/**
 * Pure on-device OCR Event & Date Parser (zero cloud, zero new ML models).
 * Detects upcoming events from existing ML Kit OCR text and builds pre-filled
 * `ACTION_INSERT` Calendar intents (no `WRITE_CALENDAR` permission required).
 */
object EventDateExtractor {

    private val EVENT_KEYWORDS = listOf(
        "add to calendar", "event time", "event", "raid day", "community day",
        "meeting", "exam", "concert", "webinar", "deadline", "appointment",
        "workshop", "conference", "livestream", "festival", "ticket", "reminder"
    )

    private val NOISE_LINES = setOf(
        "add to calendar", "share", "copy", "save", "close", "done", "cancel",
        "back", "menu", "more", "event time", "local time", "details", "home"
    )

    private val MONTH_MAP = mapOf(
        "jan" to Month.JANUARY, "january" to Month.JANUARY,
        "feb" to Month.FEBRUARY, "february" to Month.FEBRUARY,
        "mar" to Month.MARCH, "march" to Month.MARCH,
        "apr" to Month.APRIL, "april" to Month.APRIL,
        "may" to Month.MAY,
        "jun" to Month.JUNE, "june" to Month.JUNE,
        "jul" to Month.JULY, "july" to Month.JULY,
        "aug" to Month.AUGUST, "august" to Month.AUGUST,
        "sep" to Month.SEPTEMBER, "sept" to Month.SEPTEMBER, "september" to Month.SEPTEMBER,
        "oct" to Month.OCTOBER, "october" to Month.OCTOBER,
        "nov" to Month.NOVEMBER, "november" to Month.NOVEMBER,
        "dec" to Month.DECEMBER, "december" to Month.DECEMBER
    )

    // Matches "January 9, 2027", "Jan 9 2027", "Jan 9"
    private val REGEX_MONTH_DAY_YEAR = Regex(
        """\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+(\d{1,2})(?:st|nd|rd|th)?(?:\s*,?\s*(\d{4}))?\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches "9 Jan 2027", "9 January, 2027"
    private val REGEX_DAY_MONTH_YEAR = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?\s+(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)(?:\s*,?\s*(\d{4}))?\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches "2027-01-09"
    private val REGEX_ISO_DATE = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")

    // Matches "09/01/2027" (DD/MM/YYYY)
    private val REGEX_SLASH_DATE = Regex("""\b(\d{1,2})/(\d{1,2})/(\d{4})\b""")

    // Matches "2:00 PM – 5:00 PM", "2 p.m. to 5 p.m.", "14:00 - 17:00"
    private val REGEX_TIME_RANGE = Regex(
        """\b(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?\s*(?:–|—|-|to)\s*(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches single time "2:00 PM", "14:30"
    private val REGEX_SINGLE_TIME = Regex(
        """\b(\d{1,2}):(\d{2})\s*(a\.?m\.?|p\.?m\.?)?\b""",
        RegexOption.IGNORE_CASE
    )

    fun extract(
        ocrText: String?,
        imageTitle: String? = null,
        nowDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DetectedCalendarEvent? {
        val raw = ocrText?.trim().orEmpty()
        if (raw.length < 6) return null

        val lower = raw.lowercase(Locale.ROOT)
        val hasEventKeyword = EVENT_KEYWORDS.any { lower.contains(it) }

        val dateMatch = findBestDate(raw, nowDate) ?: return null
        val (date, dateLineIndex) = dateMatch

        // Past-date guard: only suggest today or future dates
        if (date.isBefore(nowDate)) return null

        val timeRange = parseTimeRange(raw)
        val singleTime = if (timeRange == null) parseSingleTime(raw) else null

        // Confidence filter: require either a clear time range OR an event keyword
        if (timeRange == null && !hasEventKeyword) return null

        val isAllDay = timeRange == null && singleTime == null
        val startTime = timeRange?.first ?: singleTime ?: LocalTime.of(9, 0)
        val endTime = timeRange?.second ?: startTime.plusHours(1)

        val startMillis = ZonedDateTime.of(date, startTime, zoneId).toInstant().toEpochMilli()
        val endDate = if (!isAllDay && !endTime.isAfter(startTime)) date.plusDays(1) else date
        val endMillis = if (isAllDay) {
            ZonedDateTime.of(date.plusDays(1), LocalTime.MIDNIGHT, zoneId).toInstant().toEpochMilli()
        } else {
            ZonedDateTime.of(endDate, endTime, zoneId).toInstant().toEpochMilli()
        }

        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        val title = extractTitle(lines, dateLineIndex, imageTitle)
        val shortDate = date.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        val badgeLabel = if (isAllDay) {
            shortDate
        } else {
            val tFmt = startTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
            "$shortDate, $tFmt"
        }

        val desc = lines.take(4).joinToString(" • ").take(280)
        return DetectedCalendarEvent(
            title = title,
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            isAllDay = isAllDay,
            description = desc,
            shortBadgeLabel = badgeLabel
        )
    }

    private fun findBestDate(raw: String, nowDate: LocalDate): Pair<LocalDate, Int>? {
        val lines = raw.lines()
        for ((idx, line) in lines.withIndex()) {
            REGEX_MONTH_DAY_YEAR.find(line)?.let { m ->
                val month = MONTH_MAP[m.groupValues[1].lowercase(Locale.ROOT)] ?: return@let
                val day = m.groupValues[2].toIntOrNull() ?: return@let
                val year = m.groupValues[3].toIntOrNull() ?: inferYear(month, day, nowDate)
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it to idx }
            }
            REGEX_DAY_MONTH_YEAR.find(line)?.let { m ->
                val day = m.groupValues[1].toIntOrNull() ?: return@let
                val month = MONTH_MAP[m.groupValues[2].lowercase(Locale.ROOT)] ?: return@let
                val year = m.groupValues[3].toIntOrNull() ?: inferYear(month, day, nowDate)
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it to idx }
            }
            REGEX_ISO_DATE.find(line)?.let { m ->
                val year = m.groupValues[1].toIntOrNull() ?: return@let
                val month = m.groupValues[2].toIntOrNull() ?: return@let
                val day = m.groupValues[3].toIntOrNull() ?: return@let
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it to idx }
            }
            REGEX_SLASH_DATE.find(line)?.let { m ->
                val day = m.groupValues[1].toIntOrNull() ?: return@let
                val month = m.groupValues[2].toIntOrNull() ?: return@let
                val year = m.groupValues[3].toIntOrNull() ?: return@let
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it to idx }
            }
        }
        return null
    }

    private fun inferYear(month: Month, day: Int, nowDate: LocalDate): Int {
        val candidate = runCatching { LocalDate.of(nowDate.year, month, day) }.getOrNull()
        return if (candidate != null && candidate.isBefore(nowDate)) nowDate.year + 1 else nowDate.year
    }

    private fun parseTimeRange(raw: String): Pair<LocalTime, LocalTime>? {
        val m = REGEX_TIME_RANGE.find(raw) ?: return null
        val h1 = m.groupValues[1].toIntOrNull() ?: return null
        val min1 = m.groupValues[2].toIntOrNull() ?: 0
        val mer1 = m.groupValues[3].lowercase(Locale.ROOT).replace(".", "")
        val h2 = m.groupValues[4].toIntOrNull() ?: return null
        val min2 = m.groupValues[5].toIntOrNull() ?: 0
        val mer2 = m.groupValues[6].lowercase(Locale.ROOT).replace(".", "")

        // Must have at least one meridiem OR colon-based 24h times to avoid matching date ranges like "1 - 5"
        val hasMeridiem = mer1.isNotEmpty() || mer2.isNotEmpty()
        val hasColon = m.groupValues[2].isNotEmpty() && m.groupValues[5].isNotEmpty()
        if (!hasMeridiem && !hasColon) return null

        val effectiveMer1 = mer1.ifEmpty { mer2 }
        val start = toLocalTime(h1, min1, effectiveMer1) ?: return null
        val end = toLocalTime(h2, min2, mer2) ?: return null
        return start to end
    }

    private fun parseSingleTime(raw: String): LocalTime? {
        val m = REGEX_SINGLE_TIME.find(raw) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val mer = m.groupValues[3].lowercase(Locale.ROOT).replace(".", "")
        return toLocalTime(h, min, mer)
    }

    private fun toLocalTime(hourRaw: Int, minute: Int, meridiem: String): LocalTime? {
        if (minute !in 0..59) return null
        val hour = when (meridiem) {
            "am" -> {
                if (hourRaw !in 1..12) return null
                if (hourRaw == 12) 0 else hourRaw
            }
            "pm" -> {
                if (hourRaw !in 1..12) return null
                if (hourRaw == 12) 12 else hourRaw + 12
            }
            else -> {
                if (hourRaw !in 0..23) return null
                hourRaw
            }
        }
        return runCatching { LocalTime.of(hour, minute) }.getOrNull()
    }

    private fun extractTitle(lines: List<String>, dateLineIndex: Int, fallback: String?): String {
        val candidateLines = lines
            .filterIndexed { idx, line ->
                val lower = line.lowercase(Locale.ROOT)
                idx != dateLineIndex &&
                    line.length in 4..80 &&
                    lower !in NOISE_LINES &&
                    !lower.startsWith("http") &&
                    !REGEX_TIME_RANGE.containsMatchIn(line) &&
                    !Regex("""^\d{1,2}:\d{2}\b""").containsMatchIn(line) &&
                    !line.all { it.isDigit() || it == '%' || it == ':' || it == ' ' }
            }
        val preferred = candidateLines.firstOrNull { line ->
            val l = line.lowercase(Locale.ROOT)
            l.contains("day") || l.contains("event") || l.contains("meeting") ||
                l.contains("concert") || l.contains("exam") || l.contains("webinar") ||
                l.contains("raid")
        } ?: candidateLines.firstOrNull()
        return preferred ?: fallback?.takeIf { it.isNotBlank() } ?: "Event Reminder"
    }

    fun openCalendarWithEvent(context: Context, event: DetectedCalendarEvent) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, event.title)
            putExtra(CalendarContract.Events.DESCRIPTION, event.description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startTimeMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endTimeMillis)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, event.isAllDay)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No calendar app found", Toast.LENGTH_SHORT).show()
        }
    }
}
