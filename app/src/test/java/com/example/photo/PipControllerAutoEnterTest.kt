package com.example.photo

import com.example.photo.engine.player.PipController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipControllerAutoEnterTest {

    @Test
    fun `auto-PiP activates strictly when video is playing and Music Mode and Lock are OFF`() {
        assertTrue(
            PipController.shouldEnableAutoPip(
                isPlaying = true,
                isMusicModeActive = false,
                isLocked = false,
                hasActiveVideo = true
            )
        )
        assertFalse(
            PipController.shouldEnableAutoPip(
                isPlaying = false,
                isMusicModeActive = false
            )
        )
        assertFalse(
            PipController.shouldEnableAutoPip(
                isPlaying = true,
                isMusicModeActive = true
            )
        )
        assertFalse(
            PipController.shouldEnableAutoPip(
                isPlaying = true,
                isMusicModeActive = false,
                isLocked = true
            )
        )
        assertFalse(
            PipController.shouldEnableAutoPip(
                isPlaying = true,
                isMusicModeActive = false,
                hasActiveVideo = false
            )
        )
    }

    @Test
    fun `PiP aspect ratio and fitted source bounds respect portrait, landscape, and legal OS bounds`() {
        val (wPort, hPort) = PipController.computeClampedPipAspectRatio(1080, 1920)
        val portRatio = wPort.toFloat() / hPort.toFloat()
        assertTrue(portRatio >= PipController.MIN_LEGAL_PIP_ASPECT)
        assertTrue(portRatio <= PipController.MAX_LEGAL_PIP_ASPECT)
        assertTrue(hPort > wPort)

        val (wLand, hLand) = PipController.computeClampedPipAspectRatio(3840, 2160)
        val landRatio = wLand.toFloat() / hLand.toFloat()
        assertTrue(landRatio >= PipController.MIN_LEGAL_PIP_ASPECT)
        assertTrue(landRatio <= PipController.MAX_LEGAL_PIP_ASPECT)
        assertTrue(wLand > hLand)

        // Portrait video inside 16:9 watch container pillarboxes tightly around centered video frame
        val fitted = PipController.computeFittedVideoBounds(
            containerLeft = 0,
            containerTop = 100,
            containerRight = 1080,
            containerBottom = 708,
            videoWidth = 1080,
            videoHeight = 1920
        )
        assertTrue(fitted[0] > 0)
        assertTrue(fitted[2] < 1080)
        assertEquals(100, fitted[1])
        assertEquals(708, fitted[3])
    }
}
