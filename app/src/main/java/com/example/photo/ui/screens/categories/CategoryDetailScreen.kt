package com.example.photo.ui.screens.categories

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
 * AMOLED Liquid Glass Category Detail Screen.
 * Full multi-select mode, sorting, and action dock matching LibraryScreen.
 */
@Composable
fun CategoryDetailScreen(
    category: CategoryItem?,
    items: List<ScreenshotItem>,
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onDeleteCategory: (String) -> Unit,
    onFavoriteSelected: (Set<Long>) -> Unit = {},
    onAddToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onAssignCategorySelected: (Set<Long>, String?) -> Unit = { _, _ -> },
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    onHideSelected: (Set<Long>) -> Unit = {},
    onUnhideSelected: (Set<Long>) -> Unit = {},
    onRemoveFromCategorySelected: (Set<Long>) -> Unit = {},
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
    var screenshotsOnly by remember { mutableStateOf(false) }

    var showMenu by remember { mutableStateOf(false) }
    var showDeleteCategoryDialog by remember { mutableStateOf(false) }
    var showSelectionDeleteDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }

    // Filter & sort items based on Screenshots-only toggle and SortOrder
    val sortedItems = remember(items, sortOrder, screenshotsOnly) {
        val filtered = if (screenshotsOnly) items.filter { it.isScreenshot } else items
        when (sortOrder) {
            SortOrder.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAdded }
            SortOrder.OLDEST -> filtered.sortedBy { it.dateAdded }
            SortOrder.NAME -> filtered.sortedBy { it.filename.lowercase() }
            SortOrder.RELEVANCE -> filtered
            SortOrder.RECENTLY_ANALYZED -> filtered.sortedByDescending { it.analysisTimestamp ?: 0L }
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
                        title = category?.name ?: "Category",
                        onBackClick = onBackClick,
                        actions = {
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

                            // 3-dot options menu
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
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (screenshotsOnly) "Screenshots only (On)" else "Screenshots only",
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = if (screenshotsOnly) {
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
                                        screenshotsOnly = !screenshotsOnly
                                        showMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Category", color = Color(0xFFF87171)) },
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
                                        showDeleteCategoryDialog = true
                                    }
                                )
                            }
                        }
                    )
                }
            }
        ) { topGridPadding ->
            if (sortedItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Folder,
                        title = "No screenshots in this category",
                        description = "Assign screenshots to this category from the library or viewer screen."
                    )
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
            extraActionLabel = "Remove",
            extraActionIcon = AppIcons.Close,
            onExtraActionClick = { ids ->
                onRemoveFromCategorySelected(ids)
                Toast.makeText(context, "Removed ${ids.size} items from category", Toast.LENGTH_SHORT).show()
            },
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

    // Delete Category Confirmation Dialog (3-dot menu)
    if (showDeleteCategoryDialog && category != null) {
        ConfirmationDialog(
            title = "Delete Category?",
            message = "Deleting \"${category.name}\" will NOT delete the original screenshots.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCategory(category.id)
                showDeleteCategoryDialog = false
                onBackClick()
            },
            onDismiss = { showDeleteCategoryDialog = false }
        )
    }

    // Selection Delete/Remove Dialog (Trash action in Selection Toolbar)
    if (showSelectionDeleteDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showSelectionDeleteDialog = false },
            title = {
                Text(
                    text = "Remove or Delete?",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "Remove ${selectedIds.size} screenshots from \"${category?.name ?: "Category"}\" or move them to Recycle Bin?",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSelected(selectedIds)
                        Toast.makeText(context, "Moved ${selectedIds.size} items to Recycle Bin", Toast.LENGTH_SHORT).show()
                        selectedIds = emptySet()
                        showSelectionDeleteDialog = false
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFEF4444),
                        contentColor = Color.White
                    )
                ) {
                    Text("Move to Bin", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                        text = "Remove Only",
                        onClick = {
                            onRemoveFromCategorySelected(selectedIds)
                            Toast.makeText(context, "Removed ${selectedIds.size} items from category", Toast.LENGTH_SHORT).show()
                            selectedIds = emptySet()
                            showSelectionDeleteDialog = false
                        }
                    )
                    com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                        text = "Cancel",
                        onClick = { showSelectionDeleteDialog = false }
                    )
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge)
        )
    }
}
