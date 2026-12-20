package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class EventDateExtractorTest {

    private val today = LocalDate.of(2026, 12, 20)
    private val zone = ZoneId.of("UTC")

    @Test
    fun extractsFroslassRaidDayEventWithExactTimeRange() {
        val ocr = """
            Leek Duck
            Froslass Super Mega Raid Day
            EVENT TIME
            Saturday, January 9, 2027, 2:00 PM – 5:00 PM
            Add to calendar
        """.trimIndent()

        val event = EventDateExtractor.extract(ocrText = ocr, nowDate = today, zoneId = zone)
        assertNotNull(event)
        assertEquals("Froslass Super Mega Raid Day", event!!.title)
        assertFalse(event.isAllDay)
        assertEquals("Jan 9, 2:00 PM", event.shortBadgeLabel)

        val start = Instant.ofEpochMilli(event.startTimeMillis).atZone(zone)
        val end = Instant.ofEpochMilli(event.endTimeMillis).atZone(zone)
        assertEquals(LocalDate.of(2027, 1, 9), start.toLocalDate())
        assertEquals(14, start.hour)
        assertEquals(17, end.hour)
    }

    @Test
    fun rejectsPastDatesAndNonEventReceipts() {
        val pastOcr = "Meeting\nJanuary 9, 2025, 2:00 PM – 3:00 PM"
        assertNull(EventDateExtractor.extract(pastOcr, nowDate = today, zoneId = zone))

        val receiptOcr = "Supermarket Receipt\nTotal Rs 450\nJanuary 15, 2027"
        assertNull(EventDateExtractor.extract(receiptOcr, nowDate = today, zoneId = zone))
    }

    @Test
    fun singleStartTimeDefaultsToOneHourAndNoTimeIsAllDay() {
        val singleTimeOcr = "Team Meeting\n2027-02-10 at 10:30 AM"
        val single = EventDateExtractor.extract(singleTimeOcr, nowDate = today, zoneId = zone)
        assertNotNull(single)
        assertFalse(single!!.isAllDay)
        assertEquals(60 * 60 * 1000L, single.endTimeMillis - single.startTimeMillis)

        val allDayOcr = "Annual Concert\n15 Mar 2027"
        val allDay = EventDateExtractor.extract(allDayOcr, nowDate = today, zoneId = zone)
        assertNotNull(allDay)
        assertTrue(allDay!!.isAllDay)
        assertEquals("Mar 15", allDay.shortBadgeLabel)
    }
}
