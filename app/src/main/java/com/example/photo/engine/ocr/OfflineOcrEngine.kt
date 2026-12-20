package com.example.photo.engine.ocr

import android.graphics.Bitmap
import com.example.photo.engine.db.dao.OcrDao
import com.example.photo.engine.db.dao.OcrRecord
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Extension to safely await Play Services Task without external play-services-coroutines artifact
private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            continuation.resume(result)
        }
        addOnFailureListener { exception ->
            continuation.resumeWithException(exception)
        }
        addOnCanceledListener {
            continuation.cancel()
        }
    }

data class OcrResult(
    val imageId: Long,
    val rawText: String,
    val normalizedText: String,
    val detectedLanguage: String,
    val confidence: Float,
    val ocrQuality: Float,
    val blocksCount: Int,
    val linesCount: Int,
    val wordCount: Int = 0
) {
    val fullText: String get() = rawText
}

typealias NormalizedOcrResult = OcrResult

/**
 * Offline-ready On-Device OCR Engine using bundled ML Kit Text Recognition v2.
 * Zero network dependencies. Runs completely local on-device.
 */
class OfflineOcrEngine(private val ocrDao: OcrDao? = null) {

    // Bundled offline Latin & English recognizer
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun processImage(bitmap: Bitmap, imageId: Long): OcrResult = withContext(Dispatchers.Default) {
        // Preprocess: scale if image is excessively large to optimize inference time and RAM
        val processedBitmap = preprocessBitmap(bitmap)

        val inputImage = InputImage.fromBitmap(processedBitmap, 0)

        val visionText: Text = try {
            recognizer.process(inputImage).awaitTask()
        } catch (_: Exception) {
            // Return empty result on recognition failure without crashing
            return@withContext OcrResult(
                imageId = imageId,
                rawText = "",
                normalizedText = "",
                detectedLanguage = "unknown",
                confidence = 0f,
                ocrQuality = 0f,
                blocksCount = 0,
                linesCount = 0,
                wordCount = 0
            )
        }

        val rawText = visionText.text
        val normalizedText = normalizeOcrText(rawText)

        // Structure blocks and lines for layout understanding
        val blocksJsonArray = JSONArray()
        var lineCount = 0
        var totalConfidenceSum = 0f
        var countedElements = 0

        for (block in visionText.textBlocks) {
            val blockObj = JSONObject().apply {
                put("text", block.text)
                val rect = block.boundingBox
                if (rect != null) {
                    put("left", rect.left)
                    put("top", rect.top)
                    put("right", rect.right)
                    put("bottom", rect.bottom)
                }
            }
            blocksJsonArray.put(blockObj)

            for (line in block.lines) {
                lineCount++
                for (element in line.elements) {
                    val conf = element.confidence ?: 1.0f
                    totalConfidenceSum += conf
                    countedElements++
                }
            }
        }

        val avgConfidence = if (countedElements > 0) totalConfidenceSum / countedElements else 1.0f
        val ocrQuality = calculateOcrQuality(rawText)

        val detectedLang = detectPrimaryScript(rawText)

        val words = normalizedText.split("\\s+".toRegex()).filter { it.isNotBlank() }

        val result = OcrResult(
            imageId = imageId,
            rawText = rawText,
            normalizedText = normalizedText,
            detectedLanguage = detectedLang,
            confidence = avgConfidence,
            ocrQuality = ocrQuality,
            blocksCount = visionText.textBlocks.size,
            linesCount = lineCount,
            wordCount = words.size
        )

        // Persist to database if DAO provided
        ocrDao?.saveOcrResult(
            OcrRecord(
                imageId = imageId,
                rawText = rawText,
                normalizedText = normalizedText,
                blocksJson = blocksJsonArray.toString(),
                detectedLanguage = detectedLang,
                confidence = avgConfidence,
                ocrQuality = ocrQuality
            )
        )
        ocrDao?.let { dao ->
            val shield = com.example.photo.engine.security.SensitiveDocShieldScanner.scanVisionText(visionText)
            dao.saveSensitiveStatus(imageId, shield)
        }

        return@withContext result
    }

    private fun preprocessBitmap(bitmap: Bitmap): Bitmap {
        val maxDimension = 1920
        if (bitmap.width <= maxDimension && bitmap.height <= maxDimension) {
            return bitmap
        }
        val ratio = maxDimension.toFloat() / Math.max(bitmap.width, bitmap.height)
        val targetWidth = (bitmap.width * ratio).toInt()
        val targetHeight = (bitmap.height * ratio).toInt()
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun normalizeOcrText(raw: String): String {
        return raw.lines()
            .map { it.trim().replace("\\s+".toRegex(), " ") }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun calculateOcrQuality(text: String): Float {
        if (text.isBlank()) return 0f
        val alphanumericCount = text.count { it.isLetterOrDigit() || it.isWhitespace() }
        val ratio = alphanumericCount.toFloat() / text.length
        return ratio.coerceIn(0f, 1f)
    }

    private fun detectPrimaryScript(text: String): String {
        var devanagariCount = 0
        var latinCount = 0
        for (char in text) {
            val code = char.code
            if (code in 0x0900..0x097F) {
                devanagariCount++
            } else if (char.isLetter()) {
                latinCount++
            }
        }
        return when {
            devanagariCount > latinCount -> "hi"
            devanagariCount > 0 && latinCount > 0 -> "mixed"
            latinCount > 0 -> "en"
            else -> "unknown"
        }
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
        }
    }
}
