package com.example.photo.ui.screens.collections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.photo.data.DocumentGroup
import com.example.photo.engine.db.dao.SmartFolderFilterOption
import com.example.photo.engine.db.dao.SmartFolderLayoutMode
import com.example.photo.engine.db.dao.SmartFolderSortOption
import com.example.photo.engine.intelligence.VisualConceptStatus
import com.example.photo.engine.intelligence.VisualConceptValidator
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FrostedHeaderGridScaffold
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelAquaTeal
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelLavenderViolet
import com.example.photo.ui.theme.PastelMintEmerald
import com.example.photo.ui.theme.PastelPeachOrange
import com.example.photo.ui.theme.PastelPeriwinkle
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.PastelWarmAmber

internal data class SmartFolderVisualStyle(
    val pastelTint: Color,
    val lightTint: Color
)

internal fun resolveSmartFolderAccent(group: DocumentGroup): SmartFolderVisualStyle {
    val key = group.accentKey.ifBlank {
        when (group.id) {
            "doc_receipts" -> "mint"
            "doc_ids" -> "sky"
            "doc_bills" -> "amber"
            "doc_notes" -> "lavender"
            "doc_tickets" -> "coral"
            else -> "periwinkle"
        }
    }
    return resolveSmartFolderAccentByKey(key)
}

internal fun resolveSmartFolderAccentByKey(key: String): SmartFolderVisualStyle = when (key) {
    "mint" -> SmartFolderVisualStyle(PastelMintEmerald, Color(0xFF059669))
    "sky" -> SmartFolderVisualStyle(PastelSkyCyan, Color(0xFF0284C7))
    "amber" -> SmartFolderVisualStyle(PastelWarmAmber, Color(0xFFD97706))
    "lavender" -> SmartFolderVisualStyle(PastelLavenderViolet, Color(0xFF7C3AED))
    "coral" -> SmartFolderVisualStyle(PastelCoralRose, Color(0xFFE11D48))
    "teal" -> SmartFolderVisualStyle(PastelAquaTeal, Color(0xFF0D9488))
    "peach" -> SmartFolderVisualStyle(PastelPeachOrange, Color(0xFFEA580C))
    else -> SmartFolderVisualStyle(PastelPeriwinkle, Color(0xFF4F46E5))
}

internal fun resolveSmartFolderIcon(iconKey: String): ImageVector = when (iconKey) {
    "receipt" -> AppIcons.Document
    "badge" -> AppIcons.Person
    "bill" -> AppIcons.Document
    "note" -> AppIcons.Ocr
    "ticket" -> AppIcons.Bookmark
    "pet" -> AppIcons.Heart
    "water" -> AppIcons.CloudPhotos
    "sky" -> AppIcons.Sparkle
    "travel" -> AppIcons.LocationPin
    "food" -> AppIcons.Star
    "nature" -> AppIcons.Sparkles
    "people" -> AppIcons.Person
    "code" -> AppIcons.Ocr
    "camera" -> AppIcons.Gallery
    "star" -> AppIcons.Star
    else -> AppIcons.Folder
}

private val FOLDER_ICON_CHOICES = listOf(
    "folder" to "Folder",
    "pet" to "Pets",
    "water" to "Water",
    "sky" to "Sky",
    "travel" to "Travel",
    "food" to "Food",
    "nature" to "Nature",
    "code" to "Code",
    "camera" to "Photos",
    "star" to "Favorites",
    "people" to "People"
)

private val FOLDER_ACCENT_CHOICES = listOf(
    "mint", "sky", "amber", "lavender", "coral", "teal", "peach", "periwinkle"
)

/**
 * Overhauled Glimpse Documents & Smart Folders Screen:
 * - Built-in system folders protected (`isSystemFolder = true`, cannot be deleted)
 * - `+` Floating Glass Button -> Create/Edit Smart Folder sheet with real-time `VisualConceptValidator`
 * - Top bar Sort (`Custom Order`, `Most Items`, `A–Z`, `Recently Updated`), Filter, & Arrange (`2-Col Grid` / `1-Col List`)
 * - Long-press Drag-to-Reorder saved cleanly in SQLite (`smart_folders.sort_order`)
 * - Full Light Mode (`#F4F5F7` / `#FFFFFF`) & AMOLED `#000000` Frosted Liquid Glass parity
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentsScreen(
    documents: List<DocumentGroup>,
    allActiveItems: List<ScreenshotItem>,
    sortOption: SmartFolderSortOption,
    filterOption: SmartFolderFilterOption,
    layoutMode: SmartFolderLayoutMode,
    onSelectSortOption: (SmartFolderSortOption) -> Unit,
    onSelectFilterOption: (SmartFolderFilterOption) -> Unit,
    onToggleLayoutMode: () -> Unit,
    onCreateCustomFolder: (
        name: String,
        subtitle: String,
        iconKey: String,
        accentKey: String,
        isAutoDetectEnabled: Boolean,
        matchLabels: List<String>
    ) -> Unit,
    onUpdateCustomFolder: (
        folderId: String,
        name: String,
        subtitle: String,
        iconKey: String,
        accentKey: String,
        isAutoDetectEnabled: Boolean,
        matchLabels: List<String>
    ) -> Unit,
    onDeleteCustomFolder: (folderId: String) -> Unit,
    onReorderFolders: (orderedIds: List<String>) -> Unit,
    onDocumentClick: (DocumentGroup) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current

    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showCreateEditSheet by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<DocumentGroup?>(null) }
    var folderPendingDelete by remember { mutableStateOf<DocumentGroup?>(null) }

    val filteredDocuments = remember(documents, filterOption) {
        when (filterOption) {
            SmartFolderFilterOption.ALL -> documents
            SmartFolderFilterOption.SYSTEM_ONLY -> documents.filter { it.isSystemFolder }
            SmartFolderFilterOption.CUSTOM_ONLY -> documents.filter { !it.isSystemFolder }
            SmartFolderFilterOption.NON_EMPTY -> documents.filter { it.items.isNotEmpty() }
        }
    }

    val localFolders = remember { mutableStateListOf<DocumentGroup>() }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(filteredDocuments, draggedId) {
        if (draggedId == null) {
            localFolders.clear()
            localFolders.addAll(filteredDocuments)
        }
    }

    val commitReorderedIds: () -> Unit = {
        val visibleOrder = localFolders.map { it.id }
        if (filterOption == SmartFolderFilterOption.ALL) {
            onReorderFolders(visibleOrder)
        } else {
            val reorderedSet = visibleOrder.toSet()
            val queue = ArrayDeque(visibleOrder)
            val merged = documents.map { doc ->
                if (doc.id in reorderedSet && queue.isNotEmpty()) queue.removeFirst() else doc.id
            }
            onReorderFolders(merged)
        }
    }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF)
    else if (colors.isAmoled) Color(0xFF141416)
    else Color(0xFF1C1F24)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FrostedHeaderGridScaffold(
            featherHeight = 28.dp,
            gridTopGap = 12.dp,
            surfaceBg = colors.background,
            header = {
                GlassTopBar(
                    title = "Documents",
                    onBackClick = onBackClick,
                    actions = {
                        // 1. Sort Menu Trigger
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    imageVector = AppIcons.Sort,
                                    contentDescription = "Sort folders",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = menuContainerColor,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                SmartFolderSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                color = colors.textPrimary,
                                                fontWeight = if (option == sortOption) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (option == sortOption) {
                                            {
                                                Icon(
                                                    imageVector = AppIcons.Check,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            showSortMenu = false
                                            onSelectSortOption(option)
                                        }
                                    )
                                }
                            }
                        }

                        // 2. Filter Menu Trigger
                        Box {
                            IconButton(onClick = { showFilterMenu = true }) {
                                Box {
                                    Icon(
                                        imageVector = AppIcons.FilterTune,
                                        contentDescription = "Filter folders",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (filterOption != SmartFolderFilterOption.ALL) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(PastelMintEmerald)
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = menuContainerColor,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                SmartFolderFilterOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                color = colors.textPrimary,
                                                fontWeight = if (option == filterOption) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (option == filterOption) {
                                            {
                                                Icon(
                                                    imageVector = AppIcons.Check,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            showFilterMenu = false
                                            onSelectFilterOption(option)
                                        }
                                    )
                                }
                            }
                        }

                        // 3. Layout Arrange Toggle (2-Col Grid <-> 1-Col List)
                        IconButton(onClick = onToggleLayoutMode) {
                            Icon(
                                imageVector = if (layoutMode == SmartFolderLayoutMode.GRID_2_COL) AppIcons.ListView else AppIcons.GridView,
                                contentDescription = if (layoutMode == SmartFolderLayoutMode.GRID_2_COL) "Switch to list view" else "Switch to 2-column grid",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                // Active Filter / Reorder Hint Strip
                AnimatedVisibility(visible = filterOption != SmartFolderFilterOption.ALL || sortOption != SmartFolderSortOption.CUSTOM_ORDER) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (filterOption != SmartFolderFilterOption.ALL) {
                            SmartFilterStatusChip(
                                label = filterOption.label,
                                onClear = { onSelectFilterOption(SmartFolderFilterOption.ALL) }
                            )
                        }
                        if (sortOption != SmartFolderSortOption.CUSTOM_ORDER) {
                            SmartFilterStatusChip(
                                label = "Sort: ${sortOption.label}",
                                onClear = { onSelectSortOption(SmartFolderSortOption.CUSTOM_ORDER) }
                            )
                        }
                    }
                }
            }
        ) { topGridPadding ->
            if (localFolders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding, bottom = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Document,
                        title = "No Matching Folders",
                        description = if (filterOption == SmartFolderFilterOption.CUSTOM_ONLY) {
                            "Tap + below to create your first Smart Folder."
                        } else {
                            "Try clearing filters or create a new custom Smart Folder."
                        }
                    )
                }
            } else if (layoutMode == SmartFolderLayoutMode.GRID_2_COL) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = topGridPadding,
                        bottom = 112.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(localFolders, key = { it.id }) { doc ->
                        val isDragging = draggedId == doc.id
                        val dragScale by animateFloatAsState(
                            targetValue = if (isDragging) 1.04f else 1f,
                            label = "gridDragScale"
                        )
                        SmartDocumentFolderCard(
                            group = doc,
                            isCompactList = false,
                            isDragging = isDragging,
                            menuContainerColor = menuContainerColor,
                            onClick = { onDocumentClick(doc) },
                            onEditClick = {
                                editingFolder = doc
                                showCreateEditSheet = true
                            },
                            onDeleteClick = {
                                if (!doc.isSystemFolder) folderPendingDelete = doc
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    scaleX = dragScale
                                    scaleY = dragScale
                                    if (isDragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                    }
                                }
                                .pointerInput(doc.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedId = doc.id
                                            dragOffset = Offset.Zero
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount
                                            val draggedInfo = gridState.layoutInfo.visibleItemsInfo
                                                .find { it.key == doc.id } ?: return@detectDragGesturesAfterLongPress
                                            val centerX = draggedInfo.offset.x + draggedInfo.size.width / 2f + dragOffset.x
                                            val centerY = draggedInfo.offset.y + draggedInfo.size.height / 2f + dragOffset.y
                                            val targetInfo = gridState.layoutInfo.visibleItemsInfo.find { info ->
                                                info.key != doc.id &&
                                                    centerX in info.offset.x.toFloat()..(info.offset.x + info.size.width).toFloat() &&
                                                    centerY in info.offset.y.toFloat()..(info.offset.y + info.size.height).toFloat()
                                            }
                                            if (targetInfo != null) {
                                                val fromIdx = localFolders.indexOfFirst { it.id == doc.id }
                                                val toIdx = localFolders.indexOfFirst { it.id == targetInfo.key }
                                                if (fromIdx in localFolders.indices && toIdx in localFolders.indices && fromIdx != toIdx) {
                                                    val moved = localFolders.removeAt(fromIdx)
                                                    localFolders.add(toIdx, moved)
                                                    dragOffset = Offset(
                                                        x = dragOffset.x - (targetInfo.offset.x - draggedInfo.offset.x),
                                                        y = dragOffset.y - (targetInfo.offset.y - draggedInfo.offset.y)
                                                    )
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                            commitReorderedIds()
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                        }
                                    )
                                }
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = topGridPadding,
                        bottom = 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(localFolders, key = { it.id }) { doc ->
                        val isDragging = draggedId == doc.id
                        val dragScale by animateFloatAsState(
                            targetValue = if (isDragging) 1.03f else 1f,
                            label = "listDragScale"
                        )
                        SmartDocumentFolderCard(
                            group = doc,
                            isCompactList = true,
                            isDragging = isDragging,
                            menuContainerColor = menuContainerColor,
                            onClick = { onDocumentClick(doc) },
                            onEditClick = {
                                editingFolder = doc
                                showCreateEditSheet = true
                            },
                            onDeleteClick = {
                                if (!doc.isSystemFolder) folderPendingDelete = doc
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    scaleX = dragScale
                                    scaleY = dragScale
                                    if (isDragging) {
                                        translationY = dragOffset.y
                                    }
                                }
                                .pointerInput(doc.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedId = doc.id
                                            dragOffset = Offset.Zero
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount
                                            val draggedInfo = listState.layoutInfo.visibleItemsInfo
                                                .find { it.key == doc.id } ?: return@detectDragGesturesAfterLongPress
                                            val centerY = draggedInfo.offset + draggedInfo.size / 2f + dragOffset.y
                                            val targetInfo = listState.layoutInfo.visibleItemsInfo.find { info ->
                                                info.key != doc.id &&
                                                    centerY in info.offset.toFloat()..(info.offset + info.size).toFloat()
                                            }
                                            if (targetInfo != null) {
                                                val fromIdx = localFolders.indexOfFirst { it.id == doc.id }
                                                val toIdx = localFolders.indexOfFirst { it.id == targetInfo.key }
                                                if (fromIdx in localFolders.indices && toIdx in localFolders.indices && fromIdx != toIdx) {
                                                    val moved = localFolders.removeAt(fromIdx)
                                                    localFolders.add(toIdx, moved)
                                                    dragOffset = Offset(
                                                        x = 0f,
                                                        y = dragOffset.y - (targetInfo.offset - draggedInfo.offset)
                                                    )
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                            commitReorderedIds()
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }

        // Bottom-Right `+` Floating Glass Action Button
        val fabFill = if (colors.isDark) Color(0xEB0E0E11) else Color(0xFFFFFFFF)
        val fabBorder = if (colors.isDark) {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.14f))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.08f))
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 20.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(fabFill, CircleShape)
                .border(1.dp, fabBorder, CircleShape)
                .clickable {
                    editingFolder = null
                    showCreateEditSheet = true
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.Add,
                contentDescription = "Add Smart Folder",
                tint = colors.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }

    if (showCreateEditSheet) {
        CreateEditSmartFolderSheet(
            initialFolder = editingFolder,
            allActiveItems = allActiveItems,
            onDismiss = {
                showCreateEditSheet = false
                editingFolder = null
            },
            onSave = { name, subtitle, iconKey, accentKey, isAutoDetect, matchLabels ->
                val target = editingFolder
                if (target == null) {
                    onCreateCustomFolder(name, subtitle, iconKey, accentKey, isAutoDetect, matchLabels)
                } else {
                    onUpdateCustomFolder(target.id, name, subtitle, iconKey, accentKey, isAutoDetect, matchLabels)
                }
                showCreateEditSheet = false
                editingFolder = null
            }
        )
    }

    folderPendingDelete?.let { pending ->
        ConfirmationDialog(
            title = "Delete Smart Folder?",
            message = "Remove '${pending.title}' from Documents? Your photos stay safely in your library.",
            confirmLabel = "Delete Folder",
            isDestructive = true,
            onConfirm = {
                onDeleteCustomFolder(pending.id)
                folderPendingDelete = null
            },
            onDismiss = { folderPendingDelete = null }
        )
    }
}

@Composable
private fun SmartFilterStatusChip(
    label: String,
    onClear: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.cardFill)
            .border(1.dp, colors.border, CircleShape)
            .clickable(onClick = onClear)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            )
        )
        Icon(
            imageVector = AppIcons.Close,
            contentDescription = "Clear",
            tint = colors.textSecondary,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun SmartDocumentFolderCard(
    group: DocumentGroup,
    isCompactList: Boolean,
    isDragging: Boolean,
    menuContainerColor: Color,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val style = resolveSmartFolderAccent(group)
    val icon = resolveSmartFolderIcon(group.iconKey)
    val iconTint = if (colors.isDark) style.pastelTint.copy(alpha = 0.90f) else style.lightTint
    var showMenu by remember { mutableStateOf(false) }

    val cardBg = if (colors.isDark) {
        colors.cardFillBrush
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF9FAFB)))
    }
    val cardBorder = if (isDragging) {
        Brush.verticalGradient(
            listOf(
                if (colors.isDark) Color.White.copy(alpha = 0.55f) else Color(0x55000000),
                if (colors.isDark) Color.White.copy(alpha = 0.25f) else Color(0x28000000)
            )
        )
    } else {
        colors.cardBorderBrush
    }

    if (isCompactList) {
        Row(
            modifier = modifier
                .clip(shape)
                .background(cardBg, shape)
                .border(if (isDragging) 1.5.dp else 1.dp, cardBorder, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(style.pastelTint.copy(alpha = 0.14f))
                    .border(1.dp, style.pastelTint.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = group.title,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = group.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${group.items.size} items",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
            )
            if (group.isSystemFolder) {
                Icon(
                    imageVector = AppIcons.Lock,
                    contentDescription = "System protected folder",
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                SmartFolderOverflowMenuButton(
                    expanded = showMenu,
                    onExpandChange = { showMenu = it },
                    menuContainerColor = menuContainerColor,
                    onEditClick = onEditClick,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(cardBg, shape)
                .border(if (isDragging) 1.5.dp else 1.dp, cardBorder, shape)
                .clickable(onClick = onClick)
                .padding(14.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(style.pastelTint.copy(alpha = 0.14f))
                            .border(1.dp, style.pastelTint.copy(alpha = 0.32f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = group.title,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (group.isSystemFolder) {
                        Icon(
                            imageVector = AppIcons.Lock,
                            contentDescription = "System protected folder",
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        SmartFolderOverflowMenuButton(
                            expanded = showMenu,
                            onExpandChange = { showMenu = it },
                            menuContainerColor = menuContainerColor,
                            onEditClick = onEditClick,
                            onDeleteClick = onDeleteClick
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = group.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${group.items.size} items",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary
                        )
                    )
                    if (!group.isSystemFolder) {
                        Text(
                            text = if (group.isAutoDetectEnabled) "• Auto AI" else "• Manual",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = colors.textMuted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartFolderOverflowMenuButton(
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    menuContainerColor: Color,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box {
        IconButton(
            onClick = { onExpandChange(true) },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = AppIcons.MoreVert,
                contentDescription = "Folder options",
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
            shape = RoundedCornerShape(16.dp),
            containerColor = menuContainerColor,
            border = BorderStroke(1.dp, colors.border)
        ) {
            DropdownMenuItem(
                text = { Text("Edit Folder", color = colors.textPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Edit,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    onExpandChange(false)
                    onEditClick()
                }
            )
            DropdownMenuItem(
                text = { Text("Delete Folder", color = Color(0xFFF87171)) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Trash,
                        contentDescription = null,
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    onExpandChange(false)
                    onDeleteClick()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateEditSmartFolderSheet(
    initialFolder: DocumentGroup?,
    allActiveItems: List<ScreenshotItem>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        subtitle: String,
        iconKey: String,
        accentKey: String,
        isAutoDetectEnabled: Boolean,
        matchLabels: List<String>
    ) -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var nameInput by remember(initialFolder?.id) { mutableStateOf(initialFolder?.title.orEmpty()) }
    var subtitleInput by remember(initialFolder?.id) { mutableStateOf(initialFolder?.subtitle.orEmpty()) }
    var selectedIconKey by remember(initialFolder?.id) { mutableStateOf(initialFolder?.iconKey ?: "folder") }
    var selectedAccentKey by remember(initialFolder?.id) { mutableStateOf(initialFolder?.accentKey ?: "mint") }
    var iconChosenByUser by remember(initialFolder?.id) { mutableStateOf(initialFolder != null) }

    val validation = remember(nameInput) { VisualConceptValidator.validate(nameInput) }
    val matchingPreviewCount = remember(validation, allActiveItems) {
        if (validation.isAutoDetectSupported && validation.expandedLabels.isNotEmpty()) {
            VisualConceptValidator.findMatchingItems(allActiveItems, validation.expandedLabels).size
        } else {
            0
        }
    }

    LaunchedEffect(validation.status, validation.suggestedIconKey) {
        if (!iconChosenByUser && validation.status == VisualConceptStatus.VALID_VISUAL) {
            selectedIconKey = validation.suggestedIconKey
        }
    }

    val sheetContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val sheetBorderColor = if (!colors.isDark) Color(0x1F000000) else Color(0x28FFFFFF)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainerColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialFolder == null) "New Smart Folder" else "Edit Smart Folder",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            Text(
                text = "Name a visual subject like 'Pet', 'Water', or 'Cars' to auto-populate matching library photos.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("Folder name") },
                placeholder = { Text("e.g. Pet, Water, Cars, Food") },
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.textPrimary,
                    unfocusedBorderColor = sheetBorderColor,
                    focusedLabelColor = colors.textPrimary,
                    unfocusedLabelColor = colors.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Live VisualConceptValidator Feedback Pill
            if (validation.status != VisualConceptStatus.EMPTY) {
                val (pillBg, pillBorder, pillTextColor) = when (validation.status) {
                    VisualConceptStatus.VALID_VISUAL -> Triple(
                        PastelMintEmerald.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                        PastelMintEmerald.copy(alpha = 0.45f),
                        if (colors.isDark) PastelMintEmerald else Color(0xFF047857)
                    )
                    VisualConceptStatus.NON_VISUAL -> Triple(
                        PastelWarmAmber.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                        PastelWarmAmber.copy(alpha = 0.45f),
                        if (colors.isDark) PastelWarmAmber else Color(0xFFB45309)
                    )
                    VisualConceptStatus.GIBBERISH -> Triple(
                        PastelCoralRose.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                        PastelCoralRose.copy(alpha = 0.45f),
                        if (colors.isDark) PastelCoralRose else Color(0xFFBE123C)
                    )
                    else -> Triple(
                        colors.surfaceElevated,
                        colors.border,
                        colors.textSecondary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(pillBg)
                        .border(1.dp, pillBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val statusHeadline = when (validation.status) {
                        VisualConceptStatus.VALID_VISUAL ->
                            "✓ Visual concept recognized • Found $matchingPreviewCount matching image${if (matchingPreviewCount == 1) "" else "s"} in your library"
                        else -> "⚠ ${validation.message}"
                    }
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillTextColor
                        )
                    )
                    if (validation.status == VisualConceptStatus.VALID_VISUAL && validation.expandedLabels.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            validation.expandedLabels.take(6).forEach { chipLabel ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.cardFill)
                                        .border(1.dp, colors.border, CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            color = colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = subtitleInput,
                onValueChange = { subtitleInput = it },
                label = { Text("Subtitle (optional)") },
                placeholder = {
                    Text(
                        if (validation.isAutoDetectSupported) "Auto-detected ${validation.normalizedName} items"
                        else "Personal folder description"
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.textPrimary,
                    unfocusedBorderColor = sheetBorderColor,
                    focusedLabelColor = colors.textPrimary,
                    unfocusedLabelColor = colors.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Icon Selector Row
            Text(
                text = "Icon & Accent",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FOLDER_ICON_CHOICES.forEach { (key, desc) ->
                    val selected = selectedIconKey == key
                    val accentStyle = resolveSmartFolderAccentByKey(selectedAccentKey)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) accentStyle.pastelTint.copy(alpha = 0.22f)
                                else colors.cardFill
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accentStyle.pastelTint else colors.border,
                                shape = CircleShape
                            )
                            .clickable {
                                selectedIconKey = key
                                iconChosenByUser = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = resolveSmartFolderIcon(key),
                            contentDescription = desc,
                            tint = if (selected) (if (colors.isDark) accentStyle.pastelTint else accentStyle.lightTint) else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FOLDER_ACCENT_CHOICES.forEach { key ->
                    val style = resolveSmartFolderAccentByKey(key)
                    val selected = selectedAccentKey == key
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) style.pastelTint else style.lightTint)
                            .border(
                                width = if (selected) 2.5.dp else 0.dp,
                                color = if (selected) colors.textPrimary else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { selectedAccentKey = key }
                    )
                }
            }

            val cleanName = nameInput.trim()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (validation.isAutoDetectSupported) {
                    Button(
                        onClick = {
                            onSave(
                                cleanName,
                                subtitleInput.trim(),
                                selectedIconKey,
                                selectedAccentKey,
                                true,
                                validation.expandedLabels
                            )
                        },
                        enabled = cleanName.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (initialFolder == null) {
                                "Create & Auto-Populate ($matchingPreviewCount)"
                            } else {
                                "Save & Update Smart Matches ($matchingPreviewCount)"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (cleanName.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            onSave(
                                cleanName,
                                subtitleInput.trim(),
                                selectedIconKey,
                                selectedAccentKey,
                                false,
                                emptyList()
                            )
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (validation.isAutoDetectSupported) {
                                "Create as Manual Folder Only"
                            } else {
                                "Create Empty Manual Folder"
                            },
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
