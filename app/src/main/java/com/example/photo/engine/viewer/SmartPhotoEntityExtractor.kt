package com.example.photo.engine.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.photo.model.ScreenshotItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class SmartEntityType(
    val priority: Int,
    val prefix: String,
    val toastLabel: String
) {
    OTP(1, "Copy OTP", "OTP"),
    PHONE(2, "Copy", "phone number"),
    UPI(3, "Copy UPI", "UPI ID"),
    BANK_IFSC(4, "Copy IFSC", "IFSC code"),
    REFERENCE_ID(5, "Copy ID", "reference ID"),
    EMAIL(6, "Copy Email", "email"),
    URL(7, "Copy Link", "link")
}

data class DetectedSmartEntity(
    val type: SmartEntityType,
    val rawValue: String,
    val displayValue: String,
    val pillLabel: String,
    val confidence: Float = 0.92f
)

private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }

/**
 * Fast, cached zero-tap on-device smart entity extractor for full-screen Photo Viewer.
 * Reuses existing DB OCR text immediately when indexed, or runs lightweight on-demand
 * ML Kit TextRecognition v2 off the UI thread and caches results by `mediaStoreId`.
 */
object SmartPhotoEntityExtractor {

    private data class CacheEntry(
        val signature: String,
        val entities: List<DetectedSmartEntity>
    )

    private val cache = ConcurrentHashMap<Long, CacheEntry>()
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val KNOWN_UPI_HANDLES = setOf(
        "okaxis", "okicici", "okhdfcbank", "oksbi",
        "ybl", "ibl", "axl",
        "paytm", "ptyes", "ptaxis", "ptsbi", "pthdfc",
        "upi", "icici", "sbi", "hdfcbank", "kotak", "indus",
        "apl", "rapl", "waicici", "wasbi", "waaxis", "wahdfcbank",
        "freecharge", "jio", "airtel", "pingpay", "barodampay",
        "mahb", "cnrb", "fbl", "kvb", "federal", "sib", "uboi",
        "unionbank", "idbi", "aubank", "bandhan", "payzapp",
        "jupiteraxis", "sliceaxis", "cred", "fam", "bajaj", "axb"
    )

    // Patterns
    private val OTP_FORWARD_REGEX = Regex(
        """(?i)(?:otp|one[\s-]*time[\s-]*(?:password|passcode|pin|code)|verification\s*(?:code|pin)|security\s*code|login\s*code|auth\s*code)\s*(?:is|:|-|=)?\s*\b(\d{4,8})\b"""
    )
    private val OTP_REVERSE_REGEX = Regex(
        """(?i)\b(\d{4,8})\b(?=\s+(?:is\s+your|is\s+the)\s+(?:otp|verification\s*code|security\s*code|login\s*code|one[\s-]*time\s*password))"""
    )

    private val EMAIL_REGEX = Regex(
        """(?i)\b([a-z0-9._%+-]{2,}@[a-z0-9.-]+\.[a-z]{2,})\b"""
    )

    private val UPI_REGEX = Regex(
        """(?i)\b([a-z0-9._-]{2,64}@[a-z0-9]{2,32})\b"""
    )

    private val IFSC_REGEX = Regex(
        """\b([A-Z]{4}0[A-Z0-9]{6})\b"""
    )

    private val REFERENCE_LABELED_REGEX = Regex(
        """(?i)(?:pnr|utr|awb|tracking\s*(?:id|no|number)?|ref(?:erence)?\s*(?:id|no|number)?|order\s*(?:id|no)|booking\s*(?:id|ref|no)|transaction\s*(?:id|ref))\s*[:#=\-\s]{1,3}\s*([A-Z0-9][A-Z0-9\-]{4,23}[A-Z0-9])\b"""
    )

    private val PHONE_LABELED_OR_INTL_REGEX = Regex(
        """(?<!\d)(?:\+\d{1,3}[\s\-]?)?(?:\(?\d{3,5}\)?[\s\-]?)?\d{3,5}[\s\-]?\d{4,5}(?!\d)"""
    )

    private val URL_REGEX = Regex(
        """(?i)\b(https?://[^\s<>"')\]]+|www\.[a-z0-9.-]+\.[a-z]{2,}[^\s<>"')\]]*)"""
    )

    fun peekCached(item: ScreenshotItem): List<DetectedSmartEntity>? {
        val signature = "${item.dateModified}:${item.ocrText?.hashCode() ?: 0}"
        val entry = cache[item.id] ?: return null
        return if (entry.signature == signature) entry.entities else null
    }

    suspend fun extractForItem(
        context: Context,
        item: ScreenshotItem
    ): List<DetectedSmartEntity> {
        val signature = "${item.dateModified}:${item.ocrText?.hashCode() ?: 0}"
        cache[item.id]?.let { existing ->
            if (existing.signature == signature) return existing.entities
        }

        val indexedText = item.ocrText?.takeIf { it.isNotBlank() }
        val resolvedText = if (indexedText != null) {
            indexedText
        } else {
            runFastOcrForUri(context, item.uri, item.filePath).orEmpty()
        }

        val entities = withContext(Dispatchers.Default) {
            extractEntitiesFromText(resolvedText, maxCount = 3)
        }
        cache[item.id] = CacheEntry(signature = signature, entities = entities)
        return entities
    }

    fun extractEntitiesFromText(
        ocrText: String,
        maxCount: Int = 3
    ): List<DetectedSmartEntity> {
        if (ocrText.isBlank()) return emptyList()

        val candidates = mutableListOf<DetectedSmartEntity>()
        val occupiedRanges = mutableListOf<IntRange>()

        // 1. OTP / Verification Code
        for (match in listOf(OTP_FORWARD_REGEX, OTP_REVERSE_REGEX).flatMap { it.findAll(ocrText).toList() }) {
            val code = match.groupValues[1].trim()
            if (code.length in 4..8 && !isLikelyYear(code)) {
                candidates += DetectedSmartEntity(
                    type = SmartEntityType.OTP,
                    rawValue = code,
                    displayValue = code,
                    pillLabel = "${SmartEntityType.OTP.prefix} • $code",
                    confidence = 0.96f
                )
                occupiedRanges += match.groups[1]?.range ?: match.range
            }
        }

        // 2. URLs (record range first so phones/handles inside URLs aren't duplicated)
        val urlMatches = URL_REGEX.findAll(ocrText).toList()
        val urlCandidates = mutableListOf<DetectedSmartEntity>()
        for (match in urlMatches) {
            val cleaned = match.groupValues[1].trimEnd('.', ',', ';', ')', ']')
            if (cleaned.length >= 8) {
                occupiedRanges += match.range
                val display = shortenLinkForChip(cleaned)
                val normalizedUrl = if (cleaned.startsWith("http", ignoreCase = true)) cleaned else "https://$cleaned"
                urlCandidates += DetectedSmartEntity(
                    type = SmartEntityType.URL,
                    rawValue = normalizedUrl,
                    displayValue = display,
                    pillLabel = "${SmartEntityType.URL.prefix} • $display",
                    confidence = 0.88f
                )
            }
        }

        // 3. Emails (parse before UPI so gmail.com etc. aren't confused with UPI handles)
        val emailValuesLower = mutableSetOf<String>()
        val emailCandidates = mutableListOf<DetectedSmartEntity>()
        for (match in EMAIL_REGEX.findAll(ocrText)) {
            if (overlapsAny(match.range, occupiedRanges)) continue
            val email = match.groupValues[1].trim()
            val handlePart = email.substringAfter('@').lowercase(Locale.ROOT)
            // Keep domain if it contains a dot
            if (handlePart.contains('.')) {
                occupiedRanges += match.range
                emailValuesLower += email.lowercase(Locale.ROOT)
                val shortEmail = shortenMiddle(email, 22)
                emailCandidates += DetectedSmartEntity(
                    type = SmartEntityType.EMAIL,
                    rawValue = email,
                    displayValue = shortEmail,
                    pillLabel = "${SmartEntityType.EMAIL.prefix} • $shortEmail",
                    confidence = 0.93f
                )
            }
        }

        // 4. UPI VPAs (strict handle allowlist or explicit UPI context)
        for (match in UPI_REGEX.findAll(ocrText)) {
            if (overlapsAny(match.range, occupiedRanges)) continue
            val vpa = match.groupValues[1].trim()
            if (vpa.lowercase(Locale.ROOT) in emailValuesLower) continue
            val suffix = vpa.substringAfter('@').lowercase(Locale.ROOT)
            val contextWindow = ocrText.substring(
                (match.range.first - 24).coerceAtLeast(0),
                (match.range.last + 20).coerceAtMost(ocrText.length)
            )
            val hasExplicitUpiContext = contextWindow.contains("upi", ignoreCase = true) ||
                contextWindow.contains("vpa", ignoreCase = true) ||
                contextWindow.contains("pay", ignoreCase = true)
            if (suffix in KNOWN_UPI_HANDLES || (hasExplicitUpiContext && !suffix.contains('.'))) {
                occupiedRanges += match.range
                val shortVpa = shortenMiddle(vpa, 22)
                candidates += DetectedSmartEntity(
                    type = SmartEntityType.UPI,
                    rawValue = vpa,
                    displayValue = shortVpa,
                    pillLabel = "${SmartEntityType.UPI.prefix} • $shortVpa",
                    confidence = 0.94f
                )
            }
        }

        // 5. Bank IFSC Codes
        for (match in IFSC_REGEX.findAll(ocrText)) {
            if (overlapsAny(match.range, occupiedRanges)) continue
            val ifsc = match.groupValues[1].trim()
            occupiedRanges += match.range
            candidates += DetectedSmartEntity(
                type = SmartEntityType.BANK_IFSC,
                rawValue = ifsc,
                displayValue = ifsc,
                pillLabel = "${SmartEntityType.BANK_IFSC.prefix} • $ifsc",
                confidence = 0.91f
            )
        }

        // 6. PNR / Tracking / UTR / Reference IDs
        for (match in REFERENCE_LABELED_REGEX.findAll(ocrText)) {
            val idGroup = match.groups[1] ?: continue
            if (overlapsAny(idGroup.range, occupiedRanges)) continue
            val refId = idGroup.value.trim()
            val digitCount = refId.count { it.isDigit() }
            if (digitCount >= 3 && refId.length in 6..24) {
                occupiedRanges += idGroup.range
                val display = shortenMiddle(refId, 16)
                candidates += DetectedSmartEntity(
                    type = SmartEntityType.REFERENCE_ID,
                    rawValue = refId,
                    displayValue = display,
                    pillLabel = "${SmartEntityType.REFERENCE_ID.prefix} • $display",
                    confidence = 0.89f
                )
            }
        }

        // 7. Phone Numbers (Indian +91 / 10-digit mobile + international +XX formats)
        for (match in PHONE_LABELED_OR_INTL_REGEX.findAll(ocrText)) {
            if (overlapsAny(match.range, occupiedRanges)) continue
            val rawMatch = match.value.trim()
            val normalized = normalizePhoneCandidate(
                raw = rawMatch,
                surroundingText = ocrText.substring(
                    (match.range.first - 20).coerceAtLeast(0),
                    (match.range.last + 12).coerceAtMost(ocrText.length)
                )
            ) ?: continue

            occupiedRanges += match.range
            val display = formatPhoneForPill(normalized)
            candidates += DetectedSmartEntity(
                type = SmartEntityType.PHONE,
                rawValue = normalized,
                displayValue = display,
                pillLabel = "${SmartEntityType.PHONE.prefix} • $display",
                confidence = 0.92f
            )
        }

        candidates += emailCandidates
        candidates += urlCandidates

        // Deduplicate by (type, canonicalValue), sort by priority DESC (smallest priority number first)
        val seenKeys = mutableSetOf<String>()
        return candidates
            .sortedWith(compareBy<DetectedSmartEntity> { it.type.priority }.thenByDescending { it.confidence })
            .filter { entity ->
                val dedupKey = when (entity.type) {
                    SmartEntityType.PHONE -> "PHONE:${entity.rawValue.filter { it.isDigit() }.takeLast(10)}"
                    else -> "${entity.type.name}:${entity.rawValue.lowercase(Locale.ROOT)}"
                }
                seenKeys.add(dedupKey)
            }
            .take(maxCount.coerceAtLeast(1))
    }

    private fun isLikelyYear(code: String): Boolean {
        if (code.length != 4) return false
        val num = code.toIntOrNull() ?: return false
        return num in 1900..2099
    }

    private fun overlapsAny(range: IntRange, occupied: List<IntRange>): Boolean =
        occupied.any { existing -> range.first <= existing.last && range.last >= existing.first }

    private fun normalizePhoneCandidate(raw: String, surroundingText: String): String? {
        // Avoid classifying decimals, amounts, dates, or labeled order/UTR numbers as phone numbers
        if (raw.contains('.')) return null
        val lowerContext = surroundingText.lowercase(Locale.ROOT)
        if (lowerContext.contains("utr") ||
            lowerContext.contains("a/c") ||
            lowerContext.contains("acct") ||
            lowerContext.contains("account") ||
            lowerContext.contains("order id") ||
            lowerContext.contains("invoice") ||
            lowerContext.contains("rs.") ||
            lowerContext.contains("₹")
        ) {
            return null
        }

        val hasPlus = raw.startsWith("+")
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 10 || digits.length > 13) return null

        // If plain 10-digit number without `+`, require Indian mobile leading digit [6-9] or explicit phone context
        val hasPhoneKeyword = lowerContext.contains("call") ||
            lowerContext.contains("phone") ||
            lowerContext.contains("mob") ||
            lowerContext.contains("tel") ||
            lowerContext.contains("contact") ||
            lowerContext.contains("whatsapp")
        if (!hasPlus && digits.length == 10 && digits.first() !in '6'..'9' && !hasPhoneKeyword) {
            return null
        }
        if (!hasPlus && digits.length == 12 && digits.startsWith("91") && digits[2] in '6'..'9') {
            return "+$digits"
        }
        if (!hasPlus && digits.length == 11 && digits.startsWith("0") && digits[1] in '6'..'9') {
            return digits.drop(1)
        }
        return if (hasPlus) "+$digits" else digits
    }

    private fun formatPhoneForPill(normalized: String): String {
        val digits = normalized.filter { it.isDigit() }
        return if (normalized.startsWith("+91") && digits.length == 12) {
            "+91 ${digits.substring(2, 7)} ${digits.substring(7)}"
        } else if (digits.length == 10) {
            "${digits.substring(0, 5)} ${digits.substring(5)}"
        } else {
            shortenMiddle(normalized, 16)
        }
    }

    private fun shortenLinkForChip(url: String): String {
        val withoutScheme = url
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        val host = withoutScheme.substringBefore('/')
        return shortenMiddle(host, 20)
    }

    private fun shortenMiddle(text: String, maxLen: Int): String {
        if (text.length <= maxLen) return text
        val keep = (maxLen - 1) / 2
        return "${text.take(keep)}…${text.takeLast(keep)}"
    }

    private suspend fun runFastOcrForUri(
        context: Context,
        uri: Uri,
        filePath: String
    ): String? = withContext(Dispatchers.IO) {
        val bitmap = decodeScaledBitmap(context, uri, filePath, maxDimension = 1600) ?: return@withContext null
        try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(inputImage).awaitResult().text
        } catch (_: Exception) {
            null
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        filePath: String,
        maxDimension: Int
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri, filePath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            openStream(context, uri, filePath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun openStream(context: Context, uri: Uri, filePath: String) =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching {
                filePath.takeIf { it.isNotBlank() }?.let { path ->
                    val file = File(path)
                    if (file.exists()) file.inputStream() else null
                }
            }.getOrNull()
}
