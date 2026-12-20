package com.example.photo.engine.player

import android.net.TestUri
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesEpisodeIndexerTest {

    private fun fakeVideo(
        id: Long,
        filename: String,
        bucketName: String
    ): VideoMediaItem = VideoMediaItem(
        id = id,
        uri = TestUri("content://media/external/video/media/$id"),
        filePath = "/storage/emulated/0/$bucketName/$filename",
        filename = filename,
        durationMs = 2_400_000L,
        sizeBytes = 500_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1_700_000_000L + id,
        bucketName = bucketName,
        bucketId = bucketName.lowercase()
    )

    @Test
    fun `parses common season and episode filename formats while stripping release tags`() {
        val p1 = SeriesEpisodeIndexer.parseEpisodeInfo("The_Boys_S01E02_The_Name_of_the_Game_1080p_HEVC_WEB-DL.mkv")
        assertNotNull(p1)
        assertEquals("the boys", p1?.seriesKey)
        assertEquals(1, p1?.seasonNumber)
        assertEquals(2, p1?.episodeNumber)
        assertEquals("The Name of the Game", p1?.episodeTitle)

        val p2 = SeriesEpisodeIndexer.parseEpisodeInfo("Loki.s1e4.4K.HDR.mp4")
        assertNotNull(p2)
        assertEquals("loki", p2?.seriesKey)
        assertEquals(1, p2?.seasonNumber)
        assertEquals(4, p2?.episodeNumber)

        val p3 = SeriesEpisodeIndexer.parseEpisodeInfo("Dark 2x07 [Dual Audio].mkv")
        assertNotNull(p3)
        assertEquals("dark", p3?.seriesKey)
        assertEquals(2, p3?.seasonNumber)
        assertEquals(7, p3?.episodeNumber)

        val p4 = SeriesEpisodeIndexer.parseEpisodeInfo("Panchayat Season 2 Ep 3.mkv")
        assertNotNull(p4)
        assertEquals("panchayat", p4?.seriesKey)
        assertEquals(2, p4?.seasonNumber)
        assertEquals(3, p4?.episodeNumber)

        val p5 = SeriesEpisodeIndexer.parseEpisodeInfo("Kota Factory Part 2 x265.mp4")
        assertNotNull(p5)
        assertEquals("kota factory", p5?.seriesKey)
        assertEquals(1, p5?.seasonNumber)
        assertEquals(2, p5?.episodeNumber)
    }

    @Test
    fun `groups episodes across multiple folders and auto-advances across seasons`() {
        val ep1 = fakeVideo(1L, "The_Boys_S01E01_Pilot.mp4", "Telegram")
        val ep2 = fakeVideo(2L, "The_Boys_S01E02_The_Name_of_the_Game_1080p.mkv", "Downloads")
        val s2ep3 = fakeVideo(3L, "The Boys Season 2 Ep 3 Over the Hill.mkv", "WhatsApp Video")
        val unrelated = fakeVideo(4L, "VID_20261216_101500.mp4", "Camera")

        val all = listOf(ep2, unrelated, s2ep3, ep1)
        val group = SeriesEpisodeIndexer.buildSeriesForVideo(ep2, all)

        assertNotNull(group)
        assertTrue(group!!.isCrossFolder)
        assertEquals(listOf(1, 2), group.seasons)
        assertEquals(3, group.flatOrderedEpisodes.size)

        // Verify chronological ordering S01E01 -> S01E02 -> S02E03
        assertEquals(ep1.uri.toString(), group.flatOrderedEpisodes[0].video.uri.toString())
        assertEquals(ep2.uri.toString(), group.flatOrderedEpisodes[1].video.uri.toString())
        assertEquals(s2ep3.uri.toString(), group.flatOrderedEpisodes[2].video.uri.toString())

        // Last episode of Season 1 advances seamlessly into Season 2 across folders
        val nextAfterS1End = group.nextEpisodeAfter(ep2.uri.toString())
        assertEquals(s2ep3.uri.toString(), nextAfterS1End?.video?.uri?.toString())
        assertEquals(2, nextAfterS1End?.seasonNumber)
        assertEquals(3, nextAfterS1End?.episodeNumber)
        assertNull(group.nextEpisodeAfter(s2ep3.uri.toString()))
    }

    @Test
    fun `returns null for normal camera clips and single isolated episodes`() {
        val cameraClip = fakeVideo(10L, "VID_20261216_101500.mp4", "Camera")
        val lonelyEpisode = fakeVideo(11L, "Severance_S01E01_1080p.mkv", "Downloads")

        assertNull(SeriesEpisodeIndexer.buildSeriesForVideo(cameraClip, listOf(cameraClip, lonelyEpisode)))
        assertNull(SeriesEpisodeIndexer.buildSeriesForVideo(lonelyEpisode, listOf(cameraClip, lonelyEpisode)))
    }

    @Test
    fun `metadata title rescues bare S01E01 filenames inside generic folders`() {
        val bareEp1 = fakeVideo(21L, "S01E01.mp4", "Telegram")
        val namedEp2 = fakeVideo(22L, "The_Boys_S01E02.mkv", "Downloads")
        val group = SeriesEpisodeIndexer.buildSeriesForVideo(
            activeVideo = namedEp2,
            allDeviceVideos = listOf(bareEp1, namedEp2),
            metadataTitlesByUri = mapOf(bareEp1.uri.toString() to "The Boys S01E01")
        )

        assertNotNull(group)
        assertEquals(2, group?.flatOrderedEpisodes?.size)
        assertEquals(bareEp1.uri.toString(), group?.flatOrderedEpisodes?.first()?.video?.uri?.toString())
    }

    @Test
    fun `fuzzy matching groups minor title variations while blocking distinct numbered sequels`() {
        val a = fakeVideo(31L, "Stranger.Thing.S01E01.mkv", "Downloads")
        val b = fakeVideo(32L, "Stranger Things - S01E02.mp4", "Telegram")
        val group = SeriesEpisodeIndexer.buildSeriesForVideo(a, listOf(a, b))
        assertNotNull(group)
        assertEquals(2, group?.flatOrderedEpisodes?.size)

        // Distinct numbered titles ("Show 1" vs "Show 2") must not fuzzily collapse
        assertFalse(SeriesEpisodeIndexer.seriesKeysMatchFuzzy("avatar 1", "avatar 2"))
        assertTrue(SeriesEpisodeIndexer.seriesKeysMatchFuzzy("money heist", "money hiest"))
    }

    @Test
    fun `strictly displays only existing local seasons and handles missing episode gaps offline`() {
        // Phone only has S01E02 (Downloads) and S02E03 (WhatsApp Video) -> no S01E01 or Season 3/4
        val s1e2 = fakeVideo(41L, "Show_S01E02.mp4", "Downloads")
        val s2e3 = fakeVideo(42L, "Show_S02E03.mp4", "WhatsApp Video")

        val group = SeriesEpisodeIndexer.buildSeriesForVideo(s1e2, listOf(s1e2, s2e3))
        assertNotNull(group)
        assertEquals(listOf(1, 2), group?.seasons)
        assertEquals(1, group?.episodesBySeason?.get(1)?.size)
        assertEquals(1, group?.episodesBySeason?.get(2)?.size)
        // Missing episode gap: S01E02 advances directly to S02E03
        assertEquals(s2e3.uri.toString(), group?.nextEpisodeAfter(s1e2.uri.toString())?.video?.uri?.toString())
    }

    @Test
    fun `development registry documents v8_49_0 cross-folder series episodes release`() {
        assertFalse(DevelopmentRegistry.recentAdditions.none { it.version == "v8.49.0" })
    }
}
