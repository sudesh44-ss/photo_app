package com.example.photo.engine.security

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.mlkit.vision.text.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

enum class SensitiveCredentialCategory(val label: String) {
    NATIONAL_ID_AADHAAR("National ID / Aadhaar"),
    PAN_CARD("PAN Tax ID"),
    PAYMENT_CARD("Payment Card Number"),
    API_SECRET_OR_PASSWORD("API Key / Password")
}

data class SensitiveBoundingRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val category: SensitiveCredentialCategory
)

data class SensitiveDocScanResult(
    val isSensitiveDoc: Boolean,
    val categories: List<SensitiveCredentialCategory>,
    val reasonsSummary: String,
    val boundingRegions: List<SensitiveBoundingRegion>
)

/**
 * Feature 7 (Part B - Batch 3): On-Device Sensitive Document Auto-Shield.
 *
 * Scans OCR text blocks/lines for high-risk credentials:
 * - 12-digit National ID / Aadhaar patterns
 * - 10-character PAN card pattern (`[A-Z]{5}[0-9]{4}[A-Z]`)
 * - 16-digit payment card numbers validated with strict Luhn checksum
 * - API keys, Bearer tokens, and explicit password literals
 */
object SensitiveDocShieldScanner {

    private val AADHAAR_REGEX = Regex("""\b[2-9][0-9]{3}[\s-]?[0-9]{4}[\s-]?[0-9]{4}\b""")
    private val PAN_REGEX = Regex("""\b[A-Z]{5}[0-9]{4}[A-Z]\b""")
    private val CARD_CANDIDATE_REGEX = Regex("""\b(?:\d[\s-]?){15}\d\b""")
    private val SECRET_REGEX = Regex(
        """(?i)(?:bearer\s+[a-z0-9\-._~+/=]{12,}|(?:api[_-]?key|secret[_-]?key|access[_-]?token|password|passwd|pwd)\s*[:=]\s*[^\s,;]{4,}|AIza[0-9A-Za-z_-]{25,}|ghp_[A-Za-z0-9]{20,}|sk-[A-Za-z0-9]{20,})"""
    )

    fun passesLuhnCheck(digitsOnly: String): Boolean {
        val clean = digitsOnly.filter { it.isDigit() }
        if (clean.length !in 13..19) return false
        var sum = 0
        var alternate = false
        for (i in clean.length - 1 downTo 0) {
            var n = clean[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }

    fun scanText(
        rawText: String,
        lineBoxes: List<Pair<String, Rect?>> = emptyList()
    ): SensitiveDocScanResult {
        if (rawText.isBlank() && lineBoxes.isEmpty()) {
            return SensitiveDocScanResult(false, emptyList(), "", emptyList())
        }

        val detectedCategories = linkedSetOf<SensitiveCredentialCategory>()
        val regions = mutableListOf<SensitiveBoundingRegion>()

        fun inspectLine(text: String, box: Rect?) {
            if (AADHAAR_REGEX.containsMatchIn(text)) {
                detectedCategories += SensitiveCredentialCategory.NATIONAL_ID_AADHAAR
                box?.let {
                    regions += SensitiveBoundingRegion(it.left, it.top, it.right, it.bottom, SensitiveCredentialCategory.NATIONAL_ID_AADHAAR)
                }
            }
            if (PAN_REGEX.containsMatchIn(text)) {
                detectedCategories += SensitiveCredentialCategory.PAN_CARD
                box?.let {
                    regions += SensitiveBoundingRegion(it.left, it.top, it.right, it.bottom, SensitiveCredentialCategory.PAN_CARD)
                }
            }
            CARD_CANDIDATE_REGEX.findAll(text).forEach { match ->
                val digits = match.value.filter { it.isDigit() }
                if (digits.length == 16 && passesLuhnCheck(digits)) {
                    detectedCategories += SensitiveCredentialCategory.PAYMENT_CARD
                    box?.let {
                        regions += SensitiveBoundingRegion(it.left, it.top, it.right, it.bottom, SensitiveCredentialCategory.PAYMENT_CARD)
                    }
                }
            }
            if (SECRET_REGEX.containsMatchIn(text)) {
                detectedCategories += SensitiveCredentialCategory.API_SECRET_OR_PASSWORD
                box?.let {
                    regions += SensitiveBoundingRegion(it.left, it.top, it.right, it.bottom, SensitiveCredentialCategory.API_SECRET_OR_PASSWORD)
                }
            }
        }

        if (lineBoxes.isNotEmpty()) {
            lineBoxes.forEach { (lineText, rect) -> inspectLine(lineText, rect) }
        }
        inspectLine(rawText, null)

        val cats = detectedCategories.toList()
        val summary = cats.joinToString(", ") { it.label }
        return SensitiveDocScanResult(
            isSensitiveDoc = cats.isNotEmpty(),
            categories = cats,
            reasonsSummary = summary,
            boundingRegions = regions
        )
    }

    fun scanVisionText(visionText: Text): SensitiveDocScanResult {
        val lines = mutableListOf<Pair<String, Rect?>>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                lines += line.text to line.boundingBox
            }
        }
        return scanText(visionText.text, lines)
    }

    fun serializeRegionsJson(regions: List<SensitiveBoundingRegion>): String {
        val arr = JSONArray()
        for (r in regions) {
            arr.put(
                JSONObject().apply {
                    put("l", r.left)
                    put("t", r.top)
                    put("r", r.right)
                    put("b", r.bottom)
                    put("c", r.category.name)
                }
            )
        }
        return arr.toString()
    }

    fun parseRegionsJson(json: String?): List<SensitiveBoundingRegion> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cat = runCatching {
                        SensitiveCredentialCategory.valueOf(o.optString("c", SensitiveCredentialCategory.NATIONAL_ID_AADHAAR.name))
                    }.getOrDefault(SensitiveCredentialCategory.NATIONAL_ID_AADHAAR)
                    add(
                        SensitiveBoundingRegion(
                            left = o.getInt("l"),
                            top = o.getInt("t"),
                            right = o.getInt("r"),
                            bottom = o.getInt("b"),
                            category = cat
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Pixelates/redacts every matched bounding box inside [source] (operating purely in RAM),
     * returning the redacted bitmap. Coordinates can optionally be scaled from OCR dimension.
     */
    fun pixelateSensitiveRegions(
        source: Bitmap,
        regions: List<SensitiveBoundingRegion>,
        ocrSpaceWidth: Int = source.width,
        ocrSpaceHeight: Int = source.height,
        pixelBlockSize: Int = 22
    ): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val sx = if (ocrSpaceWidth > 0) mutable.width.toFloat() / ocrSpaceWidth.toFloat() else 1f
        val sy = if (ocrSpaceHeight > 0) mutable.height.toFloat() / ocrSpaceHeight.toFloat() else 1f

        val targets = if (regions.isNotEmpty()) regions else listOf(
            // Safe center-band fallback if rawText matched without stored OCR coordinates
            SensitiveBoundingRegion(
                left = (mutable.width * 0.14f).toInt(),
                top = (mutable.height * 0.42f).toInt(),
                right = (mutable.width * 0.86f).toInt(),
                bottom = (mutable.height * 0.58f).toInt(),
                category = SensitiveCredentialCategory.NATIONAL_ID_AADHAAR
            )
        )

        val step = pixelBlockSize.coerceIn(10, 48)
        for (region in targets) {
            val l = (region.left * sx).toInt().coerceIn(0, mutable.width - 1)
            val t = (region.top * sy).toInt().coerceIn(0, mutable.height - 1)
            val r = (region.right * sx).toInt().coerceIn(l + 1, mutable.width)
            val b = (region.bottom * sy).toInt().coerceIn(t + 1, mutable.height)

            var y = t
            while (y < b) {
                var x = l
                while (x < r) {
                    val bw = min(step, r - x)
                    val bh = min(step, b - y)
                    val sampleX = (x + bw / 2).coerceIn(0, mutable.width - 1)
                    val sampleY = (y + bh / 2).coerceIn(0, mutable.height - 1)
                    paint.color = mutable.getPixel(sampleX, sampleY)
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + bw).toFloat(), (y + bh).toFloat(), paint)
                    x += max(1, bw)
                }
                y += max(1, min(step, b - y))
            }
        }
        return mutable
    }

    suspend fun saveRedactedCopyToPictures(
        context: Context,
        redactedBitmap: Bitmap,
        baseName: String
    ): Uri? = withContext(Dispatchers.IO) {
        val safe = baseName.substringBeforeLast(".").replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Shielded" }
        val fileName = "${safe}_Shielded_${System.currentTimeMillis()}.jpg"
        val stream = ByteArrayOutputStream()
        redactedBitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
        val bytes = stream.toByteArray()

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse_Protected")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            }
            uri
        }.onFailure {
            runCatching { resolver.delete(uri, null, null) }
        }.getOrNull()
    }
}
