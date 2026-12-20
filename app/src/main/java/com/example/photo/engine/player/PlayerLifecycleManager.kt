package com.example.photo.engine.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import androidx.core.content.ContextCompat
import com.example.photo.R

/**
 * Coordinates PiP `RemoteAction` commands (including `±10s` skip alongside Play/Pause),
 * Background Audio lifecycle notifications, and instant `ACTION_AUDIO_BECOMING_NOISY`
 * earbud/Bluetooth disconnect auto-pause.
 */
object PlayerLifecycleManager {

    const val PIP_CMD_SKIP_BACK_10S: Int = 101
    const val PIP_CMD_SKIP_FORWARD_10S: Int = 102
    const val PIP_SKIP_INTERVAL_MS: Long = 10_000L

    fun computeSkipPositionMs(currentMs: Long, deltaMs: Long, totalDurationMs: Long): Long {
        val raw = currentMs + deltaMs
        return if (totalDurationMs > 0L) raw.coerceIn(0L, totalDurationMs) else raw.coerceAtLeast(0L)
    }

    fun buildPipParamsWithTenSecondSkip(
        context: Context,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean,
        sourceRectHint: Rect?,
        autoEnterEnabled: Boolean
    ): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null

        val (ratioW, ratioH) = PipController.computeClampedPipAspectRatio(videoWidth, videoHeight)
        val aspectRatio = Rational(ratioW, ratioH)

        val actions = arrayListOf(
            createPipAction(
                context = context,
                command = PIP_CMD_SKIP_BACK_10S,
                requestCode = 6101,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Back 10s"
            ),
            createPipAction(
                context = context,
                command = UniversalPlayerFactory.PIP_CMD_PLAY_PAUSE,
                requestCode = 6102,
                iconRes = if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                title = if (isPlaying) "Pause" else "Play"
            ),
            createPipAction(
                context = context,
                command = PIP_CMD_SKIP_FORWARD_10S,
                requestCode = 6103,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Forward 10s"
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(actions)
        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun createPipAction(
        context: Context,
        command: Int,
        requestCode: Int,
        iconRes: Int,
        title: String
    ): RemoteAction {
        val intent = Intent(UniversalPlayerFactory.ACTION_PIP_CONTROL)
            .setPackage(context.packageName)
            .putExtra(UniversalPlayerFactory.EXTRA_PIP_COMMAND, command)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        return RemoteAction(
            Icon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent
        )
    }

    /**
     * Registers `AudioManager.ACTION_AUDIO_BECOMING_NOISY` so unplugging wired earphones or
     * disconnecting a Bluetooth neckband/earbuds pauses active playback immediately.
     */
    fun registerNoisyAudioReceiver(
        context: Context,
        onBecomingNoisy: () -> Unit
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    onBecomingNoisy()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        return receiver
    }
}
