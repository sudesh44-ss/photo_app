package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors

/**
 * Floating Selection Toolbar for Folder Multi-Select Mode (Liquid Glass Aesthetic).
 * Sits cleanly above/over the bottom navigation bar with an opaque frosted pill.
 */
@Composable
fun FolderSelectionToolbar(
    selectedCount: Int,
    totalCount: Int,
    isVisible: Boolean,
    onCloseSelection: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onMergeClick: () -> Unit,
    onHideClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isAllSelected = selectedCount > 0 && selectedCount == totalCount
    val pillBackground = if (colors.isDark) Color(0xFF0E1014) else Color(0xFFFFFFFF)
    val pillBorder = if (colors.isDark) Color(0x33FFFFFF) else Color(0x26000000)

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier.zIndex(20f)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(pillBackground, CircleShape)
                    .border(
                        width = 1.dp,
                        color = pillBorder,
                        shape = CircleShape
                    ),
                color = pillBackground,
                shape = CircleShape,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Close & Count
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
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
                    }

                    // Right Actions
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 1. Select All / Deselect All
                        IconButton(onClick = onSelectAllToggle) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = if (isAllSelected) "Deselect All" else "Select All",
                                tint = if (isAllSelected) colors.textPrimary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // 2. Merge Folders (enabled when selectedCount >= 2)
                        IconButton(
                            onClick = onMergeClick,
                            enabled = selectedCount >= 2
                        ) {
                            Icon(
                                imageVector = AppIcons.Merge,
                                contentDescription = "Merge Folders",
                                tint = if (selectedCount >= 2) colors.textPrimary else colors.textMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // 3. Hide Folders
                        IconButton(onClick = onHideClick) {
                            Icon(
                                imageVector = AppIcons.VisibilityOff,
                                contentDescription = "Hide Folders",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // 4. Delete Folders
                        IconButton(onClick = onDeleteClick) {
                            Icon(
                                imageVector = AppIcons.Trash,
                                contentDescription = "Delete Folders",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
