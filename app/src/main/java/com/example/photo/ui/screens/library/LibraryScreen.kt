package com.example.photo.ui.screens.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.FilterSheet
import com.example.photo.ui.components.FrostedHeaderGridScaffold
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.util.ShareHelper

/**
 * AMOLED Liquid Glass Image Library:
 * - Pure pitch-black canvas
 * - Minimal monochrome line icons
 * - Center-aligned header
 * - Glass floating selection bar
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem>,
    collections: List<CollectionItem>,
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    filterCriteria: FilterCriteria,
    onApplyFilter: (FilterCriteria) -> Unit,
    sortOrder: SortOrder,
    onSelectSort: (SortOrder) -> Unit,
    selectedIds: Set<Long>,
    isSelectionMode: Boolean,
    onToggleSelect: (Long) -> Unit,
    onSelectAllToggle: (List<ScreenshotItem>) -> Unit,
    onCloseSelection: () -> Unit,
    onFavoriteSelected: () -> Unit,
    onAddToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onAssignCategorySelected: (Set<Long>, String?) -> Unit = { _, _ -> },
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    onHideSelected: (Set<Long>) -> Unit = {},
    onUnhideSelected: (Set<Long>) -> Unit = {},
    onArchiveSelected: ((Set<Long>) -> Unit)? = null,
    onUnarchiveSelected: ((Set<Long>) -> Unit)? = null,
    onDeleteSelected: () -> Unit,
    multiSelectActions: GridMultiSelectActions? = null,
    onSetSelectedIds: ((Set<Long>) -> Unit)? = null,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onNavigateToSwipeOrganizer: (() -> Unit)? = null,
    onBackClick: () -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    jumpToItemId: Long? = null,
    jumpToDateMillis: Long? = null,
    onConsumeJumpToItem: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()

    BackHandler(enabled = isSelectionMode) {
        onCloseSelection()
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
                // Contextual Top Selection Header vs Standard Top Bar
                if (isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        totalCount = items.size,
                        onCloseSelection = onCloseSelection,
                        onSelectAllToggle = { onSelectAllToggle(items) }
                    )
                } else {
                    ScreenshotsLibraryTopBar(
                        title = "Screenshots Library",
                        onBackClick = onBackClick,
                        hasItems = items.isNotEmpty(),
                        isFilterActive = filterCriteria.isActive,
                        onCleanClick = onNavigateToSwipeOrganizer,
                        onSortClick = { showSortSheet = true },
                        onFilterClick = { showFilterSheet = true },
                        onSelectClick = {
                            items.firstOrNull()?.let { onToggleSelect(it.id) }
                        }
                    )
                }
            }
        ) { topGridPadding ->
            // Grid View with Pull-to-Refresh
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                ScreenshotGrid(
                    items = items,
                    columns = columns,
                    gridState = gridState,
                    jumpToItemId = jumpToItemId,
                    jumpToDateMillis = jumpToDateMillis,
                    onConsumeJumpToItem = onConsumeJumpToItem,
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            onToggleSelect(item.id)
                        } else if (onScreenshotWithContextClick != null) {
                            onScreenshotWithContextClick(item, items)
                        } else {
                            onScreenshotClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        onToggleSelect(item.id)
                    },
                    onDragSelectChange = if (onSetSelectedIds != null) {
                        { newSet -> onSetSelectedIds(newSet) }
                    } else null,
                    fastScrollTopPadding = topGridPadding,
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = topGridPadding,
                        bottom = if (isSelectionMode) 116.dp else AppSpacing.bottomScrollPadding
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
            onArchive = { ids -> onArchiveSelected?.invoke(ids) },
            onUnarchive = { ids -> onUnarchiveSelected?.invoke(ids) },
            onHideLock = onHideSelected,
            onUnhideUnlock = onUnhideSelected,
            onMoveToRecycleBin = { onDeleteSelected() }
        )

        GlimpseMultiSelectDock(
            isVisible = isSelectionMode,
            selectedItems = remember(items, selectedIds) { items.filter { it.id in selectedIds } },
            selectedIds = selectedIds,
            actions = resolvedActions,
            onClearSelection = onCloseSelection,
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

    // Filter Sheet
    if (showFilterSheet) {
        FilterSheet(
            currentFilter = filterCriteria,
            availableCategories = categories,
            availableCollections = collections,
            availableTags = allExistingTags,
            onApplyFilter = onApplyFilter,
            onDismiss = { showFilterSheet = false }
        )
    }

    // Sort Sheet
    if (showSortSheet) {
        SortSheet(
            currentSort = sortOrder,
            onSelectSort = onSelectSort,
            onDismiss = { showSortSheet = false }
        )
    }

    // Delete Confirmation
    if (showDeleteConfirm) {
        ConfirmationDialog(
            title = "Move to Recycle Bin?",
            message = "Move ${selectedIds.size} screenshots to Recycle Bin? They can be restored within 30 days.",
            confirmLabel = "Move to Bin",
            isDestructive = true,
            onConfirm = {
                onDeleteSelected()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    // Bulk Add / Move to Collection Dialog
    if (showCollectionDialog) {
        var isMoveMode by remember { mutableStateOf(false) }
        var isCreatingCol by remember { mutableStateOf(false) }
        var newColName by remember { mutableStateOf("") }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isMoveMode) AppIcons.Folder else AppIcons.Collections,
                        contentDescription = null,
                        tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(end = 4.dp)
                    )
                    Text(
                        text = "${if (isMoveMode) "Move" else "Add"} ${selectedIds.size} Items",
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Segmented mode selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                            .padding(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (!isMoveMode) colors.primaryButtonFill else Color.Transparent)
                                .clickable { isMoveMode = false }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Add / Copy",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (!isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                    fontWeight = if (!isMoveMode) FontWeight.SemiBold else FontWeight.Normal
                                )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (isMoveMode) colors.primaryButtonFill else Color.Transparent)
                                .clickable { isMoveMode = true }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Move",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                    fontWeight = if (isMoveMode) FontWeight.SemiBold else FontWeight.Normal
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isMoveMode) "Transfers items to destination collection." else "Keeps existing collections and adds destination membership.",
                        style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    if (isCreatingCol) {
                        OutlinedTextField(
                            value = newColName,
                            onValueChange = { newColName = it },
                            label = { Text("Collection Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(AppRadii.card),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { isCreatingCol = false }) {
                                Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                            }
                            Button(
                                onClick = {
                                    val trimmed = newColName.trim()
                                    if (trimmed.isNotBlank()) {
                                        val created = onCreateCollection(trimmed)
                                        if (isMoveMode) {
                                            onMoveToCollectionSelected(selectedIds, created.id)
                                            Toast.makeText(context, "Moved ${selectedIds.size} items to '$trimmed'", Toast.LENGTH_SHORT).show()
                                        } else {
                                            onAddToCollectionSelected(selectedIds, created.id)
                                            Toast.makeText(context, "Added ${selectedIds.size} items to '$trimmed'", Toast.LENGTH_SHORT).show()
                                        }
                                        showCollectionDialog = false
                                        onCloseSelection()
                                    }
                                },
                                enabled = newColName.isNotBlank(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Create & Apply", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        val availableCollections = collections.filterNot { it.isFavoriteCollection || it.isTaggedCollection }
                        if (availableCollections.isNotEmpty()) {
                            availableCollections.forEach { col ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(AppRadii.md))
                                        .background(if (!colors.isDark) Color(0x08000000) else colors.cardFill)
                                        .border(1.dp, if (!colors.isDark) Color(0x1A000000) else colors.border, RoundedCornerShape(AppRadii.md))
                                        .clickable {
                                            if (isMoveMode) {
                                                onMoveToCollectionSelected(selectedIds, col.id)
                                                Toast.makeText(context, "Moved ${selectedIds.size} items to ${col.name}", Toast.LENGTH_SHORT).show()
                                            } else {
                                                onAddToCollectionSelected(selectedIds, col.id)
                                                Toast.makeText(context, "Added ${selectedIds.size} items to ${col.name}", Toast.LENGTH_SHORT).show()
                                            }
                                            showCollectionDialog = false
                                            onCloseSelection()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = AppIcons.Collections,
                                                contentDescription = null,
                                                tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = col.name,
                                                style = MaterialTheme.typography.bodyLarge.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                            )
                                        }
                                        Text(
                                            text = "${col.imageCount} items",
                                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No collections created yet.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        TextButton(
                            onClick = { isCreatingCol = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("+ Create New Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCollectionDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // Bulk Category & Tag Management Dialog
    if (showCategoryTagDialog) {
        var activeTab by remember { mutableStateOf(0) }
        var newCategoryName by remember { mutableStateOf("") }
        var isCreatingNewCategory by remember { mutableStateOf(false) }
        var newTagInput by remember { mutableStateOf("") }
        var tagsToApply by remember { mutableStateOf(listOf<String>()) }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showCategoryTagDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.Folder,
                        contentDescription = null,
                        tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(end = 4.dp)
                    )
                    Text("Organize ${selectedIds.size} Items", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Tab Selector: Category vs Tags
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                            .padding(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (activeTab == 0) colors.primaryButtonFill else Color.Transparent)
                                .clickable { activeTab = 0 }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Category",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (activeTab == 0) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                    fontWeight = if (activeTab == 0) FontWeight.SemiBold else FontWeight.Normal
                                )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (activeTab == 1) colors.primaryButtonFill else Color.Transparent)
                                .clickable { activeTab = 1 }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tags",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (activeTab == 1) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                    fontWeight = if (activeTab == 1) FontWeight.SemiBold else FontWeight.Normal
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    if (activeTab == 0) {
                        // Category Assignment Tab
                        if (isCreatingNewCategory) {
                            OutlinedTextField(
                                value = newCategoryName,
                                onValueChange = { newCategoryName = it },
                                label = { Text("New Category Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                                singleLine = true,
                                shape = RoundedCornerShape(AppRadii.card),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                    focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { isCreatingNewCategory = false }) {
                                    Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                                }
                                Button(
                                    onClick = {
                                        val trimmed = newCategoryName.trim()
                                        if (trimmed.isNotBlank()) {
                                            onCreateAndAssignCategorySelected(selectedIds, trimmed)
                                            Toast.makeText(context, "Assigned '$trimmed' to ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                                            showCategoryTagDialog = false
                                            onCloseSelection()
                                        }
                                    },
                                    enabled = newCategoryName.isNotBlank(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    )
                                ) {
                                    Text("Create & Assign", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            Text(
                                text = "Select a category to assign to all ${selectedIds.size} items:",
                                style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))

                            if (categories.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    categories.forEach { cat ->
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (!colors.isDark) Color(0x0A000000) else Color(0x0DFFFFFF))
                                                .border(1.dp, if (!colors.isDark) Color(0x1F000000) else Color(0x24FFFFFF), CircleShape)
                                                .clickable {
                                                    onAssignCategorySelected(selectedIds, cat.id)
                                                    Toast.makeText(context, "Assigned '${cat.name}' to ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                                                    showCategoryTagDialog = false
                                                    onCloseSelection()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "${cat.name} (${cat.imageCount})",
                                                style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else Color.White)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "No categories available.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                                )
                            }

                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    onAssignCategorySelected(selectedIds, null)
                                    Toast.makeText(context, "Cleared categories for ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                                    showCategoryTagDialog = false
                                    onCloseSelection()
                                }) {
                                    Text("Clear Category", color = Color(0xFFF87171))
                                }

                                TextButton(onClick = { isCreatingNewCategory = true }) {
                                    Text("+ New Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                }
                            }
                        }
                    } else {
                        // Tags Management Tab
                        Text(
                            text = "Tags to add to all ${selectedIds.size} items:",
                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        if (tagsToApply.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tagsToApply.forEach { tag ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (!colors.isDark) Color(0x0A000000) else colors.surfaceElevated)
                                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        IconButton(
                                            onClick = { tagsToApply = tagsToApply.filterNot { it.equals(tag, ignoreCase = true) } },
                                            modifier = Modifier.size(16.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Close,
                                                contentDescription = "Remove $tag",
                                                tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }

                        // Add new tag input
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newTagInput,
                                onValueChange = { newTagInput = it },
                                label = { Text("New tag", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                                singleLine = true,
                                shape = RoundedCornerShape(AppRadii.card),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                    focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Button(
                                onClick = {
                                    val trimmed = newTagInput.trim()
                                    if (trimmed.isNotBlank() && tagsToApply.none { it.equals(trimmed, ignoreCase = true) }) {
                                        tagsToApply = tagsToApply + trimmed
                                        newTagInput = ""
                                    }
                                },
                                enabled = newTagInput.isNotBlank() && tagsToApply.none { it.equals(newTagInput.trim(), ignoreCase = true) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Add", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Existing library tags suggestions
                        val suggestions = remember(allExistingTags, tagsToApply) {
                            allExistingTags.filter { existing -> tagsToApply.none { it.equals(existing, ignoreCase = true) } }
                        }
                        if (suggestions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Text(
                                text = "Library Tag Suggestions",
                                style = MaterialTheme.typography.labelSmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                suggestions.forEach { suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (!colors.isDark) Color(0x0A000000) else colors.cardFill)
                                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                                            .clickable {
                                                if (tagsToApply.none { it.equals(suggestion, ignoreCase = true) }) {
                                                    tagsToApply = tagsToApply + suggestion
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Add,
                                            contentDescription = null,
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Button(
                            onClick = {
                                if (tagsToApply.isNotEmpty()) {
                                    onAddTagsSelected(selectedIds, tagsToApply)
                                    Toast.makeText(context, "Added ${tagsToApply.size} tags to ${selectedIds.size} items", Toast.LENGTH_SHORT).show()
                                    showCategoryTagDialog = false
                                    onCloseSelection()
                                }
                            },
                            enabled = tagsToApply.isNotEmpty(),
                            modifier = Modifier.align(Alignment.End),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Apply to Selected (${selectedIds.size})", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCategoryTagDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }
}

/**
 * Collision-free `Screenshots Library` top header (`103447.jpg`):
 * Back button + weighted single-line Title slot (`Modifier.weight(1f)`) + compact `Clean` pill
 * and trailing circular action icons (`Sort`, `Filter`, `Select`) that never overlap the title.
 */
@Composable
private fun ScreenshotsLibraryTopBar(
    title: String,
    onBackClick: () -> Unit,
    hasItems: Boolean,
    isFilterActive: Boolean,
    onCleanClick: (() -> Unit)?,
    onSortClick: () -> Unit,
    onFilterClick: () -> Unit,
    onSelectClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.cardFill)
                .border(1.dp, colors.border, CircleShape)
                .clickable(onClick = onBackClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.ArrowBack,
                contentDescription = "Back",
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            textAlign = TextAlign.Start,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onCleanClick != null && hasItems) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable { onCleanClick() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = "Swipe Clean",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Clean",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onSortClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Sort,
                    contentDescription = "Sort",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onFilterClick),
                contentAlignment = Alignment.Center
            ) {
                if (isFilterActive) {
                    BadgedBox(
                        badge = {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.textPrimary)
                            )
                        }
                    ) {
                        Icon(
                            imageVector = AppIcons.FilterTune,
                            contentDescription = "Filters",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = AppIcons.FilterTune,
                        contentDescription = "Filters",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (hasItems) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable(onClick = onSelectClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = "Multi-select",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
