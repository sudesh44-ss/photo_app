package com.example.photo

import android.content.pm.ActivityInfo
import android.view.OrientationEventListener
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.VideoOrientationPolicy
import com.example.photo.engine.player.VideoSensorOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAutoRotateControllerTest {

    @Test
    fun classifySensorAngle_mapsPortraitLandscapeReverseLandscapeAndDeadzones() {
        assertEquals(VideoSensorOrientation.PORTRAIT, VideoOrientationPolicy.classifySensorAngle(0))
        assertEquals(VideoSensorOrientation.PORTRAIT, VideoOrientationPolicy.classifySensorAngle(25))
        assertEquals(VideoSensorOrientation.PORTRAIT, VideoOrientationPolicy.classifySensorAngle(335))
        assertEquals(VideoSensorOrientation.PORTRAIT, VideoOrientationPolicy.classifySensorAngle(359))

        assertEquals(VideoSensorOrientation.REVERSE_LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(65))
        assertEquals(VideoSensorOrientation.REVERSE_LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(90))
        assertEquals(VideoSensorOrientation.REVERSE_LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(115))

        assertEquals(VideoSensorOrientation.LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(245))
        assertEquals(VideoSensorOrientation.LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(270))
        assertEquals(VideoSensorOrientation.LANDSCAPE, VideoOrientationPolicy.classifySensorAngle(295))

        // Deadzones (including upside-down 180 and tilt transitions)
        assertEquals(VideoSensorOrientation.DEADZONE, VideoOrientationPolicy.classifySensorAngle(45))
        assertEquals(VideoSensorOrientation.DEADZONE, VideoOrientationPolicy.classifySensorAngle(180))
        assertEquals(VideoSensorOrientation.DEADZONE, VideoOrientationPolicy.classifySensorAngle(315))
        assertEquals(
            VideoSensorOrientation.DEADZONE,
            VideoOrientationPolicy.classifySensorAngle(OrientationEventListener.ORIENTATION_UNKNOWN)
        )
    }

    @Test
    fun resolveSafeLockOrientation_preservesCurrentLandscapeSideOrPortrait() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            VideoOrientationPolicy.resolveSafeLockOrientation(
                isCurrentlyLandscape = false,
                lastSensorOrientation = VideoSensorOrientation.PORTRAIT
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            VideoOrientationPolicy.resolveSafeLockOrientation(
                isCurrentlyLandscape = true,
                lastSensorOrientation = VideoSensorOrientation.LANDSCAPE
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            VideoOrientationPolicy.resolveSafeLockOrientation(
                isCurrentlyLandscape = true,
                lastSensorOrientation = VideoSensorOrientation.REVERSE_LANDSCAPE
            )
        )
    }

    @Test
    fun timingConstantsLandscapeHelpersAndRegistryEntry_matchSpec() {
        assertEquals(350L, VideoOrientationPolicy.STABILITY_DEBOUNCE_MS)
        assertEquals(3_000L, VideoOrientationPolicy.MANUAL_ROTATE_PROMPT_DURATION_MS)
        assertFalse(VideoSensorOrientation.PORTRAIT.isLandscapeZone())
        assertTrue(VideoSensorOrientation.LANDSCAPE.isLandscapeZone())
        assertTrue(VideoSensorOrientation.REVERSE_LANDSCAPE.isLandscapeZone())
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.7.0" && it.title.contains("Smart Video Auto-Rotate", ignoreCase = true)
            }
        )
    }
}
