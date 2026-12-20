package com.example.photo.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionToolbar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * AMOLED Liquid Glass Hidden Photos Screen.
 * Displays hidden photos with full multi-selection, unhide, and delete actions.
 */
@Composable
fun HiddenPhotosScreen(
    items: List<ScreenshotItem>,
    columns: Int = 3,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onUnhideSelected: (Set<Long>) -> Unit,
    onDeleteSelected: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val hasFolderItems = remember(items) { items.any { it.hiddenByFolderId != null } }
    val hasIndividualItems = remember(items) { items.any { it.hiddenByFolderId == null } }
    var filterIndividuallyOnly by remember(hasFolderItems) { mutableStateOf(hasFolderItems && hasIndividualItems) }

    val displayedItems = remember(items, filterIndividuallyOnly) {
        if (hasFolderItems && filterIndividuallyOnly) {
            val individual = items.filter { it.hiddenByFolderId == null }
            if (individual.isNotEmpty()) individual else items
        } else {
            items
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
                title = "Hidden Photos",
                onBackClick = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                },
                actions = {
                    if (displayedItems.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == displayedItems.size) {
                                    emptySet()
                                } else {
                                    displayedItems.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selectedIds.size == displayedItems.size && displayedItems.isNotEmpty()) {
                                    AppIcons.Close
                                } else {
                                    AppIcons.Check
                                },
                                contentDescription = if (selectedIds.size == displayedItems.size) "Deselect All" else "Select All",
                                tint = colors.iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            // Segmented filter chips when both individual and folder-hidden items exist
            if (hasFolderItems && hasIndividualItems) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val indCount = items.count { it.hiddenByFolderId == null }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (filterIndividuallyOnly) colors.primaryButtonFill else colors.cardFill)
                            .border(1.dp, if (filterIndividuallyOnly) colors.textPrimary else colors.border, CircleShape)
                            .clickable {
                                filterIndividuallyOnly = true
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Individual ($indCount)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (filterIndividuallyOnly) colors.primaryButtonContent else colors.textPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (!filterIndividuallyOnly) colors.primaryButtonFill else colors.cardFill)
                            .border(1.dp, if (!filterIndividuallyOnly) colors.textPrimary else colors.border, CircleShape)
                            .clickable {
                                filterIndividuallyOnly = false
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "All Photos (${items.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!filterIndividuallyOnly) colors.primaryButtonContent else colors.textPrimary
                        )
                    }
                }
            }

            if (displayedItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.VisibilityOff,
                        title = "No Hidden Photos",
                        description = "Photos you hide will be kept safe here."
                    )
                }
            } else {
                ScreenshotGrid(
                    items = displayedItems,
                    columns = columns,
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            selectedIds = if (item.id in selectedIds) {
                                selectedIds - item.id
                            } else {
                                selectedIds + item.id
                            }
                        } else if (onScreenshotWithContextClick != null) {
                            onScreenshotWithContextClick(item, displayedItems)
                        } else {
                            onScreenshotClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        selectedIds = if (item.id in selectedIds) {
                            selectedIds - item.id
                        } else {
                            selectedIds + item.id
                        }
                    },
                    onDragSelectChange = { selectedIds = it },
                    contentPadding = PaddingValues(
                        top = AppSpacing.sm,
                        bottom = if (isSelectionMode) 100.dp else AppSpacing.subScreenBottomPadding,
                        start = AppSpacing.md,
                        end = AppSpacing.md
                    )
                )
            }
        }

        // Floating Selection Toolbar
        SelectionToolbar(
            selectedCount = selectedIds.size,
            totalCount = displayedItems.size,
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

        // Delete Confirmation Dialog
        if (showDeleteConfirm) {
            ConfirmationDialog(
                title = "Move to Recycle Bin?",
                message = "Move ${selectedIds.size} hidden ${if (selectedIds.size == 1) "photo" else "photos"} to Recycle Bin?",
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
