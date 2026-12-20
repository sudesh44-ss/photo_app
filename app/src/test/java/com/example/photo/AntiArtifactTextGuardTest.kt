package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.AiWatermarkDetector
import com.example.photo.engine.editor.OnDeviceWatermarkRemover
import com.example.photo.engine.editor.TextGuardRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AntiArtifactTextGuardTest {

    @Test
    fun `tight corner masking clamps padding at 3px and separates paragraph text above badge`() {
        val w = 400
        val h = 300
        val bg = (0xFF shl 24) or (18 shl 16) or (20 shl 8) or 28
        val bright = (0xFF shl 24) or (245 shl 16) or (248 shl 8) or 255
        val pixels = IntArray(w * h) { bg }

        // Put a simulated text line near top of bottom-right ROI (y = 266..268), separated by 7px gap
        for (y in 266..268) {
            for (x in 340..362 step 2) {
                pixels[y * w + x] = bright
            }
        }
        // Gemini 4-point star at bottom-right (cx=380, cy=285)
        for (dy in -7..7) {
            for (dx in -7..7) {
                if ((abs(dx) <= 1 && abs(dy) <= 7) ||
                    (abs(dy) <= 1 && abs(dx) <= 7) ||
                    (abs(dx) + abs(dy) <= 4)
                ) {
                    pixels[(285 + dy) * w + (380 + dx)] = bright
                }
            }
        }

        val detected = AiWatermarkDetector.detectCornerWatermarkPixels(pixels, w, h, targetWidth = 4000, targetHeight = 3000)
        assertNotNull(detected)
        assertEquals("Gemini", detected!!.providerLabel)
        // Verify normalized top stays below the separated paragraph text (trimmed cleanly)
        assertTrue(detected.normalizedBox.top > 270f / 300f)
        // Verify padding around star did not expand explosively onto the 4000x3000 image
        val padWidthPx = (detected.pixelRight - detected.pixelLeft) - ((15f / 400f) * 4000f)
        assertTrue(padWidthPx <= 20f)
        assertEquals(3, AiWatermarkDetector.TIGHT_MASK_PADDING_PX)
        assertEquals(3, AiWatermarkDetector.TIGHT_FEATHER_RADIUS_PX)
    }

    @Test
    fun `ML Kit TextGuard protects adjacent words with 2px safety pad and excludes them as donors`() {
        val w = 64
        val h = 64
        val mask = BooleanArray(w * h)
        // Oversized initial mask slightly overlapping text rect (10..30, 10..20)
        for (y in 16..34) {
            for (x in 16..34) {
                mask[y * w + x] = true
            }
        }

        val textBoxes = listOf(TextGuardRect(left = 10, top = 10, right = 24, bottom = 20))
        val donorExclusion = OnDeviceWatermarkRemover.applyTextProtectionGuard(
            mask = mask,
            width = w,
            height = h,
            textBoxes = textBoxes,
            safetyPadPx = 2,
            subtractFromMask = true
        )

        // Text region + 2px buffer is protected from deletion AND excluded from donors
        assertFalse(mask[18 * w + 18])
        assertFalse(mask[22 * w + 22])
        assertTrue(donorExclusion[8 * w + 8])
        assertTrue(donorExclusion[22 * w + 26])
        // Watermark core away from text remains masked for removal
        assertTrue(mask[30 * w + 30])
    }

    @Test
    fun `smooth dark UI gradient routes to Biharmonic solver with zero hallucinated text clones`() {
        val w = 64
        val h = 64
        val pixels = IntArray(w * h)
        val mask = BooleanArray(w * h)
        val donorExclusion = BooleanArray(w * h)

        // Smooth dark gradient background + high-contrast text glyphs inside protected box near top
        for (y in 0 until h) {
            for (x in 0 until w) {
                val base = 18 + y / 3
                pixels[y * w + x] = (0xFF shl 24) or (base shl 16) or ((base + 2) shl 8) or (base + 6)
            }
        }
        // Bright white fake text block right above corner mark
        for (y in 20..26) {
            for (x in 26..48) {
                if ((x + y) % 2 == 0) {
                    pixels[y * w + x] = (0xFF shl 24) or (250 shl 16) or (250 shl 8) or 255
                }
                donorExclusion[y * w + x] = true
            }
        }
        // Bright watermark circle at (36..48, 36..48)
        val whiteMark = (0xFF shl 24) or (240 shl 16) or (240 shl 8) or 245
        for (y in 36..48) {
            for (x in 36..48) {
                pixels[y * w + x] = whiteMark
                mask[y * w + x] = true
            }
        }

        val stats = OnDeviceWatermarkRemover.analyzeBorderTexture(pixels, mask, donorExclusion, w, h)
        assertTrue(stats.isSmoothOrGradient)

        val restored = OnDeviceWatermarkRemover.inpaintRoiPatchPixels(pixels, mask, w, h, donorExclusion)
        // Reconstructed patch must match dark gradient (~30..36 lum), never clone white text above it!
        val center = restored[42 * w + 42]
        val cr = (center shr 16) and 0xFF
        val cg = (center shr 8) and 0xFF
        val cb = center and 0xFF
        assertTrue(cr in 22..46)
        assertTrue(cg in 24..48)
        assertTrue(cb in 28..52)
    }

    @Test
    fun `development registry records v8_10_0 anti-artifact and text-guard upgrade`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.10.0" }
        assertNotNull(entry)
    }
}
