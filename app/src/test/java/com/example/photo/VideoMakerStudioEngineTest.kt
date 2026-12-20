package com.example.photo

import com.example.photo.engine.creative.ExportResolutionPreset
import com.example.photo.engine.creative.TimelineAspectPreset
import com.example.photo.engine.creative.TimelineClip
import com.example.photo.engine.creative.TimelinePrimaryTool
import com.example.photo.engine.creative.TimelineStudioState
import com.example.photo.engine.creative.TimelineTrimSubTool
import com.example.photo.engine.creative.VideoExportConfig
import com.example.photo.engine.creative.VideoMakerStudioEngine
import com.example.photo.engine.creative.VideoThemePreset
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.screens.creative.ClipsPickerFilterTab
import com.example.photo.ui.screens.creative.ClipsPickerHelper
import com.example.photo.ui.screens.creative.MAX_TIMELINE_CLIPS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMakerStudioEngineTest {

    private fun dummyItem(
        id: Long,
        filePath: String = "/storage/emulated/0/Pictures/img_$id.jpg",
        bucketName: String? = null,
        isVideo: Boolean = false,
        isScreenshot: Boolean = false,
        hasCameraExif: Boolean = false
    ): ScreenshotItem {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as sun.misc.Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        ScreenshotItem::class.java.getDeclaredField("id").apply { isAccessible = true }.set(item, id)
        ScreenshotItem::class.java.getDeclaredField("filePath").apply { isAccessible = true }.set(item, filePath)
        ScreenshotItem::class.java.getDeclaredField("bucketName").apply { isAccessible = true }.set(item, bucketName)
        ScreenshotItem::class.java.getDeclaredField("isVideo").apply { isAccessible = true }.set(item, isVideo)
        ScreenshotItem::class.java.getDeclaredField("isScreenshot").apply { isAccessible = true }.set(item, isScreenshot)
        ScreenshotItem::class.java.getDeclaredField("hasCameraExif").apply { isAccessible = true }.set(item, hasCameraExif)
        return item
    }

    @Test
    fun testExportQualityPresetsAndDynamicSizeEstimation() {
        assertEquals(listOf("4K", "1080P", "720P", "480P"), ExportResolutionPreset.entries.map { it.label })

        val h264Cfg = VideoExportConfig(
            resolution = ExportResolutionPreset.FHD_1080P,
            fps = 30,
            useH265 = false,
            exportOriginalQuality = false
        )
        val h265Cfg = h264Cfg.copy(useH265 = true)
        val origCfg = h264Cfg.copy(exportOriginalQuality = true)

        val durMs = 21_000L
        val size264 = h264Cfg.estimateSizeMb(durMs)
        val size265 = h265Cfg.estimateSizeMb(durMs)
        val sizeOrig = origCfg.estimateSizeMb(durMs)

        assertTrue(size265 < size264)
        assertTrue(sizeOrig > size264)
        assertTrue(h264Cfg.formattedEstimateSummary(durMs).startsWith("1080P/30 fps About "))
        assertTrue(origCfg.formattedEstimateSummary(durMs).startsWith("Original/30 fps About "))
    }

    @Test
    fun testSplitCopyDeleteSortAndSpeedTimelineOperations() {
        val clip1 = TimelineClip(
            id = 10L,
            sourceItem = dummyItem(1L),
            isPhoto = false,
            sourceDurationMs = 10_000L,
            trimStartMs = 0L,
            trimEndMs = 10_000L,
            speed = 1.0f
        )
        val clip2 = TimelineClip(
            id = 20L,
            sourceItem = dummyItem(2L),
            isPhoto = true,
            sourceDurationMs = 4_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            speed = 1.0f
        )

        // Split clip1 at 4s into [0..4s] + [4s..10s]
        val afterSplit = VideoMakerStudioEngine.splitClipAtTimelineMs(
            clips = listOf(clip1, clip2),
            timelinePosMs = 4_000L,
            nextIdGenerator = { 99L }
        )
        assertEquals(3, afterSplit.size)
        assertEquals(4_000L, afterSplit[0].effectiveDurationMs)
        assertEquals(6_000L, afterSplit[1].effectiveDurationMs)
        assertEquals(14_000L, VideoMakerStudioEngine.totalDurationMs(afterSplit))

        // Edge split guard (too close to start edge < 400ms) leaves clips unchanged
        val unchanged = VideoMakerStudioEngine.splitClipAtTimelineMs(listOf(clip1), 200L)
        assertEquals(1, unchanged.size)

        // Duplicate (`Copy`)
        val afterCopy = VideoMakerStudioEngine.duplicateClip(afterSplit, 99L) { 105L }
        assertEquals(4, afterCopy.size)
        assertEquals(105L, afterCopy[2].id)

        // Move (`Sort`) & Delete
        val reordered = VideoMakerStudioEngine.moveClipOrder(afterCopy, 3, 0)
        assertEquals(20L, reordered[0].id)
        val deleted = VideoMakerStudioEngine.deleteClip(reordered, 105L)
        assertEquals(3, deleted.size)

        // Change speed (2.0x single clip vs Apply to all clips)
        val fastOne = VideoMakerStudioEngine.applySpeedToClips(deleted, targetClipId = 10L, speed = 2.0f, applyToAll = false)
        assertEquals(2_000L, fastOne.find { it.id == 10L }!!.effectiveDurationMs)
        assertEquals(1.0f, fastOne.find { it.id == 20L }!!.speed, 0.001f)

        val fastAll = VideoMakerStudioEngine.applySpeedToClips(deleted, targetClipId = 10L, speed = 2.5f, applyToAll = true)
        assertTrue(fastAll.all { it.speed == 2.5f })
    }

    @Test
    fun testPrimaryToolsAspectsThemesAndMagicAutoEdit() {
        assertEquals(listOf("Trim", "Frame", "Music", "Filters", "Text", "Theme"), TimelinePrimaryTool.entries.map { it.label })
        assertTrue(TimelineTrimSubTool.entries.any { it == TimelineTrimSubTool.CUT })
        assertEquals(6, TimelineAspectPreset.entries.size)
        assertEquals(6, VideoThemePreset.entries.size)

        val initial = TimelineStudioState(
            clips = listOf(
                TimelineClip(
                    id = 1L,
                    sourceItem = dummyItem(1L),
                    isPhoto = false,
                    sourceDurationMs = 15_000L
                )
            )
        )
        val autoEdited = VideoMakerStudioEngine.magicAutoEdit(initial)
        assertEquals(VideoThemePreset.VLOG_POP, autoEdited.selectedTheme)
        assertTrue(autoEdited.clips.first().trimmedSourceSpanMs <= 6_000L)
    }

    @Test
    fun testAddClipsPickerFoldersTabsAndDurationCap() {
        assertEquals(98, MAX_TIMELINE_CLIPS)
        assertEquals(listOf("All", "Images", "Videos"), ClipsPickerFilterTab.entries.map { it.label })
        assertEquals("0:15", ClipsPickerHelper.formatDurationShort(15_000L))
        assertEquals("1:05", ClipsPickerHelper.formatDurationShort(65_000L))

        val camPhoto = dummyItem(1L, filePath = "/storage/emulated/0/DCIM/Camera/P1.jpg", bucketName = "Camera", hasCameraExif = true)
        val vidClip = dummyItem(2L, filePath = "/storage/emulated/0/DCIM/Camera/V1.mp4", bucketName = "Camera", isVideo = true)
        val waPhoto = dummyItem(3L, filePath = "/storage/emulated/0/WhatsApp/WA1.jpg", bucketName = "WhatsApp Images")
        val ssPhoto = dummyItem(4L, filePath = "/storage/emulated/0/Screenshots/S1.png", bucketName = "Screenshots", isScreenshot = true)
        val dlPhoto = dummyItem(5L, filePath = "/storage/emulated/0/Download/D1.jpg", bucketName = "Download")

        val allItems = listOf(camPhoto, vidClip, waPhoto, ssPhoto, dlPhoto)
        val folders = ClipsPickerHelper.buildFolderOptions(allItems)
        assertTrue(folders.any { it.key == ClipsPickerHelper.KEY_ALL && it.count == 5 })
        assertTrue(folders.any { it.key == ClipsPickerHelper.KEY_VIDEOS && it.count == 1 })
        assertTrue(folders.any { it.key == ClipsPickerHelper.KEY_CAMERA && it.count == 2 })
        assertTrue(folders.any { it.key == ClipsPickerHelper.KEY_WHATSAPP && it.count == 1 })
        assertTrue(folders.any { it.key == "bucket:Download" && it.count == 1 })

        assertEquals(5, ClipsPickerHelper.filterItems(allItems, ClipsPickerHelper.KEY_ALL, ClipsPickerFilterTab.ALL).size)
        assertEquals(4, ClipsPickerHelper.filterItems(allItems, ClipsPickerHelper.KEY_ALL, ClipsPickerFilterTab.IMAGES).size)
        assertEquals(1, ClipsPickerHelper.filterItems(allItems, ClipsPickerHelper.KEY_ALL, ClipsPickerFilterTab.VIDEOS).size)
        assertEquals(1, ClipsPickerHelper.filterItems(allItems, ClipsPickerHelper.KEY_CAMERA, ClipsPickerFilterTab.VIDEOS).size)
    }
}
