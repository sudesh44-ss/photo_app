package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * Floating Selection Toolbar (AMOLED Liquid Glass).
 */
@Composable
fun SelectionToolbar(
    selectedCount: Int,
    totalCount: Int,
    isVisible: Boolean,
    onCloseSelection: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onShareClick: () -> Unit = {},
    onFavoriteClick: () -> Unit,
    onAddToCollectionClick: () -> Unit,
    onAssignCategoryClick: () -> Unit,
    onHideClick: (() -> Unit)? = null,
    onUnhideClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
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
                    .border(
                        width = 1.dp,
                        color = colors.navBarBorder,
                        shape = CircleShape
                    ),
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
                                contentDescription = "Select all toggle",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onShareClick) {
                            Icon(
                                imageVector = AppIcons.Share,
                                contentDescription = "Share",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onFavoriteClick) {
                            Icon(
                                imageVector = AppIcons.Star,
                                contentDescription = "Favorite",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onAddToCollectionClick) {
                            Icon(
                                imageVector = AppIcons.Collections,
                                contentDescription = "Add to Collection",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onAssignCategoryClick) {
                            Icon(
                                imageVector = AppIcons.Folder,
                                contentDescription = "Assign Category",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (onUnhideClick != null) {
                            IconButton(onClick = onUnhideClick) {
                                Icon(
                                    imageVector = AppIcons.Visibility,
                                    contentDescription = "Unhide Photos",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (onHideClick != null) {
                            IconButton(onClick = onHideClick) {
                                Icon(
                                    imageVector = AppIcons.VisibilityOff,
                                    contentDescription = "Hide Photos",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (onArchiveClick != null) {
                            IconButton(onClick = onArchiveClick) {
                                Icon(
                                    imageVector = AppIcons.Archive,
                                    contentDescription = "Archive Photos",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        IconButton(onClick = onDeleteClick) {
                            Icon(
                                imageVector = AppIcons.Trash,
                                contentDescription = "Delete",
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
