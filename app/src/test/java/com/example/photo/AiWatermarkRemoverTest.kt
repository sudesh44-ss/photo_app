package com.example.photo

import com.example.photo.engine.editor.AiWatermarkDetector
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.NormalizedWatermarkBox
import com.example.photo.engine.editor.OnDeviceWatermarkRemover
import com.example.photo.engine.editor.WatermarkBrushStroke
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AiWatermarkRemoverTest {

    @Test
    fun `detectCornerWatermarkPixels identifies Gemini 4-point sparkle badge in bottom-right ROI`() {
        val w = 400
        val h = 300
        val bgColor = (0xFF shl 24) or (20 shl 16) or (24 shl 8) or 34
        val starColor = (0xFF shl 24) or (245 shl 16) or (248 shl 8) or 255
        val pixels = IntArray(w * h) { bgColor }

        // Draw crisp 4-point Gemini sparkle near bottom-right corner (inside 18% x 12% ROI)
        val cx = 376
        val cy = 282
        for (dy in -10..10) {
            for (dx in -10..10) {
                val distAxis = minOf(abs(dx), abs(dy))
                val manhattan = abs(dx) + abs(dy)
                if ((abs(dx) <= 2 && abs(dy) <= 9) ||
                    (abs(dy) <= 2 && abs(dx) <= 9) ||
                    (manhattan <= 6 && distAxis <= 3)
                ) {
                    pixels[(cy + dy) * w + (cx + dx)] = starColor
                }
            }
        }

        val detected = AiWatermarkDetector.detectCornerWatermarkPixels(pixels, w, h)
        assertNotNull(detected)
        assertEquals("Gemini", detected!!.providerLabel)
        assertTrue(detected.confidence >= AiWatermarkDetector.MIN_CONFIDENCE_THRESHOLD)
        assertTrue(detected.pixelRight > 376f && detected.pixelBottom > 282f)
    }

    @Test
    fun `detectCornerWatermarkPixels identifies Meta AI bottom-left pill mark`() {
        val w = 400
        val h = 300
        val bgColor = (0xFF shl 24) or (28 shl 16) or (30 shl 8) or 38
        val ringBlue = (0xFF shl 24) or (60 shl 16) or (135 shl 8) or 250
        val textWhite = (0xFF shl 24) or (235 shl 16) or (240 shl 8) or 255
        val pixels = IntArray(w * h) { bgColor }

        // Draw "Imagined with AI" horizontal pill mark in bottom-left ROI (x in 8..60, y in 272..290)
        for (y in 274..288) {
            for (x in 10..56) {
                val onPillBorder = y == 274 || y == 288 || x == 10 || x == 56
                val innerGlyph = !onPillBorder && y in 278..284 && (x % 3 != 0)
                if (x in 13..22 && y in 277..285) {
                    pixels[y * w + x] = ringBlue
                } else if (onPillBorder || innerGlyph) {
                    pixels[y * w + x] = textWhite
                }
            }
        }

        val detected = AiWatermarkDetector.detectCornerWatermarkPixels(pixels, w, h)
        assertNotNull(detected)
        assertEquals("Meta AI", detected!!.providerLabel)
        assertTrue(detected.isBottomLeft)
        assertTrue(detected.confidence >= AiWatermarkDetector.MIN_CONFIDENCE_THRESHOLD)
    }

    @Test
    fun `detectCornerWatermarkPixels returns null on clean uniform photograph`() {
        val w = 320
        val h = 240
        val pixels = IntArray(w * h) { idx ->
            val y = idx / w
            val shade = 40 + (y * 60) / h
            (0xFF shl 24) or (shade shl 16) or ((shade + 10) shl 8) or (shade + 20)
        }
        val detected = AiWatermarkDetector.detectCornerWatermarkPixels(pixels, w, h)
        assertNull(detected)
    }

    @Test
    fun `ROI patch inpainting and 8px feathered alpha blending cleanly remove corner mark`() {
        val roiW = 64
        val roiH = 64
        val bgColor = (0xFF shl 24) or (22 shl 16) or (95 shl 8) or 140
        val markColor = (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255
        val pixels = IntArray(roiW * roiH) { bgColor }
        val mask = BooleanArray(roiW * roiH)

        // Stamp bright mark inside ROI
        for (y in 24..38) {
            for (x in 24..38) {
                pixels[y * roiW + x] = markColor
                mask[y * roiW + x] = true
            }
        }

        val inpainted = OnDeviceWatermarkRemover.inpaintRoiPatchPixels(pixels, mask, roiW, roiH)
        val blended = OnDeviceWatermarkRemover.blendWithFeatheredAlpha(
            origPixels = pixels,
            inpaintedPixels = inpainted,
            mask = mask,
            width = roiW,
            height = roiH,
            featherBorderPx = 8
        )

        val centerPixel = blended[31 * roiW + 31]
        assertNotEquals(markColor, centerPixel)
        val centerR = (centerPixel shr 16) and 0xFF
        val centerG = (centerPixel shr 8) and 0xFF
        val centerB = centerPixel and 0xFF
        assertTrue(abs(centerR - 22) <= 12)
        assertTrue(abs(centerG - 95) <= 12)
        assertTrue(abs(centerB - 140) <= 12)

        // Far outside ROI remains untouched
        assertEquals(bgColor, blended[2 * roiW + 2])
    }

    @Test
    fun `rasterizeRoiMask accurately covers manual brush strokes and normalized box`() {
        val stroke = WatermarkBrushStroke(
            points = listOf(0.5f to 0.5f, 0.7f to 0.5f),
            normalizedRadius = 0.05f
        )
        val mask = OnDeviceWatermarkRemover.rasterizeRoiMask(
            roiX0 = 0,
            roiY0 = 0,
            roiW = 100,
            roiH = 100,
            imgW = 100,
            imgH = 100,
            autoMask = NormalizedWatermarkBox(0.1f, 0.1f, 0.2f, 0.2f),
            manualStrokes = listOf(stroke)
        )
        assertTrue(mask[15 * 100 + 15])
        assertTrue(mask[50 * 100 + 60])
        assertTrue(EditorToolId.ACT_WATERMARK_REMOVER.title == "Watermark Remover")
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.8.0" })
    }
}
