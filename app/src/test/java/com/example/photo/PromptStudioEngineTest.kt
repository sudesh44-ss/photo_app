package com.example.photo

import com.example.photo.engine.ai.AiStudioKeyBackingStore
import com.example.photo.engine.ai.AiStudioKeyStore
import com.example.photo.engine.ai.GeminiPromptExtractorService
import com.example.photo.engine.ai.TripleTapPromptDispatcher
import com.example.photo.engine.db.dao.PromptHistoryDao
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.creative.PromptStudioOnboardingDefaults
import com.example.photo.ui.screens.creative.PromptStudioPrivacyDefaults
import com.example.photo.ui.screens.viewer.TripleTapGestureDefaults
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptStudioEngineTest {

    private class FakeKeyStore : AiStudioKeyBackingStore {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
    }

    @Test
    fun `AiStudioKeyStore persists, masks, validates format, and clears key locally`() {
        val store = AiStudioKeyStore(FakeKeyStore())
        assertFalse(store.hasApiKey())
        assertNull(store.getMaskedKeyPreview())

        assertFalse(AiStudioKeyStore.isValidKeyFormat("short"))
        assertFalse(AiStudioKeyStore.isValidKeyFormat("AIzaSyBad KeyWithSpaces12345"))
        assertTrue(AiStudioKeyStore.isValidKeyFormat("AIzaSyDemoValidKey1234567890"))

        store.saveApiKey("  AIzaSyDemoValidKey1234567890  ")
        assertTrue(store.hasApiKey())
        assertEquals("AIzaSyDemoValidKey1234567890", store.getApiKey())
        assertEquals("AIza••••7890", store.getMaskedKeyPreview())

        store.clearApiKey()
        assertFalse(store.hasApiKey())
        assertNull(store.getApiKey())
    }

    @Test
    fun `GeminiPromptExtractorService builds strict JSON request and parses fenced JSON response`() {
        val reqJson = GeminiPromptExtractorService.buildGenerateContentRequestJson("AQID")
        val reqObj = JSONObject(reqJson)
        assertEquals("application/json", reqObj.getJSONObject("generationConfig").getString("responseMimeType"))
        val inlineData = reqObj.getJSONArray("contents")
            .getJSONObject(0)
            .getJSONArray("parts")
            .getJSONObject(0)
            .getJSONObject("inline_data")
        assertEquals("image/jpeg", inlineData.getString("mime_type"))
        assertEquals("AQID", inlineData.getString("data"))

        val modelPayload = JSONObject().apply {
            put("applyToMyPhotoPrompt", "8k hyper-detailed golden hour rim light")
            put("outfitPrompt", "emerald velvet tailored blazer, 8k intricate")
            put("backgroundPrompt", "soft warm architectural archway")
            put("lightingPrompt", "golden hour rim light, 85mm f/1.4 shallow DOF, film grain")
            put("fullScenePrompt", "Editorial portrait in emerald velvet blazer, 85mm f/1.4, golden rim light, 8k")
            put("styleTags", JSONArray(listOf("85mm Portrait", "Golden Hour Rim Light", "Teal & Orange", "Velvet Suit", "Film Grain")))
            put("negativePrompt", "watermark, blur")
        }.toString()

        val geminiEnvelope = JSONObject().apply {
            put(
                "candidates",
                JSONArray().put(
                    JSONObject().put(
                        "content",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "```json\n$modelPayload\n```")
                            )
                        )
                    )
                )
            )
        }.toString()

        val parsed = GeminiPromptExtractorService.parseGeminiPromptResponse(geminiEnvelope)
        assertTrue(parsed.applyToMyPhotoPrompt.startsWith(GeminiPromptExtractorService.IDENTITY_LOCK_PREFIX))
        assertFalse(parsed.applyToMyPhotoPrompt.contains("8k", ignoreCase = true))
        assertFalse(parsed.applyToMyPhotoPrompt.contains("hyper-detailed", ignoreCase = true))
        assertFalse(parsed.fullScenePrompt.contains("8k", ignoreCase = true))
        assertTrue(parsed.applyToMyPhotoPrompt.contains("emerald velvet tailored blazer"))
        assertTrue(parsed.applyToMyPhotoPrompt.contains("soft warm architectural archway"))
        assertTrue(parsed.negativePrompt.contains("altered face"))
        assertTrue(parsed.negativePrompt.contains("changed hairstyle"))
        assertTrue(parsed.negativePrompt.contains("watermark"))

        val lightingOnly = GeminiPromptExtractorService.composeIdentityLockedPrompt(
            baseApplyPrompt = parsed.applyToMyPhotoPrompt,
            outfitPrompt = parsed.outfitPrompt,
            backgroundPrompt = parsed.backgroundPrompt,
            lightingPrompt = parsed.lightingPrompt,
            transferOutfit = false,
            transferBackground = false
        )
        assertTrue(lightingOnly.startsWith(GeminiPromptExtractorService.IDENTITY_LOCK_PREFIX))
        assertTrue(lightingOnly.contains("original clothing and attire completely unchanged"))
        assertTrue(lightingOnly.contains("original background environment completely unchanged"))
        assertFalse(lightingOnly.contains("emerald velvet"))
        assertTrue(lightingOnly.contains("golden hour rim light"))
    }

    @Test
    fun `cache keys, models check endpoint, privacy defaults, and v8_14_0 through v8_16_0 are wired cleanly`() {
        assertEquals("media_42", PromptHistoryDao.buildCacheKey(42L, "abc"))
        assertEquals("hash_abc", PromptHistoryDao.buildCacheKey(0L, "abc"))
        assertEquals("gemini-3.5-flash-lite", GeminiPromptExtractorService.GEMINI_MODEL_ID)
        assertTrue(GeminiPromptExtractorService.MODELS_CHECK_URL.endsWith("/models/gemini-3.5-flash-lite"))
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-2.5-flash-lite"),
            GeminiPromptExtractorService.GEMINI_MODEL_FALLBACK_CHAIN
        )
        assertTrue(GeminiPromptExtractorService.shouldRetryWithFallbackModel(404, "not found"))
        assertTrue(
            GeminiPromptExtractorService.shouldRetryWithFallbackModel(
                400,
                "This model models/gemini-2.5-flash is no longer available to new users."
            )
        )
        assertFalse(GeminiPromptExtractorService.shouldRetryWithFallbackModel(401, "API key not valid"))
        assertTrue(PromptStudioPrivacyDefaults.BODY.contains("Google AI Studio"))
        assertTrue(PromptStudioPrivacyDefaults.BODY.contains("Avoid uploading private or sensitive photos"))
        assertFalse(PromptStudioPrivacyDefaults.BODY.contains("karenge"))
        assertTrue(PromptStudioPrivacyDefaults.DONT_SHOW_AGAIN_LABEL.contains("Don't show this again"))
        assertEquals("Extract exact AI style prompts,\nfrom any photo", PromptStudioOnboardingDefaults.HEADLINE)
        assertEquals(3, PromptStudioOnboardingDefaults.SAMPLE_TAGS.size)
        val sha = GeminiPromptExtractorService.computeSha256Hex(byteArrayOf(1, 2, 3))
        assertEquals(64, sha.length)
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.14.0" })
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.15.0" })
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.16.0" })
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.17.0" })
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.18.0" })
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.19.0" })
    }

    @Test
    fun `triple tap quick-send strictly enforces intro, toggle, key, lock, and photo-only gates`() {
        assertEquals(260L, TripleTapGestureDefaults.MULTI_TAP_WINDOW_MS)
        assertEquals(2.5f, TripleTapGestureDefaults.DOUBLE_TAP_ZOOM_SCALE)

        assertTrue(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false,
                isVideo = false,
                isRecycled = false
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = false,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = false,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = false,
                isSafeViewLocked = false
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = true
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false,
                isVideo = true
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false,
                isRecycled = true
            )
        )

        val keyStore = AiStudioKeyStore(FakeKeyStore())
        keyStore.saveApiKey("AIzaSyValidTestKey_123456")
        var dispatched = false
        val allowed = TripleTapPromptDispatcher.evaluateAndDispatch(
            hasSeenPromptStudioIntro = true,
            isTripleTapSettingEnabled = true,
            keyStore = keyStore,
            isSafeViewLocked = false,
            onAllowed = { dispatched = true }
        )
        assertTrue(allowed)
        assertTrue(dispatched)
    }
}
