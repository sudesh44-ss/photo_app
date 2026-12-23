package com.example.photo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.photo.engine.ai.BurstStackManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.photo.engine.security.findFragmentActivity
import com.example.photo.engine.performance.ObserveUiScrollInteraction
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.TimelineGridEntry
import com.example.photo.model.TimelineGrouper
import com.example.photo.model.TimelineZoomLevel
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import kotlinx.coroutines.delay

/**
 * Computes contiguous selected ID set when drag-selecting across rows between [anchorIndex] and [currentIndex].
 */
internal fun computeDragSelectionIds(
    items: List<ScreenshotItem>,
    initialSelected: Set<Long>,
    anchorIndex: Int,
    currentIndex: Int
): Set<Long> = computeDragRangeIds(
    itemIds = items.map { it.id },
    initialSelected = initialSelected,
    anchorIndex = anchorIndex,
    currentIndex = currentIndex
)

/**
 * Reusable Pinchable Calendar Timeline Grid (`591014ba...jpg`, `100520.jpg`, `100519.jpg`):
 * - Two-finger non-blocking pinch-to-zoom smoothly transitions across `COMFORTABLE_DAY` (`2` cols),
 *   `COMPACT_DAY` (`3` cols, default), `MONTH_OVERVIEW` (`5` cols), and `YEAR_OVERVIEW` (`6` cols)
 *   while preserving exact scroll anchor timestamp.
 * - Calendar Day / Month / Year headers with circular 1-tap Group-Select (`✓`) checkmark button.
 * - Drag-to-select across rows & frosted `↕` fast-scroll thumb with floating date/month pill.
 */
@Composable
fun ScreenshotGrid(
    items: List<ScreenshotItem>,
    columns: Int = 3,
    selectedIds: Set<Long> = emptySet(),
    isSelectionMode: Boolean = false,
    onItemClick: (ScreenshotItem) -> Unit,
    onItemLongClick: (ScreenshotItem) -> Unit = {},
    onDragSelectChange: ((Set<Long>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.md),
    emptyMessage: String = "No screenshots found",
    emptyActionLabel: String? = null,
    onEmptyActionClick: (() -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    showFastScroll: Boolean = true,
    fastScrollTopPadding: Dp = 8.dp,
    enableTimelinePinch: Boolean = true,
    onToggleGroupSelect: ((Set<Long>) -> Unit)? = null,
    jumpToItemId: Long? = null,
    jumpToDateMillis: Long? = null,
    onConsumeJumpToItem: (() -> Unit)? = null
) {
    if (items.isEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            EmptyState(
                icon = AppIcons.Gallery,
                title = "Library is Empty",
                description = emptyMessage,
                actionLabel = emptyActionLabel,
                onActionClick = onEmptyActionClick
            )
        }
    } else {
        var zoomLevel by remember(columns) {
            mutableStateOf(
                if (enableTimelinePinch) TimelineZoomLevel.fromColumnPreference(columns)
                else TimelineZoomLevel.COMPACT_DAY
            )
        }
        var livePinchScale by remember { mutableFloatStateOf(1f) }
        var showZoomBadge by remember { mutableStateOf(false) }
        var hasPinchChanged by remember { mutableStateOf(false) }
        var pendingAnchorTs by remember { mutableLongStateOf(0L) }

        LaunchedEffect(zoomLevel) {
            if (hasPinchChanged) {
                showZoomBadge = true
                delay(1100L)
                showZoomBadge = false
            }
        }

        val activeColumns = if (enableTimelinePinch) zoomLevel.columns else columns
        val tileAspectRatio = if (enableTimelinePinch) zoomLevel.tileAspectRatio else 1f

        val timeline = remember(items, zoomLevel, enableTimelinePinch) {
            if (enableTimelinePinch) {
                TimelineGrouper.buildTimelineEntries(items, zoomLevel)
            } else {
                null
            }
        }

        // Preserve user's scroll position at the first visible item's timestamp across zoom switches
        LaunchedEffect(zoomLevel, timeline) {
            val entries = timeline?.entries ?: return@LaunchedEffect
            val ts = pendingAnchorTs
            if (ts > 0L) {
                val targetSlot = TimelineGrouper.findAnchorSlotIndex(entries, ts)
                pendingAnchorTs = 0L
                gridState.scrollToItem(targetSlot)
            }
        }

        val gap = when {
            activeColumns <= 2 -> 10.dp
            activeColumns >= 5 -> 3.dp
            activeColumns == 4 -> 4.dp
            else -> 6.dp
        }
        val radius = when {
            activeColumns <= 2 -> 16.dp
            activeColumns >= 5 -> 6.dp
            activeColumns == 4 -> 8.dp
            else -> 12.dp
        }

        val itemIds = remember(items) { items.map { it.id } }
        val slotMediaIds = timeline?.slotMediaIds
        val burstCountById by produceState<Map<Long, Int>>(initialValue = emptyMap(), items) {
            value = withContext(Dispatchers.Default) {
                val map = HashMap<Long, Int>()
                BurstStackManager.buildBurstStacks(items).forEach { stack ->
                    stack.items.forEach { member -> map[member.id] = stack.count }
                }
                map
            }
        }

        val animatedScale by animateFloatAsState(
            targetValue = livePinchScale.coerceIn(0.88f, 1.14f),
            label = "timelinePinchVisualScale"
        )
        var highlightedJumpId by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(jumpToItemId, jumpToDateMillis, timeline, items) {
            val targetId = jumpToItemId
            val targetDateMs = jumpToDateMillis
            if (targetId == null && targetDateMs == null) return@LaunchedEffect

            val listReady = (timeline?.entries?.isNotEmpty() == true) || items.isNotEmpty()
            if (!listReady) return@LaunchedEffect

            var targetSlotIdx = if (targetId != null) {
                if (timeline != null) {
                    timeline.entries.indexOfFirst { it is TimelineGridEntry.Media && it.item.id == targetId }
                } else {
                    items.indexOfFirst { it.id == targetId }
                }
            } else -1

            // Fallback: match closest item/header on the same calendar day (or nearest older date)
            if (targetSlotIdx < 0 && targetDateMs != null && targetDateMs > 0L) {
                val targetCal = java.util.Calendar.getInstance().apply { timeInMillis = targetDateMs }
                val ty = targetCal.get(java.util.Calendar.YEAR)
                val td = targetCal.get(java.util.Calendar.DAY_OF_YEAR)
                val entryCal = java.util.Calendar.getInstance()
                if (timeline != null) {
                    targetSlotIdx = timeline.entries.indexOfFirst { entry ->
                        val ts = when (entry) {
                            is TimelineGridEntry.Header -> entry.timestampMs
                            is TimelineGridEntry.Media -> entry.timestampMs
                        }
                        if (ts <= 0L) return@indexOfFirst false
                        entryCal.timeInMillis = ts
                        entryCal.get(java.util.Calendar.YEAR) == ty &&
                            entryCal.get(java.util.Calendar.DAY_OF_YEAR) == td
                    }
                    if (targetSlotIdx < 0) {
                        targetSlotIdx = timeline.entries.indexOfFirst { entry ->
                            val ts = when (entry) {
                                is TimelineGridEntry.Header -> entry.timestampMs
                                is TimelineGridEntry.Media -> entry.timestampMs
                            }
                            ts in 1L..targetDateMs
                        }
                    }
                } else {
                    targetSlotIdx = items.indexOfFirst { it.dateAdded in 1L..targetDateMs }
                }
            }

            if (targetSlotIdx >= 0) {
                val dist = kotlin.math.abs(gridState.firstVisibleItemIndex - targetSlotIdx)
                if (dist > 24) {
                    gridState.scrollToItem(targetSlotIdx)
                } else {
                    gridState.animateScrollToItem(targetSlotIdx)
                }
                if (targetId != null) {
                    highlightedJumpId = targetId
                    delay(1200L)
                    highlightedJumpId = null
                }
                onConsumeJumpToItem?.invoke()
            } else {
                onConsumeJumpToItem?.invoke()
            }
        }

        fun captureCurrentAnchorTimestamp() {
            val entries = timeline?.entries ?: return
            val firstIdx = gridState.firstVisibleItemIndex.coerceIn(0, entries.lastIndex)
            pendingAnchorTs = when (val entry = entries[firstIdx]) {
                is TimelineGridEntry.Header -> entry.timestampMs
                is TimelineGridEntry.Media -> entry.timestampMs
            }
        }

        val context = LocalContext.current
        val gridView = LocalView.current
        val haptics = LocalHapticFeedback.current
        val peekController = LocalTwoFingerPeekController.current
        val multiSelectCoordinator = LocalMultiSelectCoordinator.current
        val selectedItemsList = remember(items, selectedIds) {
            if (selectedIds.isEmpty()) emptyList() else items.filter { it.id in selectedIds }
        }

        var gridModifier = Modifier.fillMaxSize()
        if (onDragSelectChange != null) {
            gridModifier = gridModifier.photoGridDragSelection(
                gridState = gridState,
                itemIds = itemIds,
                selectedIds = selectedIds,
                isSelectionMode = isSelectionMode,
                onSelectionChange = onDragSelectChange,
                slotItemIds = slotMediaIds,
                onTryCrossAppDrag = { slotIdx ->
                    val targetItem = if (timeline != null) {
                        (timeline.entries.getOrNull(slotIdx) as? TimelineGridEntry.Media)?.item
                    } else {
                        items.getOrNull(slotIdx)
                    }
                    if (targetItem == null || targetItem.isHidden || targetItem.isRecycled) {
                        false
                    } else {
                        val isMultiWindow = context.findFragmentActivity()?.isInMultiWindowMode == true
                        val shouldDrag = (targetItem.id in selectedIds && selectedIds.isNotEmpty()) || isMultiWindow
                        if (!shouldDrag) {
                            false
                        } else {
                            val batch = MediaDragAndDropHelper.resolveDragBatch(targetItem, selectedItemsList)
                            val preview = MediaDragAndDropHelper.findCachedThumbnailBitmap(context, targetItem)
                            val started = MediaDragAndDropHelper.launchSystemDrag(
                                view = gridView,
                                context = context,
                                items = batch,
                                previewBitmap = preview
                            )
                            if (started) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            started
                        }
                    }
                }
            )
        }
        gridModifier = gridModifier.peekAndPinchGridGestures(
            gridState = gridState,
            peekEnabled = peekController != null,
            peekController = peekController,
            itemResolver = { slotIndex ->
                val targetItem = if (timeline != null) {
                    (timeline.entries.getOrNull(slotIndex) as? TimelineGridEntry.Media)?.item
                } else {
                    items.getOrNull(slotIndex)
                }
                targetItem?.let { resolved ->
                    buildDefaultScreenshotPeekPayload(
                        item = resolved,
                        context = context,
                        coordinator = multiSelectCoordinator,
                        onSelectItem = {
                            if (onDragSelectChange != null) {
                                val next = if (resolved.id in selectedIds) {
                                    selectedIds - resolved.id
                                } else {
                                    selectedIds + resolved.id
                                }
                                onDragSelectChange(next)
                            } else {
                                onItemLongClick(resolved)
                            }
                        }
                    )
                }
            },
            pinchEnabled = enableTimelinePinch && timeline != null,
            onPinchProgress = { livePinchScale = it },
            onZoomIn = {
                val next = zoomLevel.zoomIn()
                if (next != zoomLevel) {
                    hasPinchChanged = true
                    captureCurrentAnchorTimestamp()
                    zoomLevel = next
                }
            },
            onZoomOut = {
                val next = zoomLevel.zoomOut(timeline?.hasMultipleYears ?: false)
                if (next != zoomLevel) {
                    hasPinchChanged = true
                    captureCurrentAnchorTimestamp()
                    zoomLevel = next
                }
            },
            onPinchEnd = { livePinchScale = 1f }
        )

        ObserveUiScrollInteraction(
            isInteracting = gridState.isScrollInProgress,
            sourceKey = "screenshot_grid"
        )

        Box(modifier = modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(activeColumns),
                modifier = gridModifier.graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                },
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                if (timeline != null) {
                    items(
                        items = timeline.entries,
                        key = { it.stableKey },
                        contentType = { entry ->
                            when (entry) {
                                is TimelineGridEntry.Header -> "timeline_header"
                                is TimelineGridEntry.Media -> "media_tile"
                            }
                        },
                        span = { entry ->
                            when (entry) {
                                is TimelineGridEntry.Header -> GridItemSpan(maxLineSpan)
                                is TimelineGridEntry.Media -> GridItemSpan(1)
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is TimelineGridEntry.Header -> {
                                val groupCount = entry.itemIds.size
                                val selectedInGroup = if (groupCount == 0) 0 else entry.itemIds.count { it in selectedIds }
                                val allGroupSelected = groupCount > 0 && selectedInGroup == groupCount
                                val partialGroupSelected = selectedInGroup in 1 until groupCount

                                TimelineCalendarHeader(
                                    title = entry.title,
                                    allGroupSelected = allGroupSelected,
                                    partialGroupSelected = partialGroupSelected,
                                    onToggleGroupSelect = {
                                        when {
                                            onToggleGroupSelect != null -> onToggleGroupSelect(entry.itemIds)
                                            onDragSelectChange != null -> {
                                                val updated = if (allGroupSelected) {
                                                    selectedIds - entry.itemIds
                                                } else {
                                                    selectedIds + entry.itemIds
                                                }
                                                onDragSelectChange(updated)
                                            }
                                            else -> {
                                                val toFlip = if (allGroupSelected) entry.itemIds else (entry.itemIds - selectedIds)
                                                toFlip.forEach { targetId ->
                                                    items.find { it.id == targetId }?.let(onItemLongClick)
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            is TimelineGridEntry.Media -> {
                                val item = entry.item
                                val tileDragBatch = remember(item.id, selectedItemsList) {
                                    MediaDragAndDropHelper.resolveDragBatch(item, selectedItemsList)
                                }
                                val isHighlighted = highlightedJumpId == item.id
                                Box(
                                    modifier = if (isHighlighted) {
                                        Modifier
                                            .graphicsLayer {
                                                scaleX = 1.04f
                                                scaleY = 1.04f
                                            }
                                            .border(2.5.dp, Color(0xFF38BDF8), RoundedCornerShape(radius))
                                    } else {
                                        Modifier
                                    }
                                ) {
                                    ScreenshotGridItem(
                                        item = item,
                                        isSelected = item.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        onClick = { onItemClick(item) },
                                        onLongClick = { onItemLongClick(item) },
                                        cornerRadius = radius,
                                        enableLongClickGesture = (onDragSelectChange == null),
                                        tileAspectRatio = tileAspectRatio,
                                        burstCount = burstCountById[item.id] ?: 0,
                                        dragItems = tileDragBatch
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = items,
                        key = { it.id },
                        contentType = { "media_tile" }
                    ) { item ->
                        val tileDragBatch = remember(item.id, selectedItemsList) {
                            MediaDragAndDropHelper.resolveDragBatch(item, selectedItemsList)
                        }
                        ScreenshotGridItem(
                            item = item,
                            isSelected = item.id in selectedIds,
                            isSelectionMode = isSelectionMode,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) },
                            cornerRadius = radius,
                            enableLongClickGesture = (onDragSelectChange == null),
                            burstCount = burstCountById[item.id] ?: 0,
                            dragItems = tileDragBatch
                        )
                    }
                }
            }

            if (showFastScroll && items.size > 12) {
                val totalSlots = timeline?.entries?.size ?: items.size
                GlassFastScrollbar(
                    gridState = gridState,
                    itemCount = totalSlots,
                    showAlphabetBubble = false,
                    showDoubleArrowThumb = timeline != null,
                    showTimelineDatePill = timeline != null,
                    bubbleTextProvider = timeline?.let { tl ->
                        { slotIdx ->
                            tl.indexToFastScrollLabel.getOrElse(slotIdx.coerceIn(0, tl.indexToFastScrollLabel.lastIndex)) { "" }
                        }
                    },
                    topPadding = fastScrollTopPadding,
                    bottomPadding = if (isSelectionMode) 112.dp else 92.dp,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            if (enableTimelinePinch) {
                TimelineZoomModeBadge(
                    visible = showZoomBadge,
                    label = zoomLevel.label,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = fastScrollTopPadding + 8.dp)
                )
            }
        }
    }
}
