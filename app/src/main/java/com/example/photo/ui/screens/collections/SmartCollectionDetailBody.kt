package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.BulkCategoryTagDialog
import com.example.photo.ui.components.BulkCollectionDialog
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionToolbar
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.launch

/**
 * Shared AMOLED Liquid Glass detail body for system smart collections (Duplicates & Failed).
 * Provides TopBar, sorting, 3-column grid connected to ViewerScreen HorizontalPager,
 * multi-select SelectionToolbar, and customizable header action banner.
 */
@Composable
internal fun SmartCollectionDetailBody(
    title: String,
    items: List<ScreenshotItem>,
    categories: List<CategoryItem>,
    collections: List<CollectionItem>,
    allExistingTags: List<String>,
    columns: Int,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyDescription: String,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)?,
    onFavoriteSelected: (Set<Long>) -> Unit,
    onAddToCollectionSelected: (Set<Long>, String) -> Unit,
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit,
    onCreateCollection: (String) -> CollectionItem,
    onAssignCategorySelected: (Set<Long>, String?) -> Unit,
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit,
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit,
    onHideSelected: (Set<Long>) -> Unit,
    onUnhideSelected: (Set<Long>) -> Unit,
    onDeleteSelected: (Set<Long>) -> Unit,
    topActionBanner: @Composable (
        sortedItems: List<ScreenshotItem>,
        selectedIds: Set<Long>,
        onSetSelection: (Set<Long>) -> Unit,
        showMessage: (String) -> Unit
    ) -> Unit,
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
    var showSelectionDeleteDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }

    val sortedItems = remember(items, sortOrder) {
        when (sortOrder) {
            SortOrder.RECENTLY_ADDED -> items.sortedByDescending { it.dateAdded }
            SortOrder.OLDEST -> items.sortedBy { it.dateAdded }
            SortOrder.NAME -> items.sortedBy { it.filename.lowercase() }
            SortOrder.RELEVANCE -> items
            SortOrder.RECENTLY_ANALYZED -> items.sortedByDescending { it.analysisTimestamp ?: 0L }
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = title,
                onBackClick = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                },
                actions = {
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (!isSelectionMode && sortedItems.isNotEmpty()) {
                        IconButton(onClick = { selectedIds = setOf(sortedItems.first().id) }) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Multi-select",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            if (sortedItems.isNotEmpty()) {
                topActionBanner(
                    sortedItems,
                    selectedIds,
                    { newSelection -> selectedIds = newSelection },
                    showMessage
                )
            }

            if (sortedItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = emptyIcon,
                        title = emptyTitle,
                        description = emptyDescription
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
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = AppSpacing.sm,
                        bottom = if (isSelectionMode) 100.dp else AppSpacing.subScreenBottomPadding
                    )
                )
            }
        }

        SelectionToolbar(
            selectedCount = selectedIds.size,
            totalCount = sortedItems.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedIds = emptySet() },
            onSelectAllToggle = {
                selectedIds = if (selectedIds.size == sortedItems.size) {
                    emptySet()
                } else {
                    sortedItems.map { it.id }.toSet()
                }
            },
            onShareClick = {
                val selectedItems = sortedItems.filter { it.id in selectedIds }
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
            title = "Move ${selectedIds.size} Items to Recycle Bin?",
            message = "Selected screenshots will be moved to the Recycle Bin and kept for 30 days before permanent deletion.",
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
