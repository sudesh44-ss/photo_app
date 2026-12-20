package com.example.photo.engine.player

import android.content.pm.ActivityInfo
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoOrientationControllerTest {

    @Test
    fun `portrait 9_16 video keeps upright sensor portrait orientation in fullscreen`() {
        assertTrue(VideoOrientationController.isPortraitVideo(1080, 1920))
        val requested = VideoOrientationController.resolveFullscreenOrientation(
            videoWidthPx = 1080,
            videoHeightPx = 1920,
            sensorHint = VideoSensorOrientation.LANDSCAPE
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, requested)
    }

    @Test
    fun `landscape 16_9 and square videos enter landscape orientation in fullscreen`() {
        assertFalse(VideoOrientationController.isPortraitVideo(1920, 1080))
        assertFalse(VideoOrientationController.isPortraitVideo(1080, 1080))

        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            VideoOrientationController.resolveFullscreenOrientation(1920, 1080)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            VideoOrientationController.resolveFullscreenOrientation(
                1920,
                1080,
                sensorHint = VideoSensorOrientation.REVERSE_LANDSCAPE
            )
        )
    }

    @Test
    fun `swipe up past 48dp in watch mode enters fullscreen while swipe down minimizes at 96dp`() {
        val fullscreenThreshold = 48f * 3f
        val minimizeThreshold = 96f * 3f

        assertEquals(
            WatchVerticalSwipeAction.ENTER_FULLSCREEN,
            VideoOrientationController.resolveWatchVerticalSwipeAction(
                isFullscreen = false,
                totalDragY = -(fullscreenThreshold + 12f),
                fullscreenThresholdPx = fullscreenThreshold,
                minimizeThresholdPx = minimizeThreshold
            )
        )

        assertEquals(
            WatchVerticalSwipeAction.MINIMIZE_MINI_PLAYER,
            VideoOrientationController.resolveWatchVerticalSwipeAction(
                isFullscreen = false,
                totalDragY = minimizeThreshold + 10f,
                fullscreenThresholdPx = fullscreenThreshold,
                minimizeThresholdPx = minimizeThreshold
            )
        )

        assertEquals(
            WatchVerticalSwipeAction.NONE,
            VideoOrientationController.resolveWatchVerticalSwipeAction(
                isFullscreen = false,
                totalDragY = -(fullscreenThreshold - 10f),
                fullscreenThresholdPx = fullscreenThreshold,
                minimizeThresholdPx = minimizeThreshold
            )
        )
    }

    @Test
    fun `swipe down past 48dp in fullscreen exits fullscreen without minimizing to mini player`() {
        val fullscreenThreshold = 48f * 3f
        val minimizeThreshold = 96f * 3f

        assertEquals(
            WatchVerticalSwipeAction.EXIT_FULLSCREEN,
            VideoOrientationController.resolveWatchVerticalSwipeAction(
                isFullscreen = true,
                totalDragY = fullscreenThreshold + 24f,
                fullscreenThresholdPx = fullscreenThreshold,
                minimizeThresholdPx = minimizeThreshold
            )
        )
        // Even large downward swipe in fullscreen exits fullscreen cleanly instead of minimizing
        assertEquals(
            WatchVerticalSwipeAction.EXIT_FULLSCREEN,
            VideoOrientationController.resolveWatchVerticalSwipeAction(
                isFullscreen = true,
                totalDragY = minimizeThreshold + 200f,
                fullscreenThresholdPx = fullscreenThreshold,
                minimizeThresholdPx = minimizeThreshold
            )
        )
    }

    @Test
    fun `development registry documents v8_55_0 swipe fullscreen and settings toggle`() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.55.0" })
    }

    @Test
    fun `unified expand progress transition math handles panel fade scrim scale and swipe thresholds`() {
        assertEquals(1f, VideoWatchTransitionMath.computeWatchPanelAlpha(1f), 0.001f)
        assertEquals(0.5f, VideoWatchTransitionMath.computeWatchPanelAlpha(0.85f), 0.01f)
        assertEquals(0f, VideoWatchTransitionMath.computeWatchPanelAlpha(0.70f), 0.001f)
        assertEquals(0f, VideoWatchTransitionMath.computeBackdropScrimAlpha(0f), 0.001f)
        assertEquals(1f, VideoWatchTransitionMath.computeBackdropScrimAlpha(2f), 0.001f)
        assertEquals(1f, VideoWatchTransitionMath.computeFullscreenDragScale(2f), 0.001f)
        assertEquals(0.85f, VideoWatchTransitionMath.computeFullscreenDragScale(1.65f), 0.01f)
        assertTrue(VideoWatchTransitionMath.shouldSnapToMini(0.55f, 0f))
        assertTrue(VideoWatchTransitionMath.shouldSnapToMini(0.90f, 800f))
        assertFalse(VideoWatchTransitionMath.shouldSnapToMini(0.82f, 100f))
        assertTrue(VideoWatchTransitionMath.shouldExitFullscreenOnSwipeDown(400f, 360f, 0f))
        assertTrue(VideoWatchTransitionMath.shouldExitFullscreenOnSwipeDown(60f, 360f, 700f))
        assertFalse(VideoWatchTransitionMath.shouldExitFullscreenOnSwipeDown(100f, 360f, 100f))
        assertTrue(VideoWatchTransitionMath.isInOuterEdgeGestureStrip(50f, 1080f))
        assertTrue(VideoWatchTransitionMath.isInOuterEdgeGestureStrip(1020f, 1080f))
        assertFalse(VideoWatchTransitionMath.isInOuterEdgeGestureStrip(540f, 1080f))
    }
}
