package com.example.photo

import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.VideoAudioModeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAudioModeAndLandscapeHudTest {

    @Test
    fun `computeTransitionDecision disables video track clears surface and starts FGS in Audio Mode`() {
        val enterAudio = VideoAudioModeController.computeTransitionDecision(
            targetAudioOnly = true,
            isPlaying = true
        )
        assertTrue(enterAudio.disableVideoTrack)
        assertTrue(enterAudio.shouldClearVideoSurface)
        assertTrue(enterAudio.shouldStartForegroundService)
        assertFalse(enterAudio.keepScreenOn)

        val backToVideo = VideoAudioModeController.computeTransitionDecision(
            targetAudioOnly = false,
            isPlaying = true
        )
        assertFalse(backToVideo.disableVideoTrack)
        assertFalse(backToVideo.shouldClearVideoSurface)
        assertFalse(backToVideo.shouldStartForegroundService)
        assertTrue(backToVideo.keepScreenOn)
    }

    @Test
    fun `buildTrackSelectionParameters toggles TRACK_TYPE_VIDEO without touching audio track selection`() {
        val base = TrackSelectionParameters.Builder().build()
        val audioOnlyParams = VideoAudioModeController.buildTrackSelectionParameters(
            current = base,
            disableVideoTrack = true
        )
        assertTrue(C.TRACK_TYPE_VIDEO in audioOnlyParams.disabledTrackTypes)
        assertFalse(C.TRACK_TYPE_AUDIO in audioOnlyParams.disabledTrackTypes)

        val restoredParams = VideoAudioModeController.buildTrackSelectionParameters(
            current = audioOnlyParams,
            disableVideoTrack = false
        )
        assertFalse(C.TRACK_TYPE_VIDEO in restoredParams.disabledTrackTypes)
        assertFalse(C.TRACK_TYPE_AUDIO in restoredParams.disabledTrackTypes)
    }

    @Test
    fun `developmentRegistry registers v8_4_0 Audio-Only fix and compact Landscape HUD`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.4.0" }
        assertEquals("Audio-Only Mode Deadlock Fix & Compact Landscape Bottom HUD", entry?.title)
        assertTrue(entry?.summary?.contains("VideoAudioModeController") == true)
    }
}
