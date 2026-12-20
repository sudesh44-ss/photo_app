package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.DubCue
import com.example.photo.engine.player.DubVoiceGender
import com.example.photo.engine.player.DubVoiceSynthesizer
import com.example.photo.engine.player.DubbedAudioMixer
import com.example.photo.engine.player.LiveAudioDubbingEngine
import com.example.photo.engine.player.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LiveAudioDubbingEngineTest {

    @Test
    fun `DubVoiceSynthesizer fits TTS duration cleanly into dialogue slot up to 1_35x`() {
        // Fits comfortably: 1.0x
        assertEquals(1.0f, DubVoiceSynthesizer.computeFittedPlaybackSpeed(ttsDurationMs = 1500L, slotDurationMs = 2000L), 0.001f)
        // Slightly longer: compressed proportionally within 1.05x..1.35x
        assertEquals(1.20f, DubVoiceSynthesizer.computeFittedPlaybackSpeed(ttsDurationMs = 2400L, slotDurationMs = 2000L), 0.001f)
        // Much longer: capped cleanly at 1.35x pitch-preserving limit
        assertEquals(1.35f, DubVoiceSynthesizer.computeFittedPlaybackSpeed(ttsDurationMs = 4500L, slotDurationMs = 2000L), 0.001f)
        // Ultra-short slot clamped to minimum 450ms
        assertEquals(1.35f, DubVoiceSynthesizer.computeFittedPlaybackSpeed(ttsDurationMs = 1000L, slotDurationMs = 100L), 0.001f)
    }

    @Test
    fun `DubVoiceSynthesizer accurately parses RIFF WAV duration header`() {
        // 16kHz, 16-bit mono = 32,000 bytes/sec -> 64,000 data bytes = 2000ms
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(64_036)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(16_000) // sampleRate
            putInt(32_000) // byteRate
            putShort(2) // blockAlign
            putShort(16) // bitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(64_000)
        }.array()

        assertEquals(2000L, DubVoiceSynthesizer.parseWavHeaderDurationMs(header, totalFileLength = 64_044L))
    }

    @Test
    fun `DubVoiceSynthesizer matches male and female offline TTS voice tags`() {
        assertTrue(DubVoiceSynthesizer.matchesVoiceGenderHeuristic("hi-in-x-hid-local-male", emptySet(), DubVoiceGender.MALE))
        assertFalse(DubVoiceSynthesizer.matchesVoiceGenderHeuristic("hi-in-x-hid-local-female", emptySet(), DubVoiceGender.MALE))
        assertTrue(DubVoiceSynthesizer.matchesVoiceGenderHeuristic("hi-in-x-hia-local-female", emptySet(), DubVoiceGender.FEMALE))
        assertTrue(DubVoiceSynthesizer.matchesVoiceGenderHeuristic("ja-jp-x-jaf-local", emptySet(), DubVoiceGender.FEMALE))
    }

    @Test
    fun `DubbedAudioMixer computes smooth BGM ducking envelope and delay-synced cue lookup`() {
        // At default 25% BGM setting: 0.22 during active dialogue, 0.75 in non-dialogue scenes
        assertEquals(0.22f, DubbedAudioMixer.computeTargetBgmGain(isInDialogueWindow = true, originalBgmVolume = 0.25f), 0.005f)
        assertEquals(0.75f, DubbedAudioMixer.computeTargetBgmGain(isInDialogueWindow = false, originalBgmVolume = 0.25f), 0.005f)
        // At 0% (muted): stays 0
        assertEquals(0f, DubbedAudioMixer.computeTargetBgmGain(isInDialogueWindow = false, originalBgmVolume = 0f), 0.001f)

        val steppedDown = DubbedAudioMixer.stepSmoothDuckingGain(currentGain = 0.75f, targetGain = 0.22f)
        assertTrue(steppedDown in 0.22f..0.74f)

        val cues = listOf(
            DubCue(1, 2_000L, 4_200L, "Hello", "नमस्ते", "/tmp/c1.wav", 1800L, 2200L, 1.0f),
            DubCue(2, 6_000L, 8_000L, "How are you?", "आप कैसे हैं?", "/tmp/c2.wav", 2200L, 2000L, 1.1f)
        )
        assertEquals(1, DubbedAudioMixer.findActiveDubCue(cues, positionMs = 2500L, audioDelayMs = 0L)?.index)
        assertNull(DubbedAudioMixer.findActiveDubCue(cues, positionMs = 5000L, audioDelayMs = 0L))
        // Negative/positive audio delay nudge shifts sync window accurately
        assertEquals(2, DubbedAudioMixer.findActiveDubCue(cues, positionMs = 5850L, audioDelayMs = 200L)?.index)
    }

    @Test
    fun `LiveAudioDubbingEngine prioritizes synthesis around current playhead position`() {
        val cues = listOf(
            SubtitleCue(1, 1_000L, 3_000L, "One", "एक"),
            SubtitleCue(2, 10_000L, 12_000L, "Two", "दो"),
            SubtitleCue(3, 25_000L, 27_000L, "Three", "तीन"),
            SubtitleCue(4, 35_000L, 38_000L, "Four", "चार")
        )
        val ordered = LiveAudioDubbingEngine.prioritizeCuesAroundPosition(cues, anchorPositionMs = 24_000L)
        assertEquals(listOf(3, 4, 1, 2), ordered.map { it.index })

        val dubCacheDir = DubVoiceSynthesizer.computeDubCacheDir(File("H:\\tmp"), "vid_abc", "hi", DubVoiceGender.FEMALE)
        assertTrue(dubCacheDir.name.endsWith("_hi_female"))
    }

    @Test
    fun `DevelopmentRegistry includes LiveAudioDubbingEngine and DubbedAudioMixer specs`() {
        assertNotNull(DevelopmentRegistry.aiModels.firstOrNull { it.id == "live_audio_dubbing" })
        assertNotNull(DevelopmentRegistry.extractionPipelines.firstOrNull { it.id == "live_audio_dubbing_pipeline" })
    }
}
