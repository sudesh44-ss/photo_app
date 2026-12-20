package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import com.example.photo.engine.db.dao.PromptHistoryDao
import com.example.photo.engine.db.dao.PromptHistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

data class ExtractedStylePrompt(
    val applyToMyPhotoPrompt: String,
    val fullScenePrompt: String,
    val styleTags: List<String>,
    val negativePrompt: String,
    val outfitPrompt: String = "",
    val backgroundPrompt: String = "",
    val lightingPrompt: String = ""
)

data class PreparedPromptImage(
    val previewBitmap: Bitmap,
    val jpegBytes: ByteArray,
    val sha256Hex: String
)

sealed class PromptKeyValidationResult {
    object Valid : PromptKeyValidationResult()
    data class Invalid(val message: String) : PromptKeyValidationResult()
}

sealed class PromptExtractionResult {
    data class Success(val entry: PromptHistoryEntry, val fromCache: Boolean) : PromptExtractionResult()
    data class Error(val message: String, val needsApiKey: Boolean = false) : PromptExtractionResult()
}

/**
 * Gemini Multimodal Vision Extractor (`Prompt Studio`) with **Strict Identity Lock**,
 * **Minimal-Delta Style-Transfer Guardrails**, and resilient **Automatic Model Fallback**:
 * - Uses `gemini-3.5-flash-lite` as primary model with automatic fallback (`gemini-3.5-flash`, `gemini-2.5-flash-lite`).
 * - Explicitly forbids reference-subject facial/hair/skin/age/body leakage.
 * - Prepends [IDENTITY_LOCK_PREFIX] on every generated style-transfer prompt.
 * - Separates structured delta layers (`outfitPrompt`, `backgroundPrompt`, `lightingPrompt`) so
 *   `Transfer Outfit` & `Transfer Background` toggles switch cleanly before or after generation
 *   without spending extra API quota.
 * - Strips over-stylized buzzwords (`8k`, `hyper-detailed`, `intricate`, `extra accessories`) and
 *   guarantees a strict `Negative / Avoid` exclusion baseline.
 */
object GeminiPromptExtractorService {

    const val MAX_IMAGE_EDGE_PX: Int = 1024
    const val JPEG_QUALITY: Int = 85
    const val GEMINI_MODEL_ID: String = "gemini-3.5-flash-lite"
    val GEMINI_MODEL_FALLBACK_CHAIN: List<String> = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.5-flash",
        "gemini-2.5-flash-lite"
    )
    const val GEMINI_API_BASE: String = "https://generativelanguage.googleapis.com/v1beta"
    const val GENERATE_CONTENT_URL: String = "$GEMINI_API_BASE/models/$GEMINI_MODEL_ID:generateContent"
    const val MODELS_CHECK_URL: String = "$GEMINI_API_BASE/models/$GEMINI_MODEL_ID"

    fun generateContentUrl(modelId: String = GEMINI_MODEL_ID): String =
        "$GEMINI_API_BASE/models/$modelId:generateContent"

    fun modelCheckUrl(modelId: String = GEMINI_MODEL_ID): String =
        "$GEMINI_API_BASE/models/$modelId"

    internal fun shouldRetryWithFallbackModel(httpCode: Int, apiErrorMessage: String): Boolean {
        if (httpCode == 404) return true
        if (httpCode == 400 || httpCode == 403) {
            val lower = apiErrorMessage.lowercase()
            return lower.contains("no longer available") ||
                lower.contains("not found") ||
                lower.contains("not supported") ||
                lower.contains("deprecated") ||
                lower.contains("is not available")
        }
        return false
    }

    internal fun formatCleanApiError(httpCode: Int, rawApiMessage: String): String {
        val cleaned = rawApiMessage
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return when {
            httpCode == 401 || (httpCode == 403 && !shouldRetryWithFallbackModel(httpCode, cleaned)) ->
                cleaned.ifBlank { "Invalid or unauthorized Google AI Studio API key." }
            httpCode == 429 ->
                "API quota limit reached for your key. Please try again in a minute."
            cleaned.isNotBlank() -> cleaned.take(220)
            else -> "Gemini Vision request failed (HTTP $httpCode)"
        }
    }

    const val IDENTITY_LOCK_PREFIX: String =
        "Using the attached target photo as the subject, strictly preserve the exact person, facial structure, skin tone, hairstyle, and natural identity without altering their face or adding unrequested objects."

    const val MANDATORY_NEGATIVE_EXCLUSIONS: String =
        "altered face, different person, changed hairstyle, extra limbs, unwanted objects, heavy makeup, plastic skin"

    private val BUZZWORD_BLOAT_REGEX = Regex(
        pattern = "\\b(8k|4k|uhd|hyper[-\\s]?detailed|ultra[-\\s]?detailed|intricate(?:\\s+details?)?|extra\\s+accessories|masterpiece|best\\s+quality|photorealistic\\s+8k)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private const val SYSTEM_PROMPT = """
You are an expert Identity-Preserving AI Photo-Editing Prompt Engineer.
CRITICAL RULES — ZERO EXCEPTIONS:
1. ZERO SUBJECT-FEATURE LEAKAGE: NEVER describe the reference image subject's facial features, eyes, eyebrows, nose, lips, skin tone/color, facial hair, ethnicity, age, body shape/build, or hairstyle/hair color. The target user's own face must remain 100% untouched.
2. ANTI-BLOAT & NO EXTRA ARTIFACTS: NEVER add generic buzzwords such as "8k", "hyper-detailed", "ultra-detailed", "intricate", "masterpiece", or "extra accessories". Do NOT invent foreground props, jewelry, pets, or objects that are not strictly part of the outfit or clean setting.
3. MINIMAL-DELTA SEPARATION: Extract clean, separate delta layers so the user can toggle Outfit or Background independently:
   - "outfitPrompt": ONLY the clothing/attire garment type, cut, fabric, and color (0 facial or body descriptors, 0 unrequested accessories).
   - "backgroundPrompt": ONLY the clean background environment and setting (0 extra foreground props).
   - "lightingPrompt": Lighting direction (key/fill/rim), color temperature, color grading curve, lens look/depth-of-field, and mood.
4. MANDATORY PRESERVATION PREFIX: Begin "applyToMyPhotoPrompt" verbatim with:
   "Using the attached target photo as the subject, strictly preserve the exact person, facial structure, skin tone, hairstyle, and natural identity without altering their face or adding unrequested objects."

Respond STRICTLY with valid JSON containing these keys:
{
  "applyToMyPhotoPrompt": "Starts verbatim with the mandatory preservation prefix above, followed concisely by the outfit, clean background, lighting, color grade, and camera optics without any facial/hair/body words.",
  "outfitPrompt": "Clean concise clothing/attire style only.",
  "backgroundPrompt": "Clean concise background setting only, zero extra foreground props.",
  "lightingPrompt": "Lighting setup, color grading, camera angle, depth-of-field, and mood.",
  "fullScenePrompt": "Complete standalone text-to-image prompt recreating the scene composition, clothing, setting, lighting, and optics cleanly.",
  "styleTags": ["5 to 7 concise visual tags such as 85mm Portrait, Soft Rim Light, Matte Film Grade"],
  "negativePrompt": "altered face, different person, changed hairstyle, extra limbs, unwanted objects, heavy makeup, plastic skin, plus any clean exclusions"
}
"""

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20L, TimeUnit.SECONDS)
            .readTimeout(45L, TimeUnit.SECONDS)
            .writeTimeout(30L, TimeUnit.SECONDS)
            .build()
    }

    suspend fun verifyApiKey(apiKey: String): PromptKeyValidationResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (!AiStudioKeyStore.isValidKeyFormat(cleanKey)) {
            return@withContext PromptKeyValidationResult.Invalid("Paste a valid Google AI Studio API key")
        }
        try {
            var lastFailure: PromptKeyValidationResult.Invalid? = null
            for (modelId in GEMINI_MODEL_FALLBACK_CHAIN) {
                val req = Request.Builder()
                    .url("${modelCheckUrl(modelId)}?key=${Uri.encode(cleanKey)}")
                    .get()
                    .build()
                val outcome = httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        PromptKeyValidationResult.Valid to false
                    } else {
                        val errBody = resp.body?.string().orEmpty()
                        val apiMsg = runCatching {
                            JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        val retryNext = shouldRetryWithFallbackModel(resp.code, apiMsg)
                        val msg = formatCleanApiError(resp.code, apiMsg)
                        PromptKeyValidationResult.Invalid(msg) to retryNext
                    }
                }
                if (outcome.first is PromptKeyValidationResult.Valid) {
                    return@withContext PromptKeyValidationResult.Valid
                }
                lastFailure = outcome.first as PromptKeyValidationResult.Invalid
                if (!outcome.second) {
                    return@withContext lastFailure
                }
            }
            lastFailure ?: PromptKeyValidationResult.Invalid("Verification failed")
        } catch (t: Throwable) {
            PromptKeyValidationResult.Invalid(t.message ?: "Network error while verifying API key")
        }
    }

    suspend fun prepareImagePayload(
        context: Context,
        imageUri: Uri
    ): PreparedPromptImage? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            var sampleSize = 1
            while (max(srcW / sampleSize, srcH / sampleSize) > MAX_IMAGE_EDGE_PX * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return@withContext null

            val rotationDeg = resolver.openInputStream(imageUri)?.use { input ->
                runCatching {
                    val exif = ExifInterface(input)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
            } ?: 0f

            val oriented = if (rotationDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDeg) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded && !decoded.isRecycled) decoded.recycle()
                }
            } else {
                decoded
            }

            val maxSide = max(oriented.width, oriented.height)
            val resized = if (maxSide > MAX_IMAGE_EDGE_PX) {
                val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxSide.toFloat()
                val dstW = max(1, (oriented.width * scale).toInt())
                val dstH = max(1, (oriented.height * scale).toInt())
                Bitmap.createScaledBitmap(oriented, dstW, dstH, true).also {
                    if (it !== oriented && !oriented.isRecycled) oriented.recycle()
                }
            } else {
                oriented
            }

            val baos = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
            val jpegBytes = baos.toByteArray()
            val sha256 = computeSha256Hex(jpegBytes)
            PreparedPromptImage(
                previewBitmap = resized,
                jpegBytes = jpegBytes,
                sha256Hex = sha256
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun extractOrLoadCachedPrompt(
        context: Context,
        keyStore: AiStudioKeyStore,
        promptDao: PromptHistoryDao,
        imageUri: Uri,
        mediaStoreId: Long,
        displayName: String,
        transferOutfit: Boolean = true,
        transferBackground: Boolean = true,
        forceRefresh: Boolean = false
    ): PromptExtractionResult = withContext(Dispatchers.IO) {
        if (!forceRefresh && mediaStoreId > 0L) {
            promptDao.getCachedPrompt(mediaStoreId = mediaStoreId)?.let { cached ->
                val adjusted = cached.copy(
                    applyToMyPhotoPrompt = composeIdentityLockedPrompt(
                        entry = cached,
                        transferOutfit = transferOutfit,
                        transferBackground = transferBackground
                    ),
                    negativePrompt = enforceMandatoryNegatives(cached.negativePrompt)
                )
                return@withContext PromptExtractionResult.Success(adjusted, fromCache = true)
            }
        }

        val prepared = prepareImagePayload(context, imageUri)
            ?: return@withContext PromptExtractionResult.Error("Could not decode the selected image")

        try {
            if (!forceRefresh) {
                promptDao.getCachedPrompt(
                    mediaStoreId = mediaStoreId,
                    imageHash = prepared.sha256Hex
                )?.let { cached ->
                    val adjusted = cached.copy(
                        applyToMyPhotoPrompt = composeIdentityLockedPrompt(
                            entry = cached,
                            transferOutfit = transferOutfit,
                            transferBackground = transferBackground
                        ),
                        negativePrompt = enforceMandatoryNegatives(cached.negativePrompt)
                    )
                    return@withContext PromptExtractionResult.Success(adjusted, fromCache = true)
                }
            }

            val apiKey = keyStore.getApiKey()
            if (apiKey.isNullOrBlank()) {
                return@withContext PromptExtractionResult.Error(
                    message = "Add and verify your Google AI Studio API key above to analyze new images.",
                    needsApiKey = true
                )
            }

            val base64Jpeg = Base64.encodeToString(prepared.jpegBytes, Base64.NO_WRAP)
            val requestJson = buildGenerateContentRequestJson(
                base64Jpeg = base64Jpeg,
                transferOutfit = transferOutfit,
                transferBackground = transferBackground
            )

            var responseBody: String? = null
            var lastError: PromptExtractionResult.Error? = null
            for (modelId in GEMINI_MODEL_FALLBACK_CHAIN) {
                val req = Request.Builder()
                    .url("${generateContentUrl(modelId)}?key=${Uri.encode(apiKey)}")
                    .post(requestJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                val attemptOutcome = httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        Result.success(raw) to false
                    } else {
                        val apiErr = runCatching {
                            JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        val retryNext = shouldRetryWithFallbackModel(resp.code, apiErr)
                        val needsKey = !retryNext && (resp.code == 400 || resp.code == 401 || resp.code == 403)
                        Result.failure<String>(
                            IllegalStateException(formatCleanApiError(resp.code, apiErr))
                        ) to (retryNext to needsKey)
                    }
                }

                if (attemptOutcome.first.isSuccess) {
                    responseBody = attemptOutcome.first.getOrNull()
                    break
                } else {
                    val errMsg = attemptOutcome.first.exceptionOrNull()?.message ?: "Gemini Vision request failed"
                    @Suppress("UNCHECKED_CAST")
                    val flags = attemptOutcome.second as? Pair<Boolean, Boolean> ?: (false to false)
                    lastError = PromptExtractionResult.Error(message = errMsg, needsApiKey = flags.second)
                    if (!flags.first) {
                        return@withContext lastError
                    }
                }
            }

            val resolvedResponseBody = responseBody
                ?: return@withContext (lastError ?: PromptExtractionResult.Error("Gemini Vision request failed"))

            val extracted = parseGeminiPromptResponse(
                rawResponseJson = resolvedResponseBody,
                transferOutfit = transferOutfit,
                transferBackground = transferBackground
            )
            val cacheKey = PromptHistoryDao.buildCacheKey(mediaStoreId, prepared.sha256Hex)
            val entry = PromptHistoryEntry(
                cacheKey = cacheKey,
                mediaStoreId = mediaStoreId,
                imageUri = imageUri.toString(),
                imageHash = prepared.sha256Hex,
                displayName = displayName.ifBlank { "Reference Image" },
                applyToMyPhotoPrompt = extracted.applyToMyPhotoPrompt,
                fullScenePrompt = extracted.fullScenePrompt,
                styleTags = extracted.styleTags,
                negativePrompt = extracted.negativePrompt,
                createdAtMs = System.currentTimeMillis(),
                outfitPrompt = extracted.outfitPrompt,
                backgroundPrompt = extracted.backgroundPrompt,
                lightingPrompt = extracted.lightingPrompt
            )
            promptDao.savePrompt(entry)
            PromptExtractionResult.Success(entry, fromCache = false)
        } catch (t: Throwable) {
            PromptExtractionResult.Error(t.message ?: "Failed to extract AI prompt")
        } finally {
            if (!prepared.previewBitmap.isRecycled) {
                prepared.previewBitmap.recycle()
            }
        }
    }

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    fun sanitizeAntiBloat(raw: String): String =
        raw.replace(BUZZWORD_BLOAT_REGEX, "")
            .replace(Regex("\\s*,\\s*,+"), ", ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .trim(',')
            .trim()

    fun enforceMandatoryNegatives(raw: String): String {
        val existing = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val mandatory = MANDATORY_NEGATIVE_EXCLUSIONS.split(",").map { it.trim() }
        val merged = LinkedHashSet<String>(mandatory.size + existing.size)
        merged.addAll(mandatory)
        for (item in existing) {
            if (merged.none { it.equals(item, ignoreCase = true) }) {
                merged.add(item)
            }
        }
        return merged.joinToString(", ")
    }

    /**
     * Composes an identity-locked, minimal-delta style-transfer prompt from extracted delta layers
     * (`outfitPrompt`, `backgroundPrompt`, `lightingPrompt`) respecting the user's live
     * [transferOutfit] & [transferBackground] toggles with zero API re-calls.
     */
    fun composeIdentityLockedPrompt(
        entry: PromptHistoryEntry,
        transferOutfit: Boolean,
        transferBackground: Boolean
    ): String = composeIdentityLockedPrompt(
        baseApplyPrompt = entry.applyToMyPhotoPrompt,
        outfitPrompt = entry.outfitPrompt,
        backgroundPrompt = entry.backgroundPrompt,
        lightingPrompt = entry.lightingPrompt,
        transferOutfit = transferOutfit,
        transferBackground = transferBackground
    )

    fun composeIdentityLockedPrompt(
        baseApplyPrompt: String,
        outfitPrompt: String,
        backgroundPrompt: String,
        lightingPrompt: String,
        transferOutfit: Boolean,
        transferBackground: Boolean
    ): String {
        val cleanOutfit = sanitizeAntiBloat(outfitPrompt)
        val cleanBg = sanitizeAntiBloat(backgroundPrompt)
        val cleanLighting = sanitizeAntiBloat(lightingPrompt)
        val hasStructuredDelta = cleanLighting.isNotBlank() || cleanOutfit.isNotBlank() || cleanBg.isNotBlank()

        if (!hasStructuredDelta) {
            val cleanBase = sanitizeAntiBloat(
                baseApplyPrompt.removePrefix(IDENTITY_LOCK_PREFIX).trim()
            )
            val preserveClause = buildString {
                if (!transferOutfit) {
                    append(" Keep the subject's original clothing completely unchanged.")
                }
                if (!transferBackground) {
                    append(" Preserve the subject's original background completely unchanged.")
                }
            }
            return buildString {
                append(IDENTITY_LOCK_PREFIX)
                if (preserveClause.isNotEmpty()) append(preserveClause)
                if (cleanBase.isNotEmpty()) {
                    append(" ")
                    append(cleanBase)
                }
            }.trim()
        }

        return buildString {
            append(IDENTITY_LOCK_PREFIX)
            if (transferOutfit && cleanOutfit.isNotBlank()) {
                append(" Dress the subject cleanly in ")
                append(cleanOutfit.trimEnd('.'))
                append('.')
            } else {
                append(" Keep the target person's original clothing and attire completely unchanged.")
            }
            if (transferBackground && cleanBg.isNotBlank()) {
                append(" Set the clean background environment to ")
                append(cleanBg.trimEnd('.'))
                append(" without adding extra foreground props.")
            } else {
                append(" Preserve the target photo's original background environment completely unchanged.")
            }
            if (cleanLighting.isNotBlank()) {
                append(" Apply only the matching lighting, color grade, camera framing, and mood: ")
                append(cleanLighting.trimEnd('.'))
                append('.')
            }
        }.trim()
    }

    fun buildGenerateContentRequestJson(
        base64Jpeg: String,
        transferOutfit: Boolean = true,
        transferBackground: Boolean = true
    ): String {
        val systemInstruction = JSONObject().apply {
            put(
                "parts",
                JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT.trim()))
            )
        }
        val imagePart = JSONObject().apply {
            put(
                "inline_data",
                JSONObject().apply {
                    put("mime_type", "image/jpeg")
                    put("data", base64Jpeg)
                }
            )
        }
        val textPart = JSONObject().put(
            "text",
            "Dissect this reference image into outfitPrompt, backgroundPrompt, lightingPrompt, applyToMyPhotoPrompt (transferOutfit=$transferOutfit, transferBackground=$transferBackground), fullScenePrompt, 5-7 styleTags, and negativePrompt as strict JSON. Remember: ZERO face, eye, hair, skin, age, or body descriptions of the reference person."
        )
        val contents = JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(imagePart).put(textPart))
            }
        )
        val generationConfig = JSONObject().apply {
            put("responseMimeType", "application/json")
            put("temperature", 0.25)
        }
        return JSONObject().apply {
            put("systemInstruction", systemInstruction)
            put("contents", contents)
            put("generationConfig", generationConfig)
        }.toString()
    }

    fun parseGeminiPromptResponse(
        rawResponseJson: String,
        transferOutfit: Boolean = true,
        transferBackground: Boolean = true
    ): ExtractedStylePrompt {
        val root = JSONObject(rawResponseJson)
        val candidateText = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            .orEmpty()
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (candidateText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response")
        }

        val payload = JSONObject(candidateText)
        val rawApplyPrompt = payload.optString("applyToMyPhotoPrompt").trim()
        val outfitPrompt = sanitizeAntiBloat(payload.optString("outfitPrompt").trim())
        val backgroundPrompt = sanitizeAntiBloat(payload.optString("backgroundPrompt").trim())
        val lightingPrompt = sanitizeAntiBloat(payload.optString("lightingPrompt").trim())
        val scenePrompt = sanitizeAntiBloat(payload.optString("fullScenePrompt").trim())
        val negPrompt = enforceMandatoryNegatives(payload.optString("negativePrompt").trim())

        val tagsArr = payload.optJSONArray("styleTags") ?: JSONArray()
        val tags = buildList {
            for (i in 0 until min(tagsArr.length(), 7)) {
                val t = sanitizeAntiBloat(tagsArr.optString(i).trim())
                if (t.isNotEmpty()) add(t)
            }
        }

        if (rawApplyPrompt.isBlank() && scenePrompt.isBlank() && lightingPrompt.isBlank()) {
            throw IllegalStateException("Missing extracted prompt fields in JSON response")
        }

        val lockedApplyPrompt = composeIdentityLockedPrompt(
            baseApplyPrompt = rawApplyPrompt.ifBlank { scenePrompt },
            outfitPrompt = outfitPrompt,
            backgroundPrompt = backgroundPrompt,
            lightingPrompt = lightingPrompt,
            transferOutfit = transferOutfit,
            transferBackground = transferBackground
        )

        return ExtractedStylePrompt(
            applyToMyPhotoPrompt = lockedApplyPrompt,
            fullScenePrompt = scenePrompt.ifBlank { lockedApplyPrompt },
            styleTags = tags.ifEmpty { listOf("Soft Rim Light", "Natural Film Grade", "85mm Portrait") },
            negativePrompt = negPrompt,
            outfitPrompt = outfitPrompt,
            backgroundPrompt = backgroundPrompt,
            lightingPrompt = lightingPrompt
        )
    }
}
