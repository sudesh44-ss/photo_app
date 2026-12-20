package com.example.photo

import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.vault.VideoHideRepository
import com.example.photo.model.ScreenshotItem
import com.example.photo.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe

class VideoHideRepositoryTest {

    private fun allocateUnsafe(): Unsafe {
        val field = Unsafe::class.java.getDeclaredField("theUnsafe")
        field.isAccessible = true
        return field.get(null) as Unsafe
    }

    private fun createVideo(
        id: Long,
        filename: String = "clip_$id.mp4",
        filePath: String = "/storage/emulated/0/Movies/$filename",
        durationMs: Long = 12_500L,
        sizeBytes: Long = 4_200_000L,
        width: Int = 1920,
        height: Int = 1080,
        dateAdded: Long = 1_765_000_000_000L,
        bucketId: String = "bucket_movies",
        bucketName: String = "Movies",
        relativePath: String = "Movies/"
    ): VideoMediaItem {
        val video = allocateUnsafe().allocateInstance(VideoMediaItem::class.java) as VideoMediaItem
        fun set(name: String, value: Any?) {
            val f = VideoMediaItem::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(video, value)
        }
        set("id", id)
        set("filename", filename)
        set("filePath", filePath)
        set("durationMs", durationMs)
        set("sizeBytes", sizeBytes)
        set("width", width)
        set("height", height)
        set("dateAdded", dateAdded)
        set("bucketId", bucketId)
        set("bucketName", bucketName)
        set("relativePath", relativePath)
        return video
    }

    private fun createHiddenItem(
        id: Long,
        filePath: String = "/storage/emulated/0/Movies/hidden_$id.mp4",
        isVideo: Boolean = true,
        isHidden: Boolean = true
    ): ScreenshotItem {
        val item = allocateUnsafe().allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        fun set(name: String, value: Any?) {
            val f = ScreenshotItem::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(item, value)
        }
        set("id", id)
        set("filename", "hidden_$id.mp4")
        set("filePath", filePath)
        set("isVideo", isVideo)
        set("isHidden", isHidden)
        set("isRecycled", false)
        set("isArchived", false)
        return item
    }

    @Test
    fun `toHiddenVideoImageEntity preserves video metadata and marks isVideo`() {
        val video = createVideo(
            id = 501L,
            filename = "trip_reel.mp4",
            filePath = "/storage/emulated/0/DCIM/Camera/trip_reel.mp4",
            durationMs = 45_200L,
            sizeBytes = 18_400_000L,
            width = 3840,
            height = 2160,
            dateAdded = 1_766_000_000_000L,
            bucketId = "b_cam",
            bucketName = "Camera",
            relativePath = "DCIM/Camera/"
        )

        val entity = VideoHideRepository.toHiddenVideoImageEntity(video, mimeType = "video/mp4")

        assertEquals(501L, entity.id)
        assertTrue(entity.isVideo)
        assertFalse(entity.isScreenshot)
        assertFalse(entity.isHidden)
        assertEquals("ANALYZED", entity.status)
        assertEquals("trip_reel.mp4", entity.filename)
        assertEquals("video/mp4", entity.mimeType)
        assertEquals(45_200L, entity.durationMs)
        assertEquals(18_400_000L, entity.sizeBytes)
        assertEquals(3840, entity.width)
        assertEquals(2160, entity.height)
        assertEquals("DCIM/Camera/", entity.originalRelativePath)
        assertEquals("b_cam", entity.bucketId)
        assertEquals("Camera", entity.bucketName)
    }

    @Test
    fun `filterVisibleVideos excludes hidden items by id, path, and pendingHiddenIds`() {
        val v1 = createVideo(id = 1L, filePath = "/storage/emulated/0/Movies/v1.mp4")
        val v2 = createVideo(id = 2L, filePath = "/storage/emulated/0/Movies/v2.mp4")
        val v3 = createVideo(id = 3L, filePath = "/storage/emulated/0/Movies/v3.mp4")
        val v4 = createVideo(id = 4L, filePath = "/storage/emulated/0/Movies/v4.mp4")

        val hidden = listOf(
            createHiddenItem(id = 1L, filePath = "/storage/emulated/0/Movies/v1.mp4", isVideo = true),
            createHiddenItem(id = 999L, filePath = "/storage/emulated/0/Movies/v2.mp4", isVideo = true)
        )

        val visible = VideoHideRepository.filterVisibleVideos(
            videos = listOf(v1, v2, v3, v4),
            hiddenItems = hidden,
            pendingHiddenIds = setOf(3L)
        )

        assertEquals(listOf(4L), visible.map { it.id })
    }

    @Test
    fun `formatHiddenCountLabel handles singular and plural counts`() {
        assertEquals("0 videos hidden", VideoHideRepository.formatHiddenCountLabel(0, "video hidden", "videos hidden"))
        assertEquals("1 video hidden", VideoHideRepository.formatHiddenCountLabel(1, "video hidden", "videos hidden"))
        assertEquals("5 videos hidden", VideoHideRepository.formatHiddenCountLabel(5, "video hidden", "videos hidden"))
    }

    @Test
    fun `navigation routes support HiddenVideos and private vault playback flag`() {
        val vaultScreen: Screen = Screen.HiddenVideos
        val defaultPlayer = Screen.VideoPlayer(
            uriString = "content://media/external/video/media/42",
            title = "clip.mp4"
        )
        val privatePlayer = Screen.VideoPlayer(
            uriString = "content://media/external/video/media/42",
            title = "clip.mp4",
            isPrivateVaultPlayback = true
        )

        assertTrue(vaultScreen is Screen.HiddenVideos)
        assertFalse(defaultPlayer.isPrivateVaultPlayback)
        assertTrue(privatePlayer.isPrivateVaultPlayback)
    }
}
