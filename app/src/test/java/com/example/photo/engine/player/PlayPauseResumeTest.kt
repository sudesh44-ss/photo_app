package com.example.photo.engine.player

import androidx.media3.common.Player
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayPauseResumeTest {

    @Test
    fun `paused READY state resumes directly with playWhenReady`() {
        val d = UniversalPlayerFactory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = false,
            playbackState = Player.STATE_READY
        )
        assertTrue(d.shouldPlay)
        assertFalse(d.shouldSeekToStart)
        assertFalse(d.shouldPrepare)
    }

    @Test
    fun `paused IDLE state prepares before resuming`() {
        val d = UniversalPlayerFactory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = false,
            playbackState = Player.STATE_IDLE
        )
        assertTrue(d.shouldPlay)
        assertFalse(d.shouldSeekToStart)
        assertTrue(d.shouldPrepare)
    }

    @Test
    fun `STATE_ENDED replays from start even if playWhenReady remained true`() {
        val d = UniversalPlayerFactory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = true,
            playbackState = Player.STATE_ENDED
        )
        assertTrue(d.shouldPlay)
        assertTrue(d.shouldSeekToStart)
        assertFalse(d.shouldPrepare)
    }

    @Test
    fun `actively playing or buffering with playWhenReady pauses reliably`() {
        val dPlaying = UniversalPlayerFactory.computePlayPauseDecision(
            isPlaying = true,
            playWhenReady = true,
            playbackState = Player.STATE_READY
        )
        assertFalse(dPlaying.shouldPlay)

        val dBuffering = UniversalPlayerFactory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = true,
            playbackState = Player.STATE_BUFFERING
        )
        assertFalse(dBuffering.shouldPlay)
    }

    @Test
    fun `development registry documents v8_52_0 fullscreen play pause resume fix`() {
        assertEquals(
            1,
            DevelopmentRegistry.recentAdditions.count { it.version == "v8.52.0" }
        )
    }
}
