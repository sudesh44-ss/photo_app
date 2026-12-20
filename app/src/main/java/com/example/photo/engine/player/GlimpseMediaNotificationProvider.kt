package com.example.photo.engine.player

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.example.photo.R
import com.google.common.collect.ImmutableList

/**
 * Pure unit-testable policy for Music Mode background session metadata & transport routing.
 */
object GlimpseAudioSessionPolicy {

    const val ACTION_STOP_MUSIC_MODE = "com.example.photo.action.STOP_MUSIC_MODE"
    const val ACTION_TOGGLE_LIKE = "com.example.photo.action.TOGGLE_LIKE"
    const val DEFAULT_MUSIC_MODE_ARTIST = "Glimpse Music Mode"

    fun resolveArtistSubtitle(bucketName: String?, isMusicMode: Boolean): String {
        val clean = bucketName?.trim().orEmpty()
        return when {
            clean.isNotBlank() && isMusicMode -> "$clean • $DEFAULT_MUSIC_MODE_ARTIST"
            clean.isNotBlank() -> clean
            isMusicMode -> DEFAULT_MUSIC_MODE_ARTIST
            else -> "Glimpse Media"
        }
    }

    fun shouldKeepBackgroundAudioService(
        isMusicModeActive: Boolean,
        isAudioOnlyMode: Boolean,
        hasActiveMedia: Boolean
    ): Boolean = hasActiveMedia && (isMusicModeActive || isAudioOnlyMode)

    fun shouldKeepServiceOnTaskRemoved(
        isMusicModeActive: Boolean,
        isAudioOnlyMode: Boolean,
        isPlaying: Boolean
    ): Boolean = (isMusicModeActive || isAudioOnlyMode) && isPlaying

    fun needsNotificationRuntimePermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        return sdkInt >= Build.VERSION_CODES.TIRAMISU
    }
}

/**
 * Lightweight 2-way synchronization bridge connecting Media3 [GlimpsePlaybackService]
 * system notification / lockscreen / Bluetooth controls back to the active in-app
 * [YtVideoPlaybackController] queue and Floating Music Orb.
 */
internal object GlimpsePlaybackTransportBridge {
    @Volatile
    var ownerToken: Any? = null

    @Volatile
    var hasQueueNavigation: (() -> Boolean)? = null

    @Volatile
    var onSkipPrevious: (() -> Boolean)? = null

    @Volatile
    var onSkipNext: (() -> Boolean)? = null

    @Volatile
    var onStopMusicMode: (() -> Unit)? = null

    @Volatile
    var onOpenActiveSession: (() -> Boolean)? = null

    fun bind(
        owner: Any,
        hasQueueNavigation: () -> Boolean,
        onSkipPrevious: () -> Boolean,
        onSkipNext: () -> Boolean,
        onStopMusicMode: () -> Unit,
        onOpenActiveSession: () -> Boolean
    ) {
        this.ownerToken = owner
        this.hasQueueNavigation = hasQueueNavigation
        this.onSkipPrevious = onSkipPrevious
        this.onSkipNext = onSkipNext
        this.onStopMusicMode = onStopMusicMode
        this.onOpenActiveSession = onOpenActiveSession
    }

    fun unbindIfOwnedBy(owner: Any) {
        if (ownerToken === owner) {
            ownerToken = null
            hasQueueNavigation = null
            onSkipPrevious = null
            onSkipNext = null
            onStopMusicMode = null
            onOpenActiveSession = null
        }
    }
}

/**
 * Media3 `MediaNotification.Provider` customizing Glimpse's `MediaStyle` card (`103366.jpg`)
 * with high-contrast metadata, compact transport controls (`Previous`, `Play/Pause`, `Next`),
 * and a `Close / Stop` custom action synchronized 2-way with Music Mode & Floating Orb.
 */
@OptIn(UnstableApi::class)
class GlimpseMediaNotificationProvider(
    context: Context,
    channelId: String,
    notificationId: Int
) : DefaultMediaNotificationProvider(
    context.applicationContext,
    NotificationIdProvider { notificationId },
    channelId,
    DEFAULT_CHANNEL_NAME_RESOURCE_ID
) {

    init {
        setSmallIcon(R.drawable.ic_scan_notification)
    }

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        customLayout: ImmutableList<CommandButton>,
        showPauseButton: Boolean
    ): ImmutableList<CommandButton> {
        val baseButtons = super.getMediaButtons(session, playerCommands, customLayout, showPauseButton)
        val hasStopButton = baseButtons.any {
            it.sessionCommand?.customAction == GlimpseAudioSessionPolicy.ACTION_STOP_MUSIC_MODE
        }
        if (hasStopButton) return baseButtons

        return ImmutableList.builder<CommandButton>()
            .addAll(baseButtons)
            .add(buildStopMusicCommandButton())
            .build()
    }

    override fun getNotificationContentTitle(metadata: MediaMetadata): CharSequence? {
        return metadata.title?.takeIf { it.isNotBlank() } ?: super.getNotificationContentTitle(metadata)
    }

    override fun getNotificationContentText(metadata: MediaMetadata): CharSequence? {
        return metadata.artist?.takeIf { it.isNotBlank() } ?: GlimpseAudioSessionPolicy.DEFAULT_MUSIC_MODE_ARTIST
    }

    companion object {
        fun buildStopMusicCommandButton(): CommandButton {
            return CommandButton.Builder(CommandButton.ICON_STOP)
                .setSessionCommand(SessionCommand(GlimpseAudioSessionPolicy.ACTION_STOP_MUSIC_MODE, Bundle.EMPTY))
                .setDisplayName("Stop Music")
                .setSlots(CommandButton.SLOT_OVERFLOW, CommandButton.SLOT_FORWARD_SECONDARY)
                .setEnabled(true)
                .build()
        }

        fun buildToggleLikeCommandButton(isLiked: Boolean): CommandButton {
            val iconType = if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
            return CommandButton.Builder(iconType)
                .setSessionCommand(SessionCommand(GlimpseAudioSessionPolicy.ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .setDisplayName(if (isLiked) "Unlike" else "Like")
                .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .setEnabled(true)
                .build()
        }
    }
}
