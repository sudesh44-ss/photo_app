package com.example.photo.engine.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.compose.runtime.compositionLocalOf
import com.example.photo.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Provides reactive Activity Picture-in-Picture state cleanly to any composable inside `MainActivity`.
 */
val LocalIsInPictureInPictureMode = compositionLocalOf { false }

/**
 * Coordinates Android Picture-in-Picture preset aspect clamping (`4:3..16:9` landscape/square,
 * `9:16..3:4` portrait), exact fitted `sourceRectHint` computation, seamless API 31+ auto-enter,
 * and native `Previous` / `Play-Pause` / `Next` [RemoteAction] controls.
 */
object PipController {

    const val MIN_LEGAL_PIP_ASPECT = 100f / 239f
    const val MAX_LEGAL_PIP_ASPECT = 239f / 100f

    const val ACTION_PIP_PREVIOUS = "com.glimpse.app.PIP_PREVIOUS"
    const val ACTION_PIP_PLAY_PAUSE = "com.glimpse.app.PIP_PLAY_PAUSE"
    const val ACTION_PIP_NEXT = "com.glimpse.app.PIP_NEXT"

    /**
     * Enables Android Automatic PiP (API 31+ `setAutoEnterEnabled` and pre-S `onUserLeaveHint`)
     * strictly when an active video is playing and Music Mode / Screen Lock are OFF.
     */
    fun shouldEnableAutoPip(
        isPlaying: Boolean,
        isMusicModeActive: Boolean,
        isLocked: Boolean = false,
        hasActiveVideo: Boolean = true
    ): Boolean = hasActiveVideo && isPlaying && !isMusicModeActive && !isLocked

    /**
     * Returns true when PiP exits back to STOPPED/CREATED lifecycle state (user tapped `×` Close
     * or swiped away PiP rather than tapping Expand to resume the foreground Activity).
     */
    fun shouldPauseOnPipExit(
        wasInPip: Boolean,
        nowInPip: Boolean,
        isLifecycleStoppedOrCreated: Boolean,
        isMusicModeActive: Boolean,
        isChangingConfigurations: Boolean = false
    ): Boolean = wasInPip && !nowInPip && isLifecycleStoppedOrCreated && !isMusicModeActive && !isChangingConfigurations

    fun resolvePipCommandFromIntent(intent: Intent?): Int {
        if (intent == null) return 0
        return when (intent.action) {
            ACTION_PIP_PREVIOUS -> UniversalPlayerFactory.PIP_CMD_PREVIOUS
            ACTION_PIP_PLAY_PAUSE -> UniversalPlayerFactory.PIP_CMD_PLAY_PAUSE
            ACTION_PIP_NEXT -> UniversalPlayerFactory.PIP_CMD_NEXT
            UniversalPlayerFactory.ACTION_PIP_CONTROL ->
                intent.getIntExtra(UniversalPlayerFactory.EXTRA_PIP_COMMAND, 0)
            else -> 0
        }
    }

    /**
     * Resolves display-oriented pixel dimensions, accounting for track rotation (90/270 deg)
     * and non-square pixel aspect ratio.
     */
    fun resolveOrientedVideoDimensions(
        rawWidth: Int,
        rawHeight: Int,
        unappliedRotationDegrees: Int = 0,
        pixelWidthHeightRatio: Float = 1f
    ): Pair<Int, Int> {
        if (rawWidth <= 0 || rawHeight <= 0) return 0 to 0
        val normalizedRot = ((unappliedRotationDegrees % 360) + 360) % 360
        val rotated = normalizedRot == 90 || normalizedRot == 270
        val ratio = if (pixelWidthHeightRatio > 0.05f && pixelWidthHeightRatio < 20f) pixelWidthHeightRatio else 1f
        val parAdjustedW = (rawWidth * ratio).roundToInt().coerceAtLeast(1)
        return if (rotated) rawHeight to parAdjustedW else parAdjustedW to rawHeight
    }

    /**
     * Clamps any source video resolution to compact, Android-legal PiP preset aspect ratios:
     * - Unknown / zero dimensions -> `16:9`
     * - Landscape / Square (`width >= height`) -> clamped within `[4:3 .. 16:9]`
     * - Portrait (`height > width`) -> clamped within `[9:16 .. 3:4]`
     */
    fun computeClampedPipAspectRatio(
        videoWidth: Int,
        videoHeight: Int
    ): Pair<Int, Int> = UniversalPlayerFactory.resolveClampedPipAspectRatio(videoWidth, videoHeight)

    /**
     * Returns a [Rational] matching the video's true oriented proportions (including 1:1 square,
     * 9:16 portrait, 16:9 landscape, 4:3, 4:5), clamped only to Android's legal PiP aspect range
     * (`100:239` to `239:100`). Falls back to `16:9` when dimensions are unknown.
     */
    fun resolveLegalPipRational(
        videoWidth: Int,
        videoHeight: Int
    ): Rational {
        if (videoWidth <= 0 || videoHeight <= 0) return Rational(16, 9)
        val aspect = videoWidth.toFloat() / videoHeight.toFloat()
        return when {
            aspect < MIN_LEGAL_PIP_ASPECT -> Rational(100, 239)
            aspect > MAX_LEGAL_PIP_ASPECT -> Rational(239, 100)
            else -> Rational(videoWidth, videoHeight)
        }
    }

    /**
     * Computes the tight rendered video viewport `[left, top, right, bottom]` inside a full-bleed
     * player container so `setSourceRectHint` excludes black letterbox/pillarbox margins.
     */
    fun computeFittedVideoBounds(
        containerLeft: Int,
        containerTop: Int,
        containerRight: Int,
        containerBottom: Int,
        videoWidth: Int,
        videoHeight: Int
    ): IntArray {
        val cw = (containerRight - containerLeft).coerceAtLeast(0)
        val ch = (containerBottom - containerTop).coerceAtLeast(0)
        if (cw <= 0 || ch <= 0) return intArrayOf(containerLeft, containerTop, containerRight, containerBottom)
        if (videoWidth <= 0 || videoHeight <= 0) {
            return intArrayOf(containerLeft, containerTop, containerRight, containerBottom)
        }

        val containerAspect = cw.toFloat() / ch.toFloat()
        val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
        return if (abs(containerAspect - videoAspect) < 0.01f) {
            intArrayOf(containerLeft, containerTop, containerRight, containerBottom)
        } else if (videoAspect > containerAspect) {
            // Letterboxed top & bottom
            val fittedH = (cw / videoAspect).roundToInt().coerceIn(1, ch)
            val top = containerTop + ((ch - fittedH) / 2)
            intArrayOf(containerLeft, top, containerRight, top + fittedH)
        } else {
            // Pillarboxed left & right
            val fittedW = (ch * videoAspect).roundToInt().coerceIn(1, cw)
            val left = containerLeft + ((cw - fittedW) / 2)
            intArrayOf(left, containerTop, left + fittedW, containerBottom)
        }
    }

    fun computeFittedVideoSourceRectHint(
        containerLeft: Int,
        containerTop: Int,
        containerRight: Int,
        containerBottom: Int,
        videoWidth: Int,
        videoHeight: Int
    ): Rect? {
        val bounds = computeFittedVideoBounds(
            containerLeft = containerLeft,
            containerTop = containerTop,
            containerRight = containerRight,
            containerBottom = containerBottom,
            videoWidth = videoWidth,
            videoHeight = videoHeight
        )
        val rect = Rect(bounds[0], bounds[1], bounds[2], bounds[3])
        return if (rect.isEmpty) null else rect
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        context: Context,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean,
        sourceRectHint: Rect? = null,
        autoEnterEnabled: Boolean = false
    ): PictureInPictureParams {
        // Dynamically match the source video's true oriented aspect ratio (portrait 9:16, landscape 16:9,
        // square 1:1, etc.), clamped strictly to Android's legal PiP bounds [100:239 .. 239:100].
        // RESIZE_MODE_FIT stays locked inside PiP so proportions are always preserved with minimal/zero bars.
        val ratio = resolveLegalPipRational(videoWidth, videoHeight)

        fun remoteAction(actionString: String, requestCode: Int, cmd: Int, iconRes: Int, title: String): RemoteAction {
            val intent = Intent(actionString)
                .setPackage(context.packageName)
                .putExtra(UniversalPlayerFactory.EXTRA_PIP_COMMAND, cmd)
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return RemoteAction(
                Icon.createWithResource(context, iconRes),
                title,
                title,
                pi
            )
        }

        val actions = listOf(
            remoteAction(
                ACTION_PIP_PREVIOUS,
                101,
                UniversalPlayerFactory.PIP_CMD_PREVIOUS,
                R.drawable.ic_pip_prev,
                "Previous"
            ),
            remoteAction(
                ACTION_PIP_PLAY_PAUSE,
                102,
                UniversalPlayerFactory.PIP_CMD_PLAY_PAUSE,
                if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                if (isPlaying) "Pause" else "Play"
            ),
            remoteAction(
                ACTION_PIP_NEXT,
                103,
                UniversalPlayerFactory.PIP_CMD_NEXT,
                R.drawable.ic_pip_next,
                "Next"
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)
        // Omit setSourceRectHint and setExpandedAspectRatio on Android 12–15:
        // On vivo Funtouch OS (Android 15), a stale/tiny sourceRectHint or an
        // expandedAspectRatio equal to aspectRatio glitches initial PiP size and
        // breaks SystemUI's native double-tap compact <-> expanded toggle.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }
        android.util.Log.i(
            "GlimpsePip",
            "buildPipParams video=${videoWidth}x${videoHeight} ratio=${ratio.numerator}:${ratio.denominator} " +
                "autoEnter=$autoEnterEnabled isPlaying=$isPlaying sourceRect=null"
        )
        return builder.build()
    }
}
