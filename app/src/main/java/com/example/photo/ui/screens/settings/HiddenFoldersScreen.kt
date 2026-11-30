package com.example.photo.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * AMOLED Liquid Glass Hidden Folders Management Screen.
 * Lists all hidden categories and collections with unhide and delete actions.
 */
@Composable
fun HiddenFoldersScreen(
    hiddenCategories: List<CategoryItem>,
    hiddenCollections: List<CollectionItem>,
    onCategoryClick: (CategoryItem) -> Unit,
    onCollectionClick: (CollectionItem) -> Unit,
    onUnhideCategory: (String) -> Unit,
    onUnhideCollection: (String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    var deleteTargetCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var deleteTargetCollection by remember { mutableStateOf<CollectionItem?>(null) }
    var activeMenuId by remember { mutableStateOf<String?>(null) }

    val hasHiddenFolders = hiddenCategories.isNotEmpty() || hiddenCollections.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Hidden Folders",
            onBackClick = onBackClick
        )

        if (!hasHiddenFolders) {
            EmptyState(
                icon = AppIcons.FolderLock,
                title = "No Hidden Folders",
                description = "Folders and categories you hide will appear here securely."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.bottomScrollPadding
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                modifier = Modifier.fillMaxSize()
            ) {
                // Hidden Categories Section
                if (hiddenCategories.isNotEmpty()) {
                    item {
                        Text(
                            text = "Hidden Categories",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )
                    }

                    items(hiddenCategories, key = { "cat_${it.id}" }) { category ->
                        val shape = RoundedCornerShape(AppRadii.cardLarge)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.cardFillBrush)
                                .border(1.dp, colors.cardBorderBrush, shape)
                                .clickable { onCategoryClick(category) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassIconRing(
                                    icon = AppIcons.FolderLock,
                                    size = 42.dp,
                                    iconSize = 20.dp,
                                    tint = colors.textPrimary
                                )

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = category.name,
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
                                        text = "${category.imageCount} items",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            color = colors.textSecondary
                                        )
                                    )
                                }

                                // Unhide pill button
                                Button(
                                    onClick = {
                                        onUnhideCategory(category.id)
                                        Toast.makeText(context, "\"${category.name}\" restored to Categories", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = "Unhide",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // 3-dot overflow menu
                                Box(contentAlignment = Alignment.TopEnd) {
                                    IconButton(
                                        onClick = { activeMenuId = "cat_${category.id}" },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.MoreVert,
                                            contentDescription = "Options",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                                    DropdownMenu(
                                        expanded = activeMenuId == "cat_${category.id}",
                                        onDismissRequest = { activeMenuId = null },
                                        offset = DpOffset(x = (-8).dp, y = 4.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = menuContainerColor,
                                        border = BorderStroke(1.dp, colors.border)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Unhide", color = colors.textPrimary) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.Visibility,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                activeMenuId = null
                                                onUnhideCategory(category.id)
                                                Toast.makeText(context, "\"${category.name}\" restored", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = Color(0xFFF87171)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.Trash,
                                                    contentDescription = null,
                                                    tint = Color(0xFFF87171),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                activeMenuId = null
                                                deleteTargetCategory = category
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Hidden Collections Section
                if (hiddenCollections.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Hidden Collections",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )
                    }

                    items(hiddenCollections, key = { "col_${it.id}" }) { collection ->
                        val shape = RoundedCornerShape(AppRadii.cardLarge)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.cardFillBrush)
                                .border(1.dp, colors.cardBorderBrush, shape)
                                .clickable { onCollectionClick(collection) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassIconRing(
                                    icon = AppIcons.FolderLock,
                                    size = 42.dp,
                                    iconSize = 20.dp,
                                    tint = colors.textPrimary
                                )

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = collection.name,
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
                                        text = "${collection.imageCount} items",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            color = colors.textSecondary
                                        )
                                    )
                                }

                                // Unhide pill button
                                Button(
                                    onClick = {
                                        onUnhideCollection(collection.id)
                                        Toast.makeText(context, "\"${collection.name}\" restored to Collections", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = "Unhide",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // 3-dot overflow menu
                                Box(contentAlignment = Alignment.TopEnd) {
                                    IconButton(
                                        onClick = { activeMenuId = "col_${collection.id}" },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.MoreVert,
                                            contentDescription = "Options",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                                    DropdownMenu(
                                        expanded = activeMenuId == "col_${collection.id}",
                                        onDismissRequest = { activeMenuId = null },
                                        offset = DpOffset(x = (-8).dp, y = 4.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = menuContainerColor,
                                        border = BorderStroke(1.dp, colors.border)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Unhide", color = colors.textPrimary) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.Visibility,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                activeMenuId = null
                                                onUnhideCollection(collection.id)
                                                Toast.makeText(context, "\"${collection.name}\" restored", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = Color(0xFFF87171)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.Trash,
                                                    contentDescription = null,
                                                    tint = Color(0xFFF87171),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                activeMenuId = null
                                                deleteTargetCollection = collection
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Category Confirmation Dialog
    if (deleteTargetCategory != null) {
        val cat = deleteTargetCategory!!
        ConfirmationDialog(
            title = "Delete Category?",
            message = "Deleting \"${cat.name}\" will NOT delete the original screenshots.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCategory(cat.id)
                deleteTargetCategory = null
            },
            onDismiss = { deleteTargetCategory = null }
        )
    }

    // Delete Collection Confirmation Dialog
    if (deleteTargetCollection != null) {
        val col = deleteTargetCollection!!
        ConfirmationDialog(
            title = "Delete Collection?",
            message = "Deleting \"${col.name}\" will NOT delete the original screenshots.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCollection(col.id)
                deleteTargetCollection = null
            },
            onDismiss = { deleteTargetCollection = null }
        )
    }
}
