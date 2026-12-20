package com.example.photo.ui.screens.organizer

import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.organizer.SwipeDirection
import com.example.photo.engine.organizer.SwipeOrganizerEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Unified Frosted Liquid Glass card (`24.dp` radius) shared identically across **Images & Videos**:
 * - **Images**: Subtle blurred backdrop fill + crisp `ContentScale.Fit` aspect-fit preview.
 * - **Videos**: Top-left duration pill (`0:18` + mute toggle) and lightweight muted Media3 hardware
 *   preview running **strictly on the active top card only** (releasing on swipe or lifecycle pause).
 */
@Composable
fun UnifiedSwipeMediaCard(
    item: ScreenshotItem,
    stackIndex: Int,
    dealEpoch: Int,
    isUndoRestore: Boolean,
    isFullScreenPreviewActive: Boolean = false,
    dragProgressFraction: Float,
    thresholdPx: Float,
    activationPx: Float,
    programmaticSwipeRequest: Pair<Long, SwipeDirection>? = null,
    onDragDeltaChanged: (Float, Float) -> Unit,
    onDragPointerRootMoved: (Offset) -> Unit = {},
    onDragReleasedOnDockTarget: (Offset) -> Boolean = { false },
    onSwipeThresholdCrossed: () -> Unit,
    onCommitDirection: (SwipeDirection) -> Unit,
    onInfoClick: () -> Unit,
    onTapMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val scope = rememberCoroutineScope()
    val isTop = stackIndex == 0

    val deckTransform = rememberCardDeckTransform(
        itemId = item.id,
        stackIndex = stackIndex,
        dealEpoch = dealEpoch,
        isUndoRestore = isUndoRestore,
        dragProgressFraction = dragProgressFraction
    )

    val offsetX = remember(item.id) { Animatable(0f) }
    val offsetY = remember(item.id) { Animatable(0f) }
    var isCommitting by remember(item.id) { mutableStateOf(false) }
    var wasOverThreshold by remember(item.id) { mutableStateOf(false) }
    var isVideoMuted by remember(item.id) { mutableStateOf(true) }
    var forcedPreviewDirection by remember(item.id) { mutableStateOf<SwipeDirection?>(null) }
    var cardLayoutCoords by remember(item.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var lastPointerLocal by remember(item.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(programmaticSwipeRequest, isTop) {
        if (isTop && programmaticSwipeRequest != null && programmaticSwipeRequest.first == item.id && !isCommitting) {
            val dir = programmaticSwipeRequest.second
            isCommitting = true
            forcedPreviewDirection = dir
            onSwipeThresholdCrossed()
            val flyTargetX = when (dir) {
                SwipeDirection.RIGHT_KEEP -> 1450f
                SwipeDirection.LEFT_DELETE -> -1450f
                else -> 0f
            }
            val flyTargetY = when (dir) {
                SwipeDirection.UP_LIKE -> -1750f
                SwipeDirection.DOWN_MOVE_FOLDER -> 720f
                else -> 0f
            }
            onDragDeltaChanged(
                when (dir) {
                    SwipeDirection.RIGHT_KEEP -> thresholdPx
                    SwipeDirection.LEFT_DELETE -> -thresholdPx
                    else -> 0f
                },
                when (dir) {
                    SwipeDirection.UP_LIKE -> -thresholdPx
                    SwipeDirection.DOWN_MOVE_FOLDER -> thresholdPx
                    else -> 0f
                }
            )
            launch {
                offsetX.animateTo(
                    targetValue = flyTargetX,
                    animationSpec = tween(durationMillis = 220)
                )
            }
            offsetY.animateTo(
                targetValue = flyTargetY,
                animationSpec = tween(durationMillis = 220)
            )
            if (dir == SwipeDirection.DOWN_MOVE_FOLDER) {
                offsetX.snapTo(0f)
                offsetY.snapTo(0f)
                forcedPreviewDirection = null
                isCommitting = false
            }
            onCommitDirection(dir)
        }
    }

    val livePreviewDirection = when {
        !isTop -> null
        forcedPreviewDirection != null -> forcedPreviewDirection
        else -> SwipeOrganizerEngine.resolveActivePreviewDirection(offsetX.value, offsetY.value, activationPx)
    }
    val stampAlpha = when {
        !isTop -> 0f
        forcedPreviewDirection != null -> 1f
        else -> SwipeOrganizerEngine.computeGlowFraction(offsetX.value, offsetY.value, livePreviewDirection, thresholdPx)
    }

    val cardShape = RoundedCornerShape(24.dp)
    val cardBorderColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
    val cardBg = if (isDark) Color(0xFF0D0F14) else Color(0xFF16181F)
    val isDraggingDownToFolder =
        isTop && livePreviewDirection == SwipeDirection.DOWN_MOVE_FOLDER && offsetY.value > activationPx
    val downDragFraction = if (isDraggingDownToFolder) {
        ((offsetY.value - activationPx) / (thresholdPx - activationPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val effectiveScale = if (isDraggingDownToFolder) {
        (deckTransform.scale * (1f - 0.68f * downDragFraction)).coerceIn(0.30f, 1f)
    } else {
        deckTransform.scale
    }
    val effectiveAlpha = if (isDraggingDownToFolder) {
        (deckTransform.alpha * (1f - ((downDragFraction - 0.12f) / 0.25f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
    } else {
        deckTransform.alpha
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (isTop) {
                    cardLayoutCoords = coords
                }
            }
            .graphicsLayer {
                scaleX = effectiveScale
                scaleY = effectiveScale
                alpha = effectiveAlpha
                if (isTop) {
                    translationX = offsetX.value
                    translationY = offsetY.value + deckTransform.translationYDp.dp.toPx()
                    rotationZ = if (livePreviewDirection == SwipeDirection.DOWN_MOVE_FOLDER) {
                        0f
                    } else {
                        deckTransform.rotationZDeg + SwipeOrganizerEngine.computeCardRotationDegrees(offsetX.value)
                    }
                } else {
                    translationY = deckTransform.translationYDp.dp.toPx()
                    rotationZ = deckTransform.rotationZDeg
                }
            }
            .clip(cardShape)
            .background(cardBg)
            .border(1.dp, cardBorderColor, cardShape)
            .then(
                if (isTop) {
                    Modifier.pointerInput(item.id) {
                        detectDragGestures(
                            onDragStart = { startLocal ->
                                lastPointerLocal = startLocal
                            },
                            onDrag = { change, dragAmount ->
                                if (isCommitting) return@detectDragGestures
                                change.consume()
                                lastPointerLocal = change.position
                                val nextX = offsetX.value + dragAmount.x
                                val nextY = offsetY.value + dragAmount.y
                                scope.launch {
                                    offsetX.snapTo(nextX)
                                    offsetY.snapTo(nextY)
                                }
                                onDragDeltaChanged(nextX, nextY)
                                val rootPointer = cardLayoutCoords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: Offset.Zero
                                onDragPointerRootMoved(rootPointer)

                                val overNow = SwipeOrganizerEngine.resolveDragDirection(
                                    offsetX = nextX,
                                    offsetY = nextY,
                                    thresholdPx = thresholdPx
                                ) != null
                                if (overNow && !wasOverThreshold) {
                                    wasOverThreshold = true
                                    onSwipeThresholdCrossed()
                                } else if (!overNow) {
                                    wasOverThreshold = false
                                }
                            },
                            onDragEnd = {
                                if (isCommitting) return@detectDragGestures
                                val releaseRoot = cardLayoutCoords?.takeIf { it.isAttached }?.localToRoot(lastPointerLocal) ?: Offset.Zero
                                if (onDragReleasedOnDockTarget(releaseRoot)) {
                                    scope.launch {
                                        offsetX.snapTo(0f)
                                        offsetY.snapTo(0f)
                                        onDragDeltaChanged(0f, 0f)
                                    }
                                    return@detectDragGestures
                                }
                                val dir = SwipeOrganizerEngine.resolveDragDirection(
                                    offsetX = offsetX.value,
                                    offsetY = offsetY.value,
                                    thresholdPx = thresholdPx
                                )
                                if (dir == SwipeDirection.DOWN_MOVE_FOLDER) {
                                    // Lock the Bottom System Folders Dock open and settle card back cleanly
                                    scope.launch {
                                        launch { offsetX.animateTo(0f, spring()) }
                                        offsetY.animateTo(0f, spring())
                                        onDragDeltaChanged(0f, 0f)
                                    }
                                    onCommitDirection(SwipeDirection.DOWN_MOVE_FOLDER)
                                } else if (dir != null) {
                                    isCommitting = true
                                    scope.launch {
                                        val flyTargetX = when (dir) {
                                            SwipeDirection.RIGHT_KEEP -> 1450f
                                            SwipeDirection.LEFT_DELETE -> -1450f
                                            else -> offsetX.value * 1.4f
                                        }
                                        val flyTargetY = when (dir) {
                                            SwipeDirection.UP_LIKE -> -1750f
                                            else -> offsetY.value * 1.4f
                                        }
                                        launch {
                                            offsetX.animateTo(
                                                targetValue = flyTargetX,
                                                animationSpec = tween(durationMillis = 190)
                                            )
                                        }
                                        offsetY.animateTo(
                                            targetValue = flyTargetY,
                                            animationSpec = tween(durationMillis = 190)
                                        )
                                        onCommitDirection(dir)
                                    }
                                } else {
                                    scope.launch {
                                        launch {
                                            offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                        offsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                        onDragDeltaChanged(0f, 0f)
                                    }
                                }
                            },
                            onDragCancel = {
                                if (isCommitting) return@detectDragGestures
                                scope.launch {
                                    launch { offsetX.animateTo(0f, spring()) }
                                    offsetY.animateTo(0f, spring())
                                    onDragDeltaChanged(0f, 0f)
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val thumbModel: Any = remember(item.id, item.isVideo, item.vaultFilePath, item.uri) {
            if (item.isVideo) {
                MediaVideoThumbModel(
                    id = item.id,
                    uri = item.uri,
                    filePath = item.filePath
                )
            } else {
                item.vaultFilePath?.let { File(it) } ?: PersistentThumbModel(
                    id = item.id,
                    uri = item.uri,
                    filePath = item.filePath,
                    isHidden = item.isHidden,
                    vaultFilePath = item.vaultFilePath,
                    thumbnailPath = item.thumbnailPath
                )
            }
        }

        val backdropRequest = remember(thumbModel) {
            ImageRequest.Builder(context)
                .data(thumbModel)
                .size(320)
                .crossfade(false)
                .build()
        }
        val mainRequest = remember(thumbModel, isTop) {
            ImageRequest.Builder(context)
                .data(thumbModel)
                .size(if (isTop) 1440 else 860)
                .crossfade(false)
                .build()
        }

        // Subtle blurred ambient backdrop fill so non-standard aspect ratios fill the glass card smoothly
        AsyncImage(
            model = backdropRequest,
            imageLoader = AppImageLoader.get(context),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(26.dp) else Modifier)
                .alpha(0.36f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
        )

        // Sharp aspect-fit image / video thumbnail underneath live video surface
        AsyncImage(
            model = mainRequest,
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isTop) {
                        Modifier.pointerInput(item.id) {
                            detectTapGestures(
                                onTap = {
                                    if (!isCommitting) {
                                        onTapMedia()
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        )

        // Lightweight muted hardware video preview STRICTLY on the active top card only
        if (item.isVideo && isTop && !isCommitting && !isFullScreenPreviewActive) {
            SwipeTopCardVideoPreview(
                videoUri = item.uri,
                isMuted = isVideoMuted,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id) {
                        detectTapGestures(
                            onTap = {
                                if (!isCommitting) {
                                    onTapMedia()
                                }
                            }
                        )
                    }
            )
        }

        // Video top-left duration badge (`0:18`) + mute speaker toggle
        if (item.isVideo) {
            val durationLabel = remember(item.durationMs) { formatCompactDuration(item.durationMs) }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(enabled = isTop) { isVideoMuted = !isVideoMuted }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isTop) {
                        if (isVideoMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp
                    } else {
                        Icons.Outlined.PlayCircleOutline
                    },
                    contentDescription = if (isVideoMuted) "Unmute video preview" else "Mute video preview",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        // Bottom Scrim for legible date stamp & Info icon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                    )
                )
        )

        // Bottom-Left Date Stamp (`2026.07.03`) & Bottom-Right Info Button (`ⓘ`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val stampDate = remember(item.dateAdded) {
                SwipeOrganizerEngine.formatCardStampDate(item.dateAdded)
            }
            if (stampDate.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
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
                Spacer(modifier = Modifier.width(1.dp))
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .clickable(enabled = isTop) { onInfoClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Media Info",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 4-Directional Frosted Liquid Glass Stamp Overlays (`103450.jpg`, `103451.jpg`, `103452.jpg`)
        if (isTop && livePreviewDirection != null && stampAlpha > 0.04f) {
            val stampScale = 0.75f + 0.30f * stampAlpha.coerceIn(0f, 1f)
            when (livePreviewDirection) {
                SwipeDirection.LEFT_DELETE -> {
                    SwipeDirectionStampBadge(
                        text = "DELETE",
                        icon = Icons.Rounded.DeleteOutline,
                        tintColor = Color(0xFFEF4444),
                        rotationDeg = 8f,
                        alpha = stampAlpha,
                        scale = stampScale,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 28.dp, end = 24.dp)
                    )
                }
                SwipeDirection.UP_LIKE -> {
                    SwipeDirectionStampBadge(
                        text = "LIKE",
                        icon = Icons.Rounded.Favorite,
                        tintColor = Color(0xFFFF3B6B),
                        rotationDeg = 0f,
                        alpha = stampAlpha,
                        scale = stampScale,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 104.dp)
                    )
                }
                SwipeDirection.RIGHT_KEEP -> {
                    SwipeDirectionStampBadge(
                        text = "KEEP",
                        icon = Icons.Rounded.CheckCircle,
                        tintColor = Color(0xFF10B981),
                        rotationDeg = -8f,
                        alpha = stampAlpha,
                        scale = stampScale,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 28.dp, start = 24.dp)
                    )
                }
                SwipeDirection.DOWN_MOVE_FOLDER -> {
                    SwipeDirectionStampBadge(
                        text = "MOVE TO FOLDER",
                        icon = Icons.Rounded.DriveFileMove,
                        tintColor = Color(0xFF38BDF8),
                        rotationDeg = 0f,
                        alpha = stampAlpha,
                        scale = stampScale,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 28.dp)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SwipeTopCardVideoPreview(
    videoUri: Uri,
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleActive by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleActive = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!isLifecycleActive) return

    var hasFirstFrame by remember(videoUri) { mutableStateOf(false) }
    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (isMuted) 0f else 1f
            playWhenReady = true
            prepare()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasFirstFrame = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            com.example.photo.engine.player.UniversalPlayerFactory.inflateTexturePlayerView(
                context = ctx,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                shutterColor = android.graphics.Color.TRANSPARENT
            ).apply {
                isClickable = false
                isFocusable = false
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
        modifier = modifier.alpha(if (hasFirstFrame) 1f else 0f)
    )
}

@Composable
private fun SwipeDirectionStampBadge(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tintColor: Color,
    rotationDeg: Float,
    alpha: Float,
    scale: Float = 1f,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
                this.scaleX = scale
                this.scaleY = scale
                rotationZ = rotationDeg
            }
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xD914161D))
            .border(2.dp, tintColor.copy(alpha = 0.92f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                color = tintColor,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
        )
    }
}

internal fun formatCompactDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
