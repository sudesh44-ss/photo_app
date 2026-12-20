package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.player.CinematicIdlePausePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CinematicIdlePauseTest {

    @Test
    fun `stripVideoExtension removes known video containers cleanly`() {
        assertEquals("Vacation Sunset", CinematicIdlePausePolicy.stripVideoExtension("Vacation Sunset.mp4"))
        assertEquals("Lecture_02.part1", CinematicIdlePausePolicy.stripVideoExtension("Lecture_02.part1.mkv"))
        assertEquals("CustomClip", CinematicIdlePausePolicy.stripVideoExtension("CustomClip.webm"))
        assertEquals("Untitled Video", CinematicIdlePausePolicy.stripVideoExtension("   "))
    }

    @Test
    fun `buildSubtitleLine and buildTechBadgesLine format clean metadata rows`() {
        val sub = CinematicIdlePausePolicy.buildSubtitleLine(
            folderName = "Camera",
            dateAdded = 1_765_000_000L,
            activeChapterTitle = "Chapter 2: Introduction"
        )
        assertEquals("Camera · Chapter 2: Introduction", sub)

        val specs = CinematicIdlePausePolicy.buildTechBadgesLine(
            resolutionLabel = "1080p",
            frameRate = 60f,
            durationMs = 12 * 60_000L,
            codecLabel = "HEVC",
            sizeBytes = 245L * 1024L * 1024L
        )
        assertTrue(specs.contains("1080p"))
        assertTrue(specs.contains("60 FPS"))
        assertTrue(specs.contains("12 min"))
        assertTrue(specs.contains("HEVC"))
        assertTrue(specs.contains("245.0 MB"))
    }

    @Test
    fun `shouldDisplayOverlay enforces paused idle state and suppresses during active playback or modals`() {
        assertEquals(2_000L, CinematicIdlePausePolicy.IDLE_PAUSE_DELAY_MS)
        assertEquals(10_000L, CinematicIdlePausePolicy.INTRO_METADATA_DURATION_MS)
        assertEquals(500, CinematicIdlePausePolicy.INTRO_EXIT_FADE_MS)
        assertTrue(
            CinematicIdlePausePolicy.shouldDisplayOverlay(
                isPlaying = false,
                isIdleTimerElapsed = true,
                isScrubbing = false,
                hasActiveSheet = false,
                isLocked = false,
                isInPip = false,
                isAudioOnlyMode = false,
                showMoreVideosOverlay = false
            )
        )
        assertFalse(
            CinematicIdlePausePolicy.shouldDisplayOverlay(
                isPlaying = true,
                isIdleTimerElapsed = true,
                isScrubbing = false,
                hasActiveSheet = false,
                isLocked = false,
                isInPip = false,
                isAudioOnlyMode = false,
                showMoreVideosOverlay = false
            )
        )
        assertFalse(
            CinematicIdlePausePolicy.shouldDisplayOverlay(
                isPlaying = false,
                isIdleTimerElapsed = true,
                isScrubbing = true,
                hasActiveSheet = false,
                isLocked = false,
                isInPip = false,
                isAudioOnlyMode = false,
                showMoreVideosOverlay = false
            )
        )
        assertNull(
            CinematicIdlePausePolicy.resolveContextSummary(
                privateNote = null,
                digestSummary = null,
                activeChapterTitle = null,
                folderName = null,
                dateAdded = 0L
            )
        )
    }

    @Test
    fun `developmentRegistry includes v8_5_0 Cinematic Idle Pause entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.5.0" }
        assertEquals("Cinematic 2-Second Idle Pause Screen, TMDB 16/Day ClearLogo Cache & Local Metadata", entry?.title)
        assertTrue(entry?.summary?.contains("CinematicIdlePauseOverlay") == true)
    }
}
