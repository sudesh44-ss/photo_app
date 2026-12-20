package com.example.photo.engine.player

import androidx.media3.common.MimeTypes
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveVideoPlaybackTest {

    @Test
    fun `quantizeAudioSyncOffsetMs snaps cleanly to 50ms steps within minus 2s to plus 2s`() {
        assertEquals(0L, UniversalPlayerFactory.quantizeAudioSyncOffsetMs(12L))
        assertEquals(150L, UniversalPlayerFactory.quantizeAudioSyncOffsetMs(138L))
        assertEquals(-250L, UniversalPlayerFactory.quantizeAudioSyncOffsetMs(-260L))
        assertEquals(2000L, UniversalPlayerFactory.quantizeAudioSyncOffsetMs(3500L))
        assertEquals(-2000L, UniversalPlayerFactory.quantizeAudioSyncOffsetMs(-3500L))
        assertEquals("+0.25s", UniversalPlayerFactory.formatAudioSyncOffset(250L))
        assertEquals("-1.50s", UniversalPlayerFactory.formatAudioSyncOffset(-1500L))
        assertEquals("0.00s", UniversalPlayerFactory.formatAudioSyncOffset(0L))
    }

    @Test
    fun `adaptive load control thresholds match high-bitrate tuning`() {
        assertEquals(15_000, UniversalPlayerFactory.ADAPTIVE_MIN_BUFFER_MS)
        assertEquals(50_000, UniversalPlayerFactory.ADAPTIVE_MAX_BUFFER_MS)
        assertEquals(1_500, UniversalPlayerFactory.ADAPTIVE_PLAYBACK_BUFFER_MS)
        assertEquals(3_000, UniversalPlayerFactory.ADAPTIVE_REBUFFER_MS)
    }

    @Test
    fun `capability probe recommends SOFTWARE when HW lacks codec or resolution exceeds cap`() {
        val hwCaps = DeviceHardwareCapabilities(
            codecsByMime = mapOf(
                MimeTypes.VIDEO_H264 to CodecCapabilitySummary(
                    mimeType = MimeTypes.VIDEO_H264,
                    maxWidth = 1920,
                    maxHeight = 1080,
                    maxFrameRate = 60,
                    supports10BitHdr = false,
                    isHardwareAccelerated = true
                )
            ),
            displaySupportsHdr = false
        )

        // 1080p H264 is well within HW cap -> AUTO
        assertEquals(
            VideoDecoderMode.AUTO,
            DeviceCodecCapabilityProbe.recommendDecoderMode(
                videoMimeType = MimeTypes.VIDEO_H264,
                width = 1920,
                height = 1080,
                frameRate = 60f,
                audioMimeType = MimeTypes.AUDIO_AAC,
                hwCapabilities = hwCaps
            )
        )

        // 4K AV1 missing in HW table -> routes to SOFTWARE FFmpeg
        assertEquals(
            VideoDecoderMode.SOFTWARE,
            DeviceCodecCapabilityProbe.recommendDecoderMode(
                videoMimeType = MimeTypes.VIDEO_AV1,
                width = 3840,
                height = 2160,
                frameRate = 60f,
                audioMimeType = MimeTypes.AUDIO_OPUS,
                hwCapabilities = hwCaps
            )
        )
    }

    @Test
    fun `development registry records v8_47_0 adaptive video playback overhaul`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.47.0" }
        assertTrue("Expected v8.47.0 entry in DevelopmentRegistry", entry != null)
        assertTrue(entry!!.summary.contains("DeviceCodecCapabilityProbe"))
    }
}
