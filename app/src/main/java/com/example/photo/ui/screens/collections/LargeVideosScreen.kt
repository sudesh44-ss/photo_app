package com.example.photo.ui.screens.collections

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.photo.data.VideoMediaItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.screens.player.VideoCompressorDialog
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LARGE_VIDEOS_PREFS = "glimpse_large_videos_prefs"
private const val KEY_VIEW_MODE = "view_mode"
private const val KEY_SORT_ORDER = "sort_order"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LargeVideosScreen(
    allVideos: List<VideoMediaItem>,
    onBackClick: () -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    onDeleteVideos: (List<VideoMediaItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val prefs = remember { context.getSharedPreferences(LARGE_VIDEOS_PREFS, Context.MODE_PRIVATE) }

    var viewMode by remember {
        mutableStateOf(LargeVideoViewMode.fromRaw(prefs.getString(KEY_VIEW_MODE, null)))
    }
    var sortOrder by remember {
        mutableStateOf(LargeVideoSortOrder.fromRaw(prefs.getString(KEY_SORT_ORDER, null)))
    }
    var sizeFilter by remember { mutableStateOf(LargeVideoSizeFilter.ALL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var compressTarget by remember { mutableStateOf<VideoMediaItem?>(null) }

    var displayedVideos by remember { mutableStateOf<List<VideoMediaItem>>(emptyList()) }
    var totalBytes by remember { mutableStateOf(0L) }

    LaunchedEffect(allVideos, sizeFilter, sortOrder) {
        val computed = withContext(Dispatchers.Default) {
            val byId = allVideos.associateBy { it.id }
            val entries = allVideos.map { v ->
                val mod = runCatching {
                    if (v.filePath.isNotBlank()) File(v.filePath).lastModified() else 0L
                }.getOrDefault(0L).let { if (it > 0L) it else v.dateAdded }
                LargeVideoEntry(
                    id = v.id,
                    filename = v.filename,
                    sizeBytes = v.sizeBytes,
                    dateAdded = v.dateAdded,
                    dateModified = mod
                )
            }
            val ordered = LargeVideosHelper.filterAndSort(entries, sizeFilter, sortOrder)
                .mapNotNull { byId[it.id] }
            ordered to ordered.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
        displayedVideos = computed.first
        totalBytes = computed.second
    }

    val isSelecting = selectedIds.isNotEmpty()
    BackHandler(enabled = isSelecting) {
        selectedIds = emptySet()
    }

    val accent = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (isSelecting) selectedIds = emptySet() else onBackClick()
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isSelecting) "${selectedIds.size} selected" else "Large Videos",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${displayedVideos.size} videos • ${LargeVideosHelper.formatBytes(totalBytes)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                }
                // Grid / Detail View Toggle
                IconButton(onClick = {
                    val next = if (viewMode == LargeVideoViewMode.GRID) LargeVideoViewMode.DETAIL else LargeVideoViewMode.GRID
                    viewMode = next
                    prefs.edit().putString(KEY_VIEW_MODE, next.name).apply()
                }) {
                    Icon(
                        imageVector = if (viewMode == LargeVideoViewMode.GRID) {
                            Icons.AutoMirrored.Rounded.FormatListBulleted
                        } else {
                            Icons.Rounded.GridView
                        },
                        contentDescription = "Toggle View",
                        tint = colors.textPrimary
                    )
                }
                // Sort Dropdown
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort Videos",
                            tint = colors.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = if (colors.isDark) Color(0xFF1A1A1E) else Color.White
                    ) {
                        LargeVideoSortOrder.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (option == sortOrder) accent else colors.textPrimary,
                                        fontWeight = if (option == sortOrder) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 13.sp
                                    )
                                },
                                trailingIcon = if (option == sortOrder) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    sortOrder = option
                                    prefs.edit().putString(KEY_SORT_ORDER, option.name).apply()
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Size Filter Pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LargeVideoSizeFilter.entries) { filter ->
                    val selected = filter == sizeFilter
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) accent else colors.cardFill)
                            .border(
                                width = 1.dp,
                                color = if (selected) accent else colors.border,
                                shape = CircleShape
                            )
                            .clickable { sizeFilter = filter }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) Color.White else colors.textPrimary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (displayedVideos.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    EmptyState(
                        icon = Icons.Rounded.VideoLibrary,
                        title = "No Videos Found",
                        description = "No videos match ${sizeFilter.label} in your library."
                    )
                }
            } else if (viewMode == LargeVideoViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = 4.dp,
                        bottom = if (isSelecting) 96.dp else 28.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(displayedVideos, key = { it.id }) { video ->
                        val isSelected = video.id in selectedIds
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardFill)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) accent else colors.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (isSelecting) {
                                            selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                        } else {
                                            onVideoClick(video)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    }
                                )
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(video.uri)
                                    .videoFrameMillis(1000)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = video.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            // File size pill (top-left)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = LargeVideosHelper.formatBytes(video.sizeBytes),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            // Duration pill (bottom-right)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = video.formattedDuration,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = 4.dp,
                        bottom = if (isSelecting) 96.dp else 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(displayedVideos, key = { it.id }) { video ->
                        val isSelected = video.id in selectedIds
                        val modifiedMs = remember(video.filePath, video.dateAdded) {
                            runCatching {
                                if (video.filePath.isNotBlank()) File(video.filePath).lastModified() else 0L
                            }.getOrDefault(0L).let { if (it > 0L) it else video.dateAdded }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardFill)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) accent else colors.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (isSelecting) {
                                            selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                        } else {
                                            onVideoClick(video)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    }
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 88.dp, height = 58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.25f))
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(video.uri)
                                        .videoFrameMillis(1000)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = video.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(video.formattedDuration, color = Color.White, fontSize = 9.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.filename,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val resText = video.resolutionBadge?.let { " • $it" }.orEmpty()
                                Text(
                                    text = "${LargeVideosHelper.formatBytes(video.sizeBytes)}$resText • ${dateFmt.format(Date(modifiedMs))}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Multi-Select Action Pill
        if (isSelecting) {
            val selectedVideos = displayedVideos.filter { it.id in selectedIds }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xEE18181C) else Color(0xF5FFFFFF))
                    .border(1.dp, colors.border, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Share
                Row(
                    modifier = Modifier.clickable {
                        val uris = ArrayList(selectedVideos.map { it.uri })
                        if (uris.isNotEmpty()) {
                            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "video/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, "Share videos")) }
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                // Compress (single video via TargetSizeVideoCompressor)
                if (selectedVideos.size == 1) {
                    Row(
                        modifier = Modifier.clickable {
                            compressTarget = selectedVideos.first()
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Compress, contentDescription = "Compress", tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Compress", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                // Delete
                Row(
                    modifier = Modifier.clickable {
                        onDeleteVideos(selectedVideos)
                        selectedIds = emptySet()
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFE11D48), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete", color = Color(0xFFE11D48), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    val target = compressTarget
    if (target != null) {
        VideoCompressorDialog(
            sourceUri = target.uri,
            baseTitle = target.filename.substringBeforeLast('.'),
            durationMs = target.durationMs,
            sourceWidth = target.width.coerceAtLeast(640),
            sourceHeight = target.height.coerceAtLeast(360),
            onDismiss = { compressTarget = null },
            onCompressed = {
                compressTarget = null
                selectedIds = emptySet()
                Toast.makeText(context, "Compressed video saved", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
