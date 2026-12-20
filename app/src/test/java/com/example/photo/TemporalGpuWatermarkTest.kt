package com.example.photo

import android.os.PowerManager
import androidx.compose.ui.geometry.Offset
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.TemporalWatermarkSolver
import com.example.photo.engine.editor.ThermalSafeExportController
import com.example.photo.engine.editor.VideoWatermarkCleaner
import com.example.photo.engine.editor.WatermarkRemovalGlEffect
import com.example.photo.ui.components.BeforeAfterSplitMath
import com.example.photo.ui.components.WatermarkEraseAnimationDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class TemporalGpuWatermarkTest {

    @Test
    fun `packMatteTexturePixels encodes translucent alpha matte, opaque logos, and 0 alpha outside mask`() {
        val w = 24
        val h = 24
        val mask = BooleanArray(w * h)
        for (y in 8..15) {
            for (x in 8..15) {
                mask[y * w + x] = true
            }
        }
        val alpha = 0.45f
        val fg = 240
        val frames = List(16) { fIdx ->
            val bg = 30 + fIdx * 12
            IntArray(w * h) { px ->
                val v = if (mask[px]) ((1f - alpha) * bg + alpha * fg).roundToInt() else bg
                (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        val model = VideoWatermarkCleaner.solveTemporalAlphaAndMatte(frames, mask, w, h)
        assertTrue(model.isTranslucentWatermark)

        val packed = TemporalWatermarkSolver.packMatteTexturePixels(model)
        assertEquals(w * h, packed.size)
        // Outside mask -> 0 alpha (100% GPU pass-through)
        assertEquals(0, (packed[2 * w + 2] ushr 24) and 0xFF)
        // Inside translucent mask -> alpha in range matching ~0.45 * 255 (~115)
        val centerAlphaByte = (packed[12 * w + 12] ushr 24) and 0xFF
        assertTrue(centerAlphaByte in 85..155)
    }

    @Test
    fun `reverse alpha deblend via TemporalWatermarkSolver recovers exact moving pixels`() {
        val recovered = TemporalWatermarkSolver.applyReverseAlphaDeblend(
            watermarkedArgb = (0xFF shl 24) or (135 shl 16) or (165 shl 8) or 195,
            foregroundArgb = (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255,
            alpha = 0.50f
        )
        val r = (recovered shr 16) and 0xFF
        val g = (recovered shr 8) and 0xFF
        val b = recovered and 0xFF
        // I_wm = 0.5*bg + 0.5*255 -> bg = 2*I_wm - 255 = (15, 75, 135)
        assertTrue(abs(r - 15) <= 1)
        assertTrue(abs(g - 75) <= 1)
        assertTrue(abs(b - 135) <= 1)
    }

    @Test
    fun `TemporalWatermarkSolver limits ROI crop textures to 256px max and 70-30 temporal lock`() {
        assertEquals(16, TemporalWatermarkSolver.SAMPLE_FRAME_COUNT)
        assertEquals(256, TemporalWatermarkSolver.MAX_ROI_TEXTURE_DIM)
        assertEquals(0.70f, TemporalWatermarkSolver.TEMPORAL_CURRENT_WEIGHT, 0.001f)
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.11.0" })
    }

    @Test
    fun `ThermalSafeExportController adapts cadence yield and hint only at moderate or higher thermal status`() {
        assertEquals(0L, ThermalSafeExportController.computeAdaptiveYieldMs(PowerManager.THERMAL_STATUS_NONE))
        assertEquals(0L, ThermalSafeExportController.computeAdaptiveYieldMs(PowerManager.THERMAL_STATUS_LIGHT))
        assertNull(ThermalSafeExportController.buildStatusHint(PowerManager.THERMAL_STATUS_LIGHT))

        assertEquals(3L, ThermalSafeExportController.computeAdaptiveYieldMs(PowerManager.THERMAL_STATUS_MODERATE))
        assertEquals(5L, ThermalSafeExportController.computeAdaptiveYieldMs(PowerManager.THERMAL_STATUS_SEVERE))
        assertEquals(
            ThermalSafeExportController.COOL_HINT,
            ThermalSafeExportController.buildStatusHint(PowerManager.THERMAL_STATUS_MODERATE)
        )
    }

    @Test
    fun `GPU LUT cap, split curtain clamping, haptic milestones, and v8_12_0 registry entry are configured`() {
        assertEquals(128, WatermarkRemovalGlEffect.STATIC_LUT_DIM)
        assertEquals(900L, WatermarkEraseAnimationDefaults.MIN_VISUAL_SWEEP_MS)
        assertEquals(260, WatermarkEraseAnimationDefaults.CROSSFADE_SETTLE_MS)

        assertEquals(0.02f, BeforeAfterSplitMath.clampSplitFraction(-0.5f), 0.0001f)
        assertEquals(0.98f, BeforeAfterSplitMath.clampSplitFraction(1.4f), 0.0001f)
        assertTrue(BeforeAfterSplitMath.didCrossHapticMilestone(0.49f, 0.51f))
        assertFalse(BeforeAfterSplitMath.didCrossHapticMilestone(0.20f, 0.25f))
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.12.0" })
    }

    @Test
    fun `BeforeAfterSplitMath clamps synchronized zoom, pan bounds, divider arbitration, and sync drift`() {
        assertEquals(1f, BeforeAfterSplitMath.clampZoomScale(0.5f), 0.0001f)
        assertEquals(5f, BeforeAfterSplitMath.clampZoomScale(8f), 0.0001f)
        assertEquals(32L, BeforeAfterSplitMath.SYNC_MAX_DRIFT_MS)

        assertEquals(Offset.Zero, BeforeAfterSplitMath.clampPanOffset(Offset(100f, 50f), 1f, 400f, 300f))
        val clamped = BeforeAfterSplitMath.clampPanOffset(Offset(999f, -999f), 2f, 400f, 300f)
        assertEquals(200f, clamped.x, 0.01f)
        assertEquals(-150f, clamped.y, 0.01f)

        assertTrue(BeforeAfterSplitMath.shouldDragDivider(touchX = 20f, dividerX = 200f, hitSlopPx = 40f, zoomScale = 1f))
        assertTrue(BeforeAfterSplitMath.shouldDragDivider(touchX = 185f, dividerX = 200f, hitSlopPx = 40f, zoomScale = 2.5f))
        assertFalse(BeforeAfterSplitMath.shouldDragDivider(touchX = 20f, dividerX = 200f, hitSlopPx = 40f, zoomScale = 2.5f))
        assertNotNull(DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.13.0" })
    }
}
