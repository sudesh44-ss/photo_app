package com.example.photo.engine.player

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VlcUniversalFormatsTest {

    @Test
    fun `isSupportedVideoFilename recognizes all 23 containers and HLS DASH streams`() {
        val expectedContainers = listOf(
            "movie.mp4", "anime.mkv", "clip.avi", "cam.mov", "old.wmv",
            "stream.flv", "web.webm", "dvd.vob", "broadcast.ts", "bluray.mts",
            "bluray2.m2ts", "rip.divx", "pro.mxf", "real.rm", "real2.rmvb",
            "asf_clip.asf", "ogg_clip.ogv", "raw.nut", "tv.dvr-ms",
            "mpeg1.mpeg", "mpeg2.mpg", "mobile.3gp", "itunes.m4v",
            "live.m3u8?token=abc", "manifest.mpd"
        )
        for (name in expectedContainers) {
            assertTrue("Expected $name to be supported", UniversalPlayerFactory.isSupportedVideoFilename(name))
        }
        assertFalse(UniversalPlayerFactory.isSupportedVideoFilename("photo.jpg"))
        assertFalse(UniversalPlayerFactory.isSupportedVideoFilename("notes.pdf"))
    }

    @Test
    fun `resolveExtensionRendererMode maps Auto HW and SW FFmpeg modes cleanly`() {
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            UniversalPlayerFactory.resolveExtensionRendererMode(VideoDecoderMode.AUTO)
        )
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF,
            UniversalPlayerFactory.resolveExtensionRendererMode(VideoDecoderMode.HARDWARE)
        )
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
            UniversalPlayerFactory.resolveExtensionRendererMode(VideoDecoderMode.SOFTWARE)
        )
    }

    @Test
    fun `isValidNetworkStreamUrl accepts http https rtsp and rejects invalid inputs`() {
        assertTrue(UniversalPlayerFactory.isValidNetworkStreamUrl("https://example.com/live/stream.m3u8"))
        assertTrue(UniversalPlayerFactory.isValidNetworkStreamUrl("http://192.168.1.10:8080/video.mp4"))
        assertTrue(UniversalPlayerFactory.isValidNetworkStreamUrl("rtsp://192.168.1.5:554/ch01.264"))
        assertFalse(UniversalPlayerFactory.isValidNetworkStreamUrl("ftp://invalid.com/file.mp4"))
        assertFalse(UniversalPlayerFactory.isValidNetworkStreamUrl("not a url"))
    }

    @Test
    fun `resolveSubtitleMimeType maps srt vtt ass ssa ttml accurately`() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, UniversalPlayerFactory.resolveSubtitleMimeType("movie.srt"))
        assertEquals(MimeTypes.TEXT_VTT, UniversalPlayerFactory.resolveSubtitleMimeType("captions.vtt"))
        assertEquals(MimeTypes.TEXT_SSA, UniversalPlayerFactory.resolveSubtitleMimeType("anime.ass"))
        assertEquals(MimeTypes.TEXT_SSA, UniversalPlayerFactory.resolveSubtitleMimeType("anime.ssa"))
        assertEquals(MimeTypes.APPLICATION_TTML, UniversalPlayerFactory.resolveSubtitleMimeType("track.ttml"))
    }

    @Test
    fun `development registry records v8_46_0 universal video formats overhaul`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.46.0" }
        assertTrue("Expected v8.46.0 entry in DevelopmentRegistry", entry != null)
        assertTrue(entry!!.summary.contains("FFmpeg"))
    }
}
