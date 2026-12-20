package com.example.photo.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class GridDragSelectionModifierTest {

    @Test
    fun toGridContentOffsetSubtractsBeforeContentPadding() {
        // With 200px top content padding, pointer at y=350 corresponds to content y=150
        val adjusted = toGridContentOffset(Offset(x = 120f, y = 350f), beforeContentPaddingPx = 200)
        assertEquals(120f, adjusted.x, 1e-4f)
        assertEquals(150f, adjusted.y, 1e-4f)
    }

    @Test
    fun computeDragRangeIdsSkipsHeaderNullSlots() {
        val slots = listOf(null, 10L, 20L, null, 30L, 40L)
        val selected = computeDragRangeIds(
            itemIds = listOf(10L, 20L, 30L, 40L),
            initialSelected = emptySet(),
            anchorIndex = 0,
            currentIndex = 4,
            slotItemIds = slots
        )
        assertEquals(setOf(10L, 20L, 30L), selected)
    }
}
