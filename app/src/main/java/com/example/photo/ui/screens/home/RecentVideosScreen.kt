package com.example.photo.ui.screens.home

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircleOutline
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.data.RecentMediaFolderChip
import com.example.photo.data.RecentMediaRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import java.text.NumberFormat

/**
 * Dedicated **`Recent Videos`** grid screen opened from the Home **`New`** section (`101488.jpg`):
 * - Aggregates videos from every device folder sorted newest-first
 * - Quick filter chips (`All Folders`, `Today`, `This Week`, `Camera`, `Downloads`, `Screenshots`)
 * - Duration badges (`0:45`), folder hint, and direct launch into Glimpse's full-screen Video Player
 */
@Composable
fun RecentVideosScreen(
    allRecentVideos: List<VideoMediaItem>,
    onBackClick: () -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    var selectedChip by remember { mutableStateOf(RecentMediaFolderChip.ALL_FOLDERS) }

    val filteredVideos = remember(allRecentVideos, selectedChip) {
        RecentMediaRepository.filterRecentVideos(allRecentVideos, selectedChip)
    }

    val formattedCount = remember(filteredVideos.size) {
        NumberFormat.getIntegerInstance().format(filteredVideos.size)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (colors.isAmoled) Color(0xFF000000) else colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Recent Videos ($formattedCount)",
            onBackClick = onBackClick
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(RecentMediaFolderChip.values()) { chip ->
                val isSelected = selectedChip == chip
                val pillBg = if (isSelected) {
                    if (isDark) Color(0xFFA855F7) else Color(0xFF7C3AED)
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

        if (filteredVideos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = Icons.Outlined.PlayCircleOutline,
                    title = "No Recent Videos",
                    description = "Videos recorded or saved into ${selectedChip.label} will appear here automatically."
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
                items(filteredVideos, key = { it.id }) { video ->
                    val shape = RoundedCornerShape(AppRadii.md)
                    val thumbModel = remember(video.id, video.uri, video.filePath) {
                        MediaVideoThumbModel(id = video.id, uri = video.uri, filePath = video.filePath)
                    }
                    val req = remember(thumbModel, video.dateAdded, video.sizeBytes) {
                        ImageRequest.Builder(context)
                            .data(thumbModel)
                            .memoryCacheKey("recent_vid_${video.id}_${video.dateAdded}_${video.sizeBytes}")
                            .diskCacheKey("recent_vid_${video.id}_${video.dateAdded}_${video.sizeBytes}")
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .bitmapConfig(Bitmap.Config.RGB_565)
                            .allowHardware(true)
                            .size(320, 320)
                            .scale(Scale.FILL)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(Color(0xFF12141B))
                            .border(1.dp, colors.border.copy(alpha = 0.35f), shape)
                            .clickable { onVideoClick(video) }
                    ) {
                        AsyncImage(
                            model = req,
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = video.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                    )
                                )
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = video.bucketName.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 9.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayCircleOutline,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = video.formattedDuration,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        )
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
