package com.example.photo.ui.screens.categories

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.FolderSortOrder
import com.example.photo.ui.components.CategoryCard
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FolderOption
import com.example.photo.ui.components.FolderSelectionToolbar
import com.example.photo.ui.components.FolderSortSheet
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.MergeFoldersDialog
import com.example.photo.ui.components.SearchBarComponent
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Categories Screen:
 * - Header & Search Bar with toggle between 1-column list and 2-column grid.
 * - Uniform 22.dp glass category cards with 40.dp outline ring and white folder line icon.
 * - Solid #FFFFFF circular FAB with #000000 + icon (no blue).
 * - Anti-overlap contentPadding: bottom = 96.dp.
 */
@Composable
fun CategoriesScreen(
    categories: List<CategoryItem>,
    onCategoryClick: (CategoryItem) -> Unit,
    onCreateCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onHideCategory: (String, Boolean) -> Unit,
    onHideCategories: ((Set<String>, Boolean) -> Unit)? = null,
    onMergeCategories: ((Set<String>, String) -> Unit)? = null,
    onMergeCategoriesToNew: ((Set<String>, String) -> Unit)? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var sortOrder by rememberSaveable { mutableStateOf(FolderSortOrder.DEFAULT) }
    var lastAppliedSort by rememberSaveable { mutableStateOf(sortOrder) }
    var showSortSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(sortOrder) {
        if (sortOrder != lastAppliedSort) {
            lastAppliedSort = sortOrder
            listState.scrollToItem(index = 0, scrollOffset = 0)
            gridState.scrollToItem(index = 0, scrollOffset = 0)
        }
    }

    // Multi-Select Folder State
    var selectedFolderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedFolderIds.isNotEmpty()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isSelectionMode) {
        onSelectionModeChange(isSelectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedFolderIds = emptySet()
    }

    // Dialog States
    var showCreateDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteBatchConfirm by remember { mutableStateOf(false) }
    var categoryToRename by remember { mutableStateOf<CategoryItem?>(null) }
    var categoryToDelete by remember { mutableStateOf<CategoryItem?>(null) }
    var activeMenuCategoryId by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filteredCategories = remember(categories, searchQuery, sortOrder) {
        val searched = categories.filter {
            !it.isHidden && it.name.contains(searchQuery, ignoreCase = true)
        }
        when (sortOrder) {
            FolderSortOrder.DEFAULT -> {
                val (newFolders, otherFolders) = searched.partition { it.isNew }
                val sortedNew = newFolders.sortedByDescending { it.createdAt }
                val sortedOthers = otherFolders.sortedWith(
                    compareByDescending<CategoryItem> { it.imageCount }.thenBy { it.name.lowercase() }
                )
                sortedNew + sortedOthers
            }
            FolderSortOrder.NEWEST_FIRST -> searched.sortedByDescending { it.createdAt }
            FolderSortOrder.MOST_ITEMS -> searched.sortedWith(
                compareByDescending<CategoryItem> { it.imageCount }.thenBy { it.name.lowercase() }
            )
            FolderSortOrder.NAME_ASC -> searched.sortedBy { it.name.lowercase() }
            FolderSortOrder.NAME_DESC -> searched.sortedByDescending { it.name.lowercase() }
        }
    }

    val colors = LocalAppColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Categories",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Intelligent topic clusters",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort Categories",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(
                            imageVector = if (isGridView) AppIcons.ListView else AppIcons.GridView,
                            contentDescription = "Toggle Grid/List View",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Capsule Search Bar
            SearchBarComponent(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSearch = {},
                placeholderText = "Search categories...",
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredCategories.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.CategoriesOrganization,
                        title = if (searchQuery.isNotEmpty()) "No matching categories" else "No categories discovered",
                        description = if (searchQuery.isNotEmpty()) "Try a different search term"
                        else "Categories will automatically emerge as screenshots are analyzed, or you can create one manually.",
                        actionLabel = "Create Category",
                        onActionClick = { showCreateDialog = true }
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isGridView) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.xs,
                                bottom = if (selectedFolderIds.isNotEmpty()) 164.dp else 156.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredCategories, key = { it.id }) { category ->
                                val isSelected = category.id in selectedFolderIds
                                CategoryCard(
                                    category = category,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedFolderIds = if (isSelected) {
                                                selectedFolderIds - category.id
                                            } else {
                                                selectedFolderIds + category.id
                                            }
                                        } else {
                                            onCategoryClick(category)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedFolderIds = if (isSelected) {
                                            selectedFolderIds - category.id
                                        } else {
                                            selectedFolderIds + category.id
                                        }
                                    },
                                    onMenuClick = { activeMenuCategoryId = category.id },
                                    menuExpanded = activeMenuCategoryId == category.id,
                                    onDismissMenu = { activeMenuCategoryId = null },
                                    menuContent = {
                                        DropdownMenuItem(
                                            text = { Text("Rename", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                categoryToRename = category
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Hide", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                onHideCategory(category.id, true)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Folder moved to Hidden Folders",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        onHideCategory(category.id, false)
                                                    }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = Color(0xFFF87171)) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                categoryToDelete = category
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        if (filteredCategories.size > 4) {
                            GlassFastScrollbar(
                                gridState = gridState,
                                itemCount = filteredCategories.size,
                                showAlphabetBubble = true,
                                bubbleTextProvider = { index ->
                                    val name = filteredCategories.getOrNull(index)?.name?.trim() ?: ""
                                    val firstChar = name.firstOrNull()?.uppercaseChar()
                                    if (firstChar != null && firstChar in 'A'..'Z') firstChar.toString() else "#"
                                },
                                topPadding = 4.dp,
                                bottomPadding = if (isSelectionMode) 164.dp else 160.dp,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .navigationBarsPadding()
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.xs,
                                bottom = if (selectedFolderIds.isNotEmpty()) 164.dp else 156.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredCategories, key = { it.id }) { category ->
                                val isSelected = category.id in selectedFolderIds
                                CategoryCard(
                                    category = category,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedFolderIds = if (isSelected) {
                                                selectedFolderIds - category.id
                                            } else {
                                                selectedFolderIds + category.id
                                            }
                                        } else {
                                            onCategoryClick(category)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedFolderIds = if (isSelected) {
                                            selectedFolderIds - category.id
                                        } else {
                                            selectedFolderIds + category.id
                                        }
                                    },
                                    onMenuClick = { activeMenuCategoryId = category.id },
                                    menuExpanded = activeMenuCategoryId == category.id,
                                    onDismissMenu = { activeMenuCategoryId = null },
                                    menuContent = {
                                        DropdownMenuItem(
                                            text = { Text("Rename", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                categoryToRename = category
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Hide", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                onHideCategory(category.id, true)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Folder moved to Hidden Folders",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        onHideCategory(category.id, false)
                                                    }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = Color(0xFFF87171)) },
                                            onClick = {
                                                activeMenuCategoryId = null
                                                categoryToDelete = category
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        if (filteredCategories.size > 4) {
                            GlassFastScrollbar(
                                listState = listState,
                                itemCount = filteredCategories.size,
                                showAlphabetBubble = true,
                                bubbleTextProvider = { index ->
                                    val name = filteredCategories.getOrNull(index)?.name?.trim() ?: ""
                                    val firstChar = name.firstOrNull()?.uppercaseChar()
                                    if (firstChar != null && firstChar in 'A'..'Z') firstChar.toString() else "#"
                                },
                                topPadding = 4.dp,
                                bottomPadding = if (isSelectionMode) 100.dp else 160.dp,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .navigationBarsPadding()
                            )
                        }
                    }
                }
            }
        }

        // Circular Primary Action FAB (hidden in multi-select mode)
        if (!isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 92.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.primaryButtonFill)
                    .clickable { showCreateDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "Create Category",
                    tint = colors.primaryButtonContent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Floating Folder Selection Action Toolbar
        FolderSelectionToolbar(
            selectedCount = selectedFolderIds.size,
            totalCount = filteredCategories.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedFolderIds = emptySet() },
            onSelectAllToggle = {
                selectedFolderIds = if (selectedFolderIds.size == filteredCategories.size) {
                    emptySet()
                } else {
                    filteredCategories.map { it.id }.toSet()
                }
            },
            onMergeClick = { showMergeDialog = true },
            onHideClick = {
                val targetIds = selectedFolderIds
                val count = targetIds.size
                if (onHideCategories != null) {
                    onHideCategories(targetIds, true)
                } else {
                    targetIds.forEach { onHideCategory(it, true) }
                }
                selectedFolderIds = emptySet()
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "$count folder${if (count > 1) "s" else ""} and contained photos moved to Hidden Vault",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        if (onHideCategories != null) {
                            onHideCategories(targetIds, false)
                        } else {
                            targetIds.forEach { onHideCategory(it, false) }
                        }
                    }
                }
            },
            onDeleteClick = { showDeleteBatchConfirm = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(20f)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 156.dp else 96.dp)
        )
    }

    // Create Category Dialog
    if (showCreateDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Category Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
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
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            onCreateCategory(nameInput)
                            showCreateDialog = false
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Create", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // Rename Category Dialog
    categoryToRename?.let { category ->
        var renameInput by remember { mutableStateOf(category.name) }
        AlertDialog(
            onDismissRequest = { categoryToRename = null },
            title = { Text("Rename Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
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
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            onRenameCategory(category.id, renameInput)
                            categoryToRename = null
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToRename = null }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // Delete Category Confirmation Dialog
    categoryToDelete?.let { category ->
        ConfirmationDialog(
            title = "Delete Category?",
            message = "Deleting \"${category.name}\" will NOT delete the original screenshots. It will only unassign the category from those items.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCategory(category.id)
                categoryToDelete = null
            },
            onDismiss = { categoryToDelete = null }
        )
    }

    if (showSortSheet) {
        FolderSortSheet(
            title = "Sort Categories",
            currentSort = sortOrder,
            onSelectSort = { selected ->
                sortOrder = selected
                lastAppliedSort = selected
                scope.launch {
                    listState.scrollToItem(index = 0, scrollOffset = 0)
                    gridState.scrollToItem(index = 0, scrollOffset = 0)
                }
            },
            onDismiss = { showSortSheet = false }
        )
    }

    // Batch Merge Folders Dialog
    if (showMergeDialog && selectedFolderIds.size >= 2) {
        val selectedFoldersList = categories
            .filter { it.id in selectedFolderIds }
            .map { FolderOption(id = it.id, name = it.name, itemCount = it.imageCount) }

        MergeFoldersDialog(
            selectedFolders = selectedFoldersList,
            onConfirmMerge = { targetId, newFolderName ->
                showMergeDialog = false
                val sourceIds = selectedFolderIds
                selectedFolderIds = emptySet()

                if (!newFolderName.isNullOrBlank()) {
                    val trimmedName = newFolderName.trim()
                    if (onMergeCategoriesToNew != null) {
                        onMergeCategoriesToNew(sourceIds, trimmedName)
                    } else {
                        onCreateCategory(trimmedName)
                        val resolvedTargetId = categories.find { it.name.equals(trimmedName, ignoreCase = true) }?.id ?: targetId
                        if (resolvedTargetId != null) {
                            onMergeCategories?.invoke(sourceIds, resolvedTargetId)
                        }
                    }
                } else if (targetId != null) {
                    onMergeCategories?.invoke(sourceIds, targetId)
                }
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "${sourceIds.size} folders merged",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    // Batch Delete Folders Dialog
    if (showDeleteBatchConfirm && selectedFolderIds.isNotEmpty()) {
        val count = selectedFolderIds.size
        ConfirmationDialog(
            title = "Delete $count Categories?",
            message = "Deleting $count selected categories will NOT delete original screenshots. They will remain in your library.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                val targetIds = selectedFolderIds
                selectedFolderIds = emptySet()
                targetIds.forEach { onDeleteCategory(it) }
                showDeleteBatchConfirm = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "$count category${if (count > 1) "ies" else ""} deleted",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showDeleteBatchConfirm = false }
        )
    }
}
