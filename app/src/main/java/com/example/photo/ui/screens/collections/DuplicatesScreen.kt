package com.example.photo.ui.screens.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.util.Locale

/**
 * AMOLED Liquid Glass Duplicates Detail Screen.
 * Shows all detected duplicate screenshots with 1-tap "Select All Duplicates" & "Move to Recycle Bin" cleanup.
 */
@Composable
fun DuplicatesScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onFavoriteSelected: (Set<Long>) -> Unit = {},
    onAddToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onMoveToCollectionSelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onAssignCategorySelected: (Set<Long>, String?) -> Unit = { _, _ -> },
    onCreateAndAssignCategorySelected: (Set<Long>, String) -> Unit = { _, _ -> },
    onAddTagsSelected: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    onHideSelected: (Set<Long>) -> Unit = {},
    onUnhideSelected: (Set<Long>) -> Unit = {},
    onDeleteSelected: (Set<Long>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pendingCleanupIds by remember { mutableStateOf<Set<Long>?>(null) }

    SmartCollectionDetailBody(
        title = "Duplicates",
        items = items,
        categories = categories,
        collections = collections,
        allExistingTags = allExistingTags,
        columns = columns,
        emptyIcon = AppIcons.Copy,
        emptyTitle = "No Duplicates Detected",
        emptyDescription = "Duplicate screenshots detected during device scans will appear here for easy cleanup.",
        onBackClick = onBackClick,
        onScreenshotClick = onScreenshotClick,
        onScreenshotWithContextClick = onScreenshotWithContextClick,
        onFavoriteSelected = onFavoriteSelected,
        onAddToCollectionSelected = onAddToCollectionSelected,
        onMoveToCollectionSelected = onMoveToCollectionSelected,
        onCreateCollection = onCreateCollection,
        onAssignCategorySelected = onAssignCategorySelected,
        onCreateAndAssignCategorySelected = onCreateAndAssignCategorySelected,
        onAddTagsSelected = onAddTagsSelected,
        onHideSelected = onHideSelected,
        onUnhideSelected = onUnhideSelected,
        onDeleteSelected = onDeleteSelected,
        topActionBanner = { sortedItems, selectedIds, onSetSelection, _ ->
            val colors = LocalAppColors.current
            val totalBytes = remember(sortedItems) { sortedItems.sumOf { it.sizeBytes } }
            val allSelected = selectedIds.size == sortedItems.size && sortedItems.isNotEmpty()
            val targetIds = if (selectedIds.isNotEmpty()) selectedIds else sortedItems.map { it.id }.toSet()
            val destructiveTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

            val shape = RoundedCornerShape(AppRadii.cardLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = 6.dp)
                    .clip(shape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${sortedItems.size} duplicate screenshot${if (sortedItems.size == 1) "" else "s"} • ${formatStorageSize(totalBytes)} reclaimable",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassPill(
                            text = if (allSelected) "Deselect All" else "Select All Duplicates",
                            isSelected = allSelected,
                            leadingIcon = AppIcons.Check,
                            onClick = {
                                onSetSelection(
                                    if (allSelected) emptySet() else sortedItems.map { it.id }.toSet()
                                )
                            }
                        )

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x1FF87171))
                                .border(1.dp, Color(0x4DF87171), CircleShape)
                                .clickable { pendingCleanupIds = targetIds }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.Trash,
                                contentDescription = null,
                                tint = destructiveTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Move to Recycle Bin",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = destructiveTint
                                )
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier
    )

    pendingCleanupIds?.let { targetIds ->
        ConfirmationDialog(
            title = "Clean Up ${targetIds.size} Duplicate${if (targetIds.size == 1) "" else "s"}?",
            message = "These duplicate screenshots will be moved to the Recycle Bin so you can free up storage while keeping originals safe.",
            confirmLabel = "Move to Recycle Bin",
            isDestructive = true,
            onConfirm = {
                onDeleteSelected(targetIds)
                pendingCleanupIds = null
            },
            onDismiss = { pendingCleanupIds = null }
        )
    }
}

private fun formatStorageSize(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
