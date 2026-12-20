package com.example.photo.ui.screens.player

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterMath
import com.example.photo.engine.player.VideoChapterSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * YouTube-Style Responsive `Chapters` Panel (`Modal`-style Bottom Sheet in Portrait,
 * sleek `340.dp` right-side Frosted Liquid Glass drawer in Landscape — `100664.jpg`).
 */
@Composable
fun ChaptersDrawerSheet(
    isLandscape: Boolean,
    chapters: List<VideoChapter>,
    activeChapterIndex: Int,
    loopingChapterIndex: Int?,
    onSeekToChapter: (VideoChapter) -> Unit,
    onToggleLoopChapter: (VideoChapter) -> Unit,
    onShareChapterTimestamp: (VideoChapter) -> Unit,
    onLoadChapterThumbnail: suspend (VideoChapter) -> String?,
    onOpenQuickDigest: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetShape = if (isLandscape) {
        RoundedCornerShape(22.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeChapterIndex) {
        if (activeChapterIndex in chapters.indices) {
            runCatching { listState.animateScrollToItem(activeChapterIndex) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (isLandscape) {
                        Modifier
                            .align(Alignment.CenterEnd)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(end = 16.dp, top = 12.dp, bottom = 12.dp)
                            .width(340.dp)
                            .fillMaxHeight()
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                    }
                )
                .clip(sheetShape)
                .background(Color(0xF2101116))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.09f))
                    ),
                    shape = sheetShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .then(if (!isLandscape) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (!isLandscape) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }

            // Header: "Chapters" + optional AI badge + Circular Close (X)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Chapters",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    )
                    val isAiGenerated = chapters.any { it.source == VideoChapterSource.AI_GENERATED }
                    if (isAiGenerated) {
                        Text(
                            text = "AI Auto",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFF60A5FA),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x283B82F6))
                                .border(0.75.dp, Color(0x6660A5FA), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenQuickDigest != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x2838BDF8))
                                .border(0.75.dp, Color(0x8838BDF8), CircleShape)
                                .clickable {
                                    onDismiss()
                                    onOpenQuickDigest()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Quick Digest",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFBAE6FD),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chapters",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(chapters, key = { it.index }) { chapter ->
                    val isActive = chapter.index == activeChapterIndex
                    val isLoopingThis = loopingChapterIndex == chapter.index
                    ChapterItemCard(
                        chapter = chapter,
                        isActive = isActive,
                        isLoopingThis = isLoopingThis,
                        onLoadThumbnail = { onLoadChapterThumbnail(chapter) },
                        onClick = { onSeekToChapter(chapter) },
                        onShareClick = { onShareChapterTimestamp(chapter) },
                        onLoopClick = { onToggleLoopChapter(chapter) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterItemCard(
    chapter: VideoChapter,
    isActive: Boolean,
    isLoopingThis: Boolean,
    onLoadThumbnail: suspend () -> String?,
    onClick: () -> Unit,
    onShareClick: () -> Unit,
    onLoopClick: () -> Unit
) {
    var thumbBitmap by remember(chapter.index, chapter.thumbnailPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(chapter.index, chapter.thumbnailPath) {
        val path = chapter.thumbnailPath?.takeIf { File(it).exists() } ?: onLoadThumbnail()
        if (!path.isNullOrBlank()) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
            if (loaded != null) thumbBitmap = loaded
        }
    }

    val cardBg = if (isActive) {
        Color(0x2B3B82F6)
    } else {
        Color.White.copy(alpha = 0.05f)
    }
    val cardBorder = if (isActive) {
        Color(0x7760A5FA)
    } else {
        Color.White.copy(alpha = 0.10f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Leading 16:9 Thumbnail (`112.dp x 64.dp`)
        Box(
            modifier = Modifier
                .size(width = 112.dp, height = 64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1B22))
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = chapter.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Movie,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Title + Blue Timestamp Badge + Active Controls (`Share` & `Loop`)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (isActive) Color(0xFF93C5FD) else Color.White,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 16.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = VideoChapterMath.formatChapterTimestamp(chapter.startMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFF60A5FA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x2E3B82F6))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )

                if (isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onShareClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share timestamp",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isLoopingThis) Color(0xFF3B82F6) else Color.White.copy(alpha = 0.12f)
                                )
                                .clickable(onClick = onLoopClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RepeatOne,
                                contentDescription = "Loop chapter",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
            }
        }
    }
}
