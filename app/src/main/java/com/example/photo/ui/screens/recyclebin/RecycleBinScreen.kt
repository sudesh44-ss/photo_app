package com.example.photo.ui.screens.recyclebin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary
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
    modifier: Modifier = Modifier
) {
    var itemToDeletePermanently by remember { mutableStateOf<ScreenshotItem?>(null) }
    var showEmptyBinDialog by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Recycle Bin",
            onBackClick = onBackClick,
            actions = {
                if (items.isNotEmpty()) {
                    IconButton(onClick = { showEmptyBinDialog = true }) {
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
