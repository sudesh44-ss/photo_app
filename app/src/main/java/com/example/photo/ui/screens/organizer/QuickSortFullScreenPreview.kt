package com.example.photo.ui.screens.organizer

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.organizer.SwipeOrganizerEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/**
 * Pure zoom/pan & swipe-down dismiss math for [QuickSortFullScreenPreview] (`101413.jpg`).
 */
object QuickSortLightboxMath {
    const val MIN_SCALE: Float = 1.0f
    const val MAX_SCALE: Float = 4.0f
    const val DOUBLE_TAP_ZOOM_SCALE: Float = 2.5f
    const val ENTER_DURATION_MS: Int = 220
    const val EXIT_DURATION_MS: Int = 180
    const val DISMISS_THRESHOLD_DP: Float = 110f

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun toggleDoubleTapScale(currentScale: Float): Float {
        return if (currentScale > 1.05f) MIN_SCALE else DOUBLE_TAP_ZOOM_SCALE
    }

    fun clampPanOffset(
        offset: Offset,
        scale: Float,
        viewportSize: IntSize
    ): Offset {
        if (scale <= 1.01f || viewportSize.width <= 0 || viewportSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = (viewportSize.width * (scale - 1f)) / 2f
        val maxY = (viewportSize.height * (scale - 1f)) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY)
        )
    }

    fun shouldDismissOnVerticalDrag(dragY: Float, thresholdPx: Float): Boolean {
        return dragY >= thresholdPx
    }
}

/**
 * Single-tap Full-Screen Zoomable Lightbox Preview (`101415.jpg` & `101413.jpg`) overlaid inside
 * `Quick Sort` (`SwipeOrganizerScreen`):
 * - Smooth `220ms` `FastOutSlowInEasing` expansion over AMOLED `#000000`
 * - `1.0f..4.0f` pinch-to-zoom, bounded pan, double-tap `1.0f <-> 2.5f` zoom
 * - Single-tap toggles top-right `×` close pill and bottom-left `2026.07.03` date stamp
 * - Drag downward at `1.0f` zoom or tap `×` to return cleanly to the exact card deck slot
 * - For videos: hardware fullscreen playback with mute/unmute pill & interactive scrubber bar
 */
@OptIn(UnstableApi::class)
@Composable
fun QuickSortFullScreenPreview(
    item: ScreenshotItem,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val enterAnim = remember(item.id) { Animatable(0f) }
    var isClosing by remember(item.id) { mutableStateOf(false) }

    var zoomScale by remember(item.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(item.id) { mutableStateOf(Offset.Zero) }
    val dragDismissY = remember(item.id) { Animatable(0f) }
    var showOverlayChrome by remember(item.id) { mutableStateOf(true) }

    val dismissThresholdPx = with(density) { QuickSortLightboxMath.DISMISS_THRESHOLD_DP.dp.toPx() }

    LaunchedEffect(item.id) {
        enterAnim.snapTo(0f)
        enterAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = QuickSortLightboxMath.ENTER_DURATION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }

    val closeSmoothly: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                enterAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = QuickSortLightboxMath.EXIT_DURATION_MS,
                        easing = FastOutSlowInEasing
                    )
                )
                onDismiss()
            }
        }
    }

    BackHandler { closeSmoothly() }

    // Video player state (only instantiated when inspecting a video card)
    var isVideoMuted by remember(item.id) { mutableStateOf(false) }
    var isVideoPlaying by remember(item.id) { mutableStateOf(true) }
    var videoPositionMs by remember(item.id) { mutableLongStateOf(0L) }
    var videoDurationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }

    val videoPlayer = if (item.isVideo) {
        remember(item.id, item.uri) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(item.uri))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 1f
                playWhenReady = true
                prepare()
            }
        }
    } else null

    if (videoPlayer != null) {
        LaunchedEffect(videoPlayer, isVideoMuted) {
            videoPlayer.volume = if (isVideoMuted) 0f else 1f
        }
        LaunchedEffect(videoPlayer) {
            while (isActive) {
                videoPositionMs = videoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = videoPlayer.duration
                if (dur > 0L) videoDurationMs = dur
                isVideoPlaying = videoPlayer.isPlaying
                delay(200L)
            }
        }
        DisposableEffect(videoPlayer) {
            onDispose {
                videoPlayer.stop()
                videoPlayer.release()
            }
        }
    }

    val dragFraction = (dragDismissY.value / (dismissThresholdPx * 2.2f)).coerceIn(0f, 0.55f)
    val backdropAlpha = (enterAnim.value * (1f - dragFraction)).coerceIn(0f, 1f)
    val enterScale = lerp(0.86f, 1f, enterAnim.value)
    val frostedBg = Color(0xCC12141B)
    val frostedBorder = Color.White.copy(alpha = 0.22f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
    ) {
        val viewportSize = remember(constraints.maxWidth, constraints.maxHeight) {
            IntSize(constraints.maxWidth, constraints.maxHeight)
        }

        // Media layer supporting 1.0f..4.0f pinch-zoom, bounded pan, double-tap zoom, single-tap chrome toggle,
        // and downward swipe-to-dismiss when at 1.0f zoom.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val combinedScale = enterScale * zoomScale
                    scaleX = combinedScale
                    scaleY = combinedScale
                    translationX = panOffset.x
                    translationY = panOffset.y + dragDismissY.value
                    alpha = enterAnim.value
                }
                .pointerInput(item.id) {
                    detectTapGestures(
                        onTap = {
                            showOverlayChrome = !showOverlayChrome
                        },
                        onDoubleTap = {
                            if (item.isVideo) {
                                videoPlayer?.let { p ->
                                    if (p.isPlaying) p.pause() else p.play()
                                }
                            } else {
                                val nextScale = QuickSortLightboxMath.toggleDoubleTapScale(zoomScale)
                                zoomScale = nextScale
                                panOffset = QuickSortLightboxMath.clampPanOffset(panOffset, nextScale, viewportSize)
                            }
                        }
                    )
                }
                .pointerInput(item.id, viewportSize) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var totalVerticalAt1x = 0f
                        var passedSlop = false
                        var hadMultiTouch = false

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount > 1) {
                                hadMultiTouch = true
                            }
                            if (hadMultiTouch || zoomScale > 1.02f) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val nextScale = QuickSortLightboxMath.clampScale(zoomScale * zoomChange)
                                    val nextPan = QuickSortLightboxMath.clampPanOffset(
                                        offset = panOffset + panChange,
                                        scale = nextScale,
                                        viewportSize = viewportSize
                                    )
                                    zoomScale = nextScale
                                    panOffset = nextPan
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } else if (pressedCount == 1) {
                                val panChange = event.calculatePan()
                                if (!passedSlop && abs(panChange.y) > touchSlop * 0.35f && abs(panChange.y) >= abs(panChange.x)) {
                                    passedSlop = true
                                }
                                if (passedSlop) {
                                    totalVerticalAt1x = (totalVerticalAt1x + panChange.y).coerceAtLeast(0f)
                                    scope.launch { dragDismissY.snapTo(totalVerticalAt1x) }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!hadMultiTouch && zoomScale <= 1.02f && dragDismissY.value > 0f) {
                            if (QuickSortLightboxMath.shouldDismissOnVerticalDrag(dragDismissY.value, dismissThresholdPx)) {
                                closeSmoothly()
                            } else {
                                scope.launch { dragDismissY.animateTo(0f, spring()) }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (item.isVideo && videoPlayer != null) {
                val thumbRequest = remember(item.id) {
                    ImageRequest.Builder(context)
                        .data(MediaVideoThumbModel(id = item.id, uri = item.uri, filePath = item.filePath))
                        .size(1440)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = thumbRequest,
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                AndroidView(
                    factory = { ctx ->
                        com.example.photo.engine.player.UniversalPlayerFactory.inflateTexturePlayerView(
                            context = ctx,
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                            shutterColor = android.graphics.Color.TRANSPARENT
                        ).apply {
                            isClickable = false
                            isFocusable = false
                            player = videoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== videoPlayer) view.player = videoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val modelData: Any = remember(item.id, item.vaultFilePath, item.uri) {
                    item.vaultFilePath?.let { File(it) } ?: PersistentThumbModel(
                        id = item.id,
                        uri = item.uri,
                        filePath = item.filePath,
                        isHidden = item.isHidden,
                        vaultFilePath = item.vaultFilePath,
                        thumbnailPath = item.thumbnailPath
                    )
                }
                val request = remember(modelData) {
                    ImageRequest.Builder(context)
                        .data(modelData)
                        .size(2048)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top-Right Close (`×`) Button (`101415.jpg` / `101413.jpg`)
        AnimatedVisibility(
            visible = showOverlayChrome && !isClosing,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(frostedBg)
                    .border(1.dp, frostedBorder, CircleShape)
                    .clickable { closeSmoothly() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close Full-Screen Preview",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Bottom Chrome: Date Stamp (`2026.07.03`) + Compact Video Scrubber / Mute Bar (for Videos)
        AnimatedVisibility(
            visible = showOverlayChrome && !isClosing,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.isVideo && videoPlayer != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(frostedBg)
                            .border(1.dp, frostedBorder, RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    if (videoPlayer.isPlaying) videoPlayer.pause() else videoPlayer.play()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isVideoPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isVideoPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Text(
                            text = formatCompactDuration(videoPositionMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontFeatureSettings = "tnum"
                            )
                        )

                        val safeDuration = videoDurationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = (videoPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                val seekTarget = (fraction * safeDuration).toLong()
                                videoPositionMs = seekTarget
                                videoPlayer.seekTo(seekTarget)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color(0xFF38BDF8),
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            text = formatCompactDuration(videoDurationMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.8f),
                                fontFeatureSettings = "tnum"
                            )
                        )

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { isVideoMuted = !isVideoMuted },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isVideoMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = if (isVideoMuted) "Unmute" else "Mute",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                val stampDate = remember(item.dateAdded) {
                    SwipeOrganizerEngine.formatCardStampDate(item.dateAdded)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stampDate.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(frostedBg)
                                .border(1.dp, frostedBorder, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stampDate,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    if (!item.isVideo && zoomScale > 1.05f) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(frostedBg)
                                .border(1.dp, frostedBorder, CircleShape)
                                .clickable {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${String.format("%.1f", zoomScale)}×",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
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
