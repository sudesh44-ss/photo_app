package com.example.photo.ui.screens.collections

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GifBox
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
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader

/**
 * Shared offline-first GIF matcher excluding recycled/trashed items.
 */
object GifsCollectionHelper {
    fun isGifMetadata(
        filename: String,
        filePath: String,
        uriString: String,
        isVideo: Boolean,
        isRecycled: Boolean
    ): Boolean {
        if (isVideo || isRecycled) return false
        val path = filePath.lowercase()
        val name = filename.lowercase()
        val uriStr = uriString.lowercase()
        if (path.contains(".trashed") || name.startsWith(".trashed")) return false
        return name.endsWith(".gif") || path.endsWith(".gif") || uriStr.endsWith(".gif")
    }

    fun isGifItem(item: ScreenshotItem): Boolean = isGifMetadata(
        filename = item.filename,
        filePath = item.filePath,
        uriString = item.uri.toString(),
        isVideo = item.isVideo,
        isRecycled = item.isRecycled
    )

    fun filterGifItems(items: List<ScreenshotItem>): List<ScreenshotItem> =
        items.filter(::isGifItem)
}

/**
 * Smart Collection screen listing all active animated GIF images on-device.
 * Uses Coil's `ImageDecoderDecoder` (API 28+) / `GifDecoder` (older APIs) registered in [AppImageLoader]
 * for smooth animation inside the viewer while keeping scrolling fast in the grid.
 */
@Composable
fun GifsScreen(
    allImages: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onImageClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val gifItems = remember(allImages) { GifsCollectionHelper.filterGifItems(allImages) }
    val accentColor = if (colors.isDark) Color(0xFFF472B6) else Color(0xFFDB2777)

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
                    text = "GIFs",
                    color = colors.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${gifItems.size} item${if (gifItems.size == 1) "" else "s"} • Animated GIF images",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        if (gifItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GifBox,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "No GIFs found",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Saved or downloaded animated GIF images on your device will appear here automatically.",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(gifItems, key = { it.id }) { item ->
                    val request = remember(item.id, item.uri) {
                        ImageRequest.Builder(context)
                            .data(item.uri)
                            .size(360)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardFill)
                            .clickable { onImageClick(item, gifItems) }
                    ) {
                        AsyncImage(
                            model = request,
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "GIF",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
