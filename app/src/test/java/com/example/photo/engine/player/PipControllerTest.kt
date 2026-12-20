package com.example.photo.engine.player

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipControllerTest {

    @Test
    fun resolveOrientedVideoDimensions_swapsOn90And270RotationAndAppliesPar() {
        assertEquals(1080 to 1920, PipController.resolveOrientedVideoDimensions(1920, 1080, unappliedRotationDegrees = 90))
        assertEquals(1080 to 1920, PipController.resolveOrientedVideoDimensions(1920, 1080, unappliedRotationDegrees = 270))
        assertEquals(1920 to 1080, PipController.resolveOrientedVideoDimensions(1920, 1080, unappliedRotationDegrees = 0))
        assertEquals(1920 to 1080, PipController.resolveOrientedVideoDimensions(1920, 1080, unappliedRotationDegrees = 180))
        assertEquals(0 to 0, PipController.resolveOrientedVideoDimensions(0, 1080, unappliedRotationDegrees = 90))
        assertEquals(1920 to 1080, PipController.resolveOrientedVideoDimensions(1440, 1080, unappliedRotationDegrees = 0, pixelWidthHeightRatio = 4f / 3f))
    }

    @Test
    fun computeClampedPipAspectRatio_keepsAllVideoSizesWithinCompactLegalBounds() {
        val cases = listOf(
            0 to 0,
            1920 to 1080,
            2560 to 1080,
            1080 to 1080,
            1440 to 1080,
            1080 to 1920,
            1080 to 2408,
            1080 to 1350
        )
        for ((w, h) in cases) {
            val (rw, rh) = PipController.computeClampedPipAspectRatio(w, h)
            val ratio = rw.toFloat() / rh.toFloat()
            assertTrue("Width must be positive", rw > 0)
            assertTrue("Height must be positive", rh > 0)
            assertTrue("Ratio $ratio below Android PiP minimum", ratio >= PipController.MIN_LEGAL_PIP_ASPECT)
            assertTrue("Ratio $ratio above Android PiP maximum", ratio <= PipController.MAX_LEGAL_PIP_ASPECT)
        }
        assertEquals(16 to 9, PipController.computeClampedPipAspectRatio(0, 0))
        assertEquals(16 to 9, PipController.computeClampedPipAspectRatio(2560, 1080))
        assertEquals(4 to 3, PipController.computeClampedPipAspectRatio(1080, 1080))
        assertEquals(9 to 16, PipController.computeClampedPipAspectRatio(1080, 2408))
    }

    @Test
    fun computeFittedVideoBounds_stripsLetterboxAndPillarboxMargins() {
        // 16:9 landscape video inside 1080x2400 portrait container -> fitted height = 1080 / (16/9) = 608
        val landscapeInPortrait = PipController.computeFittedVideoBounds(
            containerLeft = 0,
            containerTop = 0,
            containerRight = 1080,
            containerBottom = 2400,
            videoWidth = 1920,
            videoHeight = 1080
        )
        assertEquals(0, landscapeInPortrait[0])
        assertEquals(896, landscapeInPortrait[1])
        assertEquals(1080, landscapeInPortrait[2])
        assertEquals(1504, landscapeInPortrait[3])

        // 9:16 portrait video inside 2400x1080 landscape container -> fitted width = 1080 * (9/16) = 608
        val portraitInLandscape = PipController.computeFittedVideoBounds(
            containerLeft = 0,
            containerTop = 0,
            containerRight = 2400,
            containerBottom = 1080,
            videoWidth = 1080,
            videoHeight = 1920
        )
        assertEquals(896, portraitInLandscape[0])
        assertEquals(0, portraitInLandscape[1])
        assertEquals(1504, portraitInLandscape[2])
        assertEquals(1080, portraitInLandscape[3])
    }

    @Test
    fun developmentRegistry_containsPipControllerV810() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.1.0" })
    }

    @Test
    fun shouldPauseOnPipExit_handlesCloseVsExpandVsMusicModeAndUniqueActions() {
        assertTrue(
            PipController.shouldPauseOnPipExit(
                wasInPip = true,
                nowInPip = false,
                isLifecycleStoppedOrCreated = true,
                isMusicModeActive = false,
                isChangingConfigurations = false
            )
        )
        // Expanding back into foreground STARTED/RESUMED app must NOT pause playback
        assertTrue(
            !PipController.shouldPauseOnPipExit(
                wasInPip = true,
                nowInPip = false,
                isLifecycleStoppedOrCreated = false,
                isMusicModeActive = false,
                isChangingConfigurations = false
            )
        )
        // Music Mode keeps audio running
        assertTrue(
            !PipController.shouldPauseOnPipExit(
                wasInPip = true,
                nowInPip = false,
                isLifecycleStoppedOrCreated = true,
                isMusicModeActive = true,
                isChangingConfigurations = false
            )
        )
        assertEquals(
            3,
            setOf(
                PipController.ACTION_PIP_PREVIOUS,
                PipController.ACTION_PIP_PLAY_PAUSE,
                PipController.ACTION_PIP_NEXT
            ).size
        )
    }
}
