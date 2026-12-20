package com.example.photo.engine.intelligence

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class EphemeralCategory(
    val id: String,
    val label: String,
    val shortLabel: String
) {
    OTP("OTP", "OTP & Verification Code", "OTP Codes"),
    QR_PASS("QR_PASS", "Temporary QR & Wi-Fi Passes", "QR & Wi-Fi"),
    TICKET("TICKET", "Transit & Event Tickets", "Tickets"),
    PAYMENT("PAYMENT", "Transient Payment & Order Status", "Payment Receipts");

    companion object {
        fun fromId(id: String?): EphemeralCategory? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }

        fun defaultEnabledIds(): Set<String> = entries.map { it.id }.toSet()
    }
}

enum class EphemeralExpiryWindow(val hours: Int, val label: String) {
    HOURS_24(24, "24 Hours"),
    DAYS_3(72, "3 Days"),
    DAYS_7(168, "7 Days");

    companion object {
        fun fromHours(hours: Int): EphemeralExpiryWindow = when {
            hours <= 24 -> HOURS_24
            hours <= 72 -> DAYS_3
            else -> DAYS_7
        }
    }
}

enum class EphemeralExpiryAction(val id: String, val label: String, val pillVerb: String) {
    RECYCLE_BIN("RECYCLE_BIN", "Move to Recycle Bin", "Auto-Deletes"),
    AUTO_ARCHIVE("AUTO_ARCHIVE", "Auto-Archive", "Auto-Archives");

    companion object {
        fun fromId(id: String?): EphemeralExpiryAction =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: RECYCLE_BIN
    }
}

data class EphemeralClassificationResult(
    val category: EphemeralCategory,
    val suggestedExpiresAtMs: Long,
    val confidence: Float,
    val matchedReason: String
)

/**
 * Pure on-device ephemeral capture intent detector.
 *
 * Identifies temporary captures (OTPs, temporary Wi-Fi/QR passes, transit/event tickets,
 * transient payment/order statuses) without misclassifying formal legal/tax documents or
 * normal personal photographs.
 */
object EphemeralIntentDetector {

    private const val HOUR_MS = 60L * 60L * 1000L
    private const val DAY_MS = 24L * HOUR_MS
    private const val MAX_FUTURE_TICKET_HORIZON_MS = 180L * DAY_MS

    private val OTP_KEYWORD_REGEX = Regex(
        """\b(?:otp|one[\s-]*time[\s-]*(?:password|passcode|pin|code)|verification\s*(?:code|pin)|security\s*code|login\s*code|auth\s*code|2fa|passcode)\b""",
        RegexOption.IGNORE_CASE
    )
    private val OTP_CONTEXT_REGEX = Regex(
        """\b(?:do\s+not\s+share|never\s+share|valid\s+for\s+\d+\s*(?:min|mins|minutes|sec|seconds)|expires\s+in\s+\d+\s*(?:min|mins|minutes))\b""",
        RegexOption.IGNORE_CASE
    )
    private val OTP_CODE_REGEX = Regex("""\b\d{4,8}\b""")

    private val QR_PASS_REGEX = Regex(
        """\b(?:wi[\s-]*fi|wifi|ssid|wpa2?|wpa3?|gate\s*pass|visitor\s*pass|entry\s*pass|boarding\s*qr|token\s*no|queue\s*no|parcel\s*locker|pickup\s*code|pickup\s*pin|scan\s*(?:to\s*)?(?:enter|unlock|connect|pickup))\b""",
        RegexOption.IGNORE_CASE
    )

    private val TICKET_KEYWORD_REGEX = Regex(
        """\b(?:pnr|irctc|boarding\s*pass|e[\s-]*ticket|flight\s*(?:ticket|no)|train\s*(?:ticket|no)|metro\s*(?:ticket|qr)|bus\s*ticket|movie\s*ticket|bookmyshow|admit\s*one|seat\s*(?:no|number)?|coach\s*[a-z]\d+|departure|gate\s*[a-z0-9]{1,4}|platform\s*no|showtime|event\s*pass)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PAYMENT_STATUS_REGEX = Regex(
        """\b(?:payment\s*successful|paid\s*successfully|paid\s*to|money\s*sent|transaction\s*(?:successful|completed|id)|upi\s*ref|utr\s*(?:no|number)?|order\s*(?:confirmed|placed|shipped|dispatched)|out\s*for\s*delivery|arriving\s*(?:today|tomorrow)|delivery\s*(?:pin|code|partner)|track\s*order)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PERMANENT_DOC_GUARD_REGEX = Regex(
        """\b(?:income\s*tax|form\s*16|salary\s*slip|pay\s*slip|tax\s*return|itr[\s-]*[1-7]|aadhaar|passport|pan\s*card|driving\s*licen[cs]e|degree\s*certificate|marksheet|transcript|balance\s*sheet|audit\s*report|lease\s*agreement|offer\s*letter|contract)\b""",
        RegexOption.IGNORE_CASE
    )

    private val DATE_PATTERNS = listOf(
        SimpleDateFormat("dd MMM yyyy", Locale.US),
        SimpleDateFormat("dd-MMM-yyyy", Locale.US),
        SimpleDateFormat("dd/MM/yyyy", Locale.US),
        SimpleDateFormat("dd-MM-yyyy", Locale.US),
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    ).onEach { it.isLenient = false }

    private val DATE_CANDIDATE_REGEX = Regex(
        """\b(?:\d{1,2}\s+[A-Za-z]{3}\s+\d{4}|\d{1,2}-[A-Za-z]{3}-\d{4}|\d{1,2}[/-]\d{1,2}[/-]\d{4}|\d{4}-\d{2}-\d{2})\b"""
    )

    fun classify(
        ocrText: String?,
        semanticLabel: String? = null,
        detectedConcepts: List<String> = emptyList(),
        folderHint: String? = null,
        isScreenshot: Boolean = true,
        captureTimestampMs: Long = System.currentTimeMillis(),
        defaultWindowHours: Int = 72,
        nowMs: Long = System.currentTimeMillis()
    ): EphemeralClassificationResult? {
        val text = ocrText?.trim().orEmpty()
        val combinedHints = buildString {
            append(semanticLabel.orEmpty())
            append(' ')
            append(detectedConcepts.joinToString(" "))
            append(' ')
            append(folderHint.orEmpty())
        }

        // Guard formal identity/tax/academic documents from ever being auto-flagged
        if (text.isNotBlank() && PERMANENT_DOC_GUARD_REGEX.containsMatchIn(text)) {
            return null
        }

        val safeAnchorMs = if (captureTimestampMs > 0L) captureTimestampMs else nowMs
        val safeWindowHours = defaultWindowHours.coerceIn(1, 30 * 24)
        val defaultExpiryMs = computeManualExpiryTimestamp(safeWindowHours, safeAnchorMs, nowMs)

        // 1. OTP & Verification Codes (highest ephemerality confidence)
        val hasOtpKeyword = text.isNotBlank() && OTP_KEYWORD_REGEX.containsMatchIn(text)
        val hasOtpContext = text.isNotBlank() && OTP_CONTEXT_REGEX.containsMatchIn(text)
        val hasOtpDigits = text.isNotBlank() && OTP_CODE_REGEX.containsMatchIn(text)
        if ((hasOtpKeyword && hasOtpDigits) || (hasOtpKeyword && hasOtpContext) || (hasOtpContext && hasOtpDigits && isScreenshot)) {
            return EphemeralClassificationResult(
                category = EphemeralCategory.OTP,
                suggestedExpiresAtMs = defaultExpiryMs,
                confidence = if (hasOtpKeyword && hasOtpDigits) 0.94f else 0.84f,
                matchedReason = "OTP or verification code"
            )
        }

        // 2. Transit & Event Tickets (supports extracted future travel/event dates)
        val hasTicketText = text.isNotBlank() && TICKET_KEYWORD_REGEX.containsMatchIn(text)
        val hasTicketSemantic = semanticLabel?.contains("ticket", ignoreCase = true) == true ||
            semanticLabel?.contains("boarding", ignoreCase = true) == true
        if (hasTicketText || (hasTicketSemantic && isScreenshot && text.length >= 20)) {
            val extractedEventExpiry = extractFutureEventExpiryMs(text, safeAnchorMs, nowMs)
            val suggestedExpiry = maxOf(defaultExpiryMs, extractedEventExpiry ?: defaultExpiryMs)
            return EphemeralClassificationResult(
                category = EphemeralCategory.TICKET,
                suggestedExpiresAtMs = suggestedExpiry,
                confidence = if (hasTicketText) 0.90f else 0.78f,
                matchedReason = if (extractedEventExpiry != null) "Ticket with event date" else "Transit or event ticket"
            )
        }

        // 3. Temporary QR & Wi-Fi Passes
        val hasQrPassText = text.isNotBlank() && QR_PASS_REGEX.containsMatchIn(text)
        val hasQrConcept = combinedHints.contains("qr", ignoreCase = true) ||
            combinedHints.contains("wifi", ignoreCase = true)
        if (hasQrPassText || (hasQrConcept && isScreenshot && text.contains("password", ignoreCase = true))) {
            return EphemeralClassificationResult(
                category = EphemeralCategory.QR_PASS,
                suggestedExpiresAtMs = defaultExpiryMs,
                confidence = 0.86f,
                matchedReason = "Temporary QR or Wi-Fi pass"
            )
        }

        // 4. Transient Payment & Order Status (screenshots primarily)
        val hasPaymentStatus = text.isNotBlank() && PAYMENT_STATUS_REGEX.containsMatchIn(text)
        if (hasPaymentStatus && (isScreenshot || text.contains("order", ignoreCase = true) || text.contains("utr", ignoreCase = true))) {
            return EphemeralClassificationResult(
                category = EphemeralCategory.PAYMENT,
                suggestedExpiresAtMs = defaultExpiryMs,
                confidence = 0.82f,
                matchedReason = "Transient payment or order status"
            )
        }

        return null
    }

    fun extractFutureEventExpiryMs(
        ocrText: String,
        anchorTimestampMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Long? {
        if (ocrText.isBlank()) return null
        val matches = DATE_CANDIDATE_REGEX.findAll(ocrText)
        var bestFutureEndMs: Long? = null
        val maxReasonableMs = nowMs + MAX_FUTURE_TICKET_HORIZON_MS

        for (match in matches) {
            val raw = match.value.trim()
            val parsed: Date = DATE_PATTERNS.firstNotNullOfOrNull { fmt ->
                runCatching { synchronized(fmt) { fmt.parse(raw) } }.getOrNull()
            } ?: continue

            val cal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 0)
            }
            // Allow 12-hour buffer after travel/event day ends
            val expiryMs = cal.timeInMillis + (12L * HOUR_MS)
            if (expiryMs > anchorTimestampMs && expiryMs <= maxReasonableMs) {
                if (bestFutureEndMs == null || expiryMs > bestFutureEndMs) {
                    bestFutureEndMs = expiryMs
                }
            }
        }
        return bestFutureEndMs
    }

    fun computeManualExpiryTimestamp(
        windowHours: Int,
        anchorTimestampMs: Long = System.currentTimeMillis(),
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        val safeHours = windowHours.coerceIn(1, 30 * 24)
        val base = if (anchorTimestampMs > 0L) anchorTimestampMs else nowMs
        // Ensure a newly armed rule is never already expired on initial toggle if anchor was old
        val rawTarget = base + safeHours * HOUR_MS
        val minManualTarget = nowMs + safeHours * HOUR_MS
        return if (anchorTimestampMs == nowMs) rawTarget else maxOf(rawTarget, minManualTarget.coerceAtMost(nowMs + safeHours * HOUR_MS))
    }

    fun formatRemainingTime(
        expiresAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val remainingMs = (expiresAtMs - nowMs).coerceAtLeast(0L)
        if (remainingMs < 60_000L) return "soon"
        val totalMinutes = remainingMs / 60_000L
        val totalHours = totalMinutes / 60L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days >= 1L && hours > 0L -> "${days}d ${hours}h"
            days >= 1L -> "${days}d"
            totalHours >= 1L -> "${totalHours}h"
            else -> "${totalMinutes.coerceAtLeast(1L)}m"
        }
    }
}
