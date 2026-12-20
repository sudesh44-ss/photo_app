package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ingestion.OldImagesTimelineSection
import com.example.photo.engine.ingestion.SimilarityGroupingEngine
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.BulkCategoryTagDialog
import com.example.photo.ui.components.BulkCollectionDialog
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.components.SelectionToolbar
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class OldImagesMediaFilter(val label: String) {
    ALL("All Old"),
    SCREENSHOTS("Screenshots"),
    CAMERA_AND_PHOTOS("Photos & Media")
}

/**
 * Smart Collection detail screen for images older than 3 months (90 days).
 * Supports all standard folder actions (Select, Sort, Filter, Search, Share, Album, Tag,
 * Hide, Recycle Bin) plus a dedicated `Date & Year` chronological timeline (newest-old down
 * to oldest years) with sticky Month/Year section headers and a right-edge Date/Year scrubber.
 */
@Composable
fun OldImagesScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onFavoriteSelected: (Set<Long>) -> Unit = {},
    onAddToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onAssignCategorySelected: (Set<Long>, String?) -> Unit = { _, _ -> },
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    onHideSelected: (Set<Long>) -> Unit = {},
    onUnhideSelected: (Set<Long>) -> Unit = {},
    onDeleteSelected: (Set<Long>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val timelineGridState = rememberLazyGridState()
    val compactGridState = rememberLazyGridState()

    var isDateYearMode by remember { mutableStateOf(true) }
    var mediaFilter by remember { mutableStateOf(OldImagesMediaFilter.ALL) }
    var sortOrder by remember { mutableStateOf(SortOrder.RECENTLY_ADDED) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showSelectionDeleteDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }

    val isSelectionMode = selectedIds.isNotEmpty()
    BackHandler(enabled = isSelectionMode || showSearchBar) {
        when {
            isSelectionMode -> selectedIds = emptySet()
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
        }
    }

    val filteredItems = remember(items, mediaFilter, searchQuery, sortOrder, isDateYearMode) {
        val base = items.filter { item ->
            val matchesFilter = when (mediaFilter) {
                OldImagesMediaFilter.ALL -> true
                OldImagesMediaFilter.SCREENSHOTS -> item.isScreenshot
                OldImagesMediaFilter.CAMERA_AND_PHOTOS -> !item.isScreenshot
            }
            if (!matchesFilter) return@filter false
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return@filter true
            item.filename.lowercase(Locale.ROOT).contains(q) ||
                item.aiTitle?.lowercase(Locale.ROOT)?.contains(q) == true ||
                item.ocrText?.lowercase(Locale.ROOT)?.contains(q) == true ||
                item.tags.any { it.lowercase(Locale.ROOT).contains(q) }
        }
        if (isDateYearMode) {
            when (sortOrder) {
                SortOrder.OLDEST -> base.sortedBy { it.dateAdded }
                else -> base.sortedByDescending { it.dateAdded }
            }
        } else {
            when (sortOrder) {
                SortOrder.RECENTLY_ADDED -> base.sortedByDescending { it.dateAdded }
                SortOrder.OLDEST -> base.sortedBy { it.dateAdded }
                SortOrder.NAME -> base.sortedBy { it.filename.lowercase(Locale.ROOT) }
                SortOrder.RELEVANCE -> base
                SortOrder.RECENTLY_ANALYZED -> base.sortedByDescending { it.analysisTimestamp ?: 0L }
            }
        }
    }

    val timelineSections: List<OldImagesTimelineSection> = remember(filteredItems, isDateYearMode, sortOrder) {
        if (!isDateYearMode) emptyList()
        else {
            val sections = SimilarityGroupingEngine.buildOldImagesTimelineSections(filteredItems)
            if (sortOrder == SortOrder.OLDEST) sections.reversed() else sections
        }
    }

    // Track header grid indices & label per grid index for floating sticky badge + Year/Date fast scrubber
    val gridIndexToLabel = remember(timelineSections) {
        val map = LinkedHashMap<Int, String>()
        var cursor = 0
        for (sec in timelineSections) {
            map[cursor] = "${sec.headerTitle} • ${sec.dateRangeSubtitle}"
            cursor += 1
            for (ignored in sec.items) {
                map[cursor] = sec.shortBadgeLabel
                cursor += 1
            }
        }
        map
    }
    val totalGridSlots = remember(timelineSections, filteredItems) {
        filteredItems.size + timelineSections.size
    }
    val currentStickyHeaderLabel by remember(timelineSections, gridIndexToLabel, timelineGridState) {
        derivedStateOf {
            if (timelineSections.isEmpty()) ""
            else {
                val idx = timelineGridState.firstVisibleItemIndex
                gridIndexToLabel[idx]
                    ?: gridIndexToLabel.entries.lastOrNull { it.key <= idx }?.value
                    ?: "${timelineSections.first().headerTitle} • ${timelineSections.first().dateRangeSubtitle}"
            }
        }
    }

    val totalBytes = remember(filteredItems) { filteredItems.sumOf { it.sizeBytes } }
    val gap = when (columns) {
        2 -> 10.dp
        4 -> 4.dp
        else -> 6.dp
    }
    val radius = when (columns) {
        2 -> 16.dp
        4 -> 8.dp
        else -> 12.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Old Images",
                onBackClick = {
                    if (isSelectionMode) selectedIds = emptySet() else onBackClick()
                },
                actions = {
                    IconButton(onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) searchQuery = ""
                    }) {
                        Icon(
                            imageVector = if (showSearchBar) AppIcons.Close else AppIcons.Search,
                            contentDescription = "Search",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (!isSelectionMode && filteredItems.isNotEmpty()) {
                        IconButton(onClick = { selectedIds = setOf(filteredItems.first().id) }) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Select",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            AnimatedVisibility(visible = showSearchBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = 6.dp)
                        .clip(CircleShape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search old images by name, text, or tag...",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary.copy(alpha = 0.7f))
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.textPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Clear search",
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            // Summary + Date & Year Arrangement + Folder Filter Pills
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${filteredItems.size} item${if (filteredItems.size == 1) "" else "s"} older than 3 months • ${formatOldBytes(totalBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPill(
                        text = "Date & Year",
                        isSelected = isDateYearMode,
                        leadingIcon = AppIcons.History,
                        onClick = { isDateYearMode = !isDateYearMode }
                    )
                    OldImagesMediaFilter.entries.forEach { f ->
                        GlassPill(
                            text = f.label,
                            isSelected = mediaFilter == f,
                            onClick = { mediaFilter = f }
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.History,
                        title = "No Old Images Yet",
                        description = "Images older than 3 months (90 days) will appear here grouped cleanly by Date & Year."
                    )
                }
            } else if (!isDateYearMode) {
                ScreenshotGrid(
                    items = filteredItems,
                    columns = columns,
                    gridState = compactGridState,
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                        } else if (onScreenshotWithContextClick != null) {
                            onScreenshotWithContextClick(item, filteredItems)
                        } else {
                            onScreenshotClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                    },
                    onDragSelectChange = { selectedIds = it },
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = AppSpacing.xs,
                        bottom = if (isSelectionMode) 108.dp else AppSpacing.subScreenBottomPadding
                    ),
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyVerticalGrid(
                        state = timelineGridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = AppSpacing.sm,
                            end = AppSpacing.sm,
                            top = 34.dp,
                            bottom = if (isSelectionMode) 108.dp else AppSpacing.subScreenBottomPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        timelineSections.forEach { section ->
                            item(
                                key = "old_hdr_${section.sectionKey}",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                val secIds = section.items.map { it.id }.toSet()
                                val allInSecSelected = secIds.isNotEmpty() && secIds.all { it in selectedIds }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp, bottom = 4.dp, start = 4.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = section.headerTitle,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${section.dateRangeSubtitle} • ${section.items.size} item${if (section.items.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = colors.textSecondary
                                            )
                                        )
                                    }
                                    GlassPill(
                                        text = if (allInSecSelected) "Selected" else "Select",
                                        isSelected = allInSecSelected,
                                        onClick = {
                                            selectedIds = if (allInSecSelected) {
                                                selectedIds - secIds
                                            } else {
                                                selectedIds + secIds
                                            }
                                        }
                                    )
                                }
                            }

                            items(
                                items = section.items,
                                key = { item -> "old_${section.sectionKey}_${item.id}" }
                            ) { item ->
                                ScreenshotGridItem(
                                    item = item,
                                    isSelected = item.id in selectedIds,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (item.id in selectedIds) {
                                                selectedIds - item.id
                                            } else {
                                                selectedIds + item.id
                                            }
                                        } else if (onScreenshotWithContextClick != null) {
                                            onScreenshotWithContextClick(item, filteredItems)
                                        } else {
                                            onScreenshotClick(item)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (item.id in selectedIds) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    },
                                    cornerRadius = radius
                                )
                            }
                        }
                    }

                    // Sticky floating Month / Year banner anchored over the scrolling timeline
                    if (currentStickyHeaderLabel.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = AppSpacing.md, vertical = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (colors.isDark) Color(0xD90E0E13) else Color(0xEBFFFFFF)
                                )
                                .border(1.dp, colors.cardBorderBrush, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = currentStickyHeaderLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Right-Edge Year / Date Fast Scrubber (↕)
                    if (totalGridSlots > 12) {
                        OldImagesYearDateScrubber(
                            gridState = timelineGridState,
                            totalItems = totalGridSlots,
                            labelForIndex = { idx ->
                                gridIndexToLabel[idx]
                                    ?: gridIndexToLabel.entries.lastOrNull { it.key <= idx }?.value
                                    ?: timelineSections.firstOrNull()?.shortBadgeLabel.orEmpty()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(top = 36.dp, bottom = if (isSelectionMode) 112.dp else 92.dp)
                        )
                    }
                }
            }
        }

        SelectionToolbar(
            selectedCount = selectedIds.size,
            totalCount = filteredItems.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedIds = emptySet() },
            onSelectAllToggle = {
                selectedIds = if (selectedIds.size == filteredItems.size) {
                    emptySet()
                } else {
                    filteredItems.map { it.id }.toSet()
                }
            },
            onShareClick = {
                val selectedItems = filteredItems.filter { it.id in selectedIds }
                ShareHelper.shareImages(context, selectedItems)
            },
            onFavoriteClick = {
                onFavoriteSelected(selectedIds)
                Toast.makeText(context, "Favorited ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                selectedIds = emptySet()
            },
            onAddToCollectionClick = { showCollectionDialog = true },
            onAssignCategoryClick = { showCategoryTagDialog = true },
            onHideClick = {
                val targetIds = selectedIds
                val count = targetIds.size
                onHideSelected(targetIds)
                selectedIds = emptySet()
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "$count photo${if (count > 1) "s" else ""} moved to Hidden Photos",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        onUnhideSelected(targetIds)
                    }
                }
            },
            onDeleteClick = { showSelectionDeleteDialog = true },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        com.example.photo.ui.components.GlimpseGlassToastHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 84.dp else 16.dp)
        )
    }

    if (showSortSheet) {
        SortSheet(
            currentSort = sortOrder,
            onSelectSort = {
                sortOrder = it
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false }
        )
    }

    if (showSelectionDeleteDialog && selectedIds.isNotEmpty()) {
        ConfirmationDialog(
            title = "Move ${selectedIds.size} Old Image${if (selectedIds.size == 1) "" else "s"} to Recycle Bin?",
            message = "Selected images older than 3 months will be moved to the Recycle Bin and kept for 30 days.",
            confirmLabel = "Move to Bin",
            isDestructive = true,
            onConfirm = {
                onDeleteSelected(selectedIds)
                selectedIds = emptySet()
                showSelectionDeleteDialog = false
            },
            onDismiss = { showSelectionDeleteDialog = false }
        )
    }

    if (showCollectionDialog) {
        BulkCollectionDialog(
            selectedCount = selectedIds.size,
            collections = collections,
            onAddToCollection = { colId ->
                onAddToCollectionSelected(selectedIds, colId)
                selectedIds = emptySet()
            },
            onMoveToCollection = { colId ->
                onMoveToCollectionSelected(selectedIds, colId)
                selectedIds = emptySet()
            },
            onCreateCollection = onCreateCollection,
            onDismiss = { showCollectionDialog = false }
        )
    }

    if (showCategoryTagDialog) {
        BulkCategoryTagDialog(
            selectedCount = selectedIds.size,
            categories = categories,
            allExistingTags = allExistingTags,
            onAssignCategory = { catId ->
                onAssignCategorySelected(selectedIds, catId)
                selectedIds = emptySet()
            },
            onCreateAndAssignCategory = { catName ->
                onCreateAndAssignCategorySelected(selectedIds, catName)
                selectedIds = emptySet()
            },
            onAddTags = { tags ->
                onAddTagsSelected(selectedIds, tags)
                selectedIds = emptySet()
            },
            onDismiss = { showCategoryTagDialog = false }
        )
    }
}

@Composable
private fun OldImagesYearDateScrubber(
    gridState: LazyGridState,
    totalItems: Int,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction by remember(gridState, totalItems, isDragging, dragFraction) {
        derivedStateOf {
            if (isDragging) dragFraction
            else if (totalItems <= 1) 0f
            else (gridState.firstVisibleItemIndex.toFloat() / (totalItems - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val thumbSizePx = with(density) { 42.dp.toPx() }
    val thumbOffsetY = ((trackHeightPx - thumbSizePx).coerceAtLeast(1f) * activeFraction).roundToInt()
    val activeIdx = (activeFraction * (totalItems - 1).coerceAtLeast(0)).roundToInt()
    val bubbleText = labelForIndex(activeIdx)

    Box(
        modifier = modifier
            .width(34.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(totalItems) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.y / trackHeightPx).coerceIn(0f, 1f)
                        dragFraction = frac
                        val idx = (frac * (totalItems - 1).coerceAtLeast(0)).roundToInt()
                        scope.launch { gridState.scrollToItem(idx) }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.y / trackHeightPx).coerceIn(0f, 1f)
                        dragFraction = frac
                        val idx = (frac * (totalItems - 1).coerceAtLeast(0)).roundToInt()
                        scope.launch { gridState.scrollToItem(idx) }
                    }
                )
            }
    ) {
        if (isDragging && bubbleText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(-with(density) { 44.dp.roundToPx() }, thumbOffsetY) }
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xF0111218) else Color(0xF2FFFFFF))
                    .border(1.dp, colors.cardBorderBrush, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = bubbleText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-with(density) { 4.dp.roundToPx() }, thumbOffsetY) }
                .size(width = 24.dp, height = 42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (colors.isDark) Color(0xD9191B22) else Color(0xEBFFFFFF))
                .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "↕",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
        }
    }
}

private fun formatOldBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
