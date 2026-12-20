package com.example.photo.ui.components

import android.graphics.RectF
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

object BeforeAfterSplitMath {
    const val MIN_SPLIT = 0.02f
    const val MAX_SPLIT = 0.98f
    const val CENTER_SPLIT = 0.50f
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 5f
    const val SYNC_MAX_DRIFT_MS = 32L

    fun clampSplitFraction(value: Float): Float = value.coerceIn(MIN_SPLIT, MAX_SPLIT)

    fun clampZoomScale(value: Float): Float = value.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun clampPanOffset(
        offset: Offset,
        zoomScale: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Offset {
        if (zoomScale <= 1.005f) return Offset.Zero
        val maxPanX = ((zoomScale - 1f) * viewportWidth * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((zoomScale - 1f) * viewportHeight * 0.5f).coerceAtLeast(0f)
        return Offset(
            x = offset.x.coerceIn(-maxPanX, maxPanX),
            y = offset.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * When zoomed in (`> 1.05x`), 1-finger touches near the vertical divider scrub `< | >`,
     * while touches away from the divider pan both synchronized layers smoothly.
     */
    fun shouldDragDivider(
        touchX: Float,
        dividerX: Float,
        hitSlopPx: Float,
        zoomScale: Float
    ): Boolean = zoomScale <= 1.05f || abs(touchX - dividerX) <= hitSlopPx

    fun didCrossHapticMilestone(previous: Float, current: Float): Boolean {
        val crossedCenter = (previous < CENTER_SPLIT && current >= CENTER_SPLIT) ||
            (previous > CENTER_SPLIT && current <= CENTER_SPLIT)
        val hitEdge = (current <= MIN_SPLIT + 0.002f && previous > MIN_SPLIT + 0.002f) ||
            (current >= MAX_SPLIT - 0.002f && previous < MAX_SPLIT - 0.002f)
        return crossedCenter || hitEdge
    }
}

/**
 * Animated & Interactive **Before / After Split-Curtain Slider** (`BeforeAfterSplitReveal`):
 * - While [isProcessing] is `true`: renders [WatermarkEraseAnimationOverlay] with live progressive
 *   stroke-mask erase reveal + left-to-right progress curtain synced to [processingProgress].
 * - Upon completion (`isProcessing == false`): crossfades smoothly (`260ms`) into a centered `50%`
 *   crisp white vertical divider with a Frosted Liquid Glass `< | >` draggable handle, auto-fading
 *   `After` / `Before` pills, center/edge haptic feedback, and optional synchronized 2-finger
 *   pinch-to-zoom & pan (`double-tap` to reset) across both clipped layers.
 */
@Composable
fun BeforeAfterSplitReveal(
    isProcessing: Boolean,
    processingProgress: Float,
    statusLabel: String,
    watermarkBounds: RectF,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    thermalHint: String? = null,
    enableHorizontalDrag: Boolean = true,
    enablePinchZoom: Boolean = true,
    forceShowBefore: Boolean = false,
    resetSplitKey: Any? = Unit,
    beforeContent: @Composable BoxScope.() -> Unit,
    afterContent: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dividerHitSlopPx = with(density) { 44.dp.toPx() }

    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1f) }
    var splitFraction by remember(resetSplitKey) { mutableFloatStateOf(BeforeAfterSplitMath.CENTER_SPLIT) }
    var zoomScale by remember(resetSplitKey) { mutableFloatStateOf(1f) }
    var panOffset by remember(resetSplitKey) { mutableStateOf(Offset.Zero) }
    var wasProcessing by remember { mutableStateOf(isProcessing) }

    LaunchedEffect(isProcessing) {
        if (wasProcessing && !isProcessing) {
            splitFraction = BeforeAfterSplitMath.CENTER_SPLIT
            zoomScale = 1f
            panOffset = Offset.Zero
        }
        wasProcessing = isProcessing
    }

    val animatedSplit by animateFloatAsState(
        targetValue = if (forceShowBefore) 0f else splitFraction,
        animationSpec = tween(durationMillis = if (forceShowBefore) 120 else 0),
        label = "splitFraction"
    )

    val transformModifier = Modifier.graphicsLayer {
        scaleX = zoomScale
        scaleY = zoomScale
        translationX = panOffset.x
        translationY = panOffset.y
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                canvasWidthPx = sz.width.coerceAtLeast(1).toFloat()
                canvasHeightPx = sz.height.coerceAtLeast(1).toFloat()
            }
            .then(
                if (!isProcessing && enablePinchZoom && !forceShowBefore) {
                    Modifier.pointerInput(resetSplitKey) {
                        detectTapGestures(
                            onDoubleTap = {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (!isProcessing && (enableHorizontalDrag || enablePinchZoom) && !forceShowBefore) {
                    Modifier.pointerInput(enableHorizontalDrag, enablePinchZoom, resetSplitKey) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var dragDividerActive = enableHorizontalDrag && BeforeAfterSplitMath.shouldDragDivider(
                                touchX = down.position.x,
                                dividerX = canvasWidthPx * splitFraction,
                                hitSlopPx = dividerHitSlopPx,
                                zoomScale = zoomScale
                            )
                            var isMultiTouch = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2 && enablePinchZoom) {
                                    isMultiTouch = true
                                    dragDividerActive = false
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val newZoom = BeforeAfterSplitMath.clampZoomScale(zoomScale * zoomChange)
                                    zoomScale = newZoom
                                    panOffset = BeforeAfterSplitMath.clampPanOffset(
                                        offset = panOffset + panChange,
                                        zoomScale = newZoom,
                                        viewportWidth = canvasWidthPx,
                                        viewportHeight = canvasHeightPx
                                    )
                                    event.changes.forEach { it.consume() }
                                } else if (pressedCount == 1 && !isMultiTouch) {
                                    val c = event.changes.firstOrNull() ?: continue
                                    val delta = c.position - c.previousPosition
                                    if (delta != Offset.Zero) {
                                        if (dragDividerActive && enableHorizontalDrag) {
                                            val prev = splitFraction
                                            val next = BeforeAfterSplitMath.clampSplitFraction(
                                                prev + delta.x / canvasWidthPx
                                            )
                                            if (BeforeAfterSplitMath.didCrossHapticMilestone(prev, next)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            splitFraction = next
                                            c.consume()
                                        } else if (enablePinchZoom && zoomScale > 1.05f) {
                                            panOffset = BeforeAfterSplitMath.clampPanOffset(
                                                offset = panOffset + delta,
                                                zoomScale = zoomScale,
                                                viewportWidth = canvasWidthPx,
                                                viewportHeight = canvasHeightPx
                                            )
                                            c.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        // Right layer: Original Before (with watermark), synchronized zoom/pan
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(transformModifier),
            content = beforeContent
        )

        // Left / progressively revealed layer: Cleaned After, identically zoomed/panned inside clip
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isProcessing) {
                        Modifier.clipProgressiveEraseReveal(
                            watermarkBounds = watermarkBounds,
                            progress = processingProgress
                        )
                    } else {
                        Modifier.drawWithContent {
                            clipRect(right = size.width * animatedSplit.coerceIn(0f, 1f)) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(transformModifier),
                content = afterContent
            )
        }

        // Phase 1: Live Animated Erasing Brush & Curtain Sweep (`isProcessing == true`)
        AnimatedVisibility(
            visible = isProcessing,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(WatermarkEraseAnimationDefaults.CROSSFADE_SETTLE_MS)),
            modifier = Modifier.fillMaxSize()
        ) {
            WatermarkEraseAnimationOverlay(
                watermarkBounds = watermarkBounds,
                progress = processingProgress,
                statusLabel = statusLabel,
                thermalHint = thermalHint,
                accentColor = accentColor,
                isDark = isDark
            )
        }

        // Phase 2: Interactive `< | >` Split-Curtain Divider + After / Before Pills (`isProcessing == false`)
        AnimatedVisibility(
            visible = !isProcessing && enableHorizontalDrag && !forceShowBefore,
            enter = fadeIn(tween(WatermarkEraseAnimationDefaults.CROSSFADE_SETTLE_MS)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val dividerX = canvasWidthPx * animatedSplit
                val afterAlpha by animateFloatAsState(
                    targetValue = if (animatedSplit > 0.14f) 1f else 0f,
                    animationSpec = tween(160),
                    label = "afterLabelAlpha"
                )
                val beforeAlpha by animateFloatAsState(
                    targetValue = if (animatedSplit < 0.86f) 1f else 0f,
                    animationSpec = tween(160),
                    label = "beforeLabelAlpha"
                )

                // Minimal Frosted Liquid Glass `After` (left side) & `Before` (right side) pills
                SplitSideLabelPill(
                    text = if (zoomScale > 1.05f) "After • ${"%.1f".format(zoomScale)}x" else "After",
                    isDark = isDark,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .alpha(afterAlpha)
                )
                SplitSideLabelPill(
                    text = "Before",
                    isDark = isDark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .alpha(beforeAlpha)
                )

                // Crisp 2.dp pure white vertical line with soft dark shadow backing
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * animatedSplit
                    drawLine(
                        color = Color(0x55000000),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 4.5.dp.toPx()
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Centered Frosted Liquid Glass `< | >` Handle
                val handleSizePx = with(density) { 36.dp.toPx() }
                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color(0xB811141D) else Color(0xE0FFFFFF),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.92f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset {
                            IntOffset(
                                x = (dividerX - handleSizePx * 0.5f).roundToInt(),
                                y = 0
                            )
                        }
                        .size(36.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val iconTint = if (isDark) Color.White else Color(0xFF0F172A)
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Drag left",
                            tint = iconTint,
                            modifier = Modifier.size(13.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .height(12.dp)
                                .background(iconTint.copy(alpha = 0.85f))
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Drag right",
                            tint = iconTint,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitSideLabelPill(
    text: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (isDark) Color(0x990D1017) else Color(0xCCFFFFFF),
        border = BorderStroke(1.dp, if (isDark) Color(0x33FFFFFF) else Color(0x1F000000)),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = if (isDark) Color.White else Color(0xFF0F172A),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Dual-layer **Synchronized Looping Video Split Preview** backed by GPU-composited [TextureView]s
 * (instead of `SurfaceView`, so Compose `clipRect` cleanly slices the live video layers at `< | >`!).
 * Drives `cleanedUri` (`After`) and `originalUri` (`Before`) off a single synchronized playback
 * clock (`<= 32ms` drift tolerance) with looping playback, Play/Pause toggle, and synchronized
 * pinch-to-zoom inspection.
 */
@OptIn(UnstableApi::class)
@Composable
fun SynchronizedSplitVideoPreview(
    originalUri: Uri,
    cleanedUri: Uri,
    watermarkBounds: RectF,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    enableHorizontalDrag: Boolean = true
) {
    val context = LocalContext.current
    var isPlaying by remember(originalUri, cleanedUri) { mutableStateOf(true) }
    var videoAspect by remember(originalUri, cleanedUri) { mutableFloatStateOf(16f / 9f) }

    val beforePlayer = remember(originalUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(originalUri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    val afterPlayer = remember(cleanedUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(cleanedUri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(beforePlayer, afterPlayer) {
        val sizeListener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height.toFloat())
                        .coerceIn(0.45f, 2.2f)
                }
            }
        }
        afterPlayer.addListener(sizeListener)
        onDispose {
            afterPlayer.removeListener(sizeListener)
            runCatching { beforePlayer.setVideoTextureView(null) }
            runCatching { afterPlayer.setVideoTextureView(null) }
            runCatching { beforePlayer.release() }
            runCatching { afterPlayer.release() }
        }
    }

    // Single synchronized master playback clock (`<= 32ms` drift tolerance)
    LaunchedEffect(beforePlayer, afterPlayer, isPlaying) {
        beforePlayer.playWhenReady = isPlaying
        afterPlayer.playWhenReady = isPlaying
        while (true) {
            delay(100L)
            val masterPos = afterPlayer.currentPosition
            val drift = abs(beforePlayer.currentPosition - masterPos)
            if (drift > BeforeAfterSplitMath.SYNC_MAX_DRIFT_MS) {
                beforePlayer.seekTo(masterPos)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize()
    ) {
        BeforeAfterSplitReveal(
            isProcessing = false,
            processingProgress = 1f,
            statusLabel = "",
            watermarkBounds = watermarkBounds,
            accentColor = accentColor,
            isDark = isDark,
            enableHorizontalDrag = enableHorizontalDrag,
            enablePinchZoom = true,
            resetSplitKey = cleanedUri,
            modifier = Modifier
                .aspectRatio(videoAspect)
                .fillMaxSize(),
            beforeContent = {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            beforePlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv -> beforePlayer.setVideoTextureView(tv) },
                    onRelease = { tv -> beforePlayer.clearVideoTextureView(tv) },
                    modifier = Modifier.fillMaxSize()
                )
            },
            afterContent = {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            afterPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv -> afterPlayer.setVideoTextureView(tv) },
                    onRelease = { tv -> afterPlayer.clearVideoTextureView(tv) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        )

        // Subtle Play/Pause toggle chip at bottom-left for inspecting live video motion
        Surface(
            onClick = { isPlaying = !isPlaying },
            shape = CircleShape,
            color = if (isDark) Color(0xAA0D1017) else Color(0xCCFFFFFF),
            border = BorderStroke(1.dp, if (isDark) Color(0x33FFFFFF) else Color(0x20000000)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                    tint = if (isDark) Color.White else Color(0xFF0F172A),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isPlaying) "Live Split" else "Paused",
                    color = if (isDark) Color.White else Color(0xFF0F172A),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
