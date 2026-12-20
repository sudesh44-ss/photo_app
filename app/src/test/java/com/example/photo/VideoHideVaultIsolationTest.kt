package com.example.photo

import com.example.photo.data.RecentMediaRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.vault.VideoHideRepository
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoHideVaultIsolationTest {

    @Test
    fun `filterVisibleVideos excludes hidden ids hidden paths and pending hidden ids`() {
        val v1 = VideoMediaItem(
            id = 101L,
            uri = android.net.TestUri("content://media/external/video/media/101"),
            filePath = "/storage/emulated/0/Movies/clip1.mp4",
            filename = "clip1.mp4",
            durationMs = 15_000L,
            sizeBytes = 1_024L,
            width = 1080,
            height = 1920,
            dateAdded = 1_000L,
            bucketName = "Movies"
        )
        val v2 = VideoMediaItem(
            id = 202L,
            uri = android.net.TestUri("content://media/external/video/media/202"),
            filePath = "/storage/emulated/0/Movies/secret.mp4",
            filename = "secret.mp4",
            durationMs = 25_000L,
            sizeBytes = 2_048L,
            width = 1080,
            height = 1920,
            dateAdded = 2_000L,
            bucketName = "Movies"
        )
        val v3 = VideoMediaItem(
            id = 303L,
            uri = android.net.TestUri("content://media/external/video/media/303"),
            filePath = "/storage/emulated/0/Movies/pending.mp4",
            filename = "pending.mp4",
            durationMs = 10_000L,
            sizeBytes = 512L,
            width = 1080,
            height = 1920,
            dateAdded = 3_000L,
            bucketName = "Movies"
        )

        val hiddenEntry = ScreenshotItem(
            id = 999L,
            uri = android.net.TestUri("content://media/external/video/media/999"),
            filePath = "/storage/emulated/0/Movies/secret.mp4",
            filename = "secret.mp4",
            dateAdded = 2_000L,
            dateModified = 2_000L,
            width = 1080,
            height = 1920,
            sizeBytes = 2_048L,
            isScreenshot = false,
            isHidden = true,
            isVideo = true,
            durationMs = 25_000L
        )

        val visible = VideoHideRepository.filterVisibleVideos(
            videos = listOf(v1, v2, v3),
            hiddenItems = listOf(hiddenEntry),
            pendingHiddenIds = setOf(303L)
        )
        assertEquals(listOf(101L), visible.map { it.id })

        val recentFiltered = RecentMediaRepository.mergeAndExcludeVideos(
            deviceVideos = listOf(v1, v2, v3),
            excludedIds = setOf(303L),
            excludedPaths = setOf("/storage/emulated/0/Movies/secret.mp4")
        )
        assertEquals(listOf(101L), recentFiltered.map { it.id })
    }

    @Test
    fun `hidden video count and undo labels format accurately`() {
        assertEquals("0 hidden videos", VideoHideRepository.formatHiddenCountLabel(0, "hidden video", "hidden videos"))
        assertEquals("1 hidden video", VideoHideRepository.formatHiddenCountLabel(1, "hidden video", "hidden videos"))
        assertEquals("4 hidden videos", VideoHideRepository.formatHiddenCountLabel(4, "hidden video", "hidden videos"))

        assertEquals("Video moved to Hidden Videos", VideoHideRepository.formatHideUndoMessage(1, videosOnly = true))
        assertEquals("3 videos moved to Hidden Videos", VideoHideRepository.formatHideUndoMessage(3, videosOnly = true))
        assertEquals("2 items moved to Hidden Vault", VideoHideRepository.formatHideUndoMessage(2, videosOnly = false))
    }

    @Test
    fun `development registry includes Video Hide Undo Snackbar v8_27_0`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.27.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Video Hide"))
    }
}
