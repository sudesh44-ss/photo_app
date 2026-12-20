package com.example.photo.engine.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

enum class WatchVerticalSwipeAction {
    NONE,
    ENTER_FULLSCREEN,
    EXIT_FULLSCREEN,
    MINIMIZE_MINI_PLAYER
}

/**
 * Pure aspect-aware orientation & swipe-to-fullscreen policy for YouTube-style Watch Screen
 * (`103362.jpg` <-> `103363.jpg`), plus WindowInsets & Activity orientation application.
 */
object VideoOrientationController {

    const val SWIPE_FULLSCREEN_THRESHOLD_DP = 48f
    const val MINIMIZE_SHEET_THRESHOLD_DP = 96f

    /**
     * Returns `true` for vertical/portrait videos (`videoHeight > videoWidth`, e.g., `9:16` reels)
     * so fullscreen stays upright Portrait without forcing landscape rotation.
     */
    fun isPortraitVideo(videoWidthPx: Int, videoHeightPx: Int): Boolean {
        return videoHeightPx > videoWidthPx && videoWidthPx > 0
    }

    /**
     * Resolves target `ActivityInfo.SCREEN_ORIENTATION_*` when entering Fullscreen from Watch mode:
     * - Portrait clips (`height > width`) stay upright (`SCREEN_ORIENTATION_SENSOR_PORTRAIT`).
     * - Landscape or square clips (`width >= height` or unknown dimensions) enter landscape
     *   (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` or specific tilt zone if supplied).
     */
    fun resolveFullscreenOrientation(
        videoWidthPx: Int,
        videoHeightPx: Int,
        sensorHint: VideoSensorOrientation? = null
    ): Int {
        return if (isPortraitVideo(videoWidthPx, videoHeightPx)) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else if (sensorHint != null && sensorHint.isLandscapeZone()) {
            sensorHint.toRequestedOrientation()
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    /**
     * Classifies a completed vertical drag on the Watch Screen video frame:
     * - Watch mode (`!isFullscreen`): swipe up (`totalDragY < -48.dp`) enters Fullscreen;
     *   swipe down (`totalDragY >= 96.dp`) collapses to floating Mini-Player.
     * - Fullscreen mode (`isFullscreen`): swipe down (`totalDragY > 48.dp`) exits back
     *   to Watch Screen without collapsing into Mini-Player.
     */
    fun resolveWatchVerticalSwipeAction(
        isFullscreen: Boolean,
        totalDragY: Float,
        fullscreenThresholdPx: Float,
        minimizeThresholdPx: Float
    ): WatchVerticalSwipeAction {
        return if (isFullscreen) {
            if (totalDragY > fullscreenThresholdPx) {
                WatchVerticalSwipeAction.EXIT_FULLSCREEN
            } else {
                WatchVerticalSwipeAction.NONE
            }
        } else {
            when {
                totalDragY < -fullscreenThresholdPx -> WatchVerticalSwipeAction.ENTER_FULLSCREEN
                totalDragY >= minimizeThresholdPx -> WatchVerticalSwipeAction.MINIMIZE_MINI_PLAYER
                else -> WatchVerticalSwipeAction.NONE
            }
        }
    }

    /**
     * Applies aspect-aware orientation & immersive edge-to-edge system bar visibility
     * without interrupting or recreating ExoPlayer.
     */
    fun applyFullscreenWindowState(
        activity: Activity?,
        fullscreen: Boolean,
        videoWidthPx: Int,
        videoHeightPx: Int,
        sensorHint: VideoSensorOrientation? = null
    ) {
        if (activity == null) return
        val targetOrientation = if (fullscreen) {
            resolveFullscreenOrientation(videoWidthPx, videoHeightPx, sensorHint)
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
        }
        val window = activity.window ?: return
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Pure unit-testable interpolation, scale, fade, and snap-threshold math driving the
 * unified YouTube-style `0f` (Floating Mini-Player) <-> `1f` (Portrait Watch) <-> `2f` (Fullscreen)
 * video container transitions (`103844.jpg`–`103849.jpg`).
 */
object VideoWatchTransitionMath {
    const val MINI_WIDTH_DP = 168f
    const val MINI_HEIGHT_DP = 96f
    const val FULLSCREEN_SWIPE_EXIT_DP = 120f
    const val MINI_EXPAND_SWIPE_UP_DP = 42f
    const val FLING_VELOCITY_THRESHOLD_PX_PER_SEC = 650f

    fun lerpFloat(start: Float, stop: Float, fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return start + (stop - start) * f
    }

    /**
     * Fades watch sheet metadata, action pills, and `Up Next` list `1f -> 0f` quickly across
     * the first `30%` of drag down (`expandProgress: 1.0f -> 0.70f`).
     */
    fun computeWatchPanelAlpha(expandProgress: Float): Float {
        if (expandProgress > 1.05f) return 0f
        return ((expandProgress - 0.70f) / 0.30f).coerceIn(0f, 1f)
    }

    /**
     * Smoothly dims/reveals the gallery background beneath the Watch Screen across `0f..1f`.
     */
    fun computeBackdropScrimAlpha(expandProgress: Float): Float {
        return expandProgress.coerceIn(0f, 1f)
    }

    /**
     * Subtly scales fullscreen video (`1.0f -> 0.85f`) when dragged top-to-bottom (`2f -> 1.65f`).
     */
    fun computeFullscreenDragScale(expandProgress: Float): Float {
        if (expandProgress <= 1f) return 1f
        val dragFrac = ((2f - expandProgress) / 0.35f).coerceIn(0f, 1f)
        return lerpFloat(1f, 0.85f, dragFrac)
    }

    fun shouldSnapToMini(expandProgress: Float, velocityY: Float): Boolean {
        return velocityY > FLING_VELOCITY_THRESHOLD_PX_PER_SEC || expandProgress < 0.62f
    }

    fun shouldExitFullscreenOnSwipeDown(
        totalDragDownPx: Float,
        exitThresholdPx: Float,
        velocityY: Float
    ): Boolean {
        return totalDragDownPx >= exitThresholdPx || velocityY > FLING_VELOCITY_THRESHOLD_PX_PER_SEC
    }

    fun isInOuterEdgeGestureStrip(startX: Float, viewportWidthPx: Float): Boolean {
        if (viewportWidthPx <= 1f) return false
        val normX = startX / viewportWidthPx
        return normX < 0.15f || normX > 0.85f
    }
}
