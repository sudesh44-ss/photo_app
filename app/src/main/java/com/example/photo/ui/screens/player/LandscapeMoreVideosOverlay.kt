package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import java.util.Locale

/**
 * YouTube-Style Landscape "More Videos" Bottom Swipe-Up Overlay Drawer
 * rendered in Glimpse's AMOLED #000000 + Frosted Liquid Glass design system.
 */
@Composable
fun LandscapeMoreVideosOverlay(
    visible: Boolean,
    currentVideo: VideoMediaItem,
    playlistVideos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity>,
    autoplayEnabled: Boolean,
    onToggleAutoplay: () -> Unit,
    onSelectVideo: (index: Int, video: VideoMediaItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rowState = rememberLazyListState()
    val currentIdx = remember(playlistVideos, currentVideo.id, currentVideo.uri) {
        playlistVideos.indexOfFirst {
            it.id == currentVideo.id || it.uri.toString() == currentVideo.uri.toString()
        }.coerceAtLeast(0)
    }

    LaunchedEffect(visible, currentIdx) {
        if (visible && playlistVideos.isNotEmpty()) {
            rowState.scrollToItem((currentIdx - 1).coerceAtLeast(0))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        exit = fadeOut() + slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        modifier = modifier.fillMaxSize()
    ) {
        var downwardDragPx by remember { mutableFloatStateOf(0f) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (downwardDragPx > 90f) onDismiss()
                            downwardDragPx = 0f
                        },
                        onDragCancel = { downwardDragPx = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0f) downwardDragPx += dragAmount
                        }
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xF0101116))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
                        ),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.30f))
                )
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = currentVideo.filename,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x22FFFFFF))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            val folderLabel = currentVideo.bucketName?.takeIf { it.isNotBlank() } ?: "Videos"
                            val countText = "${playlistVideos.size} video${if (playlistVideos.size == 1) "" else "s"}"
                            Text(
                                text = "$folderLabel • $countText",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.78f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Autoplay toggle pill
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (autoplayEnabled) Color.White else Color(0xB8111116))
                                    .border(
                                        1.dp,
                                        if (autoplayEnabled) Color.White else Color.White.copy(alpha = 0.24f),
                                        CircleShape
                                    )
                                    .clickable(onClick = onToggleAutoplay)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (autoplayEnabled) "Autoplay ON" else "Autoplay OFF",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (autoplayEnabled) Color.Black else Color.White
                                    )
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC111116))
                            .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close More Videos",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Bottom Horizontal 16:9 Carousel
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "More videos",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White.copy(alpha = 0.88f),
                            fontWeight = FontWeight.SemiBold
                        )
                    )

                    LazyRow(
                        state = rowState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(end = 12.dp)
                    ) {
                        itemsIndexed(
                            items = playlistVideos,
                            key = { idx, v -> "${v.id}_$idx" }
                        ) { idx, video ->
                            val isCurrent = idx == currentIdx
                            val progressEntity = videoProgressMap[video.uri.toString()]
                            val watchFraction = VideoProgressEntity.watchFraction(progressEntity)
                            val thumbModel = remember(video.id, video.uri, video.filePath) {
                                MediaVideoThumbModel(video.id, video.uri, video.filePath)
                            }
                            val sizeMb = if (video.sizeBytes > 0L) {
                                String.format(Locale.US, "%.1f MB", video.sizeBytes / (1024.0 * 1024.0))
                            } else {
                                ""
                            }
                            val subtitleText = listOfNotNull(
                                video.resolutionBadge?.takeIf { it.isNotBlank() },
                                sizeMb.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")

                            Column(
                                modifier = Modifier
                                    .width(176.dp)
                                    .clickable { onSelectVideo(idx, video) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF141418))
                                        .border(
                                            width = if (isCurrent) 1.5.dp else 1.dp,
                                            brush = if (isCurrent) {
                                                Brush.verticalGradient(
                                                    listOf(Color.White, Color.White.copy(alpha = 0.55f))
                                                )
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.10f))
                                                )
                                            },
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(thumbModel)
                                            .size(440)
                                            .build(),
                                        imageLoader = AppImageLoader.get(context),
                                        contentDescription = video.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    if (isCurrent) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xD90E0E11))
                                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Playing",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }

                                    // Bottom-right duration pill
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xD9000000))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = VideoMediaItem.formatDuration(video.durationMs),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }

                                    // Resume watch progress bar
                                    if (watchFraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(Color.White.copy(alpha = 0.25f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(watchFraction.coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = video.filename,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (subtitleText.isNotBlank()) {
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 11.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
