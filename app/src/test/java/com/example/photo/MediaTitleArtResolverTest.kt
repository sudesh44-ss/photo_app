package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.MediaTitleArtResolver
import com.example.photo.engine.player.TmdbTitleLogoRepository
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaTitleArtResolverTest {

    @Test
    fun `parseFilenameMetadata extracts episodic title season episode and clean subtitle`() {
        val parsed = MediaTitleArtResolver.parseFilenameMetadata(
            "Loki.S01E01.Glorious.Purpose.1080p.WEB-DL.x265.mkv"
        )
        assertEquals("Loki", parsed.cleanTitle)
        assertEquals("loki", parsed.normalizedSeriesKey)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(1, parsed.episodeNumber)
        assertEquals("Glorious Purpose", parsed.episodeTitle)
        assertEquals("S1 · E1 · Glorious Purpose", parsed.seasonEpisodeLabel)
        assertTrue(parsed.isEpisodic)
        assertTrue(parsed.isLikelyCommercialMedia)
    }

    @Test
    fun `parseFilenameMetadata extracts YouTube pipe-delimited show studio and episode`() {
        val parsed = MediaTitleArtResolver.parseFilenameMetadata(
            "Ekaki - Episode 1 | Ashish Chanchlani | ACV Studios 1080p.mp4"
        )
        assertEquals("Ekaki", parsed.cleanTitle)
        assertEquals("ekaki", parsed.normalizedSeriesKey)
        assertEquals("ASHISH CHANCHLANI · ACV STUDIOS", parsed.creatorOrStudioLine)
        assertEquals("S1 · E1", parsed.seasonEpisodeLabel)
        assertTrue(parsed.isEpisodic)
        assertFalse(parsed.isCameraOrPersonalShoot)
    }

    @Test
    fun `parseFilenameMetadata extracts movie release year and treats camera clips as personal`() {
        val movie = MediaTitleArtResolver.parseFilenameMetadata(
            "Spider-Man.No.Way.Home.2021.2160p.BluRay.HEVC.mp4"
        )
        assertEquals("Spider-Man No Way Home", movie.cleanTitle)
        assertEquals(2021, movie.releaseYear)
        assertFalse(movie.isEpisodic)
        assertTrue(movie.isLikelyCommercialMedia)

        val personal = MediaTitleArtResolver.parseFilenameMetadata("VID_20261209_132346.mp4", folderName = "Camera")
        assertTrue(personal.isCameraOrPersonalShoot)
        assertFalse(personal.isLikelyCommercialMedia)
        assertEquals("VID 20261209 132346", personal.cleanTitle)
    }

    @Test
    fun `selectBestTmdbLogoPath prefers English or Hindi PNG ClearLogo and ignores SVG`() {
        val json = """
            [
              {"file_path": "/bad_vector.svg", "iso_639_1": "en", "vote_average": 9.9, "width": 800},
              {"file_path": "/ja_logo.png", "iso_639_1": "ja", "vote_average": 8.0, "width": 700},
              {"file_path": "/loki_en.png", "iso_639_1": "en", "vote_average": 5.5, "width": 600}
            ]
        """.trimIndent()
        val chosen = MediaTitleArtResolver.selectBestTmdbLogoPath(JSONArray(json))
        assertEquals("/loki_en.png", chosen)
        assertNull(MediaTitleArtResolver.selectBestTmdbLogoPath(JSONArray("[]")))
    }

    @Test
    fun `TmdbTitleLogoRepository enforces 16 per day quota guard and 7 day negative cache`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        repeat(TmdbTitleLogoRepository.DAILY_QUOTA_LIMIT) {
            assertTrue(prefs.tryConsumeTmdbLookupQuota("2026-12-15", TmdbTitleLogoRepository.DAILY_QUOTA_LIMIT))
        }
        assertEquals(16, prefs.getTmdbQuotaUsedToday("2026-12-15"))
        // 17th lookup on same day is strictly blocked
        assertFalse(prefs.tryConsumeTmdbLookupQuota("2026-12-15", TmdbTitleLogoRepository.DAILY_QUOTA_LIMIT))
        // New calendar day resets quota automatically
        assertEquals(0, prefs.getTmdbQuotaUsedToday("2026-12-16"))
        assertTrue(prefs.tryConsumeTmdbLookupQuota("2026-12-16", TmdbTitleLogoRepository.DAILY_QUOTA_LIMIT))

        val tmpFile = File.createTempFile("tmdb_neg", ".notfound")
        try {
            val nowMs = 1_765_000_000_000L
            TmdbTitleLogoRepository.writeNegativeCacheMarker(tmpFile, nowMs)
            assertTrue(TmdbTitleLogoRepository.isNegativeCacheValid(tmpFile, nowMs + (6L * 24 * 60 * 60 * 1000L)))
            assertFalse(TmdbTitleLogoRepository.isNegativeCacheValid(tmpFile, nowMs + (8L * 24 * 60 * 60 * 1000L)))
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `tmdb preference persists cleanly and v8_5_0 documents TmdbTitleLogoRepository`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        assertEquals("", prefs.tmdbReadToken.value)
        prefs.setTmdbReadToken("  sample_tmdb_key  ")
        assertEquals("sample_tmdb_key", prefs.tmdbReadToken.value)

        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.5.0" }
        assertTrue(entry?.summary?.contains("TmdbTitleLogoRepository") == true)
        assertTrue(entry?.summary?.contains("16 lookups/day") == true)
    }
}
