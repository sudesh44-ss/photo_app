package com.example.photo

import android.net.Uri
import com.example.photo.data.RecentMediaFolderChip
import com.example.photo.data.RecentMediaRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe

class RecentMediaRepositoryTest {

    private fun makeImage(
        id: Long,
        dateAdded: Long,
        dateModified: Long = dateAdded,
        bucketName: String? = "Camera",
        path: String = "/storage/emulated/0/DCIM/Camera/IMG_$id.jpg",
        isScreenshot: Boolean = false
    ): ScreenshotItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        fun set(name: String, value: Any?) {
            val f = ScreenshotItem::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(item, value)
        }
        set("id", id)
        set("filename", if (isScreenshot) "Screenshot_$id.png" else "IMG_$id.jpg")
        set("filePath", path)
        set("dateAdded", dateAdded)
        set("dateModified", dateModified)
        set("isScreenshot", isScreenshot)
        set("bucketName", bucketName)
        return item
    }

    private fun makeVideo(
        id: Long,
        dateAdded: Long,
        bucketName: String? = "Camera",
        path: String = "/storage/emulated/0/DCIM/Camera/VID_$id.mp4"
    ): VideoMediaItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val video = unsafe.allocateInstance(VideoMediaItem::class.java) as VideoMediaItem
        fun set(name: String, value: Any?) {
            val f = VideoMediaItem::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(video, value)
        }
        set("id", id)
        set("uri", Uri.EMPTY)
        set("filePath", path)
        set("filename", "VID_$id.mp4")
        set("durationMs", 45_000L)
        set("dateAdded", dateAdded)
        set("bucketName", bucketName)
        return video
    }

    @Test
    fun `universal merge excludes Locked Archive RecycleBin and sorts newest-first across all folders`() {
        val roomCamera = makeImage(id = 1L, dateAdded = 1780000100L)
        val downloadImage = makeImage(
            id = 2L,
            dateAdded = 0L,
            dateModified = 1780000500L,
            bucketName = "Download",
            path = "/storage/emulated/0/Download/wallpaper.jpg"
        )
        val archivedImage = makeImage(id = 3L, dateAdded = 1780000900L)
        val hiddenVideo = makeVideo(id = 10L, dateAdded = 1780000800L)
        val whatsappVideo = makeVideo(
            id = 11L,
            dateAdded = 1780000700L,
            bucketName = "WhatsApp Video",
            path = "/storage/emulated/0/WhatsApp/Media/WhatsApp Video/VID_11.mp4"
        )

        val mergedImages = RecentMediaRepository.mergeAndExcludeImages(
            roomActive = listOf(roomCamera),
            deviceImages = listOf(roomCamera, downloadImage, archivedImage),
            excludedIds = setOf(3L)
        )
        assertEquals(listOf(2L, 1L), mergedImages.map { it.id })

        val mergedVideos = RecentMediaRepository.mergeAndExcludeVideos(
            deviceVideos = listOf(hiddenVideo, whatsappVideo),
            excludedIds = setOf(10L)
        )
        assertEquals(listOf(11L), mergedVideos.map { it.id })
    }

    @Test
    fun `quick folder and time filter chips filter recent images cleanly`() {
        val nowMs = 1783080000000L // 2026-07-03T12:00:00Z
        val twoWeeksAgoMs = nowMs - 14L * 24L * 60L * 60L * 1000L

        val todayCamera = makeImage(id = 1L, dateAdded = nowMs - 3_600_000L, bucketName = "Camera")
        val oldDownload = makeImage(
            id = 2L,
            dateAdded = twoWeeksAgoMs,
            bucketName = "Download",
            path = "/storage/emulated/0/Download/note.png"
        )
        val screenshotItem = makeImage(
            id = 3L,
            dateAdded = nowMs - 10_000L,
            bucketName = "Screenshots",
            path = "/storage/emulated/0/Pictures/Screenshots/Screenshot_3.png",
            isScreenshot = true
        )

        val all = listOf(todayCamera, screenshotItem, oldDownload)
        assertEquals(listOf(1L, 3L), RecentMediaRepository.filterRecentImages(all, RecentMediaFolderChip.TODAY, nowMs).map { it.id })
        assertEquals(listOf(2L), RecentMediaRepository.filterRecentImages(all, RecentMediaFolderChip.DOWNLOADS, nowMs).map { it.id })
        assertEquals(listOf(1L), RecentMediaRepository.filterRecentImages(all, RecentMediaFolderChip.CAMERA, nowMs).map { it.id })
        assertEquals(listOf(3L), RecentMediaRepository.filterRecentImages(all, RecentMediaFolderChip.SCREENSHOTS, nowMs).map { it.id })
    }

    @Test
    fun `development registry includes Home New Recent Images and Recent Videos entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.22.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Recent Images"))
        assertTrue(entry.title.contains("Recent Videos"))
    }
}
