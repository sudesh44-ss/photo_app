package com.example.photo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.getCategoryPastelColor

/**
 * AMOLED Liquid Glass Category Card (Uniform for both List & 2-Column Grid).
 *
 * Implements:
 * - RoundedCornerShape(22.dp)
 * - Neutral frosted glass fill + specular top-lit 1.dp rim border (zero card color bleed)
 * - 42.dp flat translucent pastel circular icon badge with thin line folder icon
 * - Theme-reactive category title (15.sp SemiBold) + secondary item count (12.sp)
 * - Reactive three-dot menu icon
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CategoryCard(
    category: CategoryItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuContent: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val pastelColor = getCategoryPastelColor(category.name)

    val cardBorder = if (isSelectionMode && isSelected) {
        BorderStroke(1.5.dp, if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF))
    } else {
        BorderStroke(1.dp, colors.cardBorderBrush)
    }

    val cardFillModifier = if (isSelectionMode && isSelected) {
        Modifier.background(if (!colors.isDark) Color(0x12000000) else Color(0x1AFFFFFF))
    } else {
        Modifier.background(colors.cardFillBrush)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(cardFillModifier)
            .border(cardBorder, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick ?: onMenuClick
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PastelIconRing(
                icon = AppIcons.Folder,
                accentColor = pastelColor,
                size = 42.dp,
                iconSize = 20.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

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
                        fontWeight = FontWeight.Normal,
                        color = colors.textSecondary
                    ),
                    maxLines = 1
                )
            }

            if (category.isNew) {
                NewBadge()
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .then(
                            if (isSelected) {
                                Modifier.background(if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF))
                            } else {
                                Modifier.border(1.dp, if (!colors.isDark) Color(0x33000000) else Color(0x33FFFFFF), CircleShape)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = "Selected",
                            tint = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0A),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else if (onMenuClick != null || menuContent != null) {
                Box(contentAlignment = Alignment.TopEnd) {
                    IconButton(
                        onClick = onMenuClick ?: {},
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.MoreVert,
                            contentDescription = "Category options",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (menuContent != null) {
                        val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = onDismissMenu,
                            offset = DpOffset(x = (-8).dp, y = 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = menuContainerColor,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            menuContent()
                        }
                    }
                }
            }
        }
    }
}

/**
 * AMOLED Liquid Glass Collection Card:
 * - RoundedCornerShape(22.dp) neutral frosted glass card with specular rim border
 * - Top-left 42.dp circular pastel outline ring with thin collection icon
 * - Theme-reactive title (15.sp SemiBold) + subtitle / item count
 * - Monochrome "Auto" pill on bottom-right
 * - Reactive three-dot menu icon on top-right
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionCard(
    collection: CollectionItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuContent: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val isTagged = collection.isTaggedCollection || collection.id == "col_tagged"
    val pastelColor = when {
        collection.isFavoriteCollection -> PastelCoralRose
        isTagged -> PastelSkyCyan
        else -> getCategoryPastelColor(collection.name)
    }

    val cardBorder = if (isSelectionMode && isSelected) {
        BorderStroke(1.5.dp, if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF))
    } else {
        BorderStroke(1.dp, colors.cardBorderBrush)
    }

    val cardFillModifier = if (isSelectionMode && isSelected) {
        Modifier.background(if (!colors.isDark) Color(0x12000000) else Color(0x1AFFFFFF))
    } else {
        Modifier.background(colors.cardFillBrush)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(cardFillModifier)
            .border(cardBorder, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick ?: onMenuClick
            )
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PastelIconRing(
                    icon = when {
                        collection.isFavoriteCollection -> AppIcons.Star
                        isTagged -> AppIcons.Tag
                        collection.isSavedCollection -> AppIcons.SavedItems
                        else -> AppIcons.Collections
                    },
                    accentColor = pastelColor,
                    size = 40.dp,
                    iconSize = 20.dp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (collection.isNew) {
                        NewBadge()
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    if (isSelectionMode && !collection.isAuto) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .then(
                                    if (isSelected) {
                                        Modifier.background(if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF))
                                    } else {
                                        Modifier.border(1.dp, if (!colors.isDark) Color(0x33000000) else Color(0x33FFFFFF), CircleShape)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Selected",
                                    tint = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0A),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    } else if (!collection.isAuto && (onMenuClick != null || menuContent != null)) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            IconButton(
                                onClick = onMenuClick ?: {},
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.MoreVert,
                                    contentDescription = "Collection options",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            if (menuContent != null) {
                                val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = onDismissMenu,
                                    offset = DpOffset(x = (-8).dp, y = 4.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = menuContainerColor,
                                    border = BorderStroke(1.dp, colors.border)
                                ) {
                                    menuContent()
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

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

            if (collection.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = collection.description,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${collection.imageCount} items",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                )

                if (collection.isAuto) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Green oval pill badge indicating a newly created folder/collection.
 * - Fill: Soft translucent emerald green (Color(0x2210B981) in Light mode, Color(0x2634D399) in Dark/AMOLED mode)
 * - Border: 1.dp solid (Color(0x5910B981) in Light mode, Color(0x4D34D399) in Dark/AMOLED mode)
 * - Text: "New" (10.sp, FontWeight.SemiBold, #059669 in Light mode, #34D399 in Dark/AMOLED mode)
 */
@Composable
private fun NewBadge(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (!colors.isDark) Color(0x2210B981) else Color(0x2634D399))
            .border(1.dp, if (!colors.isDark) Color(0x5910B981) else Color(0x4D34D399), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "New",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (!colors.isDark) Color(0xFF059669) else Color(0xFF34D399)
            )
        )
    }
}
