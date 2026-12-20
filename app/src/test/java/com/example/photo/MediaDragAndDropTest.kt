package com.example.photo

import android.view.View
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.components.MediaDragAndDropHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDragAndDropTest {

    @Test
    fun globalDragFlags_includeGlobalAndUriReadGrant() {
        val flags = MediaDragAndDropHelper.GLOBAL_DRAG_FLAGS
        assertTrue((flags and View.DRAG_FLAG_GLOBAL) != 0)
        assertTrue((flags and View.DRAG_FLAG_GLOBAL_URI_READ) != 0)
    }

    @Test
    fun isItemEligibleForDrag_blocksLockedHiddenRecycledAndEmptyUris() {
        assertTrue(
            MediaDragAndDropHelper.isItemEligibleForDrag(
                isHidden = false,
                isRecycled = false,
                hasValidUri = true,
                isViewerLocked = false
            )
        )
        assertFalse(
            MediaDragAndDropHelper.isItemEligibleForDrag(
                isHidden = true,
                isRecycled = false,
                hasValidUri = true,
                isViewerLocked = false
            )
        )
        assertFalse(
            MediaDragAndDropHelper.isItemEligibleForDrag(
                isHidden = false,
                isRecycled = true,
                hasValidUri = true,
                isViewerLocked = false
            )
        )
        assertFalse(
            MediaDragAndDropHelper.isItemEligibleForDrag(
                isHidden = false,
                isRecycled = false,
                hasValidUri = false,
                isViewerLocked = false
            )
        )
        assertFalse(
            MediaDragAndDropHelper.isItemEligibleForDrag(
                isHidden = false,
                isRecycled = false,
                hasValidUri = true,
                isViewerLocked = true
            )
        )
    }

    @Test
    fun resolveDragBatchIds_placesDraggedItemFirstAndPreservesMultiSelection() {
        val eligible = setOf(1L, 2L, 3L)

        val multiBatch = MediaDragAndDropHelper.resolveDragBatchIds(
            primaryId = 2L,
            selectedIds = listOf(1L, 2L, 3L),
            eligibleIds = eligible,
            isViewerLocked = false
        )
        assertEquals(listOf(2L, 1L, 3L), multiBatch)

        val singleUnselected = MediaDragAndDropHelper.resolveDragBatchIds(
            primaryId = 3L,
            selectedIds = listOf(1L, 2L),
            eligibleIds = eligible,
            isViewerLocked = false
        )
        assertEquals(listOf(3L), singleUnselected)

        val lockedBatch = MediaDragAndDropHelper.resolveDragBatchIds(
            primaryId = 2L,
            selectedIds = listOf(1L, 2L, 3L),
            eligibleIds = eligible,
            isViewerLocked = true
        )
        assertTrue(lockedBatch.isEmpty())
    }

    @Test
    fun shadowConstantsAndDevelopmentRegistryEntry_matchSpec() {
        assertEquals(96f, MediaDragAndDropHelper.SHADOW_CARD_DP, 0.01f)
        assertEquals(16f, MediaDragAndDropHelper.SHADOW_CORNER_DP, 0.01f)
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.6.0" && it.title.contains("Cross-App Drag & Drop", ignoreCase = true)
            }
        )
    }
}
