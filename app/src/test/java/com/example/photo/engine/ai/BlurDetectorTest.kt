package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurDetectorTest {

    @Test
    fun screenshotsAreSkippedAndNeverFlaggedBlurry() {
        val pixels = IntArray(300 * 300) { 0xFF808080.toInt() }
        val res = BlurDetector.evaluatePixels(pixels, 300, 300, isScreenshot = true)
        assertNull(res.sharpnessScore)
        assertFalse(res.isBlurry)
        assertEquals("SCREENSHOT", res.skippedReason)
    }

    @Test
    fun tinyThumbnailsAreSkipped() {
        val pixels = IntArray(128 * 128) { 0xFF808080.toInt() }
        val res = BlurDetector.evaluatePixels(pixels, 128, 128, isScreenshot = false)
        assertNull(res.sharpnessScore)
        assertFalse(res.isBlurry)
        assertEquals("TOO_SMALL", res.skippedReason)
    }

    @Test
    fun pureSolidColorGraphicDoesNotFalseTrigger() {
        val pixels = IntArray(300 * 300) { 0xFF404040.toInt() }
        val res = BlurDetector.evaluatePixels(pixels, 300, 300, isScreenshot = false)
        assertNull(res.sharpnessScore)
        assertFalse(res.isBlurry)
        assertEquals("SOLID_COLOR", res.skippedReason)
    }

    @Test
    fun sharpHighContrastCheckerboardIsNotBlurry() {
        val w = 300
        val h = 300
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        val res = BlurDetector.evaluatePixels(pixels, w, h, isScreenshot = false)
        assertNotNull(res.sharpnessScore)
        assertFalse(res.isBlurry)
        assertTrue(res.sharpnessScore!! >= BlurDetector.BLUR_SHARPNESS_THRESHOLD)
    }

    @Test
    fun smoothGradientIsDetectedAsBlurry() {
        val w = 300
        val h = 300
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val shade = (x * 255) / (w - 1)
            (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
        }
        val res = BlurDetector.evaluatePixels(pixels, w, h, isScreenshot = false)
        assertNotNull(res.sharpnessScore)
        assertTrue(res.isBlurry)
        assertTrue(res.sharpnessScore!! < BlurDetector.BLUR_SHARPNESS_THRESHOLD)
    }
}
