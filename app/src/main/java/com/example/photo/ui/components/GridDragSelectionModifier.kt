package com.example.photo.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure contiguous index-range selection helper supporting both forward and backward sliding.
 */
internal fun computeDragRangeIds(
    itemIds: List<Long>,
    initialSelected: Set<Long>,
    anchorIndex: Int,
    currentIndex: Int,
    slotItemIds: List<Long?>? = null
): Set<Long> {
    if (slotItemIds != null && slotItemIds.isNotEmpty()) {
        val lo = min(anchorIndex, currentIndex).coerceIn(0, slotItemIds.lastIndex)
        val hi = max(anchorIndex, currentIndex).coerceIn(0, slotItemIds.lastIndex)
        val result = HashSet(initialSelected)
        for (idx in lo..hi) {
            slotItemIds[idx]?.let { result.add(it) }
        }
        return result
    }
    if (itemIds.isEmpty()) return initialSelected
    val lo = min(anchorIndex, currentIndex).coerceIn(0, itemIds.lastIndex)
    val hi = max(anchorIndex, currentIndex).coerceIn(0, itemIds.lastIndex)
    val result = HashSet(initialSelected)
    for (idx in lo..hi) {
        result.add(itemIds[idx])
    }
    return result
}

/**
 * Computes proportional per-frame scroll delta (px) when pointer enters top/bottom [edgeThresholdPx].
 */
internal fun computeEdgeAutoScrollDeltaPx(
    pointerY: Float,
    viewportHeightPx: Float,
    edgeThresholdPx: Float,
    maxStepPx: Float
): Float {
    if (viewportHeightPx <= 0f || edgeThresholdPx <= 0f || maxStepPx <= 0f) return 0f
    return when {
        pointerY > viewportHeightPx - edgeThresholdPx -> {
            val proximity = ((pointerY - (viewportHeightPx - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0f, 1f)
            proximity * maxStepPx
        }
        pointerY < edgeThresholdPx -> {
            val proximity = ((edgeThresholdPx - pointerY) / edgeThresholdPx).coerceIn(0f, 1f)
            -(proximity * maxStepPx)
        }
        else -> 0f
    }
}

/**
 * Converts a pointer coordinate in `LazyVerticalGrid` local space into content space
 * accounting for [beforeContentPadding] (`-viewportStartOffset`), so long-press and
 * drag-selection hit-test the exact item under the finger even with tall top headers.
 */
internal fun toGridContentOffset(
    position: Offset,
    beforeContentPaddingPx: Int
): Offset = Offset(
    x = position.x,
    y = position.y - beforeContentPaddingPx
)

internal fun findGridItemIndex(
    visibleItems: List<LazyGridItemInfo>,
    position: Offset,
    allowNearestFallback: Boolean,
    beforeContentPaddingPx: Int = 0,
    slotItemIds: List<Long?>? = null
): Int? {
    if (visibleItems.isEmpty()) return null
    val candidates = if (slotItemIds != null && slotItemIds.isNotEmpty()) {
        visibleItems.filter { info -> info.index in slotItemIds.indices && slotItemIds[info.index] != null }
    } else {
        visibleItems
    }
    if (candidates.isEmpty()) return null

    val contentPos = toGridContentOffset(position, beforeContentPaddingPx)
    val px = contentPos.x.toInt()
    val py = contentPos.y.toInt()
    val exact = candidates.firstOrNull { info ->
        px in info.offset.x..(info.offset.x + info.size.width) &&
            py in info.offset.y..(info.offset.y + info.size.height)
    }
    if (exact != null || !allowNearestFallback) return exact?.index

    // While sliding quickly across grid spacing gaps or outside edge margins, snap to nearest media tile
    var bestItem: LazyGridItemInfo? = null
    var bestDistSq = Float.MAX_VALUE
    for (info in candidates) {
        val cx = info.offset.x + info.size.width * 0.5f
        val cy = info.offset.y + info.size.height * 0.5f
        val dx = contentPos.x - cx
        val dy = contentPos.y - cy
        val distSq = dx * dx + dy * dy
        if (distSq < bestDistSq) {
            bestDistSq = distSq
            bestItem = info
        }
    }
    return bestItem?.index
}

/**
 * Google Photos-style continuous drag-to-select modifier for `LazyVerticalGrid`:
 * - Long-press + slide in any direction selects contiguous range (`startIndex..currentIndex`)
 *   and shrinks smoothly when sliding backward.
 * - When already in selection mode (`isSelectionMode == true`), horizontal sliding starts
 *   contiguous drag-selection immediately without affecting normal vertical grid scrolling.
 * - Auto-scrolls smoothly when finger nears the top or bottom `72.dp` viewport edges.
 */
fun Modifier.photoGridDragSelection(
    gridState: LazyGridState,
    itemIds: List<Long>,
    selectedIds: Set<Long>,
    isSelectionMode: Boolean,
    onSelectionChange: (Set<Long>) -> Unit,
    slotItemIds: List<Long?>? = null,
    onTryCrossAppDrag: ((slotIndex: Int) -> Boolean)? = null
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val latestItemIds by rememberUpdatedState(itemIds)
    val latestSlotItemIds by rememberUpdatedState(slotItemIds)
    val latestSelectedIds by rememberUpdatedState(selectedIds)
    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val latestOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val latestOnTryCrossAppDrag by rememberUpdatedState(onTryCrossAppDrag)

    var dragAnchorIndex by remember { mutableIntStateOf(-1) }
    var dragLastTargetIndex by remember { mutableIntStateOf(-1) }
    var dragSnapshotIds by remember { mutableStateOf(emptySet<Long>()) }
    var dragPointerOffset by remember { mutableStateOf<Offset?>(null) }

    // Edge auto-scroll loop (~60fps) while actively dragging
    LaunchedEffect(dragAnchorIndex >= 0) {
        if (dragAnchorIndex < 0) return@LaunchedEffect
        val edgePx = with(density) { 72.dp.toPx() }
        val maxStepPx = with(density) { 18.dp.toPx() }
        while (dragAnchorIndex >= 0) {
            val pointer = dragPointerOffset
            val viewportH = gridState.layoutInfo.viewportSize.height.toFloat()
            if (pointer != null && viewportH > 0f) {
                val delta = computeEdgeAutoScrollDeltaPx(
                    pointerY = pointer.y,
                    viewportHeightPx = viewportH,
                    edgeThresholdPx = edgePx,
                    maxStepPx = maxStepPx
                )
                if (delta != 0f) {
                    val consumedScroll = gridState.scrollBy(delta)
                    if (abs(consumedScroll) > 0.1f) {
                        val layoutInfo = gridState.layoutInfo
                        val currentIdx = findGridItemIndex(
                            visibleItems = layoutInfo.visibleItemsInfo,
                            position = pointer,
                            allowNearestFallback = true,
                            beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                            slotItemIds = latestSlotItemIds
                        )
                        if (currentIdx != null && currentIdx != dragLastTargetIndex) {
                            dragLastTargetIndex = currentIdx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSelectionChange(
                                computeDragRangeIds(
                                    itemIds = latestItemIds,
                                    initialSelected = dragSnapshotIds,
                                    anchorIndex = dragAnchorIndex,
                                    currentIndex = currentIdx,
                                    slotItemIds = latestSlotItemIds
                                )
                            )
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    this.pointerInput(gridState) {
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var isDragSelecting = false
            var cancelledByVerticalScroll = false
            val downPos = down.position
            var latestPos = downPos

            fun beginDragSelection(startPosition: Offset, hapticType: HapticFeedbackType): Boolean {
                val layoutInfo = gridState.layoutInfo
                val anchor = findGridItemIndex(
                    visibleItems = layoutInfo.visibleItemsInfo,
                    position = startPosition,
                    allowNearestFallback = false,
                    beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                    slotItemIds = latestSlotItemIds
                ) ?: return false
                isDragSelecting = true
                dragAnchorIndex = anchor
                dragLastTargetIndex = anchor
                dragSnapshotIds = latestSelectedIds
                dragPointerOffset = startPosition
                haptics.performHapticFeedback(hapticType)
                latestOnSelectionChange(
                    computeDragRangeIds(
                        itemIds = latestItemIds,
                        initialSelected = dragSnapshotIds,
                        anchorIndex = anchor,
                        currentIndex = anchor,
                        slotItemIds = latestSlotItemIds
                    )
                )
                return true
            }

            // Phase 1: Wait for either long-press OR (when already in selection mode) horizontal drag past touchSlop
            val deadlineMs = System.currentTimeMillis() + longPressTimeoutMs
            while (!isDragSelecting && !cancelledByVerticalScroll) {
                val remainingMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
                val event = withTimeoutOrNull(remainingMs) {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
                if (event == null) {
                    val layoutInfo = gridState.layoutInfo
                    val anchorIdx = findGridItemIndex(
                        visibleItems = layoutInfo.visibleItemsInfo,
                        position = downPos,
                        allowNearestFallback = false,
                        beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                        slotItemIds = latestSlotItemIds
                    )
                    if (anchorIdx != null && latestOnTryCrossAppDrag?.invoke(anchorIdx) == true) {
                        cancelledByVerticalScroll = true
                        break
                    }
                    // Long-press timeout reached without exceeding touchSlop -> start drag selection!
                    beginDragSelection(downPos, HapticFeedbackType.LongPress)
                    break
                }
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) {
                    cancelledByVerticalScroll = true
                    break
                }
                if (event.changes.count { it.pressed } >= 2) {
                    cancelledByVerticalScroll = true
                    break
                }
                latestPos = change.position
                val dx = abs(latestPos.x - downPos.x)
                val dy = abs(latestPos.y - downPos.y)
                if (dx > touchSlop || dy > touchSlop) {
                    if (latestIsSelectionMode && dx > dy * 1.15f) {
                        // Already in selection mode & sliding horizontally across row -> instant drag-select!
                        if (beginDragSelection(downPos, HapticFeedbackType.TextHandleMove)) {
                            change.consume()
                        } else {
                            cancelledByVerticalScroll = true
                        }
                    } else {
                        // Normal scroll drag -> leave events unconsumed for LazyVerticalGrid
                        cancelledByVerticalScroll = true
                    }
                }
            }

            if (!isDragSelecting) {
                return@awaitEachGesture
            }

            // Phase 2: Continuous multi-row sliding & edge auto-scroll until finger lifts
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        event.changes.forEach { it.consume() }
                        break
                    }
                    latestPos = change.position
                    dragPointerOffset = latestPos
                    change.consume()

                    val layoutInfo = gridState.layoutInfo
                    val currentIdx = findGridItemIndex(
                        visibleItems = layoutInfo.visibleItemsInfo,
                        position = latestPos,
                        allowNearestFallback = true,
                        beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                        slotItemIds = latestSlotItemIds
                    )
                    if (currentIdx != null && currentIdx != dragLastTargetIndex) {
                        dragLastTargetIndex = currentIdx
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnSelectionChange(
                            computeDragRangeIds(
                                itemIds = latestItemIds,
                                initialSelected = dragSnapshotIds,
                                anchorIndex = dragAnchorIndex,
                                currentIndex = currentIdx,
                                slotItemIds = latestSlotItemIds
                            )
                        )
                    }
                }
            } finally {
                dragAnchorIndex = -1
                dragLastTargetIndex = -1
                dragPointerOffset = null
                dragSnapshotIds = emptySet()
            }
        }
    }
}
