package com.example.photo.ui.screens.collections

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CollectionItem
import com.example.photo.model.FolderSortOrder
import com.example.photo.ui.components.CollectionCard
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FolderOption
import com.example.photo.ui.components.FolderSelectionToolbar
import com.example.photo.ui.components.FolderSortSheet
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.MergeFoldersDialog
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Collections Screen:
 * - Smart Collections (2-Column Grid) for favorites & auto sets
 * - My Collections (2-Column Grid) for custom collections
 * - Solid #FFFFFF circular FAB with #000000 + icon
 * - Anti-overlap contentPadding: bottom = 96.dp
 */
@Composable
fun CollectionsScreen(
    collections: List<CollectionItem>,
    deletedCount: Int = 0,
    onCollectionClick: (CollectionItem) -> Unit,
    onNavigateToRecycleBin: () -> Unit = {},
    onCreateCollection: (String, String) -> Unit,
    onRenameCollection: (String, String, String?) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onHideCollection: (String, Boolean) -> Unit = { _, _ -> },
    onHideCollections: ((Set<String>, Boolean) -> Unit)? = null,
    onMergeCollections: ((Set<String>, String) -> Unit)? = null,
    onMergeCollectionsToNew: ((Set<String>, String) -> Unit)? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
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

    var showCreateDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteBatchConfirm by remember { mutableStateOf(false) }
    var collectionToRename by remember { mutableStateOf<CollectionItem?>(null) }
    var collectionToDelete by remember { mutableStateOf<CollectionItem?>(null) }
    var activeMenuCollectionId by remember { mutableStateOf<String?>(null) }
    var sortOrder by rememberSaveable { mutableStateOf(FolderSortOrder.DEFAULT) }
    var lastAppliedSort by rememberSaveable { mutableStateOf(sortOrder) }
    var showSortSheet by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(sortOrder) {
        if (sortOrder != lastAppliedSort) {
            lastAppliedSort = sortOrder
            gridState.scrollToItem(index = 0, scrollOffset = 0)
        }
    }

    val autoCollections = collections.filter { it.isAuto && !it.isHidden }
    val userCollections = remember(collections, sortOrder) {
        val nonHidden = collections.filter { !it.isAuto && !it.isHidden }
        when (sortOrder) {
            FolderSortOrder.DEFAULT -> {
                val (newFolders, otherFolders) = nonHidden.partition { it.isNew }
                val sortedNew = newFolders.sortedByDescending { it.createdAt }
                val sortedOthers = otherFolders.sortedWith(
                    compareByDescending<CollectionItem> { it.imageCount }.thenBy { it.name.lowercase() }
                )
                sortedNew + sortedOthers
            }
            FolderSortOrder.NEWEST_FIRST -> nonHidden.sortedByDescending { it.createdAt }
            FolderSortOrder.MOST_ITEMS -> nonHidden.sortedWith(
                compareByDescending<CollectionItem> { it.imageCount }.thenBy { it.name.lowercase() }
            )
            FolderSortOrder.NAME_ASC -> nonHidden.sortedBy { it.name.lowercase() }
            FolderSortOrder.NAME_DESC -> nonHidden.sortedByDescending { it.name.lowercase() }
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
                        text = "Collections",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Curated groups & favorite sets",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    )
                }

                IconButton(onClick = { showSortSheet = true }) {
                    Icon(
                        imageVector = AppIcons.Sort,
                        contentDescription = "Sort Collections",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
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
                    // Smart Collections (2-Column Grid)
                    item(span = { GridItemSpan(2) }) {
                        Text(
                            text = "Smart Collections",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(autoCollections, key = { it.id }) { collection ->
                        CollectionCard(
                            collection = collection,
                            onClick = { onCollectionClick(collection) }
                        )
                    }
                    item(key = "col_recycle_bin") {
                        RecycleBinCollectionCard(
                            deletedCount = deletedCount,
                            onClick = onNavigateToRecycleBin
                        )
                    }

                    // User Collections
                    item(span = { GridItemSpan(2) }) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "My Collections",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    if (userCollections.isEmpty()) {
                        item(span = { GridItemSpan(2) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.xl),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyState(
                                    icon = AppIcons.Collections,
                                    title = "No custom collections yet",
                                    description = "Group screenshots into projects, receipts, or ideas for easy access.",
                                    actionLabel = "New Collection",
                                    onActionClick = { showCreateDialog = true }
                                )
                            }
                        }
                    } else {
                        items(userCollections, key = { it.id }) { collection ->
                            val isSelected = collection.id in selectedFolderIds
                            CollectionCard(
                                collection = collection,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedFolderIds = if (isSelected) {
                                            selectedFolderIds - collection.id
                                        } else {
                                            selectedFolderIds + collection.id
                                        }
                                    } else {
                                        onCollectionClick(collection)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedFolderIds = if (isSelected) {
                                        selectedFolderIds - collection.id
                                    } else {
                                        selectedFolderIds + collection.id
                                    }
                                },
                                onMenuClick = { activeMenuCollectionId = collection.id },
                                menuExpanded = activeMenuCollectionId == collection.id,
                                onDismissMenu = { activeMenuCollectionId = null },
                                menuContent = {
                                    DropdownMenuItem(
                                        text = { Text("Rename", color = colors.textPrimary) },
                                        onClick = {
                                            activeMenuCollectionId = null
                                            collectionToRename = collection
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Hide", color = colors.textPrimary) },
                                        onClick = {
                                            activeMenuCollectionId = null
                                            onHideCollection(collection.id, true)
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Folder moved to Hidden Folders",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    onHideCollection(collection.id, false)
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Collection", color = Color(0xFFF87171)) },
                                        onClick = {
                                            activeMenuCollectionId = null
                                            collectionToDelete = collection
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                val totalCollections = autoCollections.size + 1 + userCollections.size
                if (totalCollections > 4) {
                    GlassFastScrollbar(
                        gridState = gridState,
                        itemCount = totalCollections,
                        showAlphabetBubble = false,
                        topPadding = 4.dp,
                        bottomPadding = if (isSelectionMode) 164.dp else 160.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .navigationBarsPadding()
                    )
                }
            }
        }

        // Floating Folder Selection Action Toolbar
        FolderSelectionToolbar(
            selectedCount = selectedFolderIds.size,
            totalCount = userCollections.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedFolderIds = emptySet() },
            onSelectAllToggle = {
                selectedFolderIds = if (selectedFolderIds.size == userCollections.size) {
                    emptySet()
                } else {
                    userCollections.map { it.id }.toSet()
                }
            },
            onMergeClick = { showMergeDialog = true },
            onHideClick = {
                val targetIds = selectedFolderIds
                val count = targetIds.size
                if (onHideCollections != null) {
                    onHideCollections(targetIds, true)
                } else {
                    targetIds.forEach { onHideCollection(it, true) }
                }
                selectedFolderIds = emptySet()
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "$count collection${if (count > 1) "s" else ""} and contained photos moved to Hidden Vault",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        if (onHideCollections != null) {
                            onHideCollections(targetIds, false)
                        } else {
                            targetIds.forEach { onHideCollection(it, false) }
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
                    contentDescription = "Create Collection",
                    tint = colors.primaryButtonContent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    // Create Collection Dialog
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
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
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description (Optional)", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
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
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateCollection(name, description)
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

    // Rename Collection Dialog
    collectionToRename?.let { col ->
        var renameName by remember { mutableStateOf(col.name) }
        var renameDesc by remember { mutableStateOf(col.description) }

        AlertDialog(
            onDismissRequest = { collectionToRename = null },
            title = { Text("Edit Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameName,
                        onValueChange = { renameName = it },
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
                    OutlinedTextField(
                        value = renameDesc,
                        onValueChange = { renameDesc = it },
                        label = { Text("Description", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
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
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameName.isNotBlank()) {
                            onRenameCollection(col.id, renameName, renameDesc)
                            collectionToRename = null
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
                TextButton(onClick = { collectionToRename = null }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // Delete Collection Dialog
    collectionToDelete?.let { col ->
        ConfirmationDialog(
            title = "Delete Collection?",
            message = "Deleting \"${col.name}\" will NOT delete the original screenshots. It will only remove the collection grouping.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCollection(col.id)
                collectionToDelete = null
            },
            onDismiss = { collectionToDelete = null }
        )
    }

    if (showSortSheet) {
        FolderSortSheet(
            title = "Sort Collections",
            currentSort = sortOrder,
            onSelectSort = { selected ->
                sortOrder = selected
                lastAppliedSort = selected
                scope.launch {
                    gridState.scrollToItem(index = 0, scrollOffset = 0)
                }
            },
            onDismiss = { showSortSheet = false }
        )
    }

    // Batch Merge Collections Dialog
    if (showMergeDialog && selectedFolderIds.size >= 2) {
        val selectedFoldersList = userCollections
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
                    if (onMergeCollectionsToNew != null) {
                        onMergeCollectionsToNew(sourceIds, trimmedName)
                    } else {
                        onCreateCollection(trimmedName, "")
                        val resolvedTargetId = userCollections.find { it.name.equals(trimmedName, ignoreCase = true) }?.id ?: targetId
                        if (resolvedTargetId != null) {
                            onMergeCollections?.invoke(sourceIds, resolvedTargetId)
                        }
                    }
                } else if (targetId != null) {
                    onMergeCollections?.invoke(sourceIds, targetId)
                }
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "${sourceIds.size} collections merged",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    // Batch Delete Collections Dialog
    if (showDeleteBatchConfirm && selectedFolderIds.isNotEmpty()) {
        val count = selectedFolderIds.size
        ConfirmationDialog(
            title = "Delete $count Collections?",
            message = "Deleting $count selected collections will NOT delete original screenshots. They will remain in your library.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                val targetIds = selectedFolderIds
                selectedFolderIds = emptySet()
                targetIds.forEach { onDeleteCollection(it) }
                showDeleteBatchConfirm = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "$count collection${if (count > 1) "s" else ""} deleted",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showDeleteBatchConfirm = false }
        )
    }
}

/**
 * Recycle Bin Card for Smart Collections:
 * Completes the 2x2 Smart Collections grid alongside Favorites, Saved Items, and Tagged.
 * - Leading Icon: 40.dp CircleShape soft light-pastel coral-rose translucent ring
 *   (Color(0x24FDA4AF) fill, 1.dp Color(0x52FDA4AF) border, #FDA4AF / #E11D48 monochrome trash line icon, zero outer glow).
 * - Title: "Recycle Bin" (15.sp SemiBold)
 * - Subtitle: "Deleted screenshots" (12.sp Normal)
 * - Bottom Row: "${deletedCount} items" (11.sp Medium) + monochrome "Auto" pill badge (1.dp border).
 */
@Composable
private fun RecycleBinCollectionCard(
    deletedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val cardBorder = BorderStroke(1.dp, colors.cardBorderBrush)
    val cardFillModifier = Modifier.background(colors.cardFillBrush)
    val iconTint = if (colors.isDark) PastelCoralRose.copy(alpha = 0.90f) else Color(0xFFE11D48)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(cardFillModifier)
            .border(cardBorder, shape)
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
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x24FDA4AF))
                        .border(1.dp, Color(0x52FDA4AF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Trash,
                        contentDescription = "Recycle Bin",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Recycle Bin",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Deleted screenshots",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "$deletedCount items",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                }
            }
        }
    }
}
