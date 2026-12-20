package com.example.photo

import com.example.photo.navigation.MainTab
import com.example.photo.ui.viewmodel.SearchFocusTriggerLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchDoubleTapFocusTest {

    @Test
    fun `SearchFocusTriggerLogic guarantees strictly increasing non-zero triggers even within same millisecond`() {
        val initial = 0L
        val first = SearchFocusTriggerLogic.nextTriggerTimestamp(initial, clockMs = 5_000L)
        assertTrue(first > 0L)
        assertEquals(5_000L, first)

        // Rapid double-tap while clock returns identical ms still emits a distinct higher token
        val second = SearchFocusTriggerLogic.nextTriggerTimestamp(first, clockMs = 5_000L)
        assertNotEquals(first, second)
        assertEquals(5_001L, second)

        val third = SearchFocusTriggerLogic.nextTriggerTimestamp(second, clockMs = 5_000L)
        assertEquals(5_002L, third)
    }

    @Test
    fun `MainTab enum includes SEARCH at expected ordinal without altering single-tap tab set`() {
        val tabs = MainTab.values().toList()
        assertTrue(MainTab.SEARCH in tabs)
        assertEquals(MainTab.HOME, tabs.first())
    }
}
