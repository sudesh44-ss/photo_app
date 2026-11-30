package com.example.photo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing

/**
 * Reusable screenshot grid that adapts to user column preferences and supports multi-select.
 * Responsive density:
 * - 2 columns: 16.dp radius, 10.dp gap
 * - 3 columns: 12.dp radius, 6.dp gap
 * - 4 columns: 8.dp radius, 4.dp gap
 */
@Composable
fun ScreenshotGrid(
    items: List<ScreenshotItem>,
    columns: Int = 3,
    selectedIds: Set<Long> = emptySet(),
    isSelectionMode: Boolean = false,
    onItemClick: (ScreenshotItem) -> Unit,
    onItemLongClick: (ScreenshotItem) -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.md),
    emptyMessage: String = "No screenshots found",
    emptyActionLabel: String? = null,
    onEmptyActionClick: (() -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    showFastScroll: Boolean = true
) {
    if (items.isEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            EmptyState(
                icon = AppIcons.Gallery,
                title = "Library is Empty",
                description = emptyMessage,
                actionLabel = emptyActionLabel,
                onActionClick = onEmptyActionClick
            )
        }
    } else {
        val gap = when (columns) {
            2 -> 10.dp
            4 -> 4.dp
            else -> 6.dp
        }
        val radius = when (columns) {
            2 -> 16.dp
            4 -> 8.dp
            else -> 12.dp
        }

        Box(modifier = modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                items(
                    items = items,
                    key = { it.id }
                ) { item ->
                    ScreenshotGridItem(
                        item = item,
                        isSelected = item.id in selectedIds,
                        isSelectionMode = isSelectionMode,
                        onClick = { onItemClick(item) },
                        onLongClick = { onItemLongClick(item) },
                        cornerRadius = radius
                    )
                }
            }

            if (showFastScroll && items.size > 15) {
                GlassFastScrollbar(
                    gridState = gridState,
                    itemCount = items.size,
                    showAlphabetBubble = false,
                    topPadding = 8.dp,
                    bottomPadding = if (isSelectionMode) 100.dp else 92.dp,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
    }
}
