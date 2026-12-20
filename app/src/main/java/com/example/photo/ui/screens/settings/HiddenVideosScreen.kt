package com.example.photo.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.example.photo.engine.performance.ObserveUiScrollInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.SelectionToolbar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel

/**
 * Vault-Protected Hidden Videos Screen styled in Glimpse's Light Mode & AMOLED `#000000`
 * Frosted Liquid Glass design language. Supports direct private playback, multi-select Unhide,
 * and Recycle Bin deletion.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HiddenVideosScreen(
    items: List<ScreenshotItem>,
    columns: Int = 3,
    onBackClick: () -> Unit,
    onVideoClick: (ScreenshotItem) -> Unit,
    onUnhideSelected: (Set<Long>) -> Unit,
    onDeleteSelected: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
                title = if (items.isNotEmpty()) "Hidden Videos (${items.size})" else "Hidden Videos",
                onBackClick = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == items.size) {
                                    emptySet()
                                } else {
                                    items.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selectedIds.size == items.size) {
                                    AppIcons.Close
                                } else {
                                    AppIcons.Check
                                },
                                contentDescription = if (selectedIds.size == items.size) "Deselect All" else "Select All",
                                tint = colors.iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Rounded.VideocamOff,
                        title = "No Hidden Videos",
                        description = "Videos you hide will be kept safe here."
                    )
                }
            } else {
                val hiddenGridState = rememberLazyGridState()
                ObserveUiScrollInteraction(
                    isInteracting = hiddenGridState.isScrollInProgress,
                    sourceKey = "hidden_videos_grid"
                )
                LazyVerticalGrid(
                    state = hiddenGridState,
                    columns = GridCells.Fixed(columns.coerceIn(2, 5)),
                    contentPadding = PaddingValues(
                        top = AppSpacing.sm,
                        bottom = if (isSelectionMode) 100.dp else AppSpacing.subScreenBottomPadding,
                        start = AppSpacing.md,
                        end = AppSpacing.md
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = items,
                        key = { it.id },
                        contentType = { "hidden_video_tile" }
                    ) { item ->
                        val isSelected = item.id in selectedIds
                        val thumbModel = remember(item.id, item.uri, item.filePath) {
                            MediaVideoThumbModel(item.id, item.uri, item.filePath)
                        }
                        val itemScale by animateFloatAsState(
                            targetValue = if (isSelected) 0.90f else 1f,
                            label = "hiddenVideoSelectScale"
                        )
                        val shape = RoundedCornerShape(14.dp)

                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(shape)
                                .background(if (colors.isDark) Color(0xFF101014) else Color(0xFFEAECEF))
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF60A5FA) else colors.border,
                                    shape = shape
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (isSelected) {
                                                selectedIds - item.id
                                            } else {
                                                selectedIds + item.id
                                            }
                                        } else {
                                            onVideoClick(item)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedIds = if (isSelected) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    }
                                )
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumbModel).size(360).build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = item.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(scaleX = itemScale, scaleY = itemScale)
                            )

                            // Top-left selection badge when in multi-select mode
                            if (isSelectionMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color(0xFF2563EB) else Color.Black.copy(alpha = 0.45f)
                                        )
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom-right duration pill
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = VideoMediaItem.formatDuration(item.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Selection Toolbar (`Unhide` & `Delete`)
        SelectionToolbar(
            selectedCount = selectedIds.size,
            totalCount = items.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedIds = emptySet() },
            onSelectAllToggle = {
                selectedIds = if (selectedIds.size == items.size) {
                    emptySet()
                } else {
                    items.map { it.id }.toSet()
                }
            },
            onFavoriteClick = {},
            onAddToCollectionClick = {},
            onAssignCategoryClick = {},
            onUnhideClick = {
                onUnhideSelected(selectedIds)
                selectedIds = emptySet()
            },
            onDeleteClick = {
                showDeleteConfirm = true
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showDeleteConfirm) {
            ConfirmationDialog(
                title = "Move to Recycle Bin?",
                message = "Move ${selectedIds.size} hidden ${if (selectedIds.size == 1) "video" else "videos"} to Recycle Bin?",
                confirmLabel = "Move to Bin",
                isDestructive = true,
                icon = AppIcons.Trash,
                onConfirm = {
                    onDeleteSelected(selectedIds)
                    selectedIds = emptySet()
                    showDeleteConfirm = false
                },
                onDismiss = { showDeleteConfirm = false }
            )
        }
    }
}
