package com.example.photo.ui.screens.player

import android.net.Uri
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.media3.common.VideoSize
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.R
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlimpseGlassTokens
import com.example.photo.ui.theme.AppIcons
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.example.photo.ui.screens.viewer.HeartBurstOverlay
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Immersive 9:16 Vertical Reels-Style Local Video Feed (`VerticalPager` + Media3 `ExoPlayer`),
 * featuring pull-to-refresh, single-tap pause, double-tap like, floating Liquid Glass action dock,
 * bottom-left folder/resolution metadata + progress bar, and one-time animated onboarding overlay.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsFeedScreen(
    videos: List<VideoMediaItem>,
    initialVideoUri: String?,
    hasSeenOnboarding: Boolean,
    favoriteVideoUris: Set<String>,
    savedVideoUris: Set<String>,
    onMarkOnboardingSeen: () -> Unit,
    onToggleFavorite: (VideoMediaItem) -> Unit,
    onToggleSave: (VideoMediaItem) -> Unit,
    onDeleteVideo: (VideoMediaItem) -> Unit,
    onOpenInFullPlayer: (VideoMediaItem, Long) -> Unit,
    onOpenInEditor: (VideoMediaItem, Long) -> Unit,
    onRefreshFeed: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val startPage = remember(videos, initialVideoUri) {
        if (initialVideoUri.isNullOrBlank()) 0
        else videos.indexOfFirst { it.uri.toString() == initialVideoUri }.takeIf { it >= 0 } ?: 0
    }

    var isRefreshing by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var userPaused by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var fillCropMode by remember { mutableStateOf(true) }
    var showMoreOptionsSheet by remember { mutableStateOf(false) }
    var pauseFlashToken by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    val playerBundle = remember(context) {
        UniversalPlayerFactory.createUniversalPlayerBundle(context = context).apply {
            player.repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    val exoPlayer = playerBundle.player

    DisposableEffect(exoPlayer) {
        onDispose {
            runCatching {
                exoPlayer.stop()
                exoPlayer.release()
            }
        }
    }

    BackHandler {
        if (showMoreOptionsSheet) {
            showMoreOptionsSheet = false
        } else {
            onBackClick()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (videos.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = AppIcons.VideoPlay,
                        title = "No Local Videos",
                        description = "Add videos on your device to browse them in Reels Feed."
                    )
                }
            }
        } else {
            val pagerState = rememberPagerState(
                initialPage = startPage.coerceIn(0, (videos.size - 1).coerceAtLeast(0)),
                pageCount = { videos.size }
            )
            val currentVideo = videos.getOrNull(pagerState.currentPage) ?: videos.first()
            var liveAspectRatio by remember(currentVideo.id) {
                mutableFloatStateOf(
                    computeReelNativeAspectRatio(
                        width = currentVideo.width,
                        height = currentVideo.height,
                        pixelWidthHeightRatio = 1f
                    )
                )
            }
            DisposableEffect(exoPlayer, currentVideo.id) {
                val listener = object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            liveAspectRatio = computeReelNativeAspectRatio(
                                width = videoSize.width,
                                height = videoSize.height,
                                pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
                            )
                        }
                    }
                }
                exoPlayer.addListener(listener)
                onDispose { exoPlayer.removeListener(listener) }
            }

            LaunchedEffect(currentVideo.uri, hasSeenOnboarding) {
                userPaused = false
                positionMs = 0L
                durationMs = currentVideo.durationMs.coerceAtLeast(0L)
                val item = MediaItem.Builder()
                    .setUri(currentVideo.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(currentVideo.filename).build())
                    .build()
                exoPlayer.setMediaItem(item)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = hasSeenOnboarding
            }

            LaunchedEffect(isMuted) {
                exoPlayer.volume = if (isMuted) 0f else 1f
            }

            LaunchedEffect(playbackSpeed) {
                exoPlayer.setPlaybackSpeed(playbackSpeed)
            }

            LaunchedEffect(hasSeenOnboarding, userPaused) {
                exoPlayer.playWhenReady = hasSeenOnboarding && !userPaused
                if (!hasSeenOnboarding || userPaused) {
                    exoPlayer.pause()
                } else {
                    exoPlayer.play()
                }
            }

            LaunchedEffect(exoPlayer, hasSeenOnboarding, userPaused, currentVideo.uri) {
                if (!hasSeenOnboarding || userPaused) return@LaunchedEffect
                while (true) {
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val d = exoPlayer.duration
                    if (d > 0L) durationMs = d
                    delay(120L)
                }
            }

            LaunchedEffect(pauseFlashToken) {
                if (pauseFlashToken > 0) {
                    delay(750L)
                    pauseFlashToken = 0
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    onRefreshFeed()
                    scope.launch {
                        delay(450L)
                        isRefreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = hasSeenOnboarding && !showMoreOptionsSheet,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val pageVideo = videos[pageIndex]
                    val isCurrentPage = pageIndex == pagerState.currentPage
                    val isFavorite = pageVideo.uri.toString() in favoriteVideoUris
                    val isSaved = pageVideo.uri.toString() in savedVideoUris
                    var heartBurstToken by remember(pageVideo.id) { mutableIntStateOf(0) }
                    var heartBurstOriginInRoot by remember(pageVideo.id) { mutableStateOf<Offset?>(null) }
                    var likeBtnCenterInRoot by remember(pageVideo.id) { mutableStateOf<Offset?>(null) }

                    val seededRatio = remember(pageVideo.id, pageVideo.width, pageVideo.height) {
                        computeReelNativeAspectRatio(pageVideo.width, pageVideo.height, 1f)
                    }
                    val activeRatio = if (isCurrentPage) liveAspectRatio else seededRatio
                    val isPortraitFull = activeRatio <= REEL_PORTRAIT_FULL_MAX_RATIO
                    val useZoomFill = fillCropMode && isPortraitFull

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        val playerContainerModifier = if (useZoomFill) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(activeRatio.coerceIn(0.45f, 2.5f))
                        }
                        if (isCurrentPage) {
                            AndroidView(
                                factory = { ctx ->
                                    (LayoutInflater.from(ctx).inflate(R.layout.view_glimpse_player, null) as PlayerView).apply {
                                        layoutParams = FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT
                                        )
                                        useController = false
                                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                        resizeMode = if (useZoomFill) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        } else {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                        player = exoPlayer
                                    }
                                },
                                update = { pv ->
                                    val targetResize = if (useZoomFill) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    if (pv.resizeMode != targetResize) pv.resizeMode = targetResize
                                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                                    val shouldKeepOn = hasSeenOnboarding && !userPaused
                                    if (pv.keepScreenOn != shouldKeepOn) pv.keepScreenOn = shouldKeepOn
                                },
                                modifier = playerContainerModifier
                            )
                        } else {
                            val thumbModel = remember(pageVideo.id, pageVideo.uri, pageVideo.filePath) {
                                MediaVideoThumbModel(pageVideo.id, pageVideo.uri, pageVideo.filePath)
                            }
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumbModel).size(720).build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = pageVideo.filename,
                                contentScale = if (useZoomFill) ContentScale.Crop else ContentScale.Fit,
                                modifier = playerContainerModifier
                            )
                        }

                        // Tap to play/pause, Double-Tap to Like
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(pageVideo.uri, hasSeenOnboarding) {
                                    if (!hasSeenOnboarding) return@pointerInput
                                    detectTapGestures(
                                        onTap = {
                                            userPaused = !userPaused
                                            pauseFlashToken += 1
                                        },
                                        onDoubleTap = { tapOffset ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            heartBurstOriginInRoot = tapOffset
                                            heartBurstToken++
                                            if (!isFavorite) {
                                                onToggleFavorite(pageVideo)
                                            }
                                        }
                                    )
                                }
                        )

                        // Bottom gradient for legible metadata
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(220.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC000000))
                                    )
                                )
                        )

                        // Top overlay controls (Back + Volume + Counter)
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0x66000000),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onBackClick)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x66000000),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable { isMuted = !isMuted }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isMuted) {
                                                Icons.AutoMirrored.Rounded.VolumeOff
                                            } else {
                                                Icons.AutoMirrored.Rounded.VolumeUp
                                            },
                                            contentDescription = if (isMuted) "Unmute" else "Mute",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Center Play/Pause indicator flash
                        if (isCurrentPage && (userPaused || pauseFlashToken > 0)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (userPaused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        // Right Floating Frosted Liquid Glass Dock
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 14.dp, bottom = 30.dp)
                        ) {
                            Box(
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    val pos = coords.positionInRoot()
                                    likeBtnCenterInRoot = Offset(
                                        pos.x + coords.size.width / 2f,
                                        pos.y + coords.size.height / 2f
                                    )
                                }
                            ) {
                                ReelsDockActionButton(
                                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    label = if (isFavorite) "Liked" else "Like",
                                    tint = if (isFavorite) Color(0xFFFF4D8D) else Color.White,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!isFavorite) {
                                            heartBurstOriginInRoot = likeBtnCenterInRoot
                                            heartBurstToken++
                                        }
                                        onToggleFavorite(pageVideo)
                                    }
                                )
                            }
                            ReelsDockActionButton(
                                icon = if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                label = if (isSaved) "Saved" else "Save",
                                tint = if (isSaved) Color(0xFF38BDF8) else Color.White,
                                onClick = { onToggleSave(pageVideo) }
                            )
                            ReelsDockActionButton(
                                icon = Icons.AutoMirrored.Rounded.Send,
                                label = "Share",
                                tint = Color.White,
                                onClick = {
                                    val shareItem = ScreenshotItem(
                                        id = pageVideo.id,
                                        uri = pageVideo.uri,
                                        filePath = pageVideo.filePath,
                                        filename = pageVideo.filename,
                                        dateAdded = pageVideo.dateAdded,
                                        dateModified = pageVideo.dateAdded,
                                        width = pageVideo.width,
                                        height = pageVideo.height,
                                        sizeBytes = pageVideo.sizeBytes,
                                        isVideo = true,
                                        durationMs = pageVideo.durationMs
                                    )
                                    ShareHelper.shareImages(context, listOf(shareItem))
                                }
                            )
                            ReelsDockActionButton(
                                icon = Icons.Outlined.DeleteOutline,
                                label = "Delete",
                                tint = Color(0xFFFF7875),
                                onClick = { onDeleteVideo(pageVideo) }
                            )
                            ReelsDockActionButton(
                                icon = Icons.Outlined.DragHandle,
                                label = "More",
                                tint = Color.White,
                                onClick = { showMoreOptionsSheet = true }
                            )
                        }

                        // Bottom-Left Metadata + Sleek Progress Bar
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(start = 16.dp, end = 86.dp, bottom = 22.dp)
                        ) {
                            val folderTitle = pageVideo.bucketName?.takeIf { it.isNotBlank() } ?: "Videos"
                            val shortEdge = minOf(pageVideo.width, pageVideo.height)
                            val resLabel = if (shortEdge > 0) "${shortEdge}p" else "HD"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x6B0F1117))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                val avatarModel = remember(pageVideo.id, pageVideo.uri, pageVideo.filePath) {
                                    MediaVideoThumbModel(pageVideo.id, pageVideo.uri, pageVideo.filePath)
                                }
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(avatarModel).size(96).build(),
                                    imageLoader = AppImageLoader.get(context),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    text = "$folderTitle • $resLabel",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = pageVideo.filename,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val totalDur = if (isCurrentPage && durationMs > 0L) durationMs else pageVideo.durationMs
                            val sizeMb = String.format(Locale.US, "%.1f MB", pageVideo.sizeBytes / (1024.0 * 1024.0))
                            Text(
                                text = "${formatReelsDuration(totalDur)} • $sizeMb",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }

                        if (isCurrentPage) {
                            val activeDur = durationMs.coerceAtLeast(1L)
                            val frac = (positionMs.toFloat() / activeDur.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .height(2.5.dp),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.22f)
                            )
                        }

                        // Shared 4-stage kinetic Heart Burst animation (same as Photo/Video/Story Viewer)
                        HeartBurstOverlay(
                            burstToken = heartBurstToken,
                            burstOriginInRoot = heartBurstOriginInRoot,
                            isFavorite = isFavorite,
                            ambientLightEffectEnabled = true,
                            onToggleFavoriteFromPill = { onToggleFavorite(pageVideo) },
                            showSettledPill = false
                        )
                    }
                }
            }

            if (showMoreOptionsSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showMoreOptionsSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = GlimpseGlassTokens.sheetContainerColor(isDark = true),
                    contentColor = Color.White
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Reels Options",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ReelsSheetActionChip(
                                icon = Icons.Outlined.OpenInFull,
                                label = "Full Player",
                                onClick = {
                                    showMoreOptionsSheet = false
                                    onOpenInFullPlayer(currentVideo, exoPlayer.currentPosition.coerceAtLeast(0L))
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ReelsSheetActionChip(
                                icon = Icons.Outlined.ContentCut,
                                label = "Edit / Trim",
                                onClick = {
                                    showMoreOptionsSheet = false
                                    onOpenInEditor(currentVideo, exoPlayer.currentPosition.coerceAtLeast(0L))
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ReelsSheetActionChip(
                                icon = Icons.Outlined.Refresh,
                                label = if (fillCropMode) "Fit Screen" else "Fill 9:16",
                                onClick = { fillCropMode = !fillCropMode },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Speed,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Playback Speed",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                                )
                            }
                            Text(
                                text = "${String.format(Locale.US, "%.2fx", playbackSpeed)}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        Slider(
                            value = playbackSpeed,
                            onValueChange = { raw ->
                                playbackSpeed = ((raw * 4f).toInt().coerceIn(2, 8) / 4f)
                            },
                            valueRange = 0.5f..2.0f,
                            steps = 5,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF38BDF8),
                                activeTrackColor = Color(0xFF38BDF8)
                            )
                        )
                    }
                }
            }
        }

        // First-Time Staggered Bento Onboarding Overlay (`hasSeenOnboarding == false`)
        ReelsOnboardingOverlay(
            visible = !hasSeenOnboarding && videos.isNotEmpty(),
            previewVideos = videos,
            onGetStartedClick = onMarkOnboardingSeen,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ReelsDockActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0x66101218),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun ReelsSheetActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal const val REEL_PORTRAIT_FULL_MAX_RATIO = 0.65f

internal fun computeReelNativeAspectRatio(
    width: Int,
    height: Int,
    pixelWidthHeightRatio: Float = 1f
): Float {
    if (width <= 0 || height <= 0) return 9f / 16f
    val par = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) pixelWidthHeightRatio else 1f
    val raw = (width * par) / height.toFloat()
    return if (raw.isFinite() && raw > 0f) raw else 9f / 16f
}

internal fun shouldReelUseFullScreenZoom(aspectRatio: Float): Boolean =
    aspectRatio <= REEL_PORTRAIT_FULL_MAX_RATIO

private fun formatReelsDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
