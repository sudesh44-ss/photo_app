package com.example.photo

import androidx.media3.common.MediaMetadata
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.MediaSessionMetadataHelper
import com.example.photo.engine.player.NanoPlaybackStateStore
import com.example.photo.engine.player.NanoWidgetThemeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NanoMusicWidgetMediaSessionTest {

    @Test
    fun `track title formatter strips media extensions cleanly`() {
        assertEquals("Midnight Lo-Fi Mix", NanoPlaybackStateStore.formatTrackTitle("Midnight Lo-Fi Mix.mp4"))
        assertEquals("Studio Session 04", NanoPlaybackStateStore.formatTrackTitle("Studio Session 04.mkv"))
        assertEquals("Ambient Track", NanoPlaybackStateStore.formatTrackTitle("Ambient Track.mp3"))
        assertEquals("Glimpse Audio", NanoPlaybackStateStore.formatTrackTitle("   "))
    }

    @Test
    fun `widget theme style defaults safely to DARK`() {
        assertEquals(NanoWidgetThemeStyle.LIGHT, NanoWidgetThemeStyle.fromStored("LIGHT"))
        assertEquals(NanoWidgetThemeStyle.LIGHT, NanoWidgetThemeStyle.fromStored("light"))
        assertEquals(NanoWidgetThemeStyle.DARK, NanoWidgetThemeStyle.fromStored("DARK"))
        assertEquals(NanoWidgetThemeStyle.DARK, NanoWidgetThemeStyle.fromStored(null))
        assertEquals(NanoWidgetThemeStyle.DARK, NanoWidgetThemeStyle.fromStored("unknown"))
    }

    @Test
    fun `buildRichMediaMetadata populates title artist mediaType and playable flags`() {
        val meta = MediaSessionMetadataHelper.buildRichMediaMetadata(
            title = "Roadtrip_Highlights_1080p.mp4",
            artist = "Camera",
            artworkBytes = byteArrayOf(1, 2, 3),
            durationMs = 95_000L
        )
        assertEquals("Roadtrip_Highlights_1080p", meta.title.toString())
        assertEquals("Camera", meta.artist.toString())
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, meta.mediaType)
        assertEquals(true, meta.isPlayable)
        assertNotNull(meta.artworkData)
    }

    @Test
    fun `development registry includes Nano Music Widget and MediaSession entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.24.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Nano Music Player"))
    }
}
