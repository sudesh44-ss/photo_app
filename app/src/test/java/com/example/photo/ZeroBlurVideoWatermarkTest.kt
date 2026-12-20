package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.OnDeviceWatermarkRemover
import com.example.photo.engine.editor.VideoWatermarkCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class ZeroBlurVideoWatermarkTest {

    @Test
    fun `image remover uses tight 3px feather border, 98 percent quality, and border grain matching`() {
        assertEquals(3, OnDeviceWatermarkRemover.FEATHER_BORDER_PX)
        assertEquals(98, OnDeviceWatermarkRemover.SAVE_JPEG_QUALITY)

        val w = 32
        val h = 32
        val mask = BooleanArray(w * h)
        val orig = IntArray(w * h)
        val flatInpainted = IntArray(w * h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val noise = if (((x * 3 + y * 5) % 2) == 0) 6 else -6
                val baseVal = 120 + noise
                orig[idx] = (0xFF shl 24) or (baseVal shl 16) or (baseVal shl 8) or baseVal
                flatInpainted[idx] = (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120
                if (x in 12..19 && y in 12..19) {
                    mask[idx] = true
                }
            }
        }

        val sigma = OnDeviceWatermarkRemover.measureBorderNoiseSigma(orig, mask, w, h)
        assertTrue(sigma > 1.5f)

        val grained = OnDeviceWatermarkRemover.applySensorGrainMatching(orig, flatInpainted, mask, w, h)
        var nonFlatMaskedPixels = 0
        for (y in 12..19) {
            for (x in 12..19) {
                if (grained[y * w + x] != flatInpainted[y * w + x]) {
                    nonFlatMaskedPixels++
                }
            }
        }
        assertTrue(nonFlatMaskedPixels > 20)
        // Unmasked outside pixels stay exact
        assertEquals(flatInpainted[2 * w + 2], grained[2 * w + 2])
    }

    @Test
    fun `reverse alpha deblend mathematically recovers true underlying pixels`() {
        val alpha = 0.40f
        val trueBgR = 45
        val trueBgG = 110
        val trueBgB = 180
        val fgR = 250
        val fgG = 250
        val fgB = 255

        val wmR = ((1f - alpha) * trueBgR + alpha * fgR).roundToInt()
        val wmG = ((1f - alpha) * trueBgG + alpha * fgG).roundToInt()
        val wmB = ((1f - alpha) * trueBgB + alpha * fgB).roundToInt()
        val wmArgb = (0xFF shl 24) or (wmR shl 16) or (wmG shl 8) or wmB
        val fgArgb = (0xFF shl 24) or (fgR shl 16) or (fgG shl 8) or fgB

        val recovered = VideoWatermarkCleaner.applyReverseAlphaDeblend(wmArgb, fgArgb, alpha)
        val rR = (recovered shr 16) and 0xFF
        val rG = (recovered shr 8) and 0xFF
        val rB = recovered and 0xFF

        assertTrue(abs(rR - trueBgR) <= 2)
        assertTrue(abs(rG - trueBgG) <= 2)
        assertTrue(abs(rB - trueBgB) <= 2)
    }

    @Test
    fun `solveTemporalAlphaAndMatte detects translucent stamp across 16 moving background frames`() {
        val w = 24
        val h = 24
        val mask = BooleanArray(w * h)
        for (y in 8..15) {
            for (x in 8..15) {
                mask[y * w + x] = true
            }
        }

        val alpha = 0.50f
        val fg = 240
        val frames = List(16) { idx ->
            val bg = 40 + idx * 10
            IntArray(w * h) { pxIdx ->
                val v = if (mask[pxIdx]) {
                    ((1f - alpha) * bg + alpha * fg).roundToInt().coerceIn(0, 255)
                } else {
                    bg
                }
                (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }

        val matte = VideoWatermarkCleaner.solveTemporalAlphaAndMatte(frames, mask, w, h)
        assertTrue(matte.isTranslucentWatermark)
        val centerAlpha = matte.alphaMap[12 * w + 12]
        assertTrue(abs(centerAlpha - 0.50f) <= 0.12f)
    }

    @Test
    fun `temporal coherence blend mixes 70 percent current with 30 percent previous and bitrate at least 1_05x`() {
        val w = 10
        val h = 10
        val mask = BooleanArray(w * h) { it == 55 }
        val prev = IntArray(w * h) { (0xFF shl 24) or (100 shl 16) or (100 shl 8) or 100 }
        val curr = IntArray(w * h) { (0xFF shl 24) or (200 shl 16) or (200 shl 8) or 200 }

        val blended = VideoWatermarkCleaner.blendTemporalCoherentRoi(curr, prev, mask, currentWeight = 0.70f)
        val maskedR = (blended[55] shr 16) and 0xFF
        // 0.7 * 200 + 0.3 * 100 = 140 + 30 = 170
        assertEquals(170, maskedR)
        assertEquals(curr[0], blended[0])

        val bitrate = VideoWatermarkCleaner.computeTargetExportBitrateBps(
            sourceBitrateBps = 10_000_000,
            width = 1920,
            height = 1080,
            frameRate = 30f
        )
        assertTrue(bitrate >= 10_500_000)
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.9.0" })
    }
}
