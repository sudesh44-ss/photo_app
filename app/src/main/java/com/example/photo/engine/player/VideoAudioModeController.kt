package com.example.photo.engine.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

data class AudioOnlyTransitionDecision(
    val disableVideoTrack: Boolean,
    val shouldClearVideoSurface: Boolean,
    val shouldStartForegroundService: Boolean,
    val keepScreenOn: Boolean
)

/**
 * Pure policy & non-blocking Media3 track controller for Video <-> Audio-Only transitions:
 * - Toggles `C.TRACK_TYPE_VIDEO` via `TrackSelectionParameters` without ever releasing or
 *   recreating the shared `ExoPlayer`.
 * - Clears the video surface before detaching `PlayerView` so MediaCodec output buffers never
 *   stall or freeze the playback/UI thread.
 */
object VideoAudioModeController {

    fun computeTransitionDecision(
        targetAudioOnly: Boolean,
        isPlaying: Boolean
    ): AudioOnlyTransitionDecision = AudioOnlyTransitionDecision(
        disableVideoTrack = targetAudioOnly,
        shouldClearVideoSurface = targetAudioOnly,
        shouldStartForegroundService = targetAudioOnly,
        keepScreenOn = !targetAudioOnly && isPlaying
    )

    @OptIn(UnstableApi::class)
    fun buildTrackSelectionParameters(
        current: TrackSelectionParameters,
        disableVideoTrack: Boolean
    ): TrackSelectionParameters =
        current.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disableVideoTrack)
            .build()

    @OptIn(UnstableApi::class)
    fun applyAudioOnlyTrackMode(
        player: ExoPlayer,
        audioOnly: Boolean
    ) {
        val currentParams = runCatching { player.trackSelectionParameters }.getOrNull()
        if (currentParams != null) {
            val isAlreadyDisabled = C.TRACK_TYPE_VIDEO in currentParams.disabledTrackTypes
            if (isAlreadyDisabled != audioOnly) {
                player.trackSelectionParameters = buildTrackSelectionParameters(currentParams, audioOnly)
            }
        }
        if (audioOnly) {
            runCatching { player.clearVideoSurface() }
        }
    }
}
