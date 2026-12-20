package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.player.AudioCueExtractor
import com.example.photo.engine.player.SkipSegmentType
import com.example.photo.engine.player.SmartSegmentDetector
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterSource
import com.example.photo.engine.player.VideoSkipSegment
import com.example.photo.ui.screens.player.SkipSegmentPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class SmartSegmentDetectorTest {

    @Test
    fun `detectFromChapters maps Intro, Music, and Outro chapters accurately`() {
        val chapters = listOf(
            VideoChapter(0, "Opening Recap & Intro", 0L, 65_000L, VideoChapterSource.EMBEDDED),
            VideoChapter(1, "Episode Dialogue", 65_000L, 180_000L, VideoChapterSource.EMBEDDED),
            VideoChapter(2, "BGM Musical Interlude", 180_000L, 210_000L, VideoChapterSource.AI_GENERATED),
            VideoChapter(3, "End Credits & Outro", 240_000L, 300_000L, VideoChapterSource.EMBEDDED)
        )

        val segments = SmartSegmentDetector.detectFromChapters(chapters, totalDurationMs = 300_000L)
        assertEquals(3, segments.size)
        assertEquals(SkipSegmentType.INTRO, segments[0].type)
        assertEquals(0L, segments[0].startMs)
        assertEquals(65_000L, segments[0].endMs)

        assertEquals(SkipSegmentType.MUSIC, segments[1].type)
        assertEquals(180_000L, segments[1].startMs)

        assertEquals(SkipSegmentType.OUTRO, segments[2].type)
        assertEquals(240_000L, segments[2].startMs)
        assertEquals(300_000L, segments[2].endMs)
    }

    @Test
    fun `analyzePcmWindowForSegments separates continuous music intro and outro from bursty dialogue`() {
        val sr = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ
        val totalSec = 70
        val pcm = ShortArray(sr * totalSec)

        // 0..15s: sustained continuous harmonic music intro (amplitude ~6000)
        for (i in 0 until sr * 15) {
            val s = sin(2.0 * Math.PI * 220.0 * i / sr) * 6000.0
            pcm[i] = s.toInt().toShort()
        }
        // 15..55s: bursty speech-like syllables (300ms active bursts + 400ms pauses -> drops below flatness threshold)
        for (sec in 15 until 55) {
            val base = sec * sr
            for (k in 0 until (sr * 3 / 10)) {
                pcm[base + k] = (sin(2.0 * Math.PI * 160.0 * k / sr) * 8000.0).toInt().toShort()
            }
        }
        // 55..70s: sustained outro music (~5500)
        for (i in sr * 55 until sr * 70) {
            val s = sin(2.0 * Math.PI * 196.0 * i / sr) * 5500.0
            pcm[i] = s.toInt().toShort()
        }

        val segments = SmartSegmentDetector.analyzePcmWindowForSegments(
            pcm = pcm,
            sampleRateHz = sr,
            windowStartMs = 0L,
            totalVideoDurationMs = 70_000L
        )

        val intro = segments.firstOrNull { it.type == SkipSegmentType.INTRO }
        val outro = segments.firstOrNull { it.type == SkipSegmentType.OUTRO }
        assertNotNull(intro)
        assertNotNull(outro)
        assertTrue(intro!!.endMs in 13_000L..16_500L)
        assertTrue(outro!!.startMs in 53_500L..57_000L)
    }

    @Test
    fun `series theme matcher detects identical opening sequence across same-folder episodes`() {
        val sr = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ
        val ep1 = ShortArray(sr * 30)
        val ep2 = ShortArray(sr * 30)

        // Both episodes share identical 12-second theme from 4s..16s, distinct dialogue afterward
        for (i in sr * 4 until sr * 16) {
            val theme = (sin(2.0 * Math.PI * 330.0 * i / sr) * 7000.0).toInt().toShort()
            ep1[i] = theme
            ep2[i] = theme
        }
        for (i in sr * 17 until sr * 30) {
            ep1[i] = if ((i / 2000) % 2 == 0) 6000 else 0
            ep2[i] = if ((i / 3500) % 2 == 1) 4000 else 0
        }

        val fp1 = SmartSegmentDetector.computeNormalizedEnergyFingerprint(ep1, sr)
        val fp2 = SmartSegmentDetector.computeNormalizedEnergyFingerprint(ep2, sr)
        val matched = SmartSegmentDetector.findMatchingThemeWindow(fp1, fp2)

        assertNotNull(matched)
        assertEquals(SkipSegmentType.INTRO, matched!!.type)
        assertEquals("SERIES_THEME_MATCH", matched.source)
        assertTrue(matched.endMs - matched.startMs >= 10_000L)
    }

    @Test
    fun `SkipSegmentPolicy enforces default-off AutoSkip and skips only Intro and Outro once`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        assertFalse(prefs.autoSkipIntroOutro.value)
        prefs.setAutoSkipIntroOutro(true)
        assertTrue(prefs.autoSkipIntroOutro.value)

        val intro = VideoSkipSegment(SkipSegmentType.INTRO, 0L, 45_000L)
        val music = VideoSkipSegment(SkipSegmentType.MUSIC, 90_000L, 120_000L)
        val outro = VideoSkipSegment(SkipSegmentType.OUTRO, 300_000L, 350_000L)

        assertFalse(SkipSegmentPolicy.shouldAutoSkip(intro, false, emptySet()))
        assertTrue(SkipSegmentPolicy.shouldAutoSkip(intro, true, emptySet()))
        assertFalse(SkipSegmentPolicy.shouldAutoSkip(intro, true, setOf(SkipSegmentPolicy.segmentUniqueKey(intro))))
        assertFalse(SkipSegmentPolicy.shouldAutoSkip(music, true, emptySet()))
        assertTrue(SkipSegmentPolicy.shouldAutoSkip(outro, true, emptySet()))
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 43)
    }
}
