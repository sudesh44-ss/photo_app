package com.example.photo.engine.player

import android.net.TestUri
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtVideoWatchAndThumbnailTest {

    private fun sampleVideo(
        id: Long,
        dateAdded: Long,
        bucketName: String = "Camera"
    ): VideoMediaItem = VideoMediaItem(
        id = id,
        uri = TestUri("content://media/external/video/media/$id"),
        filePath = "/storage/emulated/0/Movies/clip_$id.mp4",
        filename = "clip_$id.mp4",
        durationMs = 145_000L,
        sizeBytes = 12_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = dateAdded,
        bucketName = bucketName
    )

    @Test
    fun originRoutePolicy_preservesMiniWindowAcrossTabsAndDismissesOnReturnToOrigin() {
        val originKey = YtOriginRoutePolicy.routeKey(Screen.Videos)
        val homeKey = YtOriginRoutePolicy.routeKey(Screen.TabScreen(MainTab.HOME))
        val settingsKey = YtOriginRoutePolicy.routeKey(Screen.Settings)

        // Minimizing onto the origin screen itself does not auto-dismiss
        assertFalse(
            YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(
                mode = YtWatchMode.MINI_WINDOW,
                originRouteKey = originKey,
                previousRouteKey = originKey,
                currentRouteKey = originKey
            )
        )

        // Navigating forward/laterally to Home or Settings keeps mini-window alive
        assertFalse(
            YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(
                mode = YtWatchMode.MINI_WINDOW,
                originRouteKey = originKey,
                previousRouteKey = originKey,
                currentRouteKey = homeKey
            )
        )
        assertFalse(
            YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(
                mode = YtWatchMode.MINI_WINDOW,
                originRouteKey = originKey,
                previousRouteKey = homeKey,
                currentRouteKey = settingsKey
            )
        )

        // Navigating back onto the exact origin route auto-dismisses & releases mini-window
        assertTrue(
            YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(
                mode = YtWatchMode.MINI_WINDOW,
                originRouteKey = originKey,
                previousRouteKey = homeKey,
                currentRouteKey = originKey
            )
        )

        // When expanded, returning to origin route never dismisses
        assertFalse(
            YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(
                mode = YtWatchMode.EXPANDED,
                originRouteKey = originKey,
                previousRouteKey = homeKey,
                currentRouteKey = originKey
            )
        )
    }

    @Test
    fun buildUpNextQueue_includesAllNonTrashedVideosOrderedNewestFirstOrShuffled() {
        val v1 = sampleVideo(1L, 1000L)
        val v2 = sampleVideo(2L, 3000L)
        val v3 = sampleVideo(3L, 2000L)
        val all = listOf(v1, v2, v3)

        val ordered = YtOriginRoutePolicy.buildUpNextQueue(all, currentVideo = v1, shuffled = false)
        assertEquals(listOf(1L, 2L, 3L), ordered.map { it.id })

        val shuffled = YtOriginRoutePolicy.buildUpNextQueue(all, currentVideo = v1, shuffled = true, shuffleSeed = 42L)
        assertEquals(1L, shuffled.first().id)
        assertEquals(setOf(1L, 2L, 3L), shuffled.map { it.id }.toSet())
    }

    @Test
    fun cornerSnapAndTimestampFormattingWorkAccurately() {
        assertEquals(
            YtVideoCorner.TOP_START,
            YtOriginRoutePolicy.snapToNearestCorner(100f, 120f, 1080f, 2400f)
        )
        assertEquals(
            YtVideoCorner.TOP_END,
            YtOriginRoutePolicy.snapToNearestCorner(900f, 120f, 1080f, 2400f)
        )
        assertEquals(
            YtVideoCorner.BOTTOM_START,
            YtOriginRoutePolicy.snapToNearestCorner(120f, 1900f, 1080f, 2400f)
        )
        assertEquals(
            YtVideoCorner.BOTTOM_END,
            YtOriginRoutePolicy.snapToNearestCorner(920f, 2100f, 1080f, 2400f)
        )

        assertEquals("0:01", YtOriginRoutePolicy.formatTimestamp(1_200L))
        assertEquals("2:25", YtOriginRoutePolicy.formatTimestamp(145_000L))
        assertEquals("1:04:12", YtOriginRoutePolicy.formatTimestamp(3_852_000L))
    }

    @Test
    fun folderFilterChips_orderAllFavoritesAndFoldersByCountAndFilterQueuesCleanly() {
        val cam1 = sampleVideo(1L, 5000L, bucketName = "Camera")
        val cam2 = sampleVideo(2L, 4000L, bucketName = "Camera")
        val wa1 = sampleVideo(3L, 6000L, bucketName = "WhatsApp Video")
        val wa2 = sampleVideo(4L, 3000L, bucketName = "WhatsApp Video")
        val wa3 = sampleVideo(5L, 2000L, bucketName = "WhatsApp Video")
        val dl1 = sampleVideo(6L, 1000L, bucketName = "Downloads")
        val all = listOf(cam1, cam2, wa1, wa2, wa3, dl1)

        // Without favorites: All • 6, WhatsApp Video (3), Camera (2), Downloads (1)
        val noFavChips = YtOriginRoutePolicy.buildFolderFilterChips(all, favoriteVideoUris = emptySet())
        assertEquals(
            listOf("All • 6", "WhatsApp Video", "Camera", "Downloads"),
            noFavChips.map { it.label }
        )
        assertFalse(noFavChips.any { it.key == YtOriginRoutePolicy.KEY_FAVORITES })

        // With 1 favorite: Favorites appears in slot #2
        val favUris = setOf(wa1.uri.toString())
        val withFavChips = YtOriginRoutePolicy.buildFolderFilterChips(all, favoriteVideoUris = favUris)
        assertEquals(
            listOf("All • 6", "Favorites", "WhatsApp Video", "Camera", "Downloads"),
            withFavChips.map { it.label }
        )

        // Selecting Camera filters both suggestion list and auto-next queue to Camera videos only
        val camKey = YtOriginRoutePolicy.folderFilterKey("Camera")
        val filteredCam = YtOriginRoutePolicy.filterVideosByFolderChip(all, camKey, favUris)
        assertEquals(setOf(1L, 2L), filteredCam.map { it.id }.toSet())

        val camQueueFromOutside = YtOriginRoutePolicy.buildUpNextQueue(filteredCam, currentVideo = wa1, shuffled = false)
        assertEquals(listOf(1L, 2L), camQueueFromOutside.map { it.id })

        val favFiltered = YtOriginRoutePolicy.filterVideosByFolderChip(all, YtOriginRoutePolicy.KEY_FAVORITES, favUris)
        assertEquals(listOf(3L), favFiltered.map { it.id })
    }

    @Test
    fun developmentRegistry_containsV8360AndV8370Additions() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.36.0" in versions)
        assertTrue("v8.37.0" in versions)
    }

    @Test
    fun upNextViewMode_fromKeyAndToggleBehavePredictably() {
        assertEquals(UpNextViewMode.COMPACT_LIST, UpNextViewMode.fromKey(null))
        assertEquals(UpNextViewMode.COMPACT_LIST, UpNextViewMode.fromKey("unknown"))
        assertEquals(UpNextViewMode.LARGE_CARDS, UpNextViewMode.fromKey("large_cards"))
        assertEquals(UpNextViewMode.LARGE_CARDS, UpNextViewMode.COMPACT_LIST.toggle())
        assertEquals(UpNextViewMode.COMPACT_LIST, UpNextViewMode.LARGE_CARDS.toggle())
    }

    @Test
    fun verticalGestureZones_routeLeft25BrightnessCenter50SwipeAndRight25Volume() {
        val w = 1000f
        val h = 600f
        assertEquals(
            PlayerVerticalGestureZone.LEFT_BRIGHTNESS,
            UniversalPlayerFactory.resolveThreeZoneVerticalGesture(240f, 300f, w, h, 0f, false)
        )
        assertEquals(
            PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER,
            UniversalPlayerFactory.resolveThreeZoneVerticalGesture(250f, 300f, w, h, 0f, false)
        )
        assertEquals(
            PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER,
            UniversalPlayerFactory.resolveThreeZoneVerticalGesture(749f, 300f, w, h, 0f, false)
        )
        assertEquals(
            PlayerVerticalGestureZone.RIGHT_VOLUME,
            UniversalPlayerFactory.resolveThreeZoneVerticalGesture(750f, 300f, w, h, 0f, false)
        )
    }

    @Test
    fun doubleTapZones_routeLeftRewindCenterPlayPauseAndRightForward() {
        val w = 1000f
        assertEquals(DoubleTapZone.LEFT_REWIND, UniversalPlayerFactory.resolveDoubleTapZone(150f, w))
        assertEquals(DoubleTapZone.LEFT_REWIND, UniversalPlayerFactory.resolveDoubleTapZone(340f, w))
        assertEquals(DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE, UniversalPlayerFactory.resolveDoubleTapZone(500f, w))
        assertEquals(DoubleTapZone.RIGHT_FORWARD, UniversalPlayerFactory.resolveDoubleTapZone(660f, w))
        assertEquals(DoubleTapZone.RIGHT_FORWARD, UniversalPlayerFactory.resolveDoubleTapZone(850f, w))
    }

    @Test
    fun reelNativeAspectRatioFitsNonVerticalAndZoomsOnlyNineSixteen() {
        val ratio9x16 = com.example.photo.ui.screens.player.computeReelNativeAspectRatio(1080, 1920, 1f)
        val ratio16x9 = com.example.photo.ui.screens.player.computeReelNativeAspectRatio(1920, 1080, 1f)
        val ratio1x1 = com.example.photo.ui.screens.player.computeReelNativeAspectRatio(1080, 1080, 1f)
        val ratio3x4 = com.example.photo.ui.screens.player.computeReelNativeAspectRatio(900, 1200, 1f)
        val ratio4x3 = com.example.photo.ui.screens.player.computeReelNativeAspectRatio(1200, 900, 1f)

        assertTrue(com.example.photo.ui.screens.player.shouldReelUseFullScreenZoom(ratio9x16))
        assertFalse(com.example.photo.ui.screens.player.shouldReelUseFullScreenZoom(ratio16x9))
        assertFalse(com.example.photo.ui.screens.player.shouldReelUseFullScreenZoom(ratio1x1))
        assertFalse(com.example.photo.ui.screens.player.shouldReelUseFullScreenZoom(ratio3x4))
        assertFalse(com.example.photo.ui.screens.player.shouldReelUseFullScreenZoom(ratio4x3))
    }
}
