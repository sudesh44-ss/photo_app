package com.example.photo.ui.screens.collections

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel

/**
 * Dedicated "On this device" Screen (`Collections -> On this device -> View all`).
 * Supports 2-column visual grid + compact list view with storage path hints and live counts.
 */
@Composable
fun DeviceFoldersScreen(
    folders: List<DeviceFolderBucket>,
    onFolderClick: (DeviceFolderBucket) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isGridView by remember { mutableStateOf(true) }
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val screenBg = if (!isDark) Color(0xFFF4F5F7) else colors.background
    val controlBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF141416)
    val controlBorder = if (!isDark) Color(0x1F000000) else Color(0x33FFFFFF)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // Header with Back, "On this device", and Grid/List toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(1.dp, controlBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "On this device",
                        color = textPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    AnimatedContent(
                        targetState = folders.size,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                        },
                        label = "device_folders_header_count"
                    ) { folderCount ->
                        Text(
                            text = "$folderCount internal storage folders",
                            color = textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            IconButton(
                onClick = { isGridView = !isGridView },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(controlBg)
                    .border(1.dp, controlBorder, CircleShape)
            ) {
                Icon(
                    imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (folders.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = AppIcons.Folder,
                    title = "No Folders Found",
                    description = "Internal storage folders such as Screenshots, Camera, or Downloads will appear here."
                )
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(folders, key = { it.bucketId }) { folder ->
                    DeviceFolderGridTile(
                        folder = folder,
                        onClick = { onFolderClick(folder) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(folders, key = { it.bucketId }) { folder ->
                    DeviceFolderListRow(
                        folder = folder,
                        onClick = { onFolderClick(folder) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceFolderGridTile(
    folder: DeviceFolderBucket,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pathHint = folder.relativePath?.trimEnd('/') ?: "Internal Storage"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF121216))
                .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
        ) {
            BucketCoverImage(folder = folder, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = folder.itemCount,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(180)) + slideInVertically { -it / 3 })
                                .togetherWith(fadeOut(animationSpec = tween(140)) + slideOutVertically { it / 3 })
                        },
                        label = "folder_count_grid_${folder.bucketId}"
                    ) { count ->
                        Text(
                            text = "$count items",
                            color = Color(0xFFE4E4E7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = Color(0xCCF4F4F5),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        val colors = LocalAppColors.current
        val isDark = colors.isDark
        val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
        val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = folder.name,
            color = textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = pathHint,
            color = textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeviceFolderListRow(
    folder: DeviceFolderBucket,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val surfaceBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val cardBorder = if (!isDark) Color(0x14000000) else Color(0x24FFFFFF)
    val thumbBg = if (!isDark) Color(0xFFE5E7EB) else Color(0xFF18191E)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)
    val pathHint = folder.relativePath?.trimEnd('/') ?: "Internal Storage"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceBg)
            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(thumbBg)
        ) {
            BucketCoverImage(folder = folder, modifier = Modifier.fillMaxSize())
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                color = textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AnimatedContent(
                targetState = folder.itemCount,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(180)) + slideInVertically { -it / 3 })
                        .togetherWith(fadeOut(animationSpec = tween(140)) + slideOutVertically { it / 3 })
                },
                label = "folder_count_list_${folder.bucketId}"
            ) { count ->
                Text(
                    text = "$pathHint · $count items",
                    color = textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BucketCoverImage(
    folder: DeviceFolderBucket,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Crossfade(
        targetState = folder.coverId to folder.coverUri,
        animationSpec = tween(durationMillis = 220),
        label = "bucket_cover_${folder.bucketId}"
    ) { (coverId, coverUri) ->
        val thumbModel: Any = remember(coverId, coverUri, folder.coverFilePath, folder.coverIsVideo) {
            if (folder.coverIsVideo) {
                MediaVideoThumbModel(
                    id = coverId,
                    uri = coverUri,
                    filePath = folder.coverFilePath
                )
            } else {
                PersistentThumbModel(
                    id = coverId,
                    uri = coverUri,
                    filePath = folder.coverFilePath,
                    isHidden = false,
                    vaultFilePath = null,
                    thumbnailPath = null
                )
            }
        }
        val req = remember(thumbModel) {
            ImageRequest.Builder(context)
                .data(thumbModel)
                .memoryCacheKey("bucket_grid_$coverId")
                .diskCacheKey("bucket_grid_$coverId")
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .allowHardware(true)
                .size(320, 320)
                .scale(Scale.FILL)
                .crossfade(220)
                .build()
        }
        AsyncImage(
            model = req,
            imageLoader = AppImageLoader.get(context),
            contentDescription = folder.name,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}
