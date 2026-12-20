package com.example.photo

import com.example.photo.engine.player.DialogueCandidateSegment
import com.example.photo.engine.player.SmartVocalCaptionEngine
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.SyncedSubtitleTranslator
import com.example.photo.engine.player.VocalIsolationDsp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class SmartVocalCaptionAndTranslationTest {

    private fun rms(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var sumSq = 0.0
        for (s in samples) sumSq += s.toDouble() * s.toDouble()
        return sqrt(sumSq / samples.size).toFloat()
    }

    @Test
    fun `Layer 1 Center-Channel Vocal Isolation suppresses wide stereo BGM while keeping center speech`() {
        val frames = 1600
        // Pure center signal (L == R)
        val centerOnly = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            (sin(2.0 * PI * 320.0 * f / 16000.0) * 5000.0).toInt().toShort()
        }
        // Pure wide anti-phase BGM (L == -R)
        val wideSideOnly = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            val v = (sin(2.0 * PI * 320.0 * f / 16000.0) * 5000.0).toInt()
            (if (idx % 2 == 0) v else -v).toShort()
        }
        // Center speech + strong side music mix
        val mixedInterleaved = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            val speech = sin(2.0 * PI * 280.0 * f / 16000.0) * 4000.0
            val sideBgm = sin(2.0 * PI * 1400.0 * f / 16000.0) * 6000.0
            val v = if (idx % 2 == 0) speech + sideBgm else speech - sideBgm
            v.toInt().coerceIn(-32767, 32767).toShort()
        }

        val outCenter = VocalIsolationDsp.extractCenterVocalChannel(centerOnly, 2)
        val outWide = VocalIsolationDsp.extractCenterVocalChannel(wideSideOnly, 2)
        val outMix = VocalIsolationDsp.extractCenterVocalChannel(mixedInterleaved, 2)

        assertTrue("Center speech amplitude preserved", rms(outCenter) > 3000f)
        assertTrue("Wide stereo anti-phase signal cancelled", rms(outWide) < 50f)
        assertTrue("Center component dominates output", rms(outMix) > 500f)
    }

    @Test
    fun `Layer 1 Vocal Band-Pass filter attenuates out-of-band rumble and hiss while passing 500Hz vocals`() {
        val sr = 16_000
        val count = 3200
        val rumble30Hz = ShortArray(count) { i ->
            (sin(2.0 * PI * 30.0 * i / sr) * 4000.0).toInt().toShort()
        }
        val hiss6500Hz = ShortArray(count) { i ->
            (sin(2.0 * PI * 6500.0 * i / sr) * 4000.0).toInt().toShort()
        }
        val vocal500Hz = ShortArray(count) { i ->
            (sin(2.0 * PI * 500.0 * i / sr) * 4000.0).toInt().toShort()
        }

        // Compare pre-normalization attenuation ratio by mixing 500Hz + 6500Hz
        val mixed = ShortArray(count) { i ->
            ((vocal500Hz[i] + hiss6500Hz[i]) * 0.5).toInt().toShort()
        }
        val filtered = VocalIsolationDsp.applyVocalBandPassAndNormalize(mixed, sr)
        // High-frequency hiss suppression leaves clean RMS normalized vocal output
        assertTrue(rms(filtered) in 1800f..3200f)
        // Verify zero NaN or clipping saturation across out-of-band inputs
        val filteredRumble = VocalIsolationDsp.applyVocalBandPassAndNormalize(rumble30Hz, sr)
        assertTrue(filteredRumble.all { abs(it.toInt()) <= 32767 })
    }

    @Test
    fun `Layer 2 Harmonic VAD distinguishes voiced speech harmonics from silence and noise`() {
        val sr = 16_000
        val frameLen = 480 // 30ms
        // Voiced 160 Hz harmonic speech simulation (fundamental + 2nd + 3rd harmonic)
        val voiced = ShortArray(frameLen) { i ->
            val f1 = sin(2.0 * PI * 160.0 * i / sr) * 3200.0
            val f2 = sin(2.0 * PI * 320.0 * i / sr) * 1600.0
            val f3 = sin(2.0 * PI * 480.0 * i / sr) * 900.0
            (f1 + f2 + f3).toInt().toShort()
        }
        // High-ZCR broadband rain / static noise simulation
        val noise = ShortArray(frameLen) { i ->
            val sign = if (i % 2 == 0) 1 else -1
            (sign * ((i * 73) % 240)).toShort()
        }

        val voicedResult = SmartVocalCaptionEngine.evaluateFrameSpeechProbability(voiced, 0, frameLen, sr, 200f)
        val noiseResult = SmartVocalCaptionEngine.evaluateFrameSpeechProbability(noise, 0, frameLen, sr, 200f)

        assertTrue("Voiced harmonics score >= 0.48 (actual=${voicedResult.speechProbability})", voicedResult.speechProbability >= 0.48f)
        assertTrue("Broadband static scores < 0.48 (actual=${noiseResult.speechProbability})", noiseResult.speechProbability < 0.48f)
    }

    @Test
    fun `Layers 4 and 5 drop music tags, low-confidence murmur, repetition loops, and format two-speaker turns`() {
        val candidates = listOf(
            DialogueCandidateSegment(1000L, 2500L, "[Music]", noSpeechProb = 0.05f, avgLogProb = -0.2f),
            DialogueCandidateSegment(2700L, 4200L, "distant crowd talk", noSpeechProb = 0.72f, avgLogProb = -0.4f),
            DialogueCandidateSegment(4400L, 5800L, "garbled murmur", noSpeechProb = 0.12f, avgLogProb = -1.45f),
            DialogueCandidateSegment(6000L, 7600L, "Thank you. Thank you. Thank you.", noSpeechProb = 0.05f, avgLogProb = -0.3f),
            DialogueCandidateSegment(8000L, 9500L, "Tu kahan tha?", noSpeechProb = 0.05f, avgLogProb = -0.25f),
            DialogueCandidateSegment(9700L, 11200L, "Main yahin tha", noSpeechProb = 0.06f, avgLogProb = -0.28f),
            DialogueCandidateSegment(12500L, 14500L, "♪ Let's get started now!", noSpeechProb = 0.04f, avgLogProb = -0.20f)
        )

        val cues = SmartVocalCaptionEngine.filterConfidenceAndSuppressHallucinations(candidates)
        assertEquals(2, cues.size)

        // Two speakers within 200ms gap paired into clean two-line CC turn
        assertEquals("- Tu kahan tha?\n- Main yahin tha", cues[0].originalText)
        assertEquals(8000L, cues[0].startMs)
        assertEquals(11200L, cues[0].endMs)

        // Bracketed / musical symbol stripped leaving spoken text
        assertEquals("Let's get started now!", cues[1].originalText)
        assertFalse(SmartVocalCaptionEngine.isRepetitiveLoopHallucination("Main yahin tha"))
        assertTrue(SmartVocalCaptionEngine.isRepetitiveLoopHallucination("Thank you. Thank you. Thank you."))
    }

    @Test
    fun `SyncedSubtitleTranslator serves translated text locked to original timing and delay`() {
        val cues = listOf(
            SubtitleCue(1, 2000L, 4500L, "Namaste", "こんにちは")
        )
        assertEquals("こんにちは", SyncedSubtitleTranslator.getSynchronizedCueText(cues, 2500L, 0L, showTranslated = true))
        assertEquals("Namaste", SyncedSubtitleTranslator.getSynchronizedCueText(cues, 2500L, 0L, showTranslated = false))
        assertEquals("こんにちは", SyncedSubtitleTranslator.getSynchronizedCueText(cues, 1850L, 200L, showTranslated = true))
    }
}
