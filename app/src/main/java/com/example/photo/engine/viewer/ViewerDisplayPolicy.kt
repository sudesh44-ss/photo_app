package com.example.photo.engine.viewer

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager

/**
 * Pure lifecycle & policy helpers for photo-viewer display controls:
 * 1. `Keep screen on when viewing photos` -> `FLAG_KEEP_SCREEN_ON` scoped to active photo viewing.
 * 2. `Auto-rotate when viewing photos` -> `SCREEN_ORIENTATION_SENSOR` scoped to active photo viewing
 *    with deterministic restoration of the host [Activity]'s prior `requestedOrientation` on dispose.
 */
object ViewerDisplayPolicy {

    fun shouldKeepScreenOn(
        keepScreenOnEnabled: Boolean,
        isViewingPhoto: Boolean
    ): Boolean = keepScreenOnEnabled && isViewingPhoto

    fun resolveRequestedOrientation(
        autoRotateEnabled: Boolean,
        isViewingPhoto: Boolean,
        previousOrientation: Int
    ): Int {
        if (!isViewingPhoto) return previousOrientation
        return if (autoRotateEnabled) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    /**
     * Applies [FLAG_KEEP_SCREEN_ON] only when [shouldKeepOn] is `true`, and clears it only when
     * `didApplyWakeLock` is `true` so independent video-player wake-locks are never disturbed.
     */
    fun applyWakeLock(
        activity: Activity?,
        shouldKeepOn: Boolean
    ): Boolean {
        val window = activity?.window ?: return false
        if (shouldKeepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return true
        }
        return false
    }

    fun releaseWakeLockIfOwned(
        activity: Activity?,
        ownedByViewer: Boolean
    ) {
        if (!ownedByViewer) return
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
