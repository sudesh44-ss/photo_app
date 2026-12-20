package com.example.photo.ui.screens.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * AMOLED Liquid Glass Blurry Photos Smart Collection Detail Screen.
 * Reuses [SmartCollectionDetailBody] for Multi-Select, Share, Delete/Move to Trash, Sorting,
 * and adds a top "Mark Not Blurry" / Restore action banner.
 */
@Composable
fun BlurryPhotosScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onMarkNotBlurry: (Set<Long>) -> Unit,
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
    SmartCollectionDetailBody(
        title = "Blurry Photos",
        items = items,
        categories = categories,
        collections = collections,
        allExistingTags = allExistingTags,
        columns = columns,
        emptyIcon = AppIcons.Sparkle,
        emptyTitle = "No Blurry Photos",
        emptyDescription = "Out-of-focus camera shots detected by on-device sharpness analysis will appear here. Screenshots are automatically excluded.",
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
        topActionBanner = { sortedItems, selectedIds, onSetSelection, showMessage ->
            val colors = LocalAppColors.current
            val shape = RoundedCornerShape(AppRadii.cardLarge)
            val accentColor = if (colors.isDark) {
                androidx.compose.ui.graphics.Color(0xFF818CF8)
            } else {
                androidx.compose.ui.graphics.Color(0xFF4F46E5)
            }
            val targetIds = if (selectedIds.isNotEmpty()) selectedIds else sortedItems.map { it.id }.toSet()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                    .clip(shape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selectedIds.isNotEmpty()) {
                        "${selectedIds.size} selected"
                    } else {
                        "${sortedItems.size} out-of-focus shots"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.32f), CircleShape)
                        .clickable(enabled = targetIds.isNotEmpty()) {
                            onMarkNotBlurry(targetIds)
                            onSetSelection(emptySet())
                            showMessage("Restored ${targetIds.size} photo(s) from Blurry Photos")
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedIds.isNotEmpty()) "Not Blurry" else "Keep All",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }
        },
        modifier = modifier
    )
}
