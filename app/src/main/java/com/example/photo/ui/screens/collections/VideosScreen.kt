package com.example.photo.ui.screens.collections

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import com.example.photo.R
import com.example.photo.data.AppPreferences
import com.example.photo.data.MediaRepository
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.player.SeriesMetadataParser
import com.example.photo.engine.security.findFragmentActivity
import com.example.photo.ui.components.MediaDragAndDropHelper
import com.example.photo.ui.components.glimpseUriDragSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoFolderBucket
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.TimelineGridEntry
import com.example.photo.model.TimelineGrouper
import com.example.photo.model.TimelineZoomLevel
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.rememberAdaptiveCardColumns
import com.example.photo.ui.components.rememberAdaptiveGridColumns
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.LocalTwoFingerPeekController
import com.example.photo.ui.components.PeekMediaPayload
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.TimelineCalendarHeader
import com.example.photo.ui.components.TimelineZoomModeBadge
import com.example.photo.ui.components.peekAndPinchGridGestures
import com.example.photo.ui.components.photoGridDragSelection
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.delay
import java.util.Locale

private enum class VideosHubTab(val label: String) {
    FOLDERS("Folders"),
    ALL_VIDEOS("All Videos")
}

enum class VideoCategoryFilter(val label: String) {
    ALL("All Videos"),
    CAMERA("Camera"),
    SCREEN_RECORDINGS("Screen Recordings"),
    WHATSAPP("WhatsApp"),
    DOWNLOADS("Downloads")
}

/**
 * Pure filter helper classifying [VideoMediaItem] rows into user-facing source buckets cleanly
 * across OEM folder conventions (Camera, ScreenRecorder/Movies, WhatsApp Video, Download).
 */
fun filterVideosByCategory(
    videos: List<VideoMediaItem>,
    filter: VideoCategoryFilter
): List<VideoMediaItem> {
    if (filter == VideoCategoryFilter.ALL) return videos
    return videos.filter { video ->
        val bucket = video.bucketName.orEmpty().lowercase(Locale.ROOT)
        val rel = video.relativePath.orEmpty().lowercase(Locale.ROOT)
        val path = video.filePath.replace('\\', '/').lowercase(Locale.ROOT)
        val name = video.filename.lowercase(Locale.ROOT)
        when (filter) {
            VideoCategoryFilter.ALL -> true
            VideoCategoryFilter.CAMERA ->
                bucket == "camera" ||
                    rel.contains("dcim/camera") ||
                    path.contains("/dcim/camera/")
            VideoCategoryFilter.SCREEN_RECORDINGS ->
                bucket.contains("screen") ||
                    rel.contains("screenrecorder") ||
                    rel.contains("screen_record") ||
                    rel.contains("movies/screen") ||
                    path.contains("screenrecord") ||
                    name.startsWith("screenrecording") ||
                    name.startsWith("screen_recording") ||
                    name.startsWith("srecorder")
            VideoCategoryFilter.WHATSAPP ->
                bucket.contains("whatsapp") ||
                    rel.contains("whatsapp") ||
                    path.contains("whatsapp")
            VideoCategoryFilter.DOWNLOADS ->
                bucket.contains("download") ||
                    rel.contains("download") ||
                    path.contains("/download/")
        }
    }
}

/**
 * Shared 2.5.dp bottom-edge watch progress bar (`#FFFFFF` fill over translucent `#33FFFFFF` track).
 */
@Composable
internal fun VideoWatchProgressBar(
    progressFraction: Float,
    modifier: Modifier = Modifier
) {
    if (progressFraction <= 0f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Color(0x33FFFFFF))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                .background(Color.White)
        )
    }
}

/**
 * Shared Liquid Glass Video Folder card (`148.dp × 148.dp` in Collections carousel or
 * `fillMaxWidth().aspectRatio(1f)` in VideosHub Folders 2-col grid).
 */
@Composable
internal fun VideoFolderGlassCard(
    folder: VideoFolderBucket,
    watchProgressFraction: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val thumbModel = remember(folder.latestVideo.id, folder.latestVideo.uri, folder.latestVideo.filePath) {
        MediaVideoThumbModel(folder.latestVideo.id, folder.latestVideo.uri, folder.latestVideo.filePath)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF101014) else Color(0xFF1A1D24))
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(thumbModel)
                .size(480)
                .build(),
            imageLoader = AppImageLoader.get(context),
            contentDescription = folder.folderName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Top-right frosted video camera badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Videocam,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
        }

        // Bottom dark gradient scrim + Folder Name + Count
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.90f)
                        )
                    )
                )
                .padding(horizontal = 11.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = folder.folderName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
        }

        VideoWatchProgressBar(
            progressFraction = watchProgressFraction,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * Full AMOLED `#000000` Liquid Glass Videos Hub:
 * Segmented `Folders` (default, strictly video-containing device folders) and `All Videos` tabs,
 * Grid/List view toggle, multi-select Share/Delete, and direct `VideoPlayerScreen` playback.
 */
@Composable
fun VideosScreen(
    videoFolders: List<VideoFolderBucket>,
    allVideos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity> = emptyMap(),
    hasVideoPermission: Boolean,
    hasFullVideoPermission: Boolean = hasVideoPermission,
    onRequestVideoPermission: () -> Unit,
    onVideoFolderClick: (VideoFolderBucket) -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    onHideVideos: (List<VideoMediaItem>) -> Unit = {},
    onDeleteVideos: (List<VideoMediaItem>) -> Unit = {},
    onOpenNanoWidgetClick: () -> Unit = {},
    onPlayNetworkStream: (String) -> Unit = {},
    isReelsFeedEnabled: Boolean = false,
    onOpenReelsFeed: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
    val hasSeenRandomTitleHint by appPrefs.hasSeenRandomTitleHint.collectAsState()
    var activeTab by rememberSaveable { mutableStateOf(VideosHubTab.FOLDERS) }
    var activeFilter by rememberSaveable { mutableStateOf(VideoCategoryFilter.ALL) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var selectedVideoIds by remember { mutableStateOf(emptySet<Long>()) }
    var showStreamUrlDialog by remember { mutableStateOf(false) }
    var renameTargetVideo by remember { mutableStateOf<VideoMediaItem?>(null) }
    var randomTitleTargetBounds by remember { mutableStateOf<Rect?>(null) }
    val filteredVideos = remember(allVideos, activeFilter) {
        filterVideosByCategory(allVideos, activeFilter)
    }
    val visibleFolders = remember(videoFolders, filteredVideos, activeFilter) {
        if (activeFilter == VideoCategoryFilter.ALL) videoFolders
        else com.example.photo.data.MediaBucketRepository.groupVideosByFolder(filteredVideos)
    }
    val isSelectionMode = selectedVideoIds.isNotEmpty() && activeTab == VideosHubTab.ALL_VIDEOS
    val hasRandomFilename = remember(filteredVideos, activeTab) {
        activeTab == VideosHubTab.ALL_VIDEOS &&
            filteredVideos.any { SeriesMetadataParser.isGibberishFilename(it.filename) }
    }
    val showRandomTitleCoachMark = !hasSeenRandomTitleHint && hasRandomFilename && randomTitleTargetBounds != null && !isSelectionMode && renameTargetVideo == null

    LaunchedEffect(allVideos) {
        if (selectedVideoIds.isNotEmpty()) {
            val valid = allVideos.map { it.id }.toSet()
            selectedVideoIds = selectedVideoIds.intersect(valid)
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedVideoIds = emptySet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showRandomTitleCoachMark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(12.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            if (isSelectionMode) {
                val context = LocalContext.current
                val selectedVideos = remember(allVideos, selectedVideoIds) {
                    allVideos.filter { it.id in selectedVideoIds }
                }
                SelectionTopBar(
                    selectedCount = selectedVideoIds.size,
                    totalCount = allVideos.size,
                    onCloseSelection = { selectedVideoIds = emptySet() },
                    onSelectAllToggle = {
                        selectedVideoIds = if (selectedVideoIds.size >= allVideos.size) {
                            emptySet()
                        } else {
                            allVideos.map { it.id }.toSet()
                        }
                    },
                    onShareOverride = {
                        shareSelectedVideos(context, selectedVideos)
                        selectedVideoIds = emptySet()
                    },
                    onTrashOverride = {
                        selectedVideoIds = emptySet()
                        onDeleteVideos(selectedVideos)
                    }
                )
            } else {
                GlassTopBar(
                    title = "Videos",
                    onBackClick = onBackClick,
                    actions = {
                        if (isReelsFeedEnabled && allVideos.isNotEmpty()) {
                            IconButton(onClick = onOpenReelsFeed) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_reels_feed),
                                    contentDescription = "Open Reels Feed",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = { showStreamUrlDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = "Play Network Stream URL",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onOpenNanoWidgetClick) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = "Nano Music Widget",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (hasVideoPermission && allVideos.isNotEmpty()) {
                            IconButton(onClick = { isGridView = !isGridView }) {
                                Icon(
                                    imageVector = if (isGridView) AppIcons.ListView else AppIcons.GridView,
                                    contentDescription = if (isGridView) "List View" else "Grid View",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )
            }

            if (!hasVideoPermission) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            icon = AppIcons.VideoPlay,
                            title = "Video Permission Needed",
                            description = "Allow video access to display device video folders and clips."
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Button(
                            onClick = onRequestVideoPermission,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Allow Video Access", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (allVideos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            icon = AppIcons.VideoPlay,
                            title = "No Videos Found",
                            description = "Camera videos, screen recordings, and downloads will appear here."
                        )
                        if (!hasFullVideoPermission) {
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Button(
                                onClick = onRequestVideoPermission,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Allow Video Access", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                // Segmented Liquid Glass Pills (`Folders` | `All Videos`)
                Row(
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.lg, vertical = 8.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VideosHubTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (selected) colors.primaryButtonFill else Color.Transparent)
                                .clickable {
                                    activeTab = tab
                                    selectedVideoIds = emptySet()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val label = if (tab == VideosHubTab.FOLDERS) {
                                "${tab.label} (${visibleFolders.size})"
                            } else {
                                "${tab.label} (${filteredVideos.size})"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) colors.primaryButtonContent else colors.textSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }

                // Liquid Glass Source Filter Chips (`All Videos`, `Camera`, `Screen Recordings`, `WhatsApp`, `Downloads`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoCategoryFilter.entries.forEach { filter ->
                        val selected = activeFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) colors.primaryButtonFill else colors.cardFill)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.primaryButtonFill else colors.border,
                                    shape = CircleShape
                                )
                                .clickable {
                                    activeFilter = filter
                                    if (filter != VideoCategoryFilter.ALL && activeTab == VideosHubTab.FOLDERS) {
                                        activeTab = VideosHubTab.ALL_VIDEOS
                                    }
                                    selectedVideoIds = emptySet()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) colors.primaryButtonContent else colors.textPrimary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }

                when (activeTab) {
                    VideosHubTab.FOLDERS -> {
                        if (isGridView) {
                            val adaptiveFolderColumns = rememberAdaptiveCardColumns(2)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(adaptiveFolderColumns),
                                contentPadding = PaddingValues(
                                    start = AppSpacing.lg,
                                    end = AppSpacing.lg,
                                    top = 6.dp,
                                    bottom = AppSpacing.subScreenBottomPadding
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = visibleFolders,
                                    key = { it.bucketId },
                                    contentType = { "video_folder_card" }
                                ) { folder ->
                                    VideoFolderGlassCard(
                                        folder = folder,
                                        watchProgressFraction = VideoProgressEntity.watchFraction(
                                            videoProgressMap[folder.latestVideo.uri.toString()]
                                        ),
                                        onClick = { onVideoFolderClick(folder) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    horizontal = AppSpacing.lg,
                                    vertical = 6.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(visibleFolders, key = { it.bucketId }) { folder ->
                                    VideoFolderGlassListRow(
                                        folder = folder,
                                        onClick = { onVideoFolderClick(folder) }
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(48.dp)) }
                            }
                        }
                    }

                    VideosHubTab.ALL_VIDEOS -> {
                        if (filteredVideos.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyState(
                                    icon = AppIcons.VideoPlay,
                                    title = "No ${activeFilter.label}",
                                    description = "No matching videos found in this category."
                                )
                            }
                        } else {
                            VideoItemsCollectionView(
                                videos = filteredVideos,
                                videoProgressMap = videoProgressMap,
                                isGridView = isGridView,
                                selectedIds = selectedVideoIds,
                                onToggleSelect = { id ->
                                    selectedVideoIds = if (id in selectedVideoIds) selectedVideoIds - id else selectedVideoIds + id
                                },
                                onDragSelectChange = { selectedVideoIds = it },
                                onVideoClick = onVideoClick,
                                onHideVideos = onHideVideos,
                                onDeleteVideos = onDeleteVideos,
                                onRenameVideoRequest = { target ->
                                    appPrefs.setHasSeenRandomTitleHint(true)
                                    renameTargetVideo = target
                                },
                                onRandomTargetBoundsChanged = { bounds -> randomTitleTargetBounds = bounds },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        if (isSelectionMode) {
            VideoSelectionActionDock(
                selectedVideos = allVideos.filter { it.id in selectedVideoIds },
                onHide = { targets ->
                    selectedVideoIds = emptySet()
                    onHideVideos(targets)
                },
                onDelete = { targets ->
                    selectedVideoIds = emptySet()
                    onDeleteVideos(targets)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        RenameTitleCoachMark(
            visible = showRandomTitleCoachMark,
            targetBoundsInRoot = randomTitleTargetBounds,
            onDismiss = { appPrefs.setHasSeenRandomTitleHint(true) }
        )

        renameTargetVideo?.let { target ->
            VideoRenameDialogHost(
                video = target,
                onDismiss = { renameTargetVideo = null }
            )
        }
    }

    if (showStreamUrlDialog) {
        var streamUrlText by remember { mutableStateOf("") }
        val isValidUrl = com.example.photo.engine.player.UniversalPlayerFactory.isValidNetworkStreamUrl(streamUrlText)
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showStreamUrlDialog = false },
            title = {
                Text(
                    text = "Play Network Stream",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter an HTTP, HTTPS, HLS (.m3u8), DASH (.mpd), or RTSP video stream URL.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = streamUrlText,
                        onValueChange = { streamUrlText = it },
                        singleLine = true,
                        placeholder = { Text("https://... or rtsp://...") },
                        colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = streamUrlText.trim()
                        showStreamUrlDialog = false
                        onPlayNetworkStream(target)
                    },
                    enabled = isValidUrl,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Play", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { showStreamUrlDialog = false }
                )
            }
        )
    }
}

/**
 * Folder-scoped Videos screen opened when tapping any Video Folder in `Collections -> Videos`
 * or inside `VideosScreen -> Folders`.
 */
@Composable
fun VideoFolderDetailScreen(
    folderName: String,
    videos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity> = emptyMap(),
    onVideoClick: (VideoMediaItem) -> Unit,
    onHideVideos: (List<VideoMediaItem>) -> Unit = {},
    onDeleteVideos: (List<VideoMediaItem>) -> Unit = {},
    isReelsFeedEnabled: Boolean = false,
    onOpenReelsFeed: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
    val hasSeenRandomTitleHint by appPrefs.hasSeenRandomTitleHint.collectAsState()
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var selectedVideoIds by remember { mutableStateOf(emptySet<Long>()) }
    var renameTargetVideo by remember { mutableStateOf<VideoMediaItem?>(null) }
    var randomTitleTargetBounds by remember { mutableStateOf<Rect?>(null) }
    val isSelectionMode = selectedVideoIds.isNotEmpty()
    val hasRandomFilename = remember(videos) {
        videos.any { SeriesMetadataParser.isGibberishFilename(it.filename) }
    }
    val showRandomTitleCoachMark = !hasSeenRandomTitleHint && hasRandomFilename && randomTitleTargetBounds != null && !isSelectionMode && renameTargetVideo == null

    BackHandler(enabled = isSelectionMode) {
        selectedVideoIds = emptySet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showRandomTitleCoachMark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(12.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            if (isSelectionMode) {
                val context = LocalContext.current
                val selectedVideos = remember(videos, selectedVideoIds) {
                    videos.filter { it.id in selectedVideoIds }
                }
                SelectionTopBar(
                    selectedCount = selectedVideoIds.size,
                    totalCount = videos.size,
                    onCloseSelection = { selectedVideoIds = emptySet() },
                    onSelectAllToggle = {
                        selectedVideoIds = if (selectedVideoIds.size >= videos.size) {
                            emptySet()
                        } else {
                            videos.map { it.id }.toSet()
                        }
                    },
                    onShareOverride = {
                        shareSelectedVideos(context, selectedVideos)
                        selectedVideoIds = emptySet()
                    },
                    onTrashOverride = {
                        selectedVideoIds = emptySet()
                        onDeleteVideos(selectedVideos)
                    }
                )
            } else {
                GlassTopBar(
                    title = "$folderName (${videos.size})",
                    onBackClick = onBackClick,
                    actions = {
                        if (videos.isNotEmpty()) {
                            if (isReelsFeedEnabled) {
                                IconButton(onClick = onOpenReelsFeed) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_reels_feed),
                                        contentDescription = "Open Reels Feed",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { isGridView = !isGridView }) {
                                Icon(
                                    imageVector = if (isGridView) AppIcons.ListView else AppIcons.GridView,
                                    contentDescription = if (isGridView) "List View" else "Grid View",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )
            }

            if (videos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = AppIcons.VideoPlay,
                        title = "No Videos Here",
                        description = "Videos in $folderName will appear here."
                    )
                }
            } else {
                VideoItemsCollectionView(
                    videos = videos,
                    videoProgressMap = videoProgressMap,
                    isGridView = isGridView,
                    selectedIds = selectedVideoIds,
                    onToggleSelect = { id ->
                        selectedVideoIds = if (id in selectedVideoIds) selectedVideoIds - id else selectedVideoIds + id
                    },
                    onDragSelectChange = { selectedVideoIds = it },
                    onVideoClick = onVideoClick,
                    onHideVideos = onHideVideos,
                    onDeleteVideos = onDeleteVideos,
                    onRenameVideoRequest = { target ->
                        appPrefs.setHasSeenRandomTitleHint(true)
                        renameTargetVideo = target
                    },
                    onRandomTargetBoundsChanged = { bounds -> randomTitleTargetBounds = bounds },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (isSelectionMode) {
            VideoSelectionActionDock(
                selectedVideos = videos.filter { it.id in selectedVideoIds },
                onHide = { targets ->
                    selectedVideoIds = emptySet()
                    onHideVideos(targets)
                },
                onDelete = { targets ->
                    selectedVideoIds = emptySet()
                    onDeleteVideos(targets)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        RenameTitleCoachMark(
            visible = showRandomTitleCoachMark,
            targetBoundsInRoot = randomTitleTargetBounds,
            onDismiss = { appPrefs.setHasSeenRandomTitleHint(true) }
        )

        renameTargetVideo?.let { target ->
            VideoRenameDialogHost(
                video = target,
                onDismiss = { renameTargetVideo = null }
            )
        }
    }
}

@Composable
private fun VideoFolderGlassListRow(
    folder: VideoFolderBucket,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val thumbModel = remember(folder.latestVideo.id, folder.latestVideo.uri, folder.latestVideo.filePath) {
        MediaVideoThumbModel(folder.latestVideo.id, folder.latestVideo.uri, folder.latestVideo.filePath)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardFill)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(thumbModel).size(240).build(),
            imageLoader = AppImageLoader.get(context),
            contentDescription = folder.folderName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF101014))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.folderName,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val durPart = if (folder.totalDurationMs > 0L) " • ${folder.formattedTotalDuration}" else ""
            Text(
                text = "${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"}$durPart",
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoItemsCollectionView(
    videos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity>,
    isGridView: Boolean,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onDragSelectChange: (Set<Long>) -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    onHideVideos: (List<VideoMediaItem>) -> Unit = {},
    onDeleteVideos: (List<VideoMediaItem>) -> Unit = {},
    onRenameVideoRequest: (VideoMediaItem) -> Unit = {},
    onRandomTargetBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val peekController = LocalTwoFingerPeekController.current
    val inSelection = selectedIds.isNotEmpty()
    val videoGridState = rememberLazyGridState()
    val videoIds = remember(videos) { videos.map { it.id } }
    val firstRandomVideoId = remember(videos) {
        videos.firstOrNull { SeriesMetadataParser.isGibberishFilename(it.filename) }?.id
    }

    if (isGridView) {
        val adaptiveVideoColumns = rememberAdaptiveGridColumns(3)
        var zoomLevel by remember(adaptiveVideoColumns) {
            mutableStateOf(TimelineZoomLevel.fromColumnPreference(adaptiveVideoColumns))
        }
        var livePinchScale by remember { mutableFloatStateOf(1f) }
        var showZoomBadge by remember { mutableStateOf(false) }
        var hasPinchChanged by remember { mutableStateOf(false) }
        var pendingAnchorTs by remember { mutableLongStateOf(0L) }

        LaunchedEffect(zoomLevel) {
            if (hasPinchChanged) {
                showZoomBadge = true
                delay(1100L)
                showZoomBadge = false
            }
        }

        val videoById = remember(videos) { videos.associateBy { it.id } }
        val timelineItems = remember(videos) {
            videos.map { v ->
                ScreenshotItem(
                    id = v.id,
                    uri = v.uri,
                    filePath = v.filePath,
                    filename = v.filename,
                    dateAdded = v.dateAdded,
                    dateModified = v.dateAdded,
                    width = v.width,
                    height = v.height,
                    sizeBytes = v.sizeBytes,
                    isScreenshot = false,
                    isVideo = true,
                    durationMs = v.durationMs,
                    bucketId = v.bucketId,
                    bucketName = v.bucketName
                )
            }
        }
        val timeline = remember(timelineItems, zoomLevel) {
            TimelineGrouper.buildTimelineEntries(timelineItems, zoomLevel)
        }

        LaunchedEffect(zoomLevel, timeline) {
            val ts = pendingAnchorTs
            if (ts > 0L) {
                val targetSlot = TimelineGrouper.findAnchorSlotIndex(timeline.entries, ts)
                pendingAnchorTs = 0L
                videoGridState.scrollToItem(targetSlot)
            }
        }

        val animatedPinchScale by animateFloatAsState(
            targetValue = livePinchScale.coerceIn(0.88f, 1.14f),
            label = "videoTimelinePinchScale"
        )
        val gap = when {
            zoomLevel.columns <= 2 -> 10.dp
            zoomLevel.columns >= 5 -> 3.dp
            else -> 7.dp
        }
        val corner = when {
            zoomLevel.columns <= 2 -> 16.dp
            zoomLevel.columns >= 5 -> 7.dp
            else -> 13.dp
        }

        fun captureAnchor() {
            val entries = timeline.entries
            if (entries.isEmpty()) return
            val first = videoGridState.firstVisibleItemIndex.coerceIn(0, entries.lastIndex)
            pendingAnchorTs = when (val entry = entries[first]) {
                is TimelineGridEntry.Header -> entry.timestampMs
                is TimelineGridEntry.Media -> entry.timestampMs
            }
        }

        com.example.photo.engine.performance.ObserveUiScrollInteraction(
            isInteracting = videoGridState.isScrollInProgress,
            sourceKey = "video_timeline_grid"
        )

        val videoGridView = LocalView.current
        Box(modifier = modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = videoGridState,
                columns = GridCells.Fixed(zoomLevel.columns),
                contentPadding = PaddingValues(
                    start = AppSpacing.sm,
                    end = AppSpacing.sm,
                    top = AppSpacing.sm,
                    bottom = if (inSelection) 120.dp else AppSpacing.subScreenBottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier
                    .fillMaxSize()
                    .photoGridDragSelection(
                        gridState = videoGridState,
                        itemIds = videoIds,
                        selectedIds = selectedIds,
                        isSelectionMode = inSelection,
                        onSelectionChange = onDragSelectChange,
                        slotItemIds = timeline.slotMediaIds,
                        onTryCrossAppDrag = { slotIdx ->
                            val entry = timeline.entries.getOrNull(slotIdx) as? TimelineGridEntry.Media
                            val targetVideo = entry?.let { videoById[it.item.id] }
                            if (targetVideo == null) {
                                false
                            } else {
                                val isMultiWindow = context.findFragmentActivity()?.isInMultiWindowMode == true
                                val shouldDrag = (targetVideo.id in selectedIds && selectedIds.isNotEmpty()) || isMultiWindow
                                if (!shouldDrag) {
                                    false
                                } else {
                                    val uris = if (targetVideo.id in selectedIds && selectedIds.size > 1) {
                                        listOf(targetVideo.uri) + videos.filter { it.id in selectedIds && it.id != targetVideo.id }.map { it.uri }
                                    } else {
                                        listOf(targetVideo.uri)
                                    }
                                    val started = MediaDragAndDropHelper.launchSystemUriDrag(
                                        view = videoGridView,
                                        context = context,
                                        uris = uris,
                                        previewBitmap = null,
                                        isVideo = true
                                    )
                                    if (started) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    started
                                }
                            }
                        }
                    )
                    .peekAndPinchGridGestures(
                        gridState = videoGridState,
                        peekEnabled = peekController != null,
                        peekController = peekController,
                        itemResolver = { slotIndex ->
                            val entry = timeline.entries.getOrNull(slotIndex) as? TimelineGridEntry.Media
                            val targetVideo = entry?.let { videoById[it.item.id] }
                            val shareItem = entry?.item
                            targetVideo?.let { video ->
                                PeekMediaPayload.fromVideoItem(
                                    video = video,
                                    onSelect = { onToggleSelect(video.id) },
                                    onShare = {
                                        if (shareItem != null) {
                                            ShareHelper.shareImages(context, listOf(shareItem))
                                        }
                                    },
                                    onHide = { onHideVideos(listOf(video)) },
                                    onDelete = { onDeleteVideos(listOf(video)) }
                                )
                            }
                        },
                        pinchEnabled = true,
                        onPinchProgress = { livePinchScale = it },
                        onZoomIn = {
                            val next = zoomLevel.zoomIn()
                            if (next != zoomLevel) {
                                hasPinchChanged = true
                                captureAnchor()
                                zoomLevel = next
                            }
                        },
                        onZoomOut = {
                            val next = zoomLevel.zoomOut(timeline.hasMultipleYears)
                            if (next != zoomLevel) {
                                hasPinchChanged = true
                                captureAnchor()
                                zoomLevel = next
                            }
                        },
                        onPinchEnd = { livePinchScale = 1f }
                    )
                    .graphicsLayer {
                        scaleX = animatedPinchScale
                        scaleY = animatedPinchScale
                    }
            ) {
                items(
                    items = timeline.entries,
                    key = { it.stableKey },
                    contentType = { entry ->
                        when (entry) {
                            is TimelineGridEntry.Header -> "timeline_header"
                            is TimelineGridEntry.Media -> "video_tile"
                        }
                    },
                    span = { entry ->
                        when (entry) {
                            is TimelineGridEntry.Header -> GridItemSpan(maxLineSpan)
                            is TimelineGridEntry.Media -> GridItemSpan(1)
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is TimelineGridEntry.Header -> {
                            val groupCount = entry.itemIds.size
                            val selectedInGroup = if (groupCount == 0) 0 else entry.itemIds.count { it in selectedIds }
                            val allGroupSelected = groupCount > 0 && selectedInGroup == groupCount
                            val partialGroupSelected = selectedInGroup in 1 until groupCount

                            TimelineCalendarHeader(
                                title = entry.title,
                                allGroupSelected = allGroupSelected,
                                partialGroupSelected = partialGroupSelected,
                                onToggleGroupSelect = {
                                    val updated = if (allGroupSelected) {
                                        selectedIds - entry.itemIds
                                    } else {
                                        selectedIds + entry.itemIds
                                    }
                                    onDragSelectChange(updated)
                                }
                            )
                        }

                        is TimelineGridEntry.Media -> {
                            val video = videoById[entry.item.id] ?: return@items
                            val isSelected = video.id in selectedIds
                            val thumbModel = remember(video.id, video.uri, video.filePath) {
                                MediaVideoThumbModel(video.id, video.uri, video.filePath)
                            }
                            val watchFraction = VideoProgressEntity.watchFraction(videoProgressMap[video.uri.toString()])
                            val itemScale by animateFloatAsState(
                                targetValue = if (isSelected) 0.90f else 1f,
                                label = "videoSelectionScale"
                            )
                            val shape = RoundedCornerShape(corner)

                            Box(
                                modifier = Modifier
                                    .aspectRatio(zoomLevel.tileAspectRatio)
                                    .clip(shape)
                                    .background(Color(0xFF101014))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) Color(0x66FFFFFF) else colors.border,
                                        shape = shape
                                    )
                                    .clickable {
                                        if (inSelection) onToggleSelect(video.id) else onVideoClick(video)
                                    }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(thumbModel).size(360).build(),
                                    imageLoader = AppImageLoader.get(context),
                                    contentDescription = video.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(scaleX = itemScale, scaleY = itemScale)
                                )

                                if (zoomLevel.columns <= 3) {
                                    video.resolutionBadge?.let { badge ->
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = badge,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                                ) {
                                    Text(
                                        text = "${video.formattedDuration} ▶",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White,
                                            fontSize = if (zoomLevel.columns >= 5) 8.sp else 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                VideoWatchProgressBar(
                                    progressFraction = watchFraction,
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )

                                if (inSelection) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.45f))
                                            .border(1.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(Icons.Outlined.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                } else if (zoomLevel.columns <= 4) {
                                    val trackBounds = video.id == firstRandomVideoId
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .then(
                                                if (trackBounds) {
                                                    Modifier.onGloballyPositioned { coords ->
                                                        onRandomTargetBoundsChanged(coords.boundsInRoot())
                                                    }
                                                } else Modifier
                                            )
                                    ) {
                                        VideoCardActionMenuButton(
                                            video = video,
                                            isOverlayDark = true,
                                            onRenameClick = { onRenameVideoRequest(video) },
                                            onShareClick = { shareSelectedVideos(context, listOf(video)) },
                                            onHideClick = { onHideVideos(listOf(video)) },
                                            onDeleteClick = { onDeleteVideos(listOf(video)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (videos.size > 10) {
                GlassFastScrollbar(
                    gridState = videoGridState,
                    itemCount = timeline.entries.size,
                    showDoubleArrowThumb = true,
                    showTimelineDatePill = true,
                    bubbleTextProvider = { slotIdx ->
                        timeline.indexToFastScrollLabel.getOrElse(
                            slotIdx.coerceIn(0, timeline.indexToFastScrollLabel.lastIndex)
                        ) { "" }
                    },
                    topPadding = 8.dp,
                    bottomPadding = if (inSelection) 112.dp else 92.dp,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            TimelineZoomModeBadge(
                visible = showZoomBadge,
                label = zoomLevel.label,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = 6.dp,
                bottom = if (inSelection) 120.dp else 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
        ) {
            items(
                items = videos,
                key = { it.id },
                contentType = { "video_list_row" }
            ) { video ->
                val isSelected = video.id in selectedIds
                val isInMultiWindow = remember(context) { context.findFragmentActivity()?.isInMultiWindowMode == true }
                val dragUris = remember(video.id, isSelected, selectedIds, videos) {
                    if (isSelected && selectedIds.size > 1) {
                        listOf(video.uri) + videos.filter { it.id in selectedIds && it.id != video.id }.map { it.uri }
                    } else {
                        listOf(video.uri)
                    }
                }
                val thumbModel = remember(video.id, video.uri, video.filePath) {
                    MediaVideoThumbModel(video.id, video.uri, video.filePath)
                }
                val watchFraction = VideoProgressEntity.watchFraction(videoProgressMap[video.uri.toString()])
                val enableListDrag = isSelected || isInMultiWindow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) colors.surfaceElevated else colors.cardFill)
                        .border(1.dp, if (isSelected) colors.textPrimary else colors.border, RoundedCornerShape(16.dp))
                        .glimpseUriDragSource(
                            uris = dragUris,
                            label = "Glimpse Video",
                            previewBitmap = null,
                            enabled = enableListDrag
                        )
                        .then(
                            if (enableListDrag) {
                                Modifier.clickable {
                                    if (inSelection) onToggleSelect(video.id) else onVideoClick(video)
                                }
                            } else {
                                Modifier.combinedClickable(
                                    onClick = {
                                        if (inSelection) onToggleSelect(video.id) else onVideoClick(video)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleSelect(video.id)
                                    }
                                )
                            }
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF101014))
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(thumbModel).size(260).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = video.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        VideoWatchProgressBar(
                            progressFraction = watchFraction,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.filename,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sizeMb = if (video.sizeBytes > 0L) {
                            String.format(Locale.US, "%.1f MB", video.sizeBytes / (1024.0 * 1024.0))
                        } else ""
                        val resTag = video.resolutionBadge?.let { "$it • " }.orEmpty()
                        Text(
                            text = "$resTag${video.formattedDuration}${if (sizeMb.isNotBlank()) " • $sizeMb" else ""}",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                    if (!inSelection) {
                        val trackBounds = video.id == firstRandomVideoId
                        Box(
                            modifier = if (trackBounds) {
                                Modifier.onGloballyPositioned { coords ->
                                    onRandomTargetBoundsChanged(coords.boundsInRoot())
                                }
                            } else Modifier
                        ) {
                            VideoCardActionMenuButton(
                                video = video,
                                isOverlayDark = false,
                                onRenameClick = { onRenameVideoRequest(video) },
                                onShareClick = { shareSelectedVideos(context, listOf(video)) },
                                onHideClick = { onHideVideos(listOf(video)) },
                                onDeleteClick = { onDeleteVideos(listOf(video)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCardActionMenuButton(
    video: VideoMediaItem,
    isOverlayDark: Boolean,
    onRenameClick: () -> Unit,
    onShareClick: () -> Unit,
    onHideClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = LocalAppColors.current
    var expanded by remember(video.id) { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier
                .size(if (isOverlayDark) 26.dp else 32.dp)
                .clip(CircleShape)
                .background(if (isOverlayDark) Color.Black.copy(alpha = 0.62f) else Color.Transparent)
                .clickable { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Video options",
                tint = if (isOverlayDark) Color.White else colors.textSecondary,
                modifier = Modifier.size(if (isOverlayDark) 15.dp else 18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfaceElevated
        ) {
            DropdownMenuItem(
                text = { Text("Rename", color = colors.textPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DriveFileRenameOutline,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onRenameClick()
                }
            )
            DropdownMenuItem(
                text = { Text("Share", color = colors.textPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onShareClick()
                }
            )
            DropdownMenuItem(
                text = { Text("Hide", color = colors.textPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onHideClick()
                }
            )
            DropdownMenuItem(
                text = { Text("Move to Trash", color = Color(0xFFFF6B6B)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onDeleteClick()
                }
            )
        }
    }
}

@Composable
private fun VideoRenameDialogHost(
    video: VideoMediaItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { MediaRepository.getInstance(context) }
    val initialBase = remember(video.filename) {
        com.example.photo.ui.screens.player.CinematicIdlePausePolicy.stripVideoExtension(video.filename)
    }
    var draftName by remember(video.id) { mutableStateOf(initialBase) }
    var isSaving by remember(video.id) { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    repository.renameVideoItem(
                        videoUri = video.uri,
                        currentFilename = video.filename,
                        filePath = video.filePath,
                        requestedBaseName = draftName.trim(),
                        commitAfterPermission = true
                    )
                }
                isSaving = false
                when (result) {
                    is MediaRepository.MediaRenameResult.Success -> {
                        Toast.makeText(context, "Renamed to ${result.newFilename}", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    is MediaRepository.MediaRenameResult.Failed -> {
                        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    }
                    else -> Unit
                }
            }
        } else {
            isSaving = false
        }
    }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = "Rename Video",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Give this video a clean, readable title.",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    enabled = !isSaving,
                    label = { Text("Title") }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && draftName.trim().isNotBlank(),
                onClick = {
                    val requested = draftName.trim()
                    if (requested.isBlank()) return@TextButton
                    isSaving = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            repository.renameVideoItem(
                                videoUri = video.uri,
                                currentFilename = video.filename,
                                filePath = video.filePath,
                                requestedBaseName = requested,
                                commitAfterPermission = false
                            )
                        }
                        when (res) {
                            is MediaRepository.MediaRenameResult.Success -> {
                                isSaving = false
                                Toast.makeText(context, "Renamed to ${res.newFilename}", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                            is MediaRepository.MediaRenameResult.RequiresWritePermission -> {
                                permissionLauncher.launch(
                                    IntentSenderRequest.Builder(res.intentSender).build()
                                )
                            }
                            is MediaRepository.MediaRenameResult.Failed -> {
                                isSaving = false
                                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            ) {
                Text(if (isSaving) "Saving..." else "Rename", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}

private fun shareSelectedVideos(context: android.content.Context, selectedVideos: List<VideoMediaItem>) {
    if (selectedVideos.isEmpty()) return
    val mapped = selectedVideos.map { v ->
        ScreenshotItem(
            id = v.id,
            uri = v.uri,
            filePath = v.filePath,
            filename = v.filename,
            dateAdded = v.dateAdded,
            dateModified = v.dateAdded,
            width = v.width,
            height = v.height,
            sizeBytes = v.sizeBytes,
            isScreenshot = false,
            isVideo = true,
            durationMs = v.durationMs
        )
    }
    ShareHelper.shareImages(context, mapped)
}

@Composable
private fun VideoSelectionActionDock(
    selectedVideos: List<VideoMediaItem>,
    onHide: (List<VideoMediaItem>) -> Unit = {},
    onDelete: (List<VideoMediaItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = CircleShape
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (colors.isDark) Color(0xF0111116) else Color(0xFFFFFFFF))
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { shareSelectedVideos(context, selectedVideos) }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Share, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            Text("Share", color = colors.textPrimary, fontWeight = FontWeight.Medium)
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { onHide(selectedVideos) }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.VisibilityOff, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            Text("Hide", color = colors.textPrimary, fontWeight = FontWeight.Medium)
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { onDelete(selectedVideos) }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.DeleteOutline, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp))
            Text("Delete", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Medium)
        }
    }
}
