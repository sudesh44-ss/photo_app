package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterMath
import com.example.photo.engine.player.VideoChapterRepository
import com.example.photo.engine.player.VideoChapterSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VideoChapterParserAndAutoGeneratorTest {

    @Test
    fun `MP4 chpl Nero atom parser decodes embedded chapters cleanly`() {
        val titles = listOf("Intro & Recap", "Key Architecture", "Final Summary")
        val startsMs = listOf(0L, 135_000L, 2_534_000L) // 0:00, 2:15, 42:14
        val baos = ByteArrayOutputStream()
        // version=1, flags=0, reserved=0, count=3
        baos.write(byteArrayOf(1, 0, 0, 0, 0))
        baos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(titles.size).array())
        titles.forEachIndexed { idx, title ->
            val ts100Ns = startsMs[idx] * 10_000L
            baos.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(ts100Ns).array())
            val utf8 = title.toByteArray(Charsets.UTF_8)
            baos.write(utf8.size)
            baos.write(utf8)
        }

        val chapters = VideoChapterRepository.parseMp4ChplPayload(baos.toByteArray(), durationMs = 3_923_000L)
        assertEquals(3, chapters.size)
        assertEquals("Intro & Recap", chapters[0].title)
        assertEquals(0L, chapters[0].startMs)
        assertEquals(135_000L, chapters[0].endMs)
        assertEquals("Key Architecture", chapters[1].title)
        assertEquals(135_000L, chapters[1].startMs)
        assertEquals("42:14", VideoChapterMath.formatChapterTimestamp(chapters[2].startMs))
        assertEquals("1:05:23", VideoChapterMath.formatChapterTimestamp(3_923_000L))
    }

    @Test
    fun `Matroska EBML Chapters parser extracts ChapterAtom timestamps and ChapString titles`() {
        fun buildAtom(startMs: Long, title: String): ByteArray {
            val timeNs = startMs * 1_000_000L
            val tsPayload = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(timeNs).array()
            val timeElem = byteArrayOf(0x91.toByte(), (0x80 or 8).toByte()) + tsPayload

            val titleBytes = title.toByteArray(Charsets.UTF_8)
            val chapStrElem = byteArrayOf(0x85.toByte(), (0x80 or titleBytes.size).toByte()) + titleBytes
            val displayElem = byteArrayOf(0x80.toByte(), (0x80 or chapStrElem.size).toByte()) + chapStrElem

            val atomBody = timeElem + displayElem
            return byteArrayOf(0xB6.toByte(), (0x80 or atomBody.size).toByte()) + atomBody
        }

        val atoms = buildAtom(0L, "Opening") + buildAtom(60_000L, "Panchayat Scene")
        val editionElem = byteArrayOf(0x45, 0xB9.toByte(), (0x80 or atoms.size).toByte()) + atoms

        val parsed = VideoChapterRepository.parseMatroskaChaptersBytes(editionElem, durationMs = 240_000L)
        assertEquals(2, parsed.size)
        assertEquals("Opening", parsed[0].title)
        assertEquals(0L, parsed[0].startMs)
        assertEquals("Panchayat Scene", parsed[1].title)
        assertEquals(60_000L, parsed[1].startMs)
        assertEquals(240_000L, parsed[1].endMs)
    }

    @Test
    fun `VideoChapterMath active chapter lookup and AI auto-chapter generator work accurately`() {
        assertFalse(VideoChapterRepository.canGenerateAutoChapters(120_000L))
        assertTrue(VideoChapterRepository.canGenerateAutoChapters(180_000L))

        val cues = listOf(
            SubtitleCue(1, 1_000L, 6_000L, "Welcome to this Kotlin compose tutorial"),
            SubtitleCue(2, 42_000L, 48_000L, "Now let us build custom layouts"),
            SubtitleCue(3, 95_000L, 102_000L, "Handling smooth state animations"),
            SubtitleCue(4, 150_000L, 160_000L, "Wrapping up performance tips")
        )
        val scenes = listOf(42_000L, 96_000L, 152_000L)

        val autoChapters = VideoChapterRepository.buildAutoChaptersFromSignals(
            durationMs = 240_000L,
            transcriptCues = cues,
            sceneTimestampsMs = scenes
        )
        assertTrue("Expected at least 4 AI auto chapters, got ${autoChapters.size}", autoChapters.size >= 4)
        assertEquals(VideoChapterSource.AI_GENERATED, autoChapters[0].source)
        assertTrue(autoChapters[0].title.contains("Welcome", ignoreCase = true))

        val manual = listOf(
            VideoChapter(0, "Start", 0L, 30_000L),
            VideoChapter(1, "Middle", 30_000L, 90_000L),
            VideoChapter(2, "End", 90_000L, 120_000L)
        )
        assertEquals(0, VideoChapterMath.findActiveChapterIndex(manual, 15_000L))
        assertEquals(1, VideoChapterMath.findActiveChapterIndex(manual, 30_000L))
        assertEquals(2, VideoChapterMath.findActiveChapterIndex(manual, 119_000L))

        assertNotNull(
            DevelopmentRegistry.recentAdditions.firstOrNull {
                it.title.contains("Video Chapters", ignoreCase = true)
            }
        )
    }
}
