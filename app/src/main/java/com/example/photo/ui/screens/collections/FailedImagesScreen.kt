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
import androidx.compose.material3.CircularProgressIndicator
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
 * AMOLED Liquid Glass Failed Images Detail Screen.
 * Displays screenshots whose OCR / intelligence analysis failed or remained unprocessed,
 * with a top "Retry Analysis" action pill to re-run OCR & classification.
 */
@Composable
fun FailedImagesScreen(
    items: List<ScreenshotItem>,
    isRetrying: Boolean = false,
    categories: List<CategoryItem> = emptyList(),
    collections: List<CollectionItem> = emptyList(),
    allExistingTags: List<String> = emptyList(),
    columns: Int = 3,
    onBackClick: () -> Unit,
    onRetryAnalysis: (Set<Long>?, (Int) -> Unit) -> Unit,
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
        title = "Failed",
        items = items,
        categories = categories,
        collections = collections,
        allExistingTags = allExistingTags,
        columns = columns,
        emptyIcon = AppIcons.AlertCircle,
        emptyTitle = "No Failed Scans",
        emptyDescription = "Screenshots that fail OCR or intelligence analysis will appear here so you can retry them anytime.",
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
            val targetIds = if (selectedIds.isNotEmpty()) selectedIds else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = 6.dp)
                    .clip(shape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${sortedItems.size} failed scan${if (sortedItems.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary
                        )
                    )

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isRetrying) colors.primaryButtonFill.copy(alpha = 0.6f)
                                else colors.primaryButtonFill
                            )
                            .clickable(enabled = !isRetrying) {
                                onRetryAnalysis(targetIds) { recovered ->
                                    onSetSelection(emptySet())
                                    showMessage(
                                        if (recovered > 0) {
                                            "Re-analyzed $recovered screenshot${if (recovered == 1) "" else "s"} successfully"
                                        } else {
                                            "Could not recover unreadable screenshots"
                                        }
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isRetrying) {
                            CircularProgressIndicator(
                                color = colors.primaryButtonContent,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = null,
                                tint = colors.primaryButtonContent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRetrying) "Retrying..." else "Retry Analysis",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryButtonContent
                            )
                        )
                    }
                }
            }
        },
        modifier = modifier
    )
}
