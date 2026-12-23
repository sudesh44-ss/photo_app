package com.example.photo.ui.screens.collections

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.PersonCluster
import com.example.photo.engine.ingestion.DeviceFolderFilterPill
import com.example.photo.engine.ingestion.FolderSmartFilterEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FrostedHeaderGridScaffold
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.LocalMultiSelectCoordinator
import com.example.photo.ui.components.LocalTwoFingerPeekController
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.buildDefaultScreenshotPeekPayload
import com.example.photo.ui.components.peekAndPinchGridGestures
import com.example.photo.ui.components.photoGridDragSelection
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * Folder detail view for any directory opened from `On this device`, featuring a
 * content-aware horizontal Frosted Liquid Glass filter pill bar (`100211.jpg` style),
 * zero empty pills, an optional in-folder `People` avatar sub-row, and `Date` sectioning.
 */
@Composable
fun DeviceFolderDetailScreen(
    folderName: String,
    bucketId: String,
    items: List<ScreenshotItem>,
    allPeopleClusters: List<PersonCluster>,
    columns: Int = 3,
    onDeleteSelected: ((Set<Long>) -> Unit)? = null,
    multiSelectActions: GridMultiSelectActions? = null,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current

    var selectedFilterId by rememberSaveable(bucketId) { mutableStateOf(DeviceFolderFilterPill.ALL.id) }
    var isDateMode by rememberSaveable(bucketId) { mutableStateOf(false) }
    var selectedPersonId by rememberSaveable(bucketId) { mutableStateOf<Long?>(null) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    var cachedFolderItems by remember(bucketId) { mutableStateOf(items) }
    LaunchedEffect(bucketId, items) {
        if (items.isNotEmpty()) {
            cachedFolderItems = items
        }
    }
    val effectiveItems = if (items.isNotEmpty()) items else cachedFolderItems

    var isInitialLoading by remember(bucketId) { mutableStateOf(effectiveItems.isEmpty()) }
    LaunchedEffect(bucketId, effectiveItems.size) {
        if (effectiveItems.isNotEmpty()) {
            isInitialLoading = false
        } else if (isInitialLoading) {
            kotlinx.coroutines.delay(900L)
            isInitialLoading = false
        }
    }

    val selectedFilter = remember(selectedFilterId) {
        DeviceFolderFilterPill.entries.firstOrNull { it.id == selectedFilterId }
            ?: DeviceFolderFilterPill.ALL
    }

    val peopleInFolder = remember(effectiveItems, allPeopleClusters) {
        FolderSmartFilterEngine.extractPeopleInFolder(effectiveItems, allPeopleClusters)
    }

    val peopleImageIds = remember(peopleInFolder) {
        val ids = HashSet<Long>()
        peopleInFolder.forEach { match ->
            match.cluster.items.forEach { ids.add(it.id) }
        }
        ids
    }

    val pills = remember(items, peopleImageIds, selectedFilter, isDateMode) {
        FolderSmartFilterEngine.buildAvailableFolderFilterPills(
            items = items,
            peopleImageIds = peopleImageIds,
            selectedFilter = selectedFilter,
            isDateMode = isDateMode
        )
    }

    // Ensure selected filter stays valid if items change (e.g., deleted/trashed)
    LaunchedEffect(pills, selectedFilterId) {
        if (pills.isNotEmpty() && selectedFilter != DeviceFolderFilterPill.DATE && pills.none { it.pill == selectedFilter }) {
            selectedFilterId = DeviceFolderFilterPill.ALL.id
            selectedPersonId = null
        }
        if (selectedPersonId != null && peopleInFolder.none { it.cluster.personId == selectedPersonId }) {
            selectedPersonId = null
        }
    }

    val filteredItems = remember(items, selectedFilter, selectedPersonId, peopleImageIds, allPeopleClusters) {
        FolderSmartFilterEngine.filterFolderItems(
            items = items,
            selectedFilter = selectedFilter,
            selectedPersonId = selectedPersonId,
            peopleImageIds = peopleImageIds,
            allPeopleClusters = allPeopleClusters
        )
    }

    val dateSections = remember(filteredItems, isDateMode) {
        if (isDateMode) FolderSmartFilterEngine.groupFolderItemsByDateHeader(filteredItems)
        else emptyList()
    }

    LaunchedEffect(filteredItems) {
        if (selectedIds.isNotEmpty()) {
            val valid = filteredItems.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    val safeCols = columns.coerceAtLeast(3)
    val gap = when (safeCols) {
        2 -> 10.dp
        4 -> 4.dp
        else -> 6.dp
    }
    val radius = when (safeCols) {
        2 -> 16.dp
        4 -> 8.dp
        else -> 12.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FrostedHeaderGridScaffold(
            featherHeight = 28.dp,
            gridTopGap = 12.dp,
            surfaceBg = if (isSelectionMode) Color(0xF2000000) else colors.background,
            header = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isSelectionMode) {
                        SelectionTopBar(
                            selectedCount = selectedIds.size,
                            totalCount = filteredItems.size,
                            onCloseSelection = { selectedIds = emptySet() },
                            onSelectAllToggle = {
                                selectedIds = if (selectedIds.size >= filteredItems.size) {
                                    emptySet()
                                } else {
                                    filteredItems.map { it.id }.toSet()
                                }
                            }
                        )
                    } else {
                        GlassTopBar(
                            title = folderName,
                            onBackClick = onBackClick,
                            actions = {
                                if (filteredItems.isNotEmpty()) {
                                    IconButton(
                                        onClick = { selectedIds = filteredItems.map { it.id }.toSet() }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = "Select all",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = !isSelectionMode && pills.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(
                                    items = pills,
                                    key = { it.pill.id }
                                ) { pillItem ->
                                    val isSelected = pillItem.isSelected
                                    val selectedBg = if (colors.isDark) Color.White else Color(0xFF111111)
                                    val selectedFg = if (colors.isDark) Color(0xFF0A0A0A) else Color.White
                                    val unselectedBg = if (colors.isDark) {
                                        colors.cardFill
                                    } else {
                                        Color(0xFFF3F4F6).copy(alpha = 0.90f)
                                    }
                                    val labelText = when (pillItem.pill) {
                                        DeviceFolderFilterPill.ALL -> "All"
                                        DeviceFolderFilterPill.DATE -> "Date"
                                        else -> "${pillItem.pill.label} (${pillItem.count})"
                                    }

                                    Row(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) selectedBg else unselectedBg)
                                            .then(
                                                if (!isSelected) {
                                                    Modifier.border(1.dp, colors.border, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (pillItem.pill == DeviceFolderFilterPill.DATE) {
                                                    isDateMode = !isDateMode
                                                } else {
                                                    selectedFilterId = pillItem.pill.id
                                                    if (pillItem.pill != DeviceFolderFilterPill.PEOPLE) {
                                                        selectedPersonId = null
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = selectedFg,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = labelText,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isSelected) selectedFg else colors.textPrimary
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = selectedFilter == DeviceFolderFilterPill.PEOPLE && peopleInFolder.isNotEmpty(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(
                                        items = peopleInFolder,
                                        key = { "folder_person_${it.cluster.personId}" }
                                    ) { match ->
                                        val isPersonSelected = selectedPersonId == match.cluster.personId
                                        val ringColor = if (isPersonSelected) {
                                            if (colors.isDark) Color.White else Color(0xFF111111)
                                        } else {
                                            colors.border
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .widthIn(min = 48.dp, max = 64.dp)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedPersonId = if (isPersonSelected) {
                                                        null
                                                    } else {
                                                        match.cluster.personId
                                                    }
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .border(
                                                        width = if (isPersonSelected) 2.dp else 1.dp,
                                                        color = ringColor,
                                                        shape = CircleShape
                                                    )
                                                    .padding(2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PersonCircularAvatar(
                                                    avatarPath = match.cluster.effectiveAvatarPath,
                                                    fallbackItem = match.cluster.coverItem,
                                                    size = 38.dp
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = match.cluster.displayName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isPersonSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isPersonSelected) colors.textPrimary else colors.textSecondary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { topGridPadding ->
            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding),
                    contentAlignment = Alignment.Center
                ) {
                    if (isInitialLoading && effectiveItems.isEmpty()) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = colors.textPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    } else {
                        EmptyState(
                            icon = AppIcons.Folder,
                            title = if (items.isEmpty()) "Folder is Empty" else "No Matching ${selectedFilter.label}",
                            description = if (items.isEmpty()) {
                                "No photos or videos found in $folderName."
                            } else {
                                "Try selecting another filter pill above."
                            }
                        )
                    }
                }
            } else if (!isDateMode) {
                ScreenshotGrid(
                    items = filteredItems,
                    columns = safeCols,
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
                    fastScrollTopPadding = topGridPadding,
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = topGridPadding,
                        bottom = if (isSelectionMode) 116.dp else AppSpacing.subScreenBottomPadding
                    )
                )
            } else {
                val folderContext = androidx.compose.ui.platform.LocalContext.current
                val folderPeekController = LocalTwoFingerPeekController.current
                val folderCoordinator = LocalMultiSelectCoordinator.current
                val dateGridState = rememberLazyGridState()
                val flatIds = remember(dateSections) {
                    dateSections.flatMap { section -> section.items.map { it.id } }
                }
                val dateSlotItems = remember(dateSections) {
                    buildList<ScreenshotItem?> {
                        dateSections.forEach { section ->
                            add(null)
                            addAll(section.items)
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = dateGridState,
                        columns = GridCells.Fixed(safeCols),
                        contentPadding = PaddingValues(
                            start = AppSpacing.sm,
                            end = AppSpacing.sm,
                            top = topGridPadding,
                            bottom = if (isSelectionMode) 116.dp else AppSpacing.subScreenBottomPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        modifier = Modifier
                            .fillMaxSize()
                            .photoGridDragSelection(
                                gridState = dateGridState,
                                itemIds = flatIds,
                                selectedIds = selectedIds,
                                isSelectionMode = isSelectionMode,
                                onSelectionChange = { selectedIds = it }
                            )
                            .peekAndPinchGridGestures(
                                gridState = dateGridState,
                                peekEnabled = folderPeekController != null,
                                peekController = folderPeekController,
                                itemResolver = { slotIdx ->
                                    dateSlotItems.getOrNull(slotIdx)?.let { resolved ->
                                        buildDefaultScreenshotPeekPayload(
                                            item = resolved,
                                            context = folderContext,
                                            coordinator = folderCoordinator,
                                            onSelectItem = {
                                                selectedIds = if (resolved.id in selectedIds) {
                                                    selectedIds - resolved.id
                                                } else {
                                                    selectedIds + resolved.id
                                                }
                                            }
                                        )
                                    }
                                },
                                pinchEnabled = false
                            )
                    ) {
                        dateSections.forEach { section ->
                            item(
                                key = "folder_date_${section.dayEpoch}",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                val secIds = section.items.map { it.id }.toSet()
                                val allSecSelected = secIds.isNotEmpty() && secIds.all { it in selectedIds }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 4.dp, start = 4.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = section.headerLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${section.items.size} item${if (section.items.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = colors.textSecondary
                                            )
                                        )
                                    }
                                    GlassPill(
                                        text = if (allSecSelected) "Selected" else "Select",
                                        isSelected = allSecSelected,
                                        onClick = {
                                            selectedIds = if (allSecSelected) {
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
                                key = { item -> "folder_${section.dayEpoch}_${item.id}" }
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
                                    cornerRadius = radius,
                                    enableLongClickGesture = false
                                )
                            }
                        }
                    }

                    if (filteredItems.size > 15) {
                        GlassFastScrollbar(
                            gridState = dateGridState,
                            itemCount = filteredItems.size + dateSections.size,
                            showAlphabetBubble = false,
                            topPadding = topGridPadding,
                            bottomPadding = if (isSelectionMode) 112.dp else 92.dp,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }

        val resolvedActions = (multiSelectActions ?: GridMultiSelectActions(
            onMoveToRecycleBin = { ids -> onDeleteSelected?.invoke(ids) }
        ))

        GlimpseMultiSelectDock(
            isVisible = isSelectionMode,
            selectedItems = remember(filteredItems, selectedIds) {
                filteredItems.filter { it.id in selectedIds }
            },
            selectedIds = selectedIds,
            actions = resolvedActions,
            onClearSelection = { selectedIds = emptySet() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
