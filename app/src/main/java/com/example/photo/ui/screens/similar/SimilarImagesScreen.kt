package com.example.photo.ui.screens.similar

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.search.SimilarImageResult
import com.example.photo.engine.search.SimilarityType
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Similar Images Screen.
 */
@Composable
fun SimilarImagesScreen(
    sourceItem: ScreenshotItem?,
    allSimilarResults: List<SimilarImageResult>,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    columns: Int = 3,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(SimilarityType.ALL) }

    val filteredResults = remember(selectedTab, allSimilarResults) {
        when (selectedTab) {
            SimilarityType.ALL -> allSimilarResults
            SimilarityType.VISUAL -> allSimilarResults.filter { SimilarityType.VISUAL in it.matchTypes }
            SimilarityType.SEMANTIC -> allSimilarResults.filter { SimilarityType.SEMANTIC in it.matchTypes }
            SimilarityType.TEXT -> allSimilarResults.filter { SimilarityType.TEXT in it.matchTypes }
            SimilarityType.EXACT_DUPLICATE -> allSimilarResults.filter { SimilarityType.EXACT_DUPLICATE in it.matchTypes }
            SimilarityType.NEAR_DUPLICATE -> allSimilarResults.filter { SimilarityType.NEAR_DUPLICATE in it.matchTypes }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        GlassTopBar(
            title = "Similar Images",
            onBackClick = onBackClick
        )

        // Source Image Reference Banner
        if (sourceItem != null) {
            val colors = LocalAppColors.current
            val shape = RoundedCornerShape(AppRadii.cardLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = 6.dp)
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
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    ) {
                        ScreenshotGridItem(
                            item = sourceItem,
                            isSelected = false,
                            isSelectionMode = false,
                            onClick = {},
                            onLongClick = {}
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reference Screenshot",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sourceItem.aiTitle ?: sourceItem.filename,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!sourceItem.topic.isNullOrBlank()) {
                            Text(
                                text = "Topic: ${sourceItem.topic}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            )
                        }



                    }
                }
            }



        }

        Spacer(modifier = Modifier.height(6.dp))

        // Horizontal Scrollable Similarity Type Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimilarityType.values().forEach { type ->
                GlassPill(
                    text = type.displayName,
                    isSelected = selectedTab == type,
                    onClick = { selectedTab = type }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredResults.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = AppIcons.Search,
                    title = "No similar screenshots found",
                    description = "Try selecting a different similarity type or scan more screenshots to find matches."
                )
            }
        } else {
            val gap = when (columns) {
                2 -> 10.dp
                4 -> 4.dp
                else -> 6.dp
            }
            val radius = when (columns) {
                2 -> 16.dp
                4 -> 8.dp
                else -> 12.dp
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(
                    start = AppSpacing.sm,
                    end = AppSpacing.sm,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.subScreenBottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredResults, key = { it.image.id }) { result ->
                    SimilarResultGridItem(
                        result = result,
                        onClick = {
                            if (onScreenshotWithContextClick != null) {
                                onScreenshotWithContextClick(result.image, filteredResults.map { it.image })
                            } else {
                                onScreenshotClick(result.image)
                            }
                        },
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}

@Composable
private fun SimilarResultGridItem(
    result: SimilarImageResult,
    onClick: () -> Unit,
    cornerRadius: Dp = AppRadii.md
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.cardFill)
            .border(1.dp, colors.border, RoundedCornerShape(cornerRadius))
            .clickable(onClick = onClick)
    ) {
        Column {
            ScreenshotGridItem(
                item = result.image,
                isSelected = false,
                isSelectionMode = false,
                onClick = onClick,
                onLongClick = {},
                cornerRadius = cornerRadius
            )

            // Similarity score badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.cardFill)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${(result.score * 100).toInt()}% match",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                    Text(
                        text = result.matchTypes.firstOrNull()?.displayName ?: "Match",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            color = colors.textSecondary
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
