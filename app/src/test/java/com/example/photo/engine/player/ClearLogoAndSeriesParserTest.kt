package com.example.photo.engine.player

import com.example.photo.ui.screens.player.CinematicIdlePausePolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearLogoAndSeriesParserTest {

    @Test
    fun `SeriesMetadataParser filters commercial downloads from personal and gibberish clips`() {
        val longDurationMs = 45 * 60 * 1000L
        val shortDurationMs = 45 * 1000L

        assertTrue(SeriesMetadataParser.isLikelyMediaTitle("Loki.S01E01.1080p.mkv", longDurationMs))
        assertTrue(SeriesMetadataParser.isLikelyMediaTitle("Ekaki.2024.WEB-DL.HEVC.mp4", longDurationMs))

        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("Loki.S01E01.1080p.mkv", shortDurationMs))
        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("VID_20261217_102200.mp4", longDurationMs))
        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("Screenrecording_20261217_084905.mp4", longDurationMs))
        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("WhatsApp Video 2026-12-17 at 10.mp4", longDurationMs))
        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("gemini_generated_clip.mp4", longDurationMs))
        assertFalse(SeriesMetadataParser.isLikelyMediaTitle("djdjfkkrkejd.mkv", longDurationMs))
    }

    @Test
    fun `SeriesMetadataParser identifies gibberish downloader filenames without flagging real titles or camera clips`() {
        assertTrue(SeriesMetadataParser.isGibberishFilename("djdjfkkrkejd.mkv"))
        assertTrue(SeriesMetadataParser.isGibberishFilename("a9f4c28e1b0d.mp4"))
        assertTrue(SeriesMetadataParser.isGibberishFilename("xkqptzmwvr.mkv"))

        assertFalse(SeriesMetadataParser.isGibberishFilename("Ekaki.mp4"))
        assertFalse(SeriesMetadataParser.isGibberishFilename("Loki.S01E01.1080p.mkv"))
        assertFalse(SeriesMetadataParser.isGibberishFilename("Inception.2010.BluRay.mp4"))
        assertFalse(SeriesMetadataParser.isGibberishFilename("VID_20261217_102200.mp4"))
        assertFalse(SeriesMetadataParser.isGibberishFilename("Screenrecording_20261217.mp4"))
    }

    @Test
    fun `ClearLogoRepository selects highest-priority PNG Fanart ClearLogo`() {
        val payload = JSONObject().apply {
            put(
                "hdtvlogo",
                JSONArray().apply {
                    put(JSONObject().put("url", "https://assets.fanart.tv/es.png").put("lang", "es").put("likes", "9"))
                    put(JSONObject().put("url", "https://assets.fanart.tv/en_hd.png").put("lang", "en").put("likes", "4"))
                }
            )
        }
        assertEquals(
            "https://assets.fanart.tv/en_hd.png",
            ClearLogoRepository.selectBestFanartLogoUrl(payload, isEpisodic = true)
        )
    }

    @Test
    fun `Cinematic overlay formatting separates remote metadata line and local tech line`() {
        val (ratingStr, remoteTail) = CinematicIdlePausePolicy.buildRemoteMetadataLine(
            remoteRating = 8.9f,
            durationMs = 48 * 60_000L,
            releaseYear = 2024,
            genresLabel = "Drama • Comedy"
        )
        assertEquals("8.9", ratingStr)
        assertEquals("48 min • 2024 • Drama • Comedy", remoteTail)

        val localLine = CinematicIdlePausePolicy.buildLocalTechLine(
            resolutionLabel = "1080p",
            frameRate = 60f,
            codecLabel = "HEVC",
            sizeBytes = 420L * 1024L * 1024L
        )
        assertTrue(localLine.contains("1080p"))
        assertTrue(localLine.contains("60 FPS"))
        assertTrue(localLine.contains("HEVC"))
        assertTrue(localLine.contains("420.0 MB"))

        val art = ResolvedMediaTitleArt(
            parsed = ParsedMediaTitle(
                rawTitle = "Ekaki S01E01",
                cleanTitle = "Ekaki",
                seasonNumber = 1,
                episodeNumber = 1,
                episodeTitle = "Pehla Kadam",
                isEpisodic = true
            )
        )
        assertEquals("S1 • E1 • Pehla Kadam", art.effectiveSeasonEpisodeLabel)
    }
}
