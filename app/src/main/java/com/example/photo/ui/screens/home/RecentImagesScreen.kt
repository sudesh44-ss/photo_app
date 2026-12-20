package com.example.photo.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.RecentMediaFolderChip
import com.example.photo.data.RecentMediaRepository
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.text.NumberFormat

/**
 * Dedicated **`Recent Images`** grid screen opened from the Home **`New`** section (`101488.jpg`):
 * - Queries every folder/bucket across the device sorted newest-first
 * - Quick filter chips: `All Folders`, `Today`, `This Week`, `Camera`, `Downloads`, `Screenshots`
 * - Direct launch into `ViewerScreen` (`PhotoViewerScreen`)
 */
@Composable
fun RecentImagesScreen(
    allRecentImages: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onImageClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onMarkSeen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    var selectedChip by remember { mutableStateOf(RecentMediaFolderChip.ALL_FOLDERS) }

    LaunchedEffect(Unit) {
        onMarkSeen()
    }

    val filteredImages = remember(allRecentImages, selectedChip) {
        RecentMediaRepository.filterRecentImages(allRecentImages, selectedChip)
    }

    val formattedCount = remember(filteredImages.size) {
        NumberFormat.getIntegerInstance().format(filteredImages.size)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (colors.isAmoled) Color(0xFF000000) else colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Recent Images ($formattedCount)",
            onBackClick = onBackClick
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(RecentMediaFolderChip.values()) { chip ->
                val isSelected = selectedChip == chip
                val pillBg = if (isSelected) {
                    if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                } else {
                    colors.cardFill
                }
                val pillBorder = if (isSelected) pillBg else colors.border
                val pillFg = if (isSelected) Color.White else colors.textSecondary

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(1.dp, pillBorder, CircleShape)
                        .clickable { selectedChip = chip }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = pillFg,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }

        if (filteredImages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = AppIcons.Gallery,
                    title = "No Recent Images",
                    description = "Images saved or downloaded into ${selectedChip.label} will appear here automatically."
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    start = AppSpacing.md,
                    end = AppSpacing.md,
                    top = 6.dp,
                    bottom = AppSpacing.bottomScrollPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredImages, key = { it.id }) { item ->
                    Box(modifier = Modifier.aspectRatio(1f)) {
                        ScreenshotGridItem(
                            item = item,
                            isSelected = false,
                            isSelectionMode = false,
                            onClick = { onImageClick(item, filteredImages) },
                            onLongClick = {},
                            dragItems = listOf(item),
                            enableCrossAppDrag = true
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
