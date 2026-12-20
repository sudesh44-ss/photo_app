package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FrostedHeaderGridScaffold
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.ShareHelper

/**
 * AMOLED Liquid Glass Collection Detail Screen.
 * Full multi-select mode, sorting, and action dock matching LibraryScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailScreen(
    collection: CollectionItem?,
    items: List<ScreenshotItem>,
    allMediaItems: List<ScreenshotItem> = emptyList(),
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onDeleteCollection: (String) -> Unit,
    onFavoriteSelected: (Set<Long>) -> Unit = {},
    onAddToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onAssignCategorySelected: (Set<Long>, String?) -> Unit = { _, _ -> },
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    onHideSelected: (Set<Long>) -> Unit = {},
    onUnhideSelected: (Set<Long>) -> Unit = {},
    onRemoveFromCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onDeleteSelected: (Set<Long>) -> Unit = {},
    multiSelectActions: GridMultiSelectActions? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    val gridState = rememberLazyGridState()

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    var sortOrder by remember { mutableStateOf(SortOrder.RECENTLY_ADDED) }
    var showSortSheet by remember { mutableStateOf(false) }

    var showMenu by remember { mutableStateOf(false) }
    var showDeleteCollectionDialog by remember { mutableStateOf(false) }
    var showSelectionDeleteDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }
    var showMediaPickerSheet by remember { mutableStateOf(false) }
    var pickedMediaIds by remember { mutableStateOf(emptySet<Long>()) }

    // Sort items based on local SortOrder
    val sortedItems = remember(items, sortOrder) {
        when (sortOrder) {
            SortOrder.RECENTLY_ADDED -> items.sortedByDescending { it.dateAdded }
            SortOrder.OLDEST -> items.sortedBy { it.dateAdded }
            SortOrder.NAME -> items.sortedBy { it.filename.lowercase() }
            SortOrder.RELEVANCE -> items
            SortOrder.RECENTLY_ANALYZED -> items.sortedByDescending { it.analysisTimestamp ?: 0L }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FrostedHeaderGridScaffold(
            featherHeight = 28.dp,
            gridTopGap = 14.dp,
            surfaceBg = if (isSelectionMode) Color(0xF2000000) else colors.background,
            header = {
                if (isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        totalCount = sortedItems.size,
                        onCloseSelection = { selectedIds = emptySet() },
                        onSelectAllToggle = {
                            selectedIds = if (selectedIds.size >= sortedItems.size) {
                                emptySet()
                            } else {
                                sortedItems.map { it.id }.toSet()
                            }
                        }
                    )
                } else {
                    GlassTopBar(
                        title = collection?.name ?: "Collection",
                        onBackClick = onBackClick,
                        actions = {
                            // + Add photos & videos (for non-auto collections)
                            if (collection?.isAuto == false && allMediaItems.isNotEmpty()) {
                                IconButton(onClick = {
                                    pickedMediaIds = emptySet()
                                    showMediaPickerSheet = true
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add photos & videos",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            // Sort action
                            IconButton(onClick = { showSortSheet = true }) {
                                Icon(
                                    imageVector = AppIcons.Sort,
                                    contentDescription = "Sort",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Multi-select toggle button
                            if (sortedItems.isNotEmpty()) {
                                IconButton(onClick = { selectedIds = setOf(sortedItems.first().id) }) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Multi-select",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // 3-dot options menu (for non-auto collections)
                            if (collection?.isAuto == false) {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(
                                        imageVector = AppIcons.MoreVert,
                                        contentDescription = "Options",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    modifier = Modifier
                                        .background(colors.surfaceElevated)
                                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                ) {
                                    if (allMediaItems.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Add photos & videos", color = colors.textPrimary) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                pickedMediaIds = emptySet()
                                                showMediaPickerSheet = true
                                            }
                                        )
                                    }
                                    if (sortedItems.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Remove items", color = colors.textPrimary) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.Close,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                selectedIds = setOf(sortedItems.first().id)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Delete Collection", color = Color(0xFFF87171)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.Trash,
                                                contentDescription = null,
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showDeleteCollectionDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
            }
        ) { topGridPadding ->
            if (sortedItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding, start = AppSpacing.lg, end = AppSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Collections,
                        title = "No items in this collection",
                        description = if (collection?.isAuto == false) {
                            "Add photos or videos to start building this album."
                        } else {
                            "Add screenshots to this collection from the library or viewer screen."
                        }
                    )
                    if (collection?.isAuto == false && allMediaItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                pickedMediaIds = emptySet()
                                showMediaPickerSheet = true
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Add photos & videos",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                ScreenshotGrid(
                    items = sortedItems,
                    columns = columns,
                    gridState = gridState,
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            selectedIds = if (item.id in selectedIds) {
                                selectedIds - item.id
                            } else {
                                selectedIds + item.id
                            }
                        } else if (onScreenshotWithContextClick != null) {
                            onScreenshotWithContextClick(item, sortedItems)
                        } else {
                            onScreenshotClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        selectedIds = if (item.id in selectedIds) {
                            selectedIds - item.id
                        } else {
                            selectedIds + item.id
                        }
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
            }
        }

        val resolvedActions = multiSelectActions ?: GridMultiSelectActions(
            categories = categories,
            collections = collections,
            existingTags = allExistingTags,
            onAddToCollection = onAddToCollectionSelected,
            onMoveToCollection = onMoveToCollectionSelected,
            onCreateCollection = onCreateCollection,
            onAssignCategory = onAssignCategorySelected,
            onCreateAndAssignCategory = onCreateAndAssignCategorySelected,
            onAddTags = onAddTagsSelected,
            onHideLock = onHideSelected,
            onUnhideUnlock = onUnhideSelected,
            onMoveToRecycleBin = onDeleteSelected
        )

        GlimpseMultiSelectDock(
            isVisible = isSelectionMode,
            selectedItems = remember(sortedItems, selectedIds) { sortedItems.filter { it.id in selectedIds } },
            selectedIds = selectedIds,
            actions = resolvedActions,
            onClearSelection = { selectedIds = emptySet() },
            extraActionLabel = if (collection != null) "Remove" else null,
            extraActionIcon = if (collection != null) AppIcons.Close else null,
            onExtraActionClick = if (collection != null) {
                { ids ->
                    onRemoveFromCollectionSelected(ids, collection.id)
                    Toast.makeText(context, "Removed ${ids.size} items from ${collection.name}", Toast.LENGTH_SHORT).show()
                }
            } else null,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        com.example.photo.ui.components.GlimpseGlassToastHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 96.dp else 16.dp)
        )
    }

    // Sort Sheet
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

    // Delete Collection Confirmation Dialog (3-dot menu)
    if (showDeleteCollectionDialog && collection != null) {
        ConfirmationDialog(
            title = "Delete Collection?",
            message = "Deleting \"${collection.name}\" will NOT delete the original screenshots.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCollection(collection.id)
                showDeleteCollectionDialog = false
                onBackClick()
            },
            onDismiss = { showDeleteCollectionDialog = false }
        )
    }

    // Selection Delete/Remove Dialog (Trash action in Selection Toolbar)
    if (showSelectionDeleteDialog) {
        val isFavorite = collection?.isFavoriteCollection == true
        val isTagged = collection?.isTaggedCollection == true || collection?.id == "col_tagged"
        val removeLabel = when {
            isFavorite -> "Remove from Favorites"
            isTagged -> "Clear Tags"
            else -> "Remove from Collection"
        }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showSelectionDeleteDialog = false },
            title = {
                Text(
                    text = "Remove or Delete?",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "$removeLabel for ${selectedIds.size} screenshots or move them to Recycle Bin?",
                    color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSelected(selectedIds)
                        Toast.makeText(context, "Moved ${selectedIds.size} items to Recycle Bin", Toast.LENGTH_SHORT).show()
                        selectedIds = emptySet()
                        showSelectionDeleteDialog = false
                    }
                ) {
                    Text("Move to Bin", color = Color(0xFFF87171))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            if (isFavorite) {
                                onFavoriteSelected(selectedIds)
                                Toast.makeText(context, "Removed ${selectedIds.size} items from Favorites", Toast.LENGTH_SHORT).show()
                            } else if (isTagged) {
                                onRemoveFromCollectionSelected(selectedIds, collection?.id ?: "")
                                Toast.makeText(context, "Removed tags from ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                            } else {
                                onRemoveFromCollectionSelected(selectedIds, collection?.id ?: "")
                                Toast.makeText(context, "Removed ${selectedIds.size} items from collection", Toast.LENGTH_SHORT).show()
                            }
                            selectedIds = emptySet()
                            showSelectionDeleteDialog = false
                        }
                    ) {
                        Text(removeLabel, color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                    }
                    TextButton(onClick = { showSelectionDeleteDialog = false }) {
                        Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                    }
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    if (showMediaPickerSheet && collection != null) {
        val existingIds = remember(items) { items.map { it.id }.toSet() }
        val candidates = remember(allMediaItems, existingIds) {
            allMediaItems.filter { it.id !in existingIds }
        }
        val pickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showMediaPickerSheet = false
                pickedMediaIds = emptySet()
            },
            sheetState = pickerSheetState,
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add to ${collection.name}",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            if (pickedMediaIds.isNotEmpty()) {
                                val count = pickedMediaIds.size
                                onAddToCollectionSelected(pickedMediaIds, collection.id)
                                Toast.makeText(context, "Added $count item${if (count == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                            }
                            pickedMediaIds = emptySet()
                            showMediaPickerSheet = false
                        },
                        enabled = pickedMediaIds.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (pickedMediaIds.isEmpty()) "Add" else "Add (${pickedMediaIds.size})",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (candidates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            icon = AppIcons.Collections,
                            title = "All items already added",
                            description = "Every photo and video on this device is already in ${collection.name}."
                        )
                    }
                } else {
                    ScreenshotGrid(
                        items = candidates,
                        columns = columns,
                        gridState = rememberLazyGridState(),
                        selectedIds = pickedMediaIds,
                        isSelectionMode = true,
                        onItemClick = { item ->
                            pickedMediaIds = if (item.id in pickedMediaIds) {
                                pickedMediaIds - item.id
                            } else {
                                pickedMediaIds + item.id
                            }
                        },
                        onItemLongClick = { item ->
                            pickedMediaIds = if (item.id in pickedMediaIds) {
                                pickedMediaIds - item.id
                            } else {
                                pickedMediaIds + item.id
                            }
                        },
                        onDragSelectChange = { pickedMediaIds = it },
                        contentPadding = PaddingValues(
                            start = AppSpacing.sm,
                            end = AppSpacing.sm,
                            top = AppSpacing.xs,
                            bottom = 24.dp
                        )
                    )
                }
            }
        }
    }
}
