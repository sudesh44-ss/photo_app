package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ingestion.SimilarityGroupingEngine
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.BulkCategoryTagDialog
import com.example.photo.ui.components.BulkCollectionDialog
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.components.SelectionToolbar
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class SimilarPhotoClusterUi(
    val setNumber: Int,
    val groupId: Long,
    val items: List<ScreenshotItem>,
    val bestShotId: Long?
)

/**
 * Grouped Similar Photos screen showing scan-detected burst/angle sets with a
 * "Best Shot" highlight badge and 1-tap "Keep Best & Delete Rest" storage cleanup.
 */
@Composable
fun SimilarPhotosScreen(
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
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()

    var sortOrder by remember { mutableStateOf(SortOrder.RECENTLY_ADDED) }
    var showSortSheet by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var pendingDeleteIds by remember { mutableStateOf<Set<Long>?>(null) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryTagDialog by remember { mutableStateOf(false) }

    val isSelectionMode = selectedIds.isNotEmpty()
    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    val clusters = remember(items, sortOrder) {
        val grouped = items
            .filter { it.similarGroupId != null }
            .groupBy { it.similarGroupId!! }
            .entries
            .filter { it.value.size >= 2 }
        val orderedGroups = when (sortOrder) {
            SortOrder.OLDEST -> grouped.sortedBy { entry -> entry.value.minOf { it.dateAdded } }
            SortOrder.NAME -> grouped.sortedBy { entry -> entry.value.first().filename.lowercase() }
            else -> grouped.sortedByDescending { entry -> entry.value.maxOf { it.dateAdded } }
        }
        orderedGroups.mapIndexed { idx, entry ->
            val bestId = SimilarityGroupingEngine.selectBestShotId(entry.value)
            val orderedMembers = entry.value.sortedWith(
                compareByDescending<ScreenshotItem> { it.id == bestId }
                    .thenByDescending { it.dateAdded }
            )
            SimilarPhotoClusterUi(
                setNumber = idx + 1,
                groupId = entry.key,
                items = orderedMembers,
                bestShotId = bestId
            )
        }
    }

    val flatOrderedItems = remember(clusters) { clusters.flatMap { it.items } }
    val nonBestIds = remember(clusters) {
        clusters.flatMap { cluster ->
            cluster.items.filter { it.id != cluster.bestShotId }.map { it.id }
        }.toSet()
    }
    val nonBestReclaimableBytes = remember(clusters, nonBestIds) {
        flatOrderedItems.filter { it.id in nonBestIds }.sumOf { it.sizeBytes }
    }

    val radius = when (columns) {
        2 -> 16.dp
        4 -> 8.dp
        else -> 12.dp
    }
    val gap = when (columns) {
        2 -> 10.dp
        4 -> 4.dp
        else -> 6.dp
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Similar Photos",
                onBackClick = {
                    if (isSelectionMode) selectedIds = emptySet() else onBackClick()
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
                    if (!isSelectionMode && flatOrderedItems.isNotEmpty()) {
                        IconButton(onClick = {
                            selectedIds = nonBestIds.ifEmpty { setOf(flatOrderedItems.first().id) }
                        }) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Select",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            if (clusters.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Sparkles,
                        title = "No Similar Photos Detected",
                        description = "Burst shots, slightly different poses, and visually similar clicks will automatically group here during scanning."
                    )
                }
            } else {
                val destructiveTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                val allExtraSelected = nonBestIds.isNotEmpty() && nonBestIds.all { it in selectedIds }

                // Summary & Keep Best cleanup banner
                val bannerShape = RoundedCornerShape(AppRadii.cardLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.sm, vertical = 6.dp)
                        .clip(bannerShape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, bannerShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${clusters.size} similar set${if (clusters.size == 1) "" else "s"} • ${flatOrderedItems.size} photos • ${formatSimilarBytes(nonBestReclaimableBytes)} in extra shots",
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
                                text = if (allExtraSelected) "Clear Extra Selection" else "Select Extra Shots (${nonBestIds.size})",
                                isSelected = allExtraSelected,
                                leadingIcon = AppIcons.Check,
                                onClick = {
                                    selectedIds = if (allExtraSelected) emptySet() else nonBestIds
                                }
                            )
                            if (nonBestIds.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x1FF87171))
                                        .border(1.dp, Color(0x4DF87171), CircleShape)
                                        .clickable {
                                            pendingDeleteIds = selectedIds.ifEmpty { nonBestIds }
                                        }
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
                                        text = if (selectedIds.isNotEmpty()) "Delete Selected (${selectedIds.size})" else "Keep Best & Delete Rest",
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
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = AppSpacing.sm,
                            end = AppSpacing.sm,
                            top = AppSpacing.xs,
                            bottom = if (isSelectionMode) 108.dp else AppSpacing.subScreenBottomPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        clusters.forEach { cluster ->
                            item(
                                key = "similar_header_${cluster.groupId}",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                val extraInSet = cluster.items.filter { it.id != cluster.bestShotId }.map { it.id }.toSet()
                                val setSelected = extraInSet.isNotEmpty() && extraInSet.all { it in selectedIds }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 4.dp, start = 4.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Set ${cluster.setNumber} • ${cluster.items.size} similar shots",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = dateFmt.format(Date(cluster.items.maxOf { it.dateAdded })),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = colors.textSecondary
                                            )
                                        )
                                    }
                                    if (extraInSet.isNotEmpty()) {
                                        GlassPill(
                                            text = if (setSelected) "Selected" else "Select Extra",
                                            isSelected = setSelected,
                                            onClick = {
                                                selectedIds = if (setSelected) {
                                                    selectedIds - extraInSet
                                                } else {
                                                    selectedIds + extraInSet
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            items(
                                items = cluster.items,
                                key = { item -> "sim_${cluster.groupId}_${item.id}" }
                            ) { item ->
                                val isBest = item.id == cluster.bestShotId
                                Box {
                                    ScreenshotGridItem(
                                        item = item,
                                        isSelected = item.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedIds = if (item.id in selectedIds) {
                                                    selectedIds - item.id
                                                } else {
                                                    selectedIds + item.id
                                                }
                                            } else if (onScreenshotWithContextClick != null) {
                                                onScreenshotWithContextClick(item, cluster.items)
                                            } else {
                                                onScreenshotClick(item)
                                            }
                                        },
                                        onLongClick = {
                                            selectedIds = if (item.id in selectedIds) {
                                                selectedIds - item.id
                                            } else {
                                                selectedIds + item.id
                                            }
                                        },
                                        cornerRadius = radius
                                    )
                                    if (isBest) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (colors.isDark) Color(0xCC0D0E12) else Color(0xEBFFFFFF)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = Color(0x99F59E0B),
                                                    shape = CircleShape
                                                )
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Sparkle,
                                                contentDescription = null,
                                                tint = Color(0xFFF59E0B),
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = "Best Shot",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (colors.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (flatOrderedItems.size > 15) {
                        GlassFastScrollbar(
                            gridState = gridState,
                            itemCount = flatOrderedItems.size + clusters.size,
                            showAlphabetBubble = false,
                            topPadding = 8.dp,
                            bottomPadding = if (isSelectionMode) 112.dp else 92.dp,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }

        SelectionToolbar(
            selectedCount = selectedIds.size,
            totalCount = flatOrderedItems.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedIds = emptySet() },
            onSelectAllToggle = {
                selectedIds = if (selectedIds.size == flatOrderedItems.size) {
                    emptySet()
                } else {
                    flatOrderedItems.map { it.id }.toSet()
                }
            },
            onShareClick = {
                val picked = flatOrderedItems.filter { it.id in selectedIds }
                ShareHelper.shareImages(context, picked)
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
            onDeleteClick = { pendingDeleteIds = selectedIds },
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

    pendingDeleteIds?.let { targetIds ->
        ConfirmationDialog(
            title = "Move ${targetIds.size} Similar Photo${if (targetIds.size == 1) "" else "s"} to Recycle Bin?",
            message = "Selected extra shots will be moved to the Recycle Bin while keeping your Best Shots safe.",
            confirmLabel = "Move to Bin",
            isDestructive = true,
            onConfirm = {
                onDeleteSelected(targetIds)
                selectedIds = emptySet()
                pendingDeleteIds = null
            },
            onDismiss = { pendingDeleteIds = null }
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

private fun formatSimilarBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
