package com.example.photo

import com.example.photo.engine.ingestion.BatchDateEditMode
import com.example.photo.engine.ingestion.BatchMetadataEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.TimelineGridEntry
import com.example.photo.model.TimelineGrouper
import com.example.photo.model.TimelineZoomLevel
import com.example.photo.ui.components.computeDragRangeIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe
import java.util.Calendar

class TimelineZoomAndBatchMetadataTest {

    private fun sampleItem(id: Long, year: Int, monthZeroBased: Int, day: Int): ScreenshotItem {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val f = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = f.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        fun set(name: String, v: Any?) {
            ScreenshotItem::class.java.getDeclaredField(name).apply { isAccessible = true }.set(item, v)
        }
        set("id", id)
        set("filePath", "/storage/emulated/0/DCIM/Camera/IMG_$id.jpg")
        set("filename", "IMG_$id.jpg")
        set("dateAdded", cal.timeInMillis)
        set("dateModified", cal.timeInMillis / 1000L)
        set("originalDateTaken", null)
        set("isScreenshot", false)
        return item
    }

    @Test
    fun testPinchZoomTiersAndMultiYearOverviewTransitions() {
        assertEquals(2, TimelineZoomLevel.COMFORTABLE_DAY.columns)
        assertEquals(3, TimelineZoomLevel.COMPACT_DAY.columns)
        assertEquals(5, TimelineZoomLevel.MONTH_OVERVIEW.columns)
        assertEquals(6, TimelineZoomLevel.YEAR_OVERVIEW.columns)

        assertEquals(TimelineZoomLevel.COMFORTABLE_DAY, TimelineZoomLevel.COMPACT_DAY.zoomIn())
        assertEquals(TimelineZoomLevel.COMFORTABLE_DAY, TimelineZoomLevel.COMFORTABLE_DAY.zoomIn())
        assertEquals(TimelineZoomLevel.MONTH_OVERVIEW, TimelineZoomLevel.COMPACT_DAY.zoomOut(hasMultipleYears = false))
        assertEquals(TimelineZoomLevel.MONTH_OVERVIEW, TimelineZoomLevel.MONTH_OVERVIEW.zoomOut(hasMultipleYears = false))
        assertEquals(TimelineZoomLevel.YEAR_OVERVIEW, TimelineZoomLevel.MONTH_OVERVIEW.zoomOut(hasMultipleYears = true))
        assertEquals(TimelineZoomLevel.MONTH_OVERVIEW, TimelineZoomLevel.YEAR_OVERVIEW.zoomIn())
        assertEquals(TimelineZoomLevel.COMPACT_DAY, TimelineZoomLevel.fromColumnPreference(3))
        assertEquals(TimelineZoomLevel.COMFORTABLE_DAY, TimelineZoomLevel.fromColumnPreference(2))
        assertEquals(TimelineZoomLevel.MONTH_OVERVIEW, TimelineZoomLevel.fromColumnPreference(5))
    }

    @Test
    fun testTimelineGrouperDayMonthYearAndDragSlotRangeSafety() {
        val items = listOf(
            sampleItem(1L, 2026, Calendar.NOVEMBER, 23),
            sampleItem(2L, 2026, Calendar.NOVEMBER, 23),
            sampleItem(3L, 2026, Calendar.NOVEMBER, 10),
            sampleItem(4L, 2026, Calendar.OCTOBER, 31),
            sampleItem(5L, 2025, Calendar.DECEMBER, 5)
        )
        val nowMs = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis

        // Day mode produces 4 day headers (Nov 23, Nov 10, Oct 31, Dec 5 2025) + 5 media = 9 slots
        val dayTimeline = TimelineGrouper.buildTimelineEntries(items, TimelineZoomLevel.COMPACT_DAY, nowMs)
        assertTrue(dayTimeline.hasMultipleYears)
        assertEquals(9, dayTimeline.entries.size)
        val firstDayHeader = dayTimeline.entries.first() as TimelineGridEntry.Header
        assertEquals(setOf(1L, 2L), firstDayHeader.itemIds)

        // Month mode collapses Nov 23 + Nov 10 into 1 Month header ("November 2026") -> 3 headers + 5 media = 8 slots
        val monthTimeline = TimelineGrouper.buildTimelineEntries(items, TimelineZoomLevel.MONTH_OVERVIEW, nowMs)
        val monthHeaders = monthTimeline.entries.filterIsInstance<TimelineGridEntry.Header>()
        assertEquals(3, monthHeaders.size)
        assertEquals(setOf(1L, 2L, 3L), monthHeaders[0].itemIds)

        // Drag range over mixed Header (null) + Media slots skips headers cleanly
        val dragged = computeDragRangeIds(
            itemIds = items.map { it.id },
            initialSelected = emptySet(),
            anchorIndex = 0, // Header slot
            currentIndex = 4,
            slotItemIds = monthTimeline.slotMediaIds
        )
        assertEquals(setOf(1L, 2L, 3L), dragged)

        // Anchor preservation locates Oct 31 slot accurately in Month overview
        val octTs = items[3].dateAdded
        val anchorSlot = TimelineGrouper.findAnchorSlotIndex(monthTimeline.entries, octTs)
        val anchoredEntry = monthTimeline.entries[anchorSlot]
        val anchoredTs = when (anchoredEntry) {
            is TimelineGridEntry.Header -> anchoredEntry.timestampMs
            is TimelineGridEntry.Media -> anchoredEntry.timestampMs
        }
        assertEquals(octTs, anchoredTs)
    }

    @Test
    fun testBatchMetadataDateAndCoordinatesHelpers() {
        val base = 1_760_000_000_000L
        assertEquals(1_800_000_000_000L, BatchMetadataEngine.computeAdjustedTimestampMs(base, BatchDateEditMode.EXACT, 1_800_000_000_000L, 86_400_000L))
        assertEquals(base + 86_400_000L, BatchMetadataEngine.computeAdjustedTimestampMs(base, BatchDateEditMode.SHIFT, 0L, 86_400_000L))
        assertEquals(0L, BatchMetadataEngine.computeAdjustedTimestampMs(1_000L, BatchDateEditMode.SHIFT, 0L, -5_000L))

        val exifStr = BatchMetadataEngine.formatExifDateTime(base)
        assertTrue(exifStr.matches(Regex("""\d{4}:\d{2}:\d{2} \d{2}:\d{2}:\d{2}""")))

        val valid = BatchMetadataEngine.parseCoordinatesOrNull("23.3012, 81.3645")
        assertEquals(23.3012, valid!!.first, 0.0001)
        assertEquals(81.3645, valid.second, 0.0001)

        assertNull(BatchMetadataEngine.parseCoordinatesOrNull("95.0, 81.0"))
        assertNull(BatchMetadataEngine.parseCoordinatesOrNull("23.0, -190.0"))
        assertNull(BatchMetadataEngine.parseCoordinatesOrNull("Shahdol"))
        assertEquals("23/1,30/1,0/10000", BatchMetadataEngine.toExifDmsRational(23.5))
        assertFalse(TimelineGrouper.hasMultipleYears(listOf(base, base + 86_400_000L)))
    }
}
