package com.example.photo.engine.player

import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.OrientationEventListener

enum class VideoSensorOrientation {
    PORTRAIT,
    LANDSCAPE,
    REVERSE_LANDSCAPE,
    DEADZONE;

    fun isLandscapeZone(): Boolean = this == LANDSCAPE || this == REVERSE_LANDSCAPE

    fun toRequestedOrientation(): Int = when (this) {
        PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        DEADZONE -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

/**
 * Pure unit-testable tilt-angle classification & orientation-lock resolution policy
 * with ±25° angular deadzones around 0°/90°/270° and 350ms stability debounce.
 */
object VideoOrientationPolicy {

    const val STABILITY_DEBOUNCE_MS: Long = 350L
    const val MANUAL_ROTATE_PROMPT_DURATION_MS: Long = 3_000L

    fun classifySensorAngle(angleDegrees: Int): VideoSensorOrientation {
        if (angleDegrees == OrientationEventListener.ORIENTATION_UNKNOWN || angleDegrees < 0) {
            return VideoSensorOrientation.DEADZONE
        }
        val normalized = ((angleDegrees % 360) + 360) % 360
        return when {
            normalized in 65..115 -> VideoSensorOrientation.REVERSE_LANDSCAPE
            normalized in 245..295 -> VideoSensorOrientation.LANDSCAPE
            normalized >= 335 || normalized <= 25 -> VideoSensorOrientation.PORTRAIT
            else -> VideoSensorOrientation.DEADZONE
        }
    }

    fun isSystemAutoRotateEnabled(context: Context): Boolean =
        runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0
            ) == 1
        }.getOrDefault(false)

    fun resolveSafeLockOrientation(
        isCurrentlyLandscape: Boolean,
        lastSensorOrientation: VideoSensorOrientation
    ): Int = if (isCurrentlyLandscape) {
        if (lastSensorOrientation == VideoSensorOrientation.REVERSE_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    } else {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}

/**
 * Debounced physical `OrientationEventListener` wrapper notifying only after a non-deadzone
 * tilt angle remains stable for [VideoOrientationPolicy.STABILITY_DEBOUNCE_MS] (`350ms`).
 */
class VideoAutoRotateController(
    context: Context,
    private val onStableOrientationChanged: (VideoSensorOrientation) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingZone: VideoSensorOrientation? = null
    private var lastDispatchedZone: VideoSensorOrientation? = null

    private val commitRunnable = Runnable {
        val zone = pendingZone ?: return@Runnable
        pendingZone = null
        if (zone != VideoSensorOrientation.DEADZONE && zone != lastDispatchedZone) {
            lastDispatchedZone = zone
            onStableOrientationChanged(zone)
        }
    }

    private val listener = object : OrientationEventListener(context.applicationContext, SensorManager.SENSOR_DELAY_UI) {
        override fun onOrientationChanged(orientation: Int) {
            val zone = VideoOrientationPolicy.classifySensorAngle(orientation)
            if (zone == VideoSensorOrientation.DEADZONE) {
                pendingZone = null
                mainHandler.removeCallbacks(commitRunnable)
                return
            }
            if (zone == lastDispatchedZone) {
                pendingZone = null
                mainHandler.removeCallbacks(commitRunnable)
                return
            }
            if (zone != pendingZone) {
                pendingZone = zone
                mainHandler.removeCallbacks(commitRunnable)
                mainHandler.postDelayed(commitRunnable, VideoOrientationPolicy.STABILITY_DEBOUNCE_MS)
            }
        }
    }

    fun start() {
        runCatching {
            if (listener.canDetectOrientation()) {
                listener.enable()
            }
        }
    }

    fun resetLastDispatched() {
        lastDispatchedZone = null
        pendingZone = null
        mainHandler.removeCallbacks(commitRunnable)
    }

    fun stop() {
        mainHandler.removeCallbacks(commitRunnable)
        pendingZone = null
        runCatching { listener.disable() }
    }
}
