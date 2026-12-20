package com.example.photo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.organizer.SwipeBatchFilter
import com.example.photo.engine.organizer.SwipeDirection
import com.example.photo.engine.organizer.SwipeFilterSpec
import com.example.photo.engine.organizer.SwipeFolderFilter
import com.example.photo.engine.organizer.SwipeMediaTypeFilter
import com.example.photo.engine.organizer.SwipeOrganizerEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.screens.organizer.CardDeckShuffleSpec
import com.example.photo.ui.screens.organizer.QuickSortLightboxMath
import com.example.photo.ui.screens.organizer.formatCompactDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe
import java.util.TimeZone

class SwipeOrganizerEngineTest {

    private fun makePhoto(
        id: Long,
        dateAdded: Long,
        isScreenshot: Boolean = true,
        isVideo: Boolean = false,
        isHidden: Boolean = false,
        isRecycled: Boolean = false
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
        val filename = if (isScreenshot) "Screenshot_$id.png" else "IMG_$id.jpg"
        val dir = if (isScreenshot) "Screenshots" else "Camera"
        set("id", id)
        set("filename", filename)
        set("filePath", "/storage/emulated/0/Pictures/$dir/$filename")
        set("dateAdded", dateAdded)
        set("dateModified", dateAdded)
        set("isScreenshot", isScreenshot)
        set("isVideo", isVideo)
        set("isHidden", isHidden)
        set("isRecycled", isRecycled)
        return item
    }

    @Test
    fun `batch queue filters videos, hidden, recycled, respects 25-card cap, and filters by day or Screenshots`() {
        val tz = TimeZone.getTimeZone("UTC")
        // 2026-07-03T12:00:00Z = 1783080000000L
        val dayJuly3Ms = 1783080000000L
        // 2026-07-02T12:00:00Z = 1782993600000L
        val dayJuly2Ms = 1782993600000L

        val items = buildList {
            for (i in 1L..30L) {
                add(
                    makePhoto(
                        id = i,
                        dateAdded = if (i <= 10L) dayJuly3Ms + i else dayJuly2Ms + i,
                        isScreenshot = i % 2L == 0L
                    )
                )
            }
            add(makePhoto(id = 100L, dateAdded = dayJuly3Ms, isVideo = true))
            add(makePhoto(id = 101L, dateAdded = dayJuly3Ms, isHidden = true))
            add(makePhoto(id = 102L, dateAdded = dayJuly3Ms, isRecycled = true))
        }

        val allBatch = SwipeOrganizerEngine.buildBatchQueue(
            allItems = items,
            filter = SwipeBatchFilter.ALL_PHOTOS,
            timeZone = tz
        )
        assertEquals(25, allBatch.items.size)
        assertEquals(30, allBatch.totalCandidateCount)
        assertFalse(allBatch.items.any { it.id in setOf(100L, 101L, 102L) })

        val july3Screenshots = SwipeOrganizerEngine.buildBatchQueue(
            allItems = items,
            filter = SwipeBatchFilter.SCREENSHOTS,
            dayKey = "2026-07-03",
            timeZone = tz
        )
        assertEquals(5, july3Screenshots.items.size)
        assertTrue(july3Screenshots.items.all { it.id in 1L..10L && it.id % 2L == 0L })

        val excludedBatch = SwipeOrganizerEngine.buildBatchQueue(
            allItems = items,
            filter = SwipeBatchFilter.ALL_PHOTOS,
            excludedIds = setOf(1L, 2L, 3L),
            timeZone = tz
        )
        assertEquals(25, excludedBatch.items.size)
        assertEquals(27, excludedBatch.totalCandidateCount)
        assertFalse(excludedBatch.items.any { it.id in setOf(1L, 2L, 3L) })
        assertEquals("2026-07-03", SwipeOrganizerEngine.formatIsoDayKey(dayJuly3Ms, tz))
        assertEquals("2026.07.03", SwipeOrganizerEngine.formatCardStampDate(dayJuly3Ms, tz))
    }

    @Test
    fun `4-way drag threshold resolves directions, rotation, and edge glow accurately`() {
        val threshold = 360f
        assertNull(SwipeOrganizerEngine.resolveDragDirection(offsetX = 120f, offsetY = -80f, thresholdPx = threshold))
        assertEquals(
            SwipeDirection.RIGHT_KEEP,
            SwipeOrganizerEngine.resolveDragDirection(offsetX = 400f, offsetY = 50f, thresholdPx = threshold)
        )
        assertEquals(
            SwipeDirection.LEFT_DELETE,
            SwipeOrganizerEngine.resolveDragDirection(offsetX = -380f, offsetY = -40f, thresholdPx = threshold)
        )
        assertEquals(
            SwipeDirection.UP_LIKE,
            SwipeOrganizerEngine.resolveDragDirection(offsetX = 30f, offsetY = -410f, thresholdPx = threshold)
        )
        assertEquals(
            SwipeDirection.DOWN_MOVE_FOLDER,
            SwipeOrganizerEngine.resolveDragDirection(offsetX = -20f, offsetY = 390f, thresholdPx = threshold)
        )

        assertEquals(18f, SwipeOrganizerEngine.computeCardRotationDegrees(800f))
        assertEquals(-18f, SwipeOrganizerEngine.computeCardRotationDegrees(-800f))
        assertEquals(1f, SwipeOrganizerEngine.computeGlowFraction(500f, 0f, SwipeDirection.RIGHT_KEEP, threshold))
        assertEquals(0.5f, SwipeOrganizerEngine.computeGlowFraction(-180f, 0f, SwipeDirection.LEFT_DELETE, threshold))
        assertEquals(1f, SwipeOrganizerEngine.computeGlowFraction(0f, -450f, SwipeDirection.UP_LIKE, threshold))
        assertEquals(1f, SwipeOrganizerEngine.computeGlowFraction(0f, 420f, SwipeDirection.DOWN_MOVE_FOLDER, threshold))
    }

    @Test
    fun `filter media spec supports Last Year Today, Random Day, Month, Day, Type, and Folder previews`() {
        val tz = TimeZone.getTimeZone("UTC")
        // Fixed reference: 2026-07-03T12:00:00Z = 1783080000000L
        val july3_2026 = 1783080000000L
        // 2025-07-03T12:00:00Z = 1751544000000L
        val july3_2025 = 1751544000000L
        // 2026-06-15T12:00:00Z = 1781524800000L
        val june15_2026 = 1781524800000L

        val items = listOf(
            makePhoto(id = 1L, dateAdded = july3_2026, isScreenshot = true),
            makePhoto(id = 2L, dateAdded = july3_2026, isScreenshot = false),
            makePhoto(id = 3L, dateAdded = july3_2026, isScreenshot = false, isVideo = true),
            makePhoto(id = 4L, dateAdded = july3_2025, isScreenshot = true),
            makePhoto(id = 5L, dateAdded = june15_2026, isScreenshot = false)
        )

        val lastYear = SwipeOrganizerEngine.computeLastYearTodayItems(
            allItems = items,
            mediaType = SwipeMediaTypeFilter.ALL,
            timeZone = tz,
            nowMillis = july3_2026
        )
        assertEquals(listOf(4L), lastYear.map { it.id })

        val videosOnly = SwipeOrganizerEngine.filterMediaBySpec(
            allItems = items,
            spec = SwipeFilterSpec(mediaType = SwipeMediaTypeFilter.VIDEOS),
            timeZone = tz,
            nowMillis = july3_2026
        )
        assertEquals(listOf(3L), videosOnly.map { it.id })

        val julyMonthScreenshots = SwipeOrganizerEngine.filterMediaBySpec(
            allItems = items,
            spec = SwipeFilterSpec(
                mediaType = SwipeMediaTypeFilter.IMAGES,
                folderFilter = SwipeFolderFilter.SCREENSHOTS,
                monthKey = "2026-07"
            ),
            timeZone = tz,
            nowMillis = july3_2026
        )
        assertEquals(listOf(1L), julyMonthScreenshots.map { it.id })

        val folders = SwipeOrganizerEngine.buildFolderPreviewGroups(
            allItems = items,
            spec = SwipeFilterSpec(mediaType = SwipeMediaTypeFilter.IMAGES, dayKey = "2026-07-03"),
            timeZone = tz,
            nowMillis = july3_2026
        )
        assertEquals(2, folders.size)
        assertEquals("All", folders[0].title)
        assertEquals(2, folders[0].matchedCount)
        assertEquals(4, folders[0].totalCount)
        assertEquals("Screenshots", folders[1].title)
        assertEquals(1, folders[1].matchedCount)

        val randomPick = SwipeOrganizerEngine.pickRandomDay(items, timeZone = tz)
        assertNotNull(randomPick)
    }

    @Test
    fun `bottom-up card deck shuffle constants, stagger, tilts, and video duration formatting match spec`() {
        assertEquals(520f, CardDeckShuffleSpec.ENTRY_TRANSLATION_Y_DP)
        assertEquals(0.4f, CardDeckShuffleSpec.ENTRY_ALPHA)
        assertEquals(55L, CardDeckShuffleSpec.STAGGER_DELAY_MS)
        assertEquals(0.78f, CardDeckShuffleSpec.SPRING_DAMPING_RATIO)
        assertEquals(380f, CardDeckShuffleSpec.SPRING_STIFFNESS)
        assertEquals(0L, CardDeckShuffleSpec.staggerDelayMsForIndex(0))
        assertEquals(55L, CardDeckShuffleSpec.staggerDelayMsForIndex(1))
        assertEquals(110L, CardDeckShuffleSpec.staggerDelayMsForIndex(2))
        assertEquals(1.0f, CardDeckShuffleSpec.restingScaleForIndex(0))
        assertEquals(0.96f, CardDeckShuffleSpec.restingScaleForIndex(1))
        assertEquals(0.92f, CardDeckShuffleSpec.restingScaleForIndex(2))
        assertEquals(0f, CardDeckShuffleSpec.restingOffsetYDpForIndex(0))
        assertEquals(14f, CardDeckShuffleSpec.restingOffsetYDpForIndex(1))
        assertEquals(28f, CardDeckShuffleSpec.restingOffsetYDpForIndex(2))
        assertEquals(-4.5f, CardDeckShuffleSpec.entryTiltForIndex(0))
        assertEquals(3.5f, CardDeckShuffleSpec.entryTiltForIndex(1))
        assertEquals(-2.0f, CardDeckShuffleSpec.entryTiltForIndex(2))
        assertEquals("0:18", formatCompactDuration(18_000L))
        assertEquals("1:05", formatCompactDuration(65_000L))
        assertEquals("0:00", formatCompactDuration(0L))
    }

    @Test
    fun `fullscreen lightbox zoom bounds, double-tap toggle, pan clamp, and swipe-down dismiss work accurately`() {
        assertEquals(220, QuickSortLightboxMath.ENTER_DURATION_MS)
        assertEquals(1.0f, QuickSortLightboxMath.clampScale(0.5f))
        assertEquals(4.0f, QuickSortLightboxMath.clampScale(6.0f))
        assertEquals(2.5f, QuickSortLightboxMath.toggleDoubleTapScale(1.0f))
        assertEquals(1.0f, QuickSortLightboxMath.toggleDoubleTapScale(2.5f))

        val viewport = IntSize(1000, 2000)
        assertEquals(Offset.Zero, QuickSortLightboxMath.clampPanOffset(Offset(300f, 300f), 1.0f, viewport))
        val clamped2x = QuickSortLightboxMath.clampPanOffset(Offset(900f, -1500f), 2.0f, viewport)
        assertEquals(Offset(500f, -1000f), clamped2x)

        assertFalse(QuickSortLightboxMath.shouldDismissOnVerticalDrag(120f, 300f))
        assertTrue(QuickSortLightboxMath.shouldDismissOnVerticalDrag(320f, 300f))
    }

    @Test
    fun `development registry includes swipe card organizer entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.21.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Lightbox"))
    }
}
