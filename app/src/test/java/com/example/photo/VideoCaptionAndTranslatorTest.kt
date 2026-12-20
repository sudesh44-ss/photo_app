package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.AudioCueExtractor
import com.example.photo.engine.player.CaptionSpeechLanguage
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.SubtitleCueUtils
import com.example.photo.engine.player.SubtitleTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sin

class VideoCaptionAndTranslatorTest {

    @Test
    fun `AudioCueExtractor splits spoken dialogue around natural silence pauses with accurate timestamps`() {
        val sr = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ // 16000
        val totalSamples = sr * 5 // 5 seconds
        val pcm = ShortArray(totalSamples)

        // Utterance 1: 0.4s -> 1.8s
        for (i in (sr * 4 / 10) until (sr * 18 / 10)) {
            pcm[i] = (sin(i * 0.08) * 6000.0).toInt().toShort()
        }
        // Silence gap: 1.8s -> 2.7s (900ms > 280ms pause threshold)
        // Utterance 2: 2.7s -> 4.1s
        for (i in (sr * 27 / 10) until (sr * 41 / 10)) {
            pcm[i] = (sin(i * 0.11) * 6500.0).toInt().toShort()
        }

        val segments = AudioCueExtractor.detectVoiceActivitySegments(
            pcmSamples = pcm,
            sampleRateHz = sr,
            baseOffsetMs = 10_000L
        )

        assertEquals(2, segments.size)
        assertTrue(segments[0].startMs in 10_300L..10_450L)
        assertTrue(segments[0].endMs in 11_750L..11_950L)
        assertTrue(segments[1].startMs in 12_600L..12_750L)
        assertTrue(segments[1].endMs in 14_050L..14_250L)
    }

    @Test
    fun `AudioCueExtractor prioritizes windows near current playback position first`() {
        val windows = AudioCueExtractor.buildPrioritizedChunkWindows(
            totalDurationMs = 45_000L,
            anchorPositionMs = 26_000L
        )
        assertTrue(windows.isNotEmpty())
        val first = windows.first()
        assertTrue("First window should contain anchor 26000ms", 26_000L in first.startMs..first.endMs)
        assertTrue(windows.indexOfFirst { it.startMs == 0L } > 0)
    }

    @Test
    fun `SubtitleCueUtils parses SRT and VTT accurately, applies subtitle delay, and exports locked translated SRT`() {
        val rawVtt = """
            WEBVTT

            1
            00:00:01.000 --> 00:00:03.200
            <i>Namaste dosto</i>

            2
            00:00:04.500 --> 00:00:07.000
            Welcome to Glimpse!
        """.trimIndent()

        val parsed = SubtitleCueUtils.parseSrtOrVttCues(rawVtt)
        assertEquals(2, parsed.size)
        assertEquals("Namaste dosto", parsed[0].originalText)
        assertEquals(1000L, parsed[0].startMs)
        assertEquals(3200L, parsed[0].endMs)

        val translatedCues = listOf(
            parsed[0].copy(translatedText = "こんにちは、友達"),
            parsed[1].copy(translatedText = "Glimpseへようこそ！")
        )

        // Normal lookup without delay
        assertEquals("こんにちは、友達", SubtitleCueUtils.findActiveCueText(translatedCues, positionMs = 2000L, delayMs = 0L, preferTranslated = true))
        assertNull(SubtitleCueUtils.findActiveCueText(translatedCues, positionMs = 3600L, delayMs = 0L, preferTranslated = true))

        // Negative / positive delay nudge (-50ms / +50ms steps)
        assertEquals("Glimpseへようこそ！", SubtitleCueUtils.findActiveCueText(translatedCues, positionMs = 4350L, delayMs = 200L, preferTranslated = true))
        assertEquals("Namaste dosto", SubtitleCueUtils.findActiveCueText(translatedCues, positionMs = 2000L, delayMs = 0L, preferTranslated = false))

        // Exported translated SRT preserves exact dialogue timing
        val exportedSrt = SubtitleCueUtils.serializeToSrt(translatedCues, useTranslated = true)
        assertTrue(exportedSrt.contains("00:00:01,000 --> 00:00:03,200"))
        assertTrue(exportedSrt.contains("こんにちは、友達"))
        assertTrue(exportedSrt.contains("00:00:04,500 --> 00:00:07,000"))
        assertTrue(exportedSrt.contains("Glimpseへようこそ！"))
    }

    @Test
    fun `Offline script detector and ML Kit language catalog cover Japanese, Hindi, Korean, and English`() {
        assertEquals("hi", SubtitleCueUtils.detectSourceLanguageFromText("नमस्ते यह एक परीक्षण है"))
        assertEquals("ja", SubtitleCueUtils.detectSourceLanguageFromText("こんにちは世界"))
        assertEquals("ko", SubtitleCueUtils.detectSourceLanguageFromText("안녕하세요 반갑습니다"))
        assertEquals("en", SubtitleCueUtils.detectSourceLanguageFromText("Hello everyone"))

        assertEquals("hi", SubtitleTranslator.resolveMlKitLanguage("auto", "नमस्ते दुनिया"))
        assertEquals("ja", SubtitleTranslator.resolveMlKitLanguage("ja", ""))

        assertNotNull(SubtitleCueUtils.findLanguageOption("ja"))
        assertNotNull(SubtitleCueUtils.findLanguageOption("hi"))
        assertNotNull(SubtitleCueUtils.findLanguageOption("ko"))
        assertNotNull(SubtitleCueUtils.findLanguageOption("ta"))
        assertTrue(SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.size >= 45)
        assertEquals("en-IN", CaptionSpeechLanguage.ENGLISH.speechLocaleTag)
        assertEquals("hi-IN", CaptionSpeechLanguage.HINDI.speechLocaleTag)

        val cacheFile = SubtitleCueUtils.computeSubtitleCacheFile(File("H:\\tmp"), "vid_123", "trans_hi_to_ja")
        assertTrue(cacheFile.name.endsWith("_trans_hi_to_ja.srt"))
    }

    @Test
    fun `DevelopmentRegistry includes VideoCaptionEngine and ML Kit Translator specs`() {
        assertTrue(DevelopmentRegistry.aiModels.any { it.id == "video_caption_translator" })
        assertTrue(DevelopmentRegistry.extractionPipelines.any { it.id == "video_auto_captions" })
    }
}
