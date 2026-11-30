package com.example.photo.ui.screens.home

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.CategoryItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassIconButton
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.PastelIconRing
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelPeriwinkle
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.ui.theme.getCategoryPastelColor

/**
 * AMOLED Liquid Glass Home Screen (Intelligence).
 *
 * Implements:
 * - Top Header: #000000 background, left "Intelligence" (22.sp SemiBold #FFFFFF) + "Smart Screenshot Assistant" (12.sp #8CFFFFFF),
 *   right 22.dp thin white line icons for Search and Settings gear.
 * - Library Overview: 3 Bento cards in an equal-width horizontal row (8.dp gap), RoundedCornerShape(20.dp),
 *   Color(0x0DFFFFFF) fill, 1.dp border. Bold #FFFFFF metric numbers above 11.sp muted gray labels.
 * - Quick Access: 3 Action cards (20.dp radius, 1.dp border) with centered 22.dp thin white line icons
 *   (Gallery frame, QR scan corners, Trash bin) above 12.sp white labels.
 * - Recently Added: Section title #FFFFFF, "View all" in #FFFFFF (12.sp), horizontal row of 18.dp rounded thumbnails
 *   with 1.dp Color(0x1FFFFFFF) border.
 * - Discovered Categories: Full-width glass capsule cards (22.dp radius, 1.dp border, ~68.dp height).
 *   Left 42.dp circular outline ring (1.dp border) with 20.dp thin folder line icon;
 *   center bold title + gray item count cleanly filling width with balanced padding.
 * - Anti-overlap contentPadding: bottom = 96.dp.
 */
@Composable
fun HomeScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem>,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onCategoryClick: (CategoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleCategories = remember(categories) {
        val nonHidden = categories.filter { !it.isHidden }
        val (newFolders, otherFolders) = nonHidden.partition { it.isNew }
        val sortedNew = newFolders.sortedByDescending { it.createdAt }
        val sortedOthers = otherFolders.sortedWith(
            compareByDescending<CategoryItem> { it.imageCount }.thenBy { it.name.lowercase() }
        )
        sortedNew + sortedOthers
    }
    val totalIndexed = items.size
    val screenshotsDetected = items.count { it.isScreenshot }
    val categoriesCount = visibleCategories.size

    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // Top Header
        HomeTopBar(
            onSearchClick = onNavigateToSearch,
            onSettingsClick = onNavigateToSettings
        )

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = AppIcons.ScanningLibrary,
                    title = "Smart Screenshot Intelligence",
                    description = "Scan your device screenshots to organize them automatically, search extracted text, and discover topics locally.",
                    actionLabel = "Start Device Scan",
                    onActionClick = onNavigateToScan
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = AppSpacing.sm,
                    bottom = AppSpacing.bottomScrollPadding
                )
            ) {
                // Library Overview (3 Bento Cards)
                item {
                    Text(
                        text = "Library Overview",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        ),
                        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoStatCard(
                            value = totalIndexed.toString(),
                            label = "Indexed",
                            modifier = Modifier.weight(1f)
                        )
                        BentoStatCard(
                            value = screenshotsDetected.toString(),
                            label = "Screenshots",
                            modifier = Modifier.weight(1f)
                        )
                        BentoStatCard(
                            value = categoriesCount.toString(),
                            label = "Categories",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }

                // Quick Access (3 Action Cards)
                item {
                    Text(
                        text = "Quick Access",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        ),
                        modifier = Modifier.padding(horizontal = AppSpacing.lg)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickActionCard(
                            icon = AppIcons.Gallery,
                            title = "Browse Library",
                            accentColor = PastelSkyCyan,
                            onClick = onNavigateToLibrary,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            icon = AppIcons.ScanningLibrary,
                            title = "Scan Device",
                            accentColor = PastelPeriwinkle,
                            onClick = onNavigateToScan,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            icon = AppIcons.Trash,
                            title = "Recycle Bin",
                            accentColor = PastelCoralRose,
                            onClick = onNavigateToRecycleBin,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }

                // Recently Added Screenshots
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recently Added",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Text(
                            text = "View all",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier.clickable(onClick = onNavigateToLibrary)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items.take(10), key = { it.id }) { item ->
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                            ) {
                                ScreenshotGridItem(
                                    item = item,
                                    isSelected = false,
                                    isSelectionMode = false,
                                    onClick = { onScreenshotClick(item) },
                                    onLongClick = {}
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }

                // Discovered Categories (Glass Capsule Cards)
                if (visibleCategories.isNotEmpty()) {
                    item {
                        Text(
                            text = "Discovered Categories",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier.padding(horizontal = AppSpacing.lg)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    items(visibleCategories.take(5), key = { it.id }) { category ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = AppSpacing.lg, vertical = 5.dp)
                        ) {
                            DiscoveredCategoryCard(
                                category = category,
                                onClick = { onCategoryClick(category) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Top App Header for Home Screen:
 * Left: "Intelligence" (22.sp, SemiBold, #FFFFFF) + "Smart Screenshot Assistant" (12.sp, 55% White)
 * Right: 22.dp thin white line icons for Search and Settings gear.
 */
@Composable
private fun HomeTopBar(
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Intelligence",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Smart Screenshot Assistant",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary
                )
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = AppIcons.Search,
                onClick = onSearchClick,
                size = 40.dp,
                iconSize = 20.dp,
                contentDescription = "Search"
            )
            GlassIconButton(
                icon = AppIcons.Settings,
                onClick = onSettingsClick,
                size = 40.dp,
                iconSize = 20.dp,
                contentDescription = "Settings"
            )
        }
    }
}

/**
 * Bento Stat Card:
 * RoundedCornerShape(20.dp), neutral frosted glass fill, 1.dp specular rim border.
 * Large bold metric number above 11.sp muted gray label.
 */
@Composable
private fun BentoStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Quick Action Card:
 * RoundedCornerShape(20.dp), neutral frosted fill, 1.dp specular rim border.
 * Centered 42.dp flat translucent pastel icon circle badge above 12.sp label.
 */
@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PastelIconRing(
                icon = icon,
                accentColor = accentColor,
                size = 42.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Discovered Category Full-Width Glass Capsule Card:
 * - 22.dp radius, 1.dp specular rim border, ~68.dp height
 * - Left 42.dp circular pastel outline ring containing 20.dp folder line icon
 * - Center bold title + gray item count cleanly filling width
 */
@Composable
private fun DiscoveredCategoryCard(
    category: CategoryItem,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val pastelColor = getCategoryPastelColor(category.name)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 16.dp)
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

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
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
                Box(
                    modifier = Modifier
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
        }
    }
}
