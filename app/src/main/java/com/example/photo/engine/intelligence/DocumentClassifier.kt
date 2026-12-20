package com.example.photo.engine.intelligence

import com.example.photo.data.DocumentGroup
import com.example.photo.model.ScreenshotItem
import java.util.Locale

/**
 * Result of strict multi-signal classification for a single [ScreenshotItem].
 */
data class DocumentClassificationMatch(
    val groupId: String,
    val confidence: Float,
    val matchedSignals: List<String>
)

/**
 * Strict Multi-Signal Document Categorization Engine.
 *
 * Prevents random photos, memes, and short UI screenshots from leaking into
 * `Receipts & UPI`, `IDs & Cards`, `Bills & Invoices`, `Notes & Text`, or `Tickets & Passes`
 * by requiring explicit OCR + ML Kit label corroboration (`confidence >= 0.72f`).
 */
object DocumentClassifier {

    const val DOC_RECEIPTS_ID = "doc_receipts"
    const val DOC_IDS_ID = "doc_ids"
    const val DOC_BILLS_ID = "doc_bills"
    const val DOC_NOTES_ID = "doc_notes"
    const val DOC_TICKETS_ID = "doc_tickets"

    const val CONFIDENCE_THRESHOLD = 0.72f

    private val UPI_HANDLE_REGEX = Regex(
        "@[a-z0-9]*(ok|ybl|paytm|ibl|oksbi|okhdfcbank|okicici|okaxis|upi)[a-z0-9]*",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_AMOUNT_REGEX = Regex(
        "(?:₹|rs\\.?|inr|\\$|usd)\\s*\\d[\\d,]*(?:\\.\\d{1,2})?",
        RegexOption.IGNORE_CASE
    )
    private val WORD_SPLIT_REGEX = Regex("\\s+")
    private val LETTER_CHECK_REGEX = Regex("[\\p{L}]")

    private val NON_NOTE_MEDIA_MARKERS = setOf(
        "selfie", "portrait", "wallpaper", "meme", "funny", "joke", "viral",
        "landscape", "pet", "dog", "cat", "puppy", "kitten", "food", "recipe",
        "vacation", "wedding", "beach", "sunset"
    )

    private val SOCIAL_UI_PENALTY_MARKERS = setOf(
        "last seen", "typing", "forwarded", "subscribers", "followers", "following",
        "add a comment", "view all comments", "retweet", "repost", "sponsored",
        "watch later", "play next", "reels", "stories", "whatsapp", "instagram",
        "youtube", "facebook", "telegram"
    )

    private val PROMO_AD_MARKERS = setOf(
        "offer", "coupon", "promo", "promo code", "discount", "cashback up to",
        "win up to", "flat rs", "use code", "apply code", "limited period"
    )

    private val NOTE_STRUCTURE_HINTS = setOf(
        "notes", "note", "study", "lecture", "formula", "equation", "theorem",
        "chapter", "syllabus", "summary", "definition", "homework", "assignment",
        "marginal costing", "accounting", "physics", "chemistry", "mathematics",
        "handwriting", "handwritten", "notebook", "document", "essay"
    )

    private fun containsWholePhrase(haystack: String, phrase: String): Boolean {
        if (haystack.isBlank() || phrase.isBlank()) return false
        val escaped = Regex.escape(phrase.lowercase(Locale.ROOT))
        return Regex("(?<![a-z0-9])$escaped(?![a-z0-9])", RegexOption.IGNORE_CASE)
            .containsMatchIn(haystack)
    }

    private fun buildTextBlob(item: ScreenshotItem): String = buildString {
        append(item.filename).append(' ')
        item.aiTitle?.let { append(it).append(' ') }
        item.aiDescription?.let { append(it).append(' ') }
        item.topic?.let { append(it).append(' ') }
        item.subtopic?.let { append(it).append(' ') }
        item.contentType?.let { append(it).append(' ') }
        item.purpose?.let { append(it).append(' ') }
        if (item.tags.isNotEmpty()) append(item.tags.joinToString(" ")).append(' ')
        if (item.relatedConcepts.isNotEmpty()) append(item.relatedConcepts.joinToString(" ")).append(' ')
        item.ocrText?.let { append(it.take(1500)) }
    }.lowercase(Locale.ROOT)

    private fun buildLabelBlob(item: ScreenshotItem): String = buildString {
        item.aiTitle?.let { append(it).append(' ') }
        item.contentType?.let { append(it).append(' ') }
        item.purpose?.let { append(it).append(' ') }
        item.topic?.let { append(it).append(' ') }
        item.subtopic?.let { append(it).append(' ') }
        if (item.tags.isNotEmpty()) append(item.tags.joinToString(" ")).append(' ')
        if (item.relatedConcepts.isNotEmpty()) append(item.relatedConcepts.joinToString(" "))
    }.lowercase(Locale.ROOT)

    fun scoreReceiptsAndUpi(item: ScreenshotItem): DocumentClassificationMatch {
        val full = buildTextBlob(item)
        val ocr = item.ocrText.orEmpty().lowercase(Locale.ROOT)
        val labels = buildLabelBlob(item)
        var score = 0f
        val signals = mutableListOf<String>()

        if (UPI_HANDLE_REGEX.containsMatchIn(full)) {
            score += 0.52f
            signals += "upi_handle"
        }

        val strongTxnPhrases = listOf(
            "utr", "upi ref", "upi id", "transaction id", "txn id", "paid to",
            "payment successful", "transaction successful", "money sent", "debited", "credited",
            "transfer successful", "vpa"
        )
        val txnHits = strongTxnPhrases.count { containsWholePhrase(full, it) }
        if (txnHits > 0) {
            score += (0.44f + (txnHits - 1) * 0.10f).coerceAtMost(0.62f)
            signals += "txn_ref"
        }

        val paymentApps = listOf("gpay", "google pay", "phonepe", "paytm", "bhim", "upi", "cred")
        val hasAppCue = paymentApps.any { containsWholePhrase(full, it) }
        val hasCurrency = CURRENCY_AMOUNT_REGEX.containsMatchIn(ocr) ||
            containsWholePhrase(ocr, "paid") ||
            containsWholePhrase(ocr, "payment") ||
            containsWholePhrase(ocr, "receipt") ||
            containsWholePhrase(ocr, "subtotal")

        if (hasAppCue && hasCurrency && ocr.isNotBlank()) {
            score += 0.42f
            signals += "payment_app_currency"
        } else if (CURRENCY_AMOUNT_REGEX.containsMatchIn(ocr) &&
            (containsWholePhrase(full, "receipt") || containsWholePhrase(full, "payment") || containsWholePhrase(full, "paid"))
        ) {
            score += 0.44f
            signals += "currency_receipt"
        }

        if (containsWholePhrase(labels, "upi") ||
            containsWholePhrase(labels, "payment receipt") ||
            containsWholePhrase(labels, "upi payment")
        ) {
            score += 0.36f
            signals += "ml_payment_label"
        }

        val hasHardUpiOrTxnProof = UPI_HANDLE_REGEX.containsMatchIn(full) || txnHits > 0
        val isPromoBanner = !hasHardUpiOrTxnProof && PROMO_AD_MARKERS.any { containsWholePhrase(full, it) }
        if (isPromoBanner) {
            score -= 0.42f
            signals += "promo_ad_penalty"
        }

        return DocumentClassificationMatch(DOC_RECEIPTS_ID, score.coerceIn(0f, 1f), signals)
    }

    fun scoreIdsAndCards(item: ScreenshotItem): DocumentClassificationMatch {
        val full = buildTextBlob(item)
        val labels = buildLabelBlob(item)
        var score = 0f
        val signals = mutableListOf<String>()

        val strongIdPhrases = listOf(
            "aadhaar", "aadhar", "uidai", "unique identification authority",
            "permanent account number", "income tax department", "government of india",
            "driving licence", "driving license", "voter id", "election commission",
            "passport", "identity card", "student id", "employee id", "roll no", "pan card"
        )
        val strongHits = strongIdPhrases.count { containsWholePhrase(full, it) || full.contains(it.replace(' ', '_')) }
        if (strongHits > 0) {
            score += (0.56f + (strongHits - 1) * 0.16f).coerceAtMost(0.84f)
            signals += "id_authority"
        }

        // Reject software MIT/Apache license text masquerading as a Driving License
        val isSoftwareLicense = containsWholePhrase(full, "mit license") ||
            containsWholePhrase(full, "apache license") ||
            containsWholePhrase(full, "gnu general public")

        val labelIdHits = listOf("identity document", "identity", "id card", "driver's license", "passport", "aadhaar", "pan card")
            .count { containsWholePhrase(labels, it) }
        if (labelIdHits > 0 && !isSoftwareLicense) {
            score += 0.34f
            signals += "ml_id_label"
        }

        if ((containsWholePhrase(full, "dob") || containsWholePhrase(full, "date of birth")) && !isSoftwareLicense) {
            score += 0.24f
            signals += "dob_field"
        }

        return DocumentClassificationMatch(DOC_IDS_ID, score.coerceIn(0f, 1f), signals)
    }

    fun scoreBillsAndInvoices(item: ScreenshotItem): DocumentClassificationMatch {
        val full = buildTextBlob(item)
        val ocr = item.ocrText.orEmpty().lowercase(Locale.ROOT)
        var score = 0f
        val signals = mutableListOf<String>()

        val strongBillPhrases = listOf(
            "tax invoice", "gstin", "invoice no", "bill no", "total payable",
            "amount due", "due date", "electricity bill", "water bill",
            "broadband", "postpaid", "consumer no", "billing date", "order total"
        )
        val strongHits = strongBillPhrases.count { containsWholePhrase(full, it) }
        if (strongHits > 0) {
            score += (0.50f + (strongHits - 1) * 0.16f).coerceAtMost(0.82f)
            signals += "bill_phrase"
        }

        val supportingBillTerms = listOf("invoice", "bill", "gst", "statement", "recharge", "electricity", "emi", "subtotal", "total")
        val supportCount = supportingBillTerms.count { containsWholePhrase(full, it) }
        if (supportCount >= 2) {
            score += (0.34f + (supportCount - 2) * 0.12f).coerceAtMost(0.56f)
            signals += "bill_structure"
        }

        if (CURRENCY_AMOUNT_REGEX.containsMatchIn(ocr) && supportCount >= 1) {
            score += 0.24f
            signals += "bill_currency"
        }

        return DocumentClassificationMatch(DOC_BILLS_ID, score.coerceIn(0f, 1f), signals)
    }

    fun scoreTicketsAndPasses(item: ScreenshotItem): DocumentClassificationMatch {
        val full = buildTextBlob(item)
        var score = 0f
        val signals = mutableListOf<String>()

        val strongTicketPhrases = listOf(
            "pnr", "irctc", "boarding pass", "e-ticket", "booking id",
            "booking confirmed", "train ticket", "flight ticket", "movie ticket",
            "metro pass", "bus pass", "ticket", "boarding gate", "gate no"
        )
        val strongHits = strongTicketPhrases.count { containsWholePhrase(full, it) }
        if (strongHits > 0) {
            score += (0.48f + (strongHits - 1) * 0.18f).coerceAtMost(0.84f)
            signals += "ticket_phrase"
        }

        val travelKeywords = listOf("flight", "airline", "train", "railway", "coach", "berth", "seat", "departure", "arrival", "showtime", "boarding")
        val travelHits = travelKeywords.count { containsWholePhrase(full, it) }
        if (travelHits >= 2 || (strongHits > 0 && travelHits >= 1)) {
            score += (0.28f + (travelHits - 1) * 0.12f).coerceAtMost(0.46f)
            signals += "travel_context"
        }

        return DocumentClassificationMatch(DOC_TICKETS_ID, score.coerceIn(0f, 1f), signals)
    }

    fun scoreNotesAndText(
        item: ScreenshotItem,
        alreadyMatchedSpecialDoc: Boolean = false
    ): DocumentClassificationMatch {
        if (alreadyMatchedSpecialDoc) {
            return DocumentClassificationMatch(DOC_NOTES_ID, 0f, emptyList())
        }

        val labels = buildLabelBlob(item)
        val isPhotoOrMeme = NON_NOTE_MEDIA_MARKERS.any { containsWholePhrase(labels, it) }
        val ocr = item.ocrText.orEmpty().trim()
        val full = buildTextBlob(item)

        val words = if (ocr.isBlank()) {
            emptyList()
        } else {
            ocr.split(WORD_SPLIT_REGEX).filter { token ->
                token.length >= 2 && LETTER_CHECK_REGEX.containsMatchIn(token)
            }
        }
        val wordCount = words.size
        val meaningfulLines = ocr.lines().map { it.trim() }.count { it.length >= 8 }
        val hasFormulaOrCode = ocr.contains(" = ") || ocr.contains("->") || ocr.contains("=>") ||
            (ocr.contains(';') && meaningfulLines >= 3)

        val explicitNoteCues = NOTE_STRUCTURE_HINTS.count { containsWholePhrase(full, it) }
        val isSocialOrChatUi = explicitNoteCues == 0 &&
            SOCIAL_UI_PENALTY_MARKERS.any { containsWholePhrase(full, it) }

        var score = 0f
        val signals = mutableListOf<String>()

        when {
            wordCount >= 55 && meaningfulLines >= 7 && !isSocialOrChatUi -> {
                score += 0.58f
                signals += "dense_document_page"
            }
            wordCount >= 18 || meaningfulLines >= 4 -> {
                score += 0.48f
                signals += "multi_line_text"
            }
            wordCount >= 12 && (hasFormulaOrCode || explicitNoteCues >= 1) -> {
                score += 0.46f
                signals += "formula_or_note_text"
            }
        }

        if (explicitNoteCues > 0) {
            score += (0.28f + (explicitNoteCues - 1) * 0.10f).coerceAtMost(0.42f)
            signals += "note_semantics"
        }

        val ocrQuality = item.ocrQuality ?: if (wordCount >= 12) 0.80f else 0f
        if (wordCount >= 12 && ocrQuality >= 0.58f) {
            score += 0.16f
            signals += "ocr_quality"
        }

        if (isPhotoOrMeme && wordCount < 35 && explicitNoteCues == 0) {
            score -= 0.50f
            signals += "photo_meme_penalty"
        }

        if (isSocialOrChatUi && wordCount < 65) {
            score -= 0.42f
            signals += "social_chat_ui_penalty"
        }

        if (!item.isScreenshot && explicitNoteCues == 0 && wordCount < 45) {
            score -= 0.35f
            signals += "non_doc_camera_photo_penalty"
        }

        if (wordCount < 10 && explicitNoteCues < 2) {
            score -= 0.45f
        }

        return DocumentClassificationMatch(DOC_NOTES_ID, score.coerceIn(0f, 1f), signals)
    }

    /**
     * Evaluates all 5 built-in Document categories using strict multi-signal threshold (`>= 0.72f`).
     */
    fun classifyBuiltInGroups(items: List<ScreenshotItem>): List<DocumentGroup> {
        val receipts = mutableListOf<ScreenshotItem>()
        val ids = mutableListOf<ScreenshotItem>()
        val bills = mutableListOf<ScreenshotItem>()
        val notes = mutableListOf<ScreenshotItem>()
        val tickets = mutableListOf<ScreenshotItem>()

        for (item in items) {
            val rMatch = scoreReceiptsAndUpi(item)
            val idMatch = scoreIdsAndCards(item)
            val billMatch = scoreBillsAndInvoices(item)
            val ticketMatch = scoreTicketsAndPasses(item)

            var matchedSpecial = false
            if (rMatch.confidence >= CONFIDENCE_THRESHOLD) {
                receipts += item
                matchedSpecial = true
            }
            if (idMatch.confidence >= CONFIDENCE_THRESHOLD) {
                ids += item
                matchedSpecial = true
            }
            if (billMatch.confidence >= CONFIDENCE_THRESHOLD) {
                bills += item
                matchedSpecial = true
            }
            if (ticketMatch.confidence >= CONFIDENCE_THRESHOLD) {
                tickets += item
                matchedSpecial = true
            }

            val noteMatch = scoreNotesAndText(item, alreadyMatchedSpecialDoc = matchedSpecial)
            if (noteMatch.confidence >= CONFIDENCE_THRESHOLD) {
                notes += item
            }
        }

        return listOf(
            DocumentGroup(
                id = DOC_RECEIPTS_ID,
                title = "Receipts & UPI",
                subtitle = "Verified payments & transfers",
                items = receipts,
                isSystemFolder = true,
                iconKey = "receipt",
                accentKey = "mint",
                sortOrder = 0
            ),
            DocumentGroup(
                id = DOC_IDS_ID,
                title = "IDs & Cards",
                subtitle = "Aadhaar, PAN, Passport & IDs",
                items = ids,
                isSystemFolder = true,
                iconKey = "badge",
                accentKey = "sky",
                sortOrder = 1
            ),
            DocumentGroup(
                id = DOC_BILLS_ID,
                title = "Bills & Invoices",
                subtitle = "GST invoices & utility bills",
                items = bills,
                isSystemFolder = true,
                iconKey = "bill",
                accentKey = "amber",
                sortOrder = 2
            ),
            DocumentGroup(
                id = DOC_NOTES_ID,
                title = "Notes & Text",
                subtitle = "Text-dense docs & study notes",
                items = notes,
                isSystemFolder = true,
                iconKey = "note",
                accentKey = "lavender",
                sortOrder = 3
            ),
            DocumentGroup(
                id = DOC_TICKETS_ID,
                title = "Tickets & Passes",
                subtitle = "PNR, boarding & event passes",
                items = tickets,
                isSystemFolder = true,
                iconKey = "ticket",
                accentKey = "coral",
                sortOrder = 4
            )
        )
    }
}
