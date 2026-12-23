package com.example.photo.ui.screens.collections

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.db.dao.SavedNoteEntry
import com.example.photo.model.ScreenshotItem
import com.example.photo.data.VideoMediaItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader

data class SavedNoteDisplayItem(
    val entry: SavedNoteEntry,
    val image: ScreenshotItem? = null,
    val video: VideoMediaItem? = null
) {
    val stableKey: String get() = entry.mediaKey
}

/**
 * Smart Collection screen listing all photos, screenshots, and videos that have
 * an Encrypted Private Note or Voice Memo attached, with corner note/mic badges.
 */
@Composable
fun SavedNotesScreen(
    entries: List<SavedNoteEntry>,
    allImages: List<ScreenshotItem>,
    allVideos: List<VideoMediaItem>,
    onBackClick: () -> Unit,
    onImageClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    val imageById = remember(allImages) { allImages.associateBy { it.id } }
    val videoById = remember(allVideos) { allVideos.associateBy { it.id } }
    val videoByUri = remember(allVideos) { allVideos.associateBy { "video_${it.uri}" } }

    val displayItems = remember(entries, imageById, videoById, videoByUri) {
        entries.mapNotNull { entry ->
            if (entry.isVideo) {
                val v = videoByUri[entry.mediaKey] ?: videoById[entry.mediaId]
                if (v != null) SavedNoteDisplayItem(entry = entry, video = v) else null
            } else {
                val img = imageById[entry.mediaId]
                if (img != null) SavedNoteDisplayItem(entry = entry, image = img) else null
            }
        }
    }

    val contextImages = remember(displayItems) {
        displayItems.mapNotNull { it.image }
    }

    val accentColor = if (colors.isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Saved Notes",
                    color = colors.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${displayItems.size} item${if (displayItems.size == 1) "" else "s"} • Notes & voice memos",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        if (displayItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.StickyNote2,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "No saved notes yet — add a private note or voice memo to any photo.",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(displayItems, key = { it.stableKey }) { item ->
                    val model: Any? = item.image?.uri ?: item.video?.uri
                    val req = remember(model) {
                        ImageRequest.Builder(context)
                            .data(model)
                            .size(320)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardFill)
                            .clickable {
                                val img = item.image
                                val vid = item.video
                                if (img != null) {
                                    onImageClick(img, contextImages)
                                } else if (vid != null) {
                                    onVideoClick(vid)
                                }
                            }
                    ) {
                        AsyncImage(
                            model = req,
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = item.image?.filename ?: item.video?.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (item.video != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x99000000)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Video",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC0D1418))
                                .border(0.75.dp, Color(0x44FFFFFF), CircleShape)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (item.entry.hasNote) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = "Has note",
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            if (item.entry.hasVoiceMemo) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "Has voice memo",
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
