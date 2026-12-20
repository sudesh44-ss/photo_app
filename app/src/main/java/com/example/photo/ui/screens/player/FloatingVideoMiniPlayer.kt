package com.example.photo.ui.screens.player

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.photo.R
import com.example.photo.engine.player.YtOriginRoutePolicy
import com.example.photo.engine.player.YtVideoPlaybackController
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Persistent Draggable Frosted Liquid Glass Mini-Player (`168.dp × 96.dp`, `RoundedCornerShape(14.dp)` — `102302.jpg`):
 * - Stays continuously active across forward & lateral navigation (`Home`, `Albums`, `Places`, `Search`, `Settings`).
 * - Draggable to any of the 4 screen corners with smooth spring snapping.
 * - Overlaid circular `Play / Pause` & `✕ Close` controls + tap-to-expand back to `YtStyleVideoWatchSheet`.
 * - Dismisses via explicit `✕` Close, paused swipe-away, or navigating back onto the exact origin route.
 */
@OptIn(UnstableApi::class)
@Composable
fun FloatingVideoMiniPlayer(
    controller: YtVideoPlaybackController,
    modifier: Modifier = Modifier
) {
    val activeVideo = controller.currentVideo ?: return
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cardWidthDp = 168.dp
    val cardHeightDp = 96.dp
    val cardWidthPx = with(density) { cardWidthDp.toPx() }
    val cardHeightPx = with(density) { cardHeightDp.toPx() }
    val marginHPx = with(density) { 14.dp.toPx() }
    val statusTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() + 12.dp.toPx() }
    val navBottomPx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() + 92.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(cardWidthPx + marginHPx * 2f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(cardHeightPx + statusTopPx + navBottomPx)

        val initialTarget = remember(controller.miniCorner, containerW, containerH, statusTopPx, navBottomPx) {
            YtOriginRoutePolicy.cornerOffsetPx(
                corner = controller.miniCorner,
                containerWidthPx = containerW,
                containerHeightPx = containerH,
                cardWidthPx = cardWidthPx,
                cardHeightPx = cardHeightPx,
                marginHorizontalPx = marginHPx,
                marginTopPx = statusTopPx,
                marginBottomPx = navBottomPx
            )
        }

        val offsetX = remember { Animatable(initialTarget.first) }
        val offsetY = remember { Animatable(initialTarget.second) }
        var isDragging by remember { mutableStateOf(false) }
        var dragDeltaX by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(controller.miniCorner, containerW, containerH, statusTopPx, navBottomPx) {
            if (!isDragging) {
                offsetX.snapTo(initialTarget.first)
                offsetY.snapTo(initialTarget.second)
            }
        }

        val player = remember(controller) { controller.getOrCreatePlayer() }
        val cardShape = RoundedCornerShape(14.dp)
        val borderColor = if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.16f)

        Surface(
            shape = cardShape,
            color = if (colors.isDark) Color(0xFF101014) else Color(0xFF16181F),
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 14.dp,
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .width(cardWidthDp)
                .height(cardHeightDp)
                .pointerInput(activeVideo.id, containerW, containerH) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragDeltaX = 0f
                        },
                        onDragCancel = {
                            isDragging = false
                            scope.launch {
                                val target = YtOriginRoutePolicy.cornerOffsetPx(
                                    corner = controller.miniCorner,
                                    containerWidthPx = containerW,
                                    containerHeightPx = containerH,
                                    cardWidthPx = cardWidthPx,
                                    cardHeightPx = cardHeightPx,
                                    marginHorizontalPx = marginHPx,
                                    marginTopPx = statusTopPx,
                                    marginBottomPx = navBottomPx
                                )
                                launch { offsetX.animateTo(target.first, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }
                                launch { offsetY.animateTo(target.second, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            // Paused swipe-away dismissal when flung far horizontally off-edge
                            if (!controller.isPlaying && abs(dragDeltaX) > cardWidthPx * 0.72f) {
                                controller.closeAndRelease()
                                return@detectDragGestures
                            }
                            val centerX = offsetX.value + cardWidthPx * 0.5f
                            val centerY = offsetY.value + cardHeightPx * 0.5f
                            val nearest = YtOriginRoutePolicy.snapToNearestCorner(
                                centerX = centerX,
                                centerY = centerY,
                                containerWidthPx = containerW,
                                containerHeightPx = containerH
                            )
                            controller.updateCorner(nearest)
                            val target = YtOriginRoutePolicy.cornerOffsetPx(
                                corner = nearest,
                                containerWidthPx = containerW,
                                containerHeightPx = containerH,
                                cardWidthPx = cardWidthPx,
                                cardHeightPx = cardHeightPx,
                                marginHorizontalPx = marginHPx,
                                marginTopPx = statusTopPx,
                                marginBottomPx = navBottomPx
                            )
                            scope.launch {
                                launch { offsetX.animateTo(target.first, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }
                                launch { offsetY.animateTo(target.second, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragDeltaX += dragAmount.x
                            val maxX = (containerW - cardWidthPx - marginHPx).coerceAtLeast(marginHPx)
                            val maxY = (containerH - cardHeightPx - navBottomPx).coerceAtLeast(statusTopPx)
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(marginHPx * 0.25f, maxX + marginHPx * 0.5f))
                                offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(statusTopPx, maxY))
                            }
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .clickable { controller.expandFromMiniWindow() }
            ) {
                var miniPlayerView by remember { mutableStateOf<PlayerView?>(null) }
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_glimpse_player, null) as PlayerView).apply {
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            useController = false
                            this.player = player
                            miniPlayerView = this
                        }
                    },
                    update = { pv ->
                        if (pv.player !== player) {
                            pv.player = player
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                DisposableEffect(Unit) {
                    onDispose {
                        miniPlayerView?.player = null
                        miniPlayerView = null
                    }
                }

                // Subtle top scrim for legible controls (`102302.jpg`)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                            )
                        )
                )

                // Overlaid circular Play / Pause & Close `✕` buttons
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(width = 168.dp, height = 36.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniControlCircleButton(
                        icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (controller.isPlaying) "Pause" else "Play",
                        onClick = { controller.togglePlayPause() },
                        modifier = Modifier.offset(x = 6.dp, y = 4.dp)
                    )
                    MiniControlCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close mini-player",
                        onClick = { controller.closeAndRelease() },
                        modifier = Modifier.offset(x = (-6).dp, y = 4.dp)
                    )
                }

                // Bottom thin progress track
                val dur = controller.durationMs.coerceAtLeast(activeVideo.durationMs)
                if (dur > 0L) {
                    val frac = (controller.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .height(2.5.dp)
                                .background(Color(0xFFFF4D8D))
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiniControlCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.60f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = modifier
            .size(26.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
