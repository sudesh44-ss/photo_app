package com.example.photo.ui.screens.recyclebin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AMOLED Liquid Glass Recycle Bin Screen.
 */
@Composable
fun RecycleBinScreen(
    items: List<ScreenshotItem>,
    onRestoreItem: (Long) -> Unit,
    onPermanentlyDeleteItem: (Long) -> Unit,
    onEmptyRecycleBin: () -> Unit,
    onBackClick: () -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    isGridView: Boolean = false,
    onToggleGridView: () -> Unit = {},
    onRestoreItems: (Set<Long>) -> Unit = { ids -> ids.forEach(onRestoreItem) },
    onPermanentlyDeleteItems: (Set<Long>) -> Unit = { ids -> ids.forEach(onPermanentlyDeleteItem) },
    modifier: Modifier = Modifier
) {
    var itemToDeletePermanently by remember { mutableStateOf<ScreenshotItem?>(null) }
    var showEmptyBinDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = isGridView && selectedIds.isNotEmpty()
    val colors = LocalAppColors.current

    LaunchedEffect(items, isGridView) {
        if (!isGridView) {
            selectedIds = emptySet()
        } else if (selectedIds.isNotEmpty()) {
            val validIds = items.map { it.id }.toSet()
            val pruned = selectedIds.intersect(validIds)
            if (pruned != selectedIds) {
                selectedIds = pruned
            }
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Recycle Bin",
                onBackClick = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (isGridView) AppIcons.ListView else AppIcons.Categories,
                            contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (items.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = { showEmptyBinDialog = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Trash,
                                contentDescription = "Empty Recycle Bin",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            // 30-day retention notice banner
            val bannerShape = RoundedCornerShape(AppRadii.card)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                    .clip(bannerShape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, bannerShape)
                    .padding(AppSpacing.md)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.AboutDiagnostics,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Items in the Recycle Bin will be permanently deleted after 30 days.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    )
                }
            }

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Trash,
                        title = "Recycle Bin is Empty",
                        description = "Deleted screenshots will appear here before being permanently removed."
                    )
                }
            } else {
                Crossfade(
                    targetState = isGridView,
                    label = "RecycleBinViewModeCrossfade",
                    modifier = Modifier.fillMaxSize()
                ) { gridMode ->
                    if (!gridMode) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.sm,
                                bottom = AppSpacing.subScreenBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { it.id }) { item ->
                                RecycleBinItemRow(
                                    item = item,
                                    onThumbnailClick = { onScreenshotWithContextClick?.invoke(item, items) },
                                    onRestore = { onRestoreItem(item.id) },
                                    onPermanentDelete = { itemToDeletePermanently = item }
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.sm,
                                bottom = if (isSelectionMode) 100.dp else AppSpacing.subScreenBottomPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            gridItems(items, key = { it.id }) { item ->
                                val isSelected = item.id in selectedIds
                                RecycleBinGridTile(
                                    item = item,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (isSelected) {
                                                selectedIds - item.id
                                            } else {
                                                selectedIds + item.id
                                            }
                                        } else {
                                            onScreenshotWithContextClick?.invoke(item, items)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    },
                                    onRestore = { onRestoreItem(item.id) },
                                    onPermanentDelete = { itemToDeletePermanently = item }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Grid Mode Multi-Select Floating Action Bar
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            RecycleBinSelectionBar(
                selectedCount = selectedIds.size,
                allSelected = selectedIds.size == items.size && items.isNotEmpty(),
                onCloseSelection = { selectedIds = emptySet() },
                onSelectAllToggle = {
                    selectedIds = if (selectedIds.size == items.size) {
                        emptySet()
                    } else {
                        items.map { it.id }.toSet()
                    }
                },
                onRestoreSelected = {
                    val targetIds = selectedIds
                    selectedIds = emptySet()
                    onRestoreItems(targetIds)
                },
                onDeleteSelected = { showBulkDeleteDialog = true }
            )
        }
    }

    // Permanent Delete Single Item Dialog
    itemToDeletePermanently?.let { item ->
        ConfirmationDialog(
            title = "Delete Permanently?",
            message = "This screenshot will be permanently erased from device storage. This action cannot be undone.",
            confirmLabel = "Delete Forever",
            isDestructive = true,
            onConfirm = {
                onPermanentlyDeleteItem(item.id)
                itemToDeletePermanently = null
            },
            onDismiss = { itemToDeletePermanently = null }
        )
    }

    // Bulk Permanent Delete Dialog (Grid Multi-Select)
    if (showBulkDeleteDialog && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        ConfirmationDialog(
            title = "Delete $count Item${if (count == 1) "" else "s"} Permanently?",
            message = "The selected screenshot${if (count == 1) "" else "s"} will be permanently erased from device storage. This action cannot be undone.",
            confirmLabel = "Delete Forever",
            isDestructive = true,
            onConfirm = {
                val targetIds = selectedIds
                showBulkDeleteDialog = false
                selectedIds = emptySet()
                onPermanentlyDeleteItems(targetIds)
            },
            onDismiss = { showBulkDeleteDialog = false }
        )
    }

    // Empty Recycle Bin Confirmation Dialog
    if (showEmptyBinDialog) {
        ConfirmationDialog(
            title = "Empty Recycle Bin?",
            message = "Are you sure you want to permanently delete all ${items.size} items? This cannot be undone.",
            confirmLabel = "Empty Bin",
            isDestructive = true,
            onConfirm = {
                onEmptyRecycleBin()
                showEmptyBinDialog = false
            },
            onDismiss = { showEmptyBinDialog = false }
        )
    }
}

@Composable
private fun RecycleBinGridTile(
    item: ScreenshotItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    val colors = LocalAppColors.current
    val pillBackground = if (colors.isDark) Color(0xA60E0E10) else Color(0xD9FFFFFF)
    val deleteTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    Box(modifier = Modifier.aspectRatio(1f)) {
        ScreenshotGridItem(
            item = item,
            isSelected = isSelected,
            isSelectionMode = isSelectionMode,
            onClick = onClick,
            onLongClick = onLongClick,
            cornerRadius = 12.dp
        )

        if (!isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(pillBackground)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onRestore),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Refresh,
                    contentDescription = "Restore",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(pillBackground)
                    .border(1.dp, Color(0x55F87171), CircleShape)
                    .clickable(onClick = onPermanentDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Trash,
                    contentDescription = "Delete Forever",
                    tint = deleteTint,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun RecycleBinSelectionBar(
    selectedCount: Int,
    allSelected: Boolean,
    onCloseSelection: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onRestoreSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    val colors = LocalAppColors.current
    val deleteTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .border(1.dp, colors.navBarBorder, CircleShape),
            color = colors.navBarBackground,
            shape = CircleShape
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCloseSelection) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close selection",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSelectAllToggle) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = if (allSelected) "Deselect all" else "Select all",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(onClick = onRestoreSelected) {
                        Icon(
                            imageVector = AppIcons.Refresh,
                            contentDescription = "Restore selected",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(onClick = onDeleteSelected) {
                        Icon(
                            imageVector = AppIcons.Trash,
                            contentDescription = "Delete selected permanently",
                            tint = deleteTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecycleBinItemRow(
    item: ScreenshotItem,
    onThumbnailClick: () -> Unit = {},
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    val colors = LocalAppColors.current
    val deletedDate = remember(item.dateAdded) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(item.dateAdded * 1000L))
    }

    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            ) {
                ScreenshotGridItem(
                    item = item,
                    isSelected = false,
                    isSelectionMode = false,
                    onClick = onThumbnailClick,
                    onLongClick = {}
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.aiTitle ?: item.filename,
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
                    text = "Deleted: $deletedDate",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onRestore,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onPermanentDelete,
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33F87171)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Delete Forever", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
