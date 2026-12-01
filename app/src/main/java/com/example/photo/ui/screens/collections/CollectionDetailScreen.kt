package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import com.example.photo.ui.components.BulkCategoryTagDialog
import com.example.photo.ui.components.BulkCollectionDialog
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionToolbar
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
@Composable
fun CollectionDetailScreen(
    collection: CollectionItem?,
    items: List<ScreenshotItem>,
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
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = collection?.name ?: "Collection",
                onBackClick = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                },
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

                    // Multi-select toggle button when not in selection mode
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

            if (sortedItems.isEmpty()) {
                EmptyState(
                    icon = AppIcons.Collections,
                    title = "No items in this collection",
                    description = "Add screenshots to this collection from the library or viewer screen."
                )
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
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = AppSpacing.sm,
                        bottom = if (isSelectionMode) 100.dp else AppSpacing.subScreenBottomPadding
                    )
                )
            }
        }

        // Floating Selection Toolbar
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

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 84.dp else 16.dp)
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

        AlertDialog(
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

    // Bulk Collection Dialog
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

    // Bulk Category & Tag Management Dialog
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
