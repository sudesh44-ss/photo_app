package com.example.photo.ui.screens.collections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeVideosHelperTest {

    private val mb = 1024L * 1024L
    private val gb = 1024L * mb

    private val sample = listOf(
        LargeVideoEntry(1L, "clip_c.mp4", 80L * mb, dateAdded = 100L, dateModified = 500L),
        LargeVideoEntry(2L, "alpha.mp4", 150L * mb, dateAdded = 400L, dateModified = 200L),
        LargeVideoEntry(3L, "beta.mp4", 300L * mb, dateAdded = 200L, dateModified = 400L),
        LargeVideoEntry(4L, "Movie_HD.mkv", 750L * mb, dateAdded = 300L, dateModified = 300L),
        LargeVideoEntry(5L, "Trip_4K.mp4", 1500L * mb, dateAdded = 500L, dateModified = 100L),
        LargeVideoEntry(6L, "Wedding.mp4", 2500L * mb, dateAdded = 600L, dateModified = 600L)
    )

    @Test
    fun allSixSizeFilterPillsWorkAccurately() {
        assertEquals(6, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.SIZE_DESC).size)
        assertEquals(5, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.MB_100, LargeVideoSortOrder.SIZE_DESC).size)
        assertEquals(4, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.MB_250, LargeVideoSortOrder.SIZE_DESC).size)
        assertEquals(3, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.MB_500, LargeVideoSortOrder.SIZE_DESC).size)
        assertEquals(2, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.GB_1, LargeVideoSortOrder.SIZE_DESC).size)
        assertEquals(1, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.GB_2, LargeVideoSortOrder.SIZE_DESC).size)
    }

    @Test
    fun allEightSortOrdersReorderCorrectly() {
        assertEquals(6L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.SIZE_DESC).first().id)
        assertEquals(1L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.SIZE_ASC).first().id)
        assertEquals(6L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.DATE_ADDED_DESC).first().id)
        assertEquals(1L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.DATE_ADDED_ASC).first().id)
        assertEquals(2L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.NAME_ASC).first().id)
        assertEquals(6L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.NAME_DESC).first().id)
        assertEquals(6L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.DATE_MODIFIED_DESC).first().id)
        assertEquals(5L, LargeVideosHelper.filterAndSort(sample, LargeVideoSizeFilter.ALL, LargeVideoSortOrder.DATE_MODIFIED_ASC).first().id)
    }

    @Test
    fun formatBytesAndCardSubtitleMatchSpec() {
        assertEquals("500.0 MB", LargeVideosHelper.formatBytes(500L * mb))
        assertEquals("1.50 GB", LargeVideosHelper.formatBytes((1.5 * gb).toLong()))
        assertTrue(LargeVideosHelper.cardSubtitle(2L * gb).startsWith("Over 500 MB • 2.00 GB"))
        assertEquals("Over 500 MB • Manage space", LargeVideosHelper.cardSubtitle(0L))
    }
}
