package com.example.photo

import com.example.photo.ui.components.GeminiSearchLightingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSearchLightingTest {

    @Test
    fun `GeminiSearchLightingConfig enforces right-to-left beam coordinates and theme alphas`() {
        assertEquals(1.15f, GeminiSearchLightingConfig.computeBeamX(0f), 0.0001f)
        assertEquals(0.50f, GeminiSearchLightingConfig.computeBeamX(0.5f), 0.0001f)
        assertEquals(-0.15f, GeminiSearchLightingConfig.computeBeamX(1f), 0.0001f)

        assertEquals(0.40f, GeminiSearchLightingConfig.auroraMaxAlphaForTheme(isDark = true), 0.0001f)
        assertEquals(0.22f, GeminiSearchLightingConfig.auroraMaxAlphaForTheme(isDark = false), 0.0001f)
    }

    @Test
    fun `GeminiSearchLightingConfig preserves 5-stop Google Gemini aurora palette and timings`() {
        assertEquals(5, GeminiSearchLightingConfig.AURORA_COLORS.size)
        assertEquals(6, GeminiSearchLightingConfig.PERIMETER_SWEEP_COLORS.size)
        assertEquals(350, GeminiSearchLightingConfig.STAGE1_AURORA_FADE_MS)
        assertEquals(150, GeminiSearchLightingConfig.STAGE2_BEAM_DELAY_MS)
        assertEquals(400, GeminiSearchLightingConfig.STAGE2_BEAM_SWEEP_MS)
        assertEquals(6000, GeminiSearchLightingConfig.STAGE3_AMBIENT_DRIFT_MS)
        assertEquals(250, GeminiSearchLightingConfig.UNFOCUS_FADE_OUT_MS)
        assertTrue(GeminiSearchLightingConfig.BEAM_STREAK_COLORS.size >= 3)
    }
}
