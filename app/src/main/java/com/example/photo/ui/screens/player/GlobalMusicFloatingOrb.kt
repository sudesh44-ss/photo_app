package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.player.YtVideoPlaybackController
import com.example.photo.engine.player.YtWatchMode
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class OrbDockSide {
    LEFT,
    RIGHT
}

data class OrbEdgeSnapResult(
    val targetX: Float,
    val targetY: Float,
    val dockSide: OrbDockSide
)

/**
 * Pure, unit-testable visibility, edge-snap, bottom-navigation collision clamping,
 * idle-tuck, and drag-to-dismiss geometry rules for [GlobalMusicFloatingOrb] (`102353.jpg`).
 */
object GlobalMusicOrbPolicy {
    const val ORB_SIZE_DP = 46f
    const val EDGE_PADDING_DP = 6f
    const val IDLE_TUCK_SHIFT_DP = 14f
    const val IDLE_TUCK_DELAY_MS = 4000L
    const val IDLE_ALPHA = 0.80f
    const val TOP_SAFE_OFFSET_DP = 64f
    const val BOTTOM_SAFE_OFFSET_DP = 156f
    const val DEFAULT_INITIAL_Y_FRACTION = 0.58f
    const val DISMISS_ZONE_RADIUS_DP = 56f
    const val LONG_PRESS_GRAB_SCALE = 1.18f
    const val SNAP_DAMPING_RATIO = 0.75f
    const val SNAP_STIFFNESS = 400f

    /**
     * Strictly visible ONLY during active music or video Music Mode playback.
     * Completely hidden when idle, paused outside Music Mode, or dismissed.
     */
    fun shouldShowOrb(
        mode: YtWatchMode,
        isMusicModeActive: Boolean,
        hasActiveTrack: Boolean
    ): Boolean = mode == YtWatchMode.MUSIC_ORB && isMusicModeActive && hasActiveTrack

    fun clampVerticalY(
        yPx: Float,
        containerHeightPx: Float,
        orbSizePx: Float,
        topSafePx: Float,
        bottomSafePx: Float
    ): Float {
        val minY = topSafePx.coerceAtLeast(0f)
        val maxY = (containerHeightPx - orbSizePx - bottomSafePx).coerceAtLeast(minY)
        return yPx.coerceIn(minY, maxY)
    }

    fun snapHorizontalEdge(
        currentX: Float,
        currentY: Float,
        containerWidthPx: Float,
        containerHeightPx: Float,
        orbSizePx: Float,
        edgePaddingPx: Float,
        topSafePx: Float,
        bottomSafePx: Float
    ): OrbEdgeSnapResult {
        val centerX = currentX + orbSizePx * 0.5f
        val dockSide = if (centerX < containerWidthPx * 0.5f) OrbDockSide.LEFT else OrbDockSide.RIGHT
        val targetX = when (dockSide) {
            OrbDockSide.LEFT -> edgePaddingPx
            OrbDockSide.RIGHT -> (containerWidthPx - orbSizePx - edgePaddingPx).coerceAtLeast(edgePaddingPx)
        }
        val targetY = clampVerticalY(
            yPx = currentY,
            containerHeightPx = containerHeightPx,
            orbSizePx = orbSizePx,
            topSafePx = topSafePx,
            bottomSafePx = bottomSafePx
        )
        return OrbEdgeSnapResult(
            targetX = targetX,
            targetY = targetY,
            dockSide = dockSide
        )
    }

    fun idleTuckedOffsetX(
        baseEdgeX: Float,
        dockSide: OrbDockSide,
        tuckShiftPx: Float,
        isIdle: Boolean
    ): Float {
        if (!isIdle) return baseEdgeX
        return when (dockSide) {
            OrbDockSide.LEFT -> baseEdgeX - tuckShiftPx
            OrbDockSide.RIGHT -> baseEdgeX + tuckShiftPx
        }
    }

    fun isInDismissZone(
        orbCenterXPx: Float,
        orbCenterYPx: Float,
        containerWidthPx: Float,
        containerHeightPx: Float,
        dismissCenterBottomOffsetPx: Float,
        dismissRadiusPx: Float
    ): Boolean {
        val targetCenterX = containerWidthPx * 0.5f
        val targetCenterY = (containerHeightPx - dismissCenterBottomOffsetPx).coerceAtLeast(0f)
        return hypot(orbCenterXPx - targetCenterX, orbCenterYPx - targetCenterY) <= dismissRadiusPx
    }
}

/**
 * Global Draggable & Edge-Snapping Frosted Glass Music Floating Orb (`46.dp`, `102353.jpg`):
 * - Strictly invisible unless `YtWatchMode.MUSIC_ORB` + active track.
 * - Snaps magnetically (`spring(0.72f, 380f)`) to nearest horizontal edge (`Left` or `Right`, `6.dp` padding)
 *   and avoids the bottom Frosted Glass navigation pill, Cloud button, and `+` FAB.
 * - After 4 seconds of inactivity, tucks subtly (`14.dp` toward the screen edge, `0.80f` alpha).
 * - Single-Tap opens compact inline `MusicOrbPopover` beside the orb.
 * - Double-Tap toggles Play / Pause with crisp haptic pulse.
 * - Dragging over the bottom-center `✕ Stop` Frosted Glass zone stops audio and closes cleanly.
 */
@Composable
fun GlobalMusicFloatingOrb(
    controller: YtVideoPlaybackController,
    modifier: Modifier = Modifier
) {
    val activeTrack = controller.currentVideo
    if (!GlobalMusicOrbPolicy.shouldShowOrb(controller.mode, controller.isMusicModeActive, activeTrack != null) ||
        activeTrack == null
    ) {
        return
    }

    val context = LocalContext.current
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val orbSizeDp = GlobalMusicOrbPolicy.ORB_SIZE_DP.dp
    val orbSizePx = with(density) { orbSizeDp.toPx() }
    val edgePadPx = with(density) { GlobalMusicOrbPolicy.EDGE_PADDING_DP.dp.toPx() }
    val tuckShiftPx = with(density) { GlobalMusicOrbPolicy.IDLE_TUCK_SHIFT_DP.dp.toPx() }
    val topSafePx = with(density) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() +
            GlobalMusicOrbPolicy.TOP_SAFE_OFFSET_DP.dp.toPx()
    }
    val bottomNavInsetPx = with(density) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
    }
    val bottomSafePx = bottomNavInsetPx + with(density) { GlobalMusicOrbPolicy.BOTTOM_SAFE_OFFSET_DP.dp.toPx() }
    val dismissCenterBottomOffsetPx = bottomNavInsetPx + with(density) { 46.dp.toPx() }
    val dismissRadiusPx = with(density) { GlobalMusicOrbPolicy.DISMISS_ZONE_RADIUS_DP.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(orbSizePx + edgePadPx * 2f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(orbSizePx + topSafePx + bottomSafePx)

        val defaultRightX = (containerW - orbSizePx - edgePadPx).coerceAtLeast(edgePadPx)
        val defaultY = GlobalMusicOrbPolicy.clampVerticalY(
            yPx = containerH * GlobalMusicOrbPolicy.DEFAULT_INITIAL_Y_FRACTION,
            containerHeightPx = containerH,
            orbSizePx = orbSizePx,
            topSafePx = topSafePx,
            bottomSafePx = bottomSafePx
        )

        var dockSide by remember { mutableStateOf(OrbDockSide.RIGHT) }
        var isDragging by remember { mutableStateOf(false) }
        var isPopoverExpanded by remember { mutableStateOf(false) }
        var isHoveringDismiss by remember { mutableStateOf(false) }
        var isIdleTucked by remember { mutableStateOf(false) }
        var interactionVersion by remember { mutableLongStateOf(0L) }

        val offsetX = remember { Animatable(defaultRightX) }
        val offsetY = remember { Animatable(defaultY) }
        var initializedForW by remember { mutableStateOf(0f) }

        LaunchedEffect(containerW, containerH) {
            if (initializedForW == 0f || initializedForW != containerW) {
                initializedForW = containerW
                val snapped = GlobalMusicOrbPolicy.snapHorizontalEdge(
                    currentX = if (dockSide == OrbDockSide.LEFT) edgePadPx else defaultRightX,
                    currentY = offsetY.value,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH,
                    orbSizePx = orbSizePx,
                    edgePaddingPx = edgePadPx,
                    topSafePx = topSafePx,
                    bottomSafePx = bottomSafePx
                )
                dockSide = snapped.dockSide
                offsetX.snapTo(snapped.targetX)
                offsetY.snapTo(snapped.targetY)
            }
        }

        // Auto-tuck slightly toward docked edge after 4 seconds of inactivity
        LaunchedEffect(interactionVersion, isDragging, isPopoverExpanded, controller.isPlaying) {
            isIdleTucked = false
            if (!isDragging && !isPopoverExpanded) {
                delay(GlobalMusicOrbPolicy.IDLE_TUCK_DELAY_MS)
                isIdleTucked = true
            }
        }

        val animatedAlpha by animateFloatAsState(
            targetValue = if (isIdleTucked && !isDragging && !isPopoverExpanded) {
                GlobalMusicOrbPolicy.IDLE_ALPHA
            } else {
                1.0f
            },
            animationSpec = tween(260),
            label = "musicOrbAlpha"
        )
        val animatedTuckDeltaPx by animateFloatAsState(
            targetValue = if (isIdleTucked && !isDragging && !isPopoverExpanded) {
                when (dockSide) {
                    OrbDockSide.LEFT -> -tuckShiftPx
                    OrbDockSide.RIGHT -> tuckShiftPx
                }
            } else {
                0f
            },
            animationSpec = tween(280, easing = FastOutSlowInEasing),
            label = "musicOrbTuck"
        )

        // Tap-outside backdrop while popover is open
        if (isPopoverExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        isPopoverExpanded = false
                        interactionVersion++
                    }
            )
        }

        // Bottom-center Drag-to-Stop target (appears only while dragging)
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(150)) + scaleIn(tween(170), initialScale = 0.85f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 26.dp)
        ) {
            val stopBg = when {
                isHoveringDismiss -> Color(0xFFEF4444)
                colors.isDark -> Color(0xE6181920)
                else -> Color(0xF2FFFFFF)
            }
            val stopContentTint = when {
                isHoveringDismiss -> Color.White
                colors.isDark -> Color.White
                else -> Color(0xFF14161A)
            }
            Surface(
                shape = CircleShape,
                color = stopBg,
                shadowElevation = 10.dp,
                modifier = Modifier.border(
                    1.dp,
                    if (isHoveringDismiss) Color(0xFFFFA5A5) else colors.border,
                    CircleShape
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Drop here to Stop",
                        tint = stopContentTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Drop here to Stop",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = stopContentTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        val currentVisualX = (offsetX.value + animatedTuckDeltaPx)
        val currentVisualY = offsetY.value

        // Inline Popover anchored seamlessly next to the Orb
        val popoverMaxWidthPx = with(density) { 282.dp.toPx() }
        val gapPx = with(density) { 10.dp.toPx() }
        val popoverX = when (dockSide) {
            OrbDockSide.LEFT -> (currentVisualX + orbSizePx + gapPx)
                .coerceAtMost((containerW - popoverMaxWidthPx - edgePadPx).coerceAtLeast(edgePadPx))
            OrbDockSide.RIGHT -> (currentVisualX - popoverMaxWidthPx - gapPx)
                .coerceAtLeast(edgePadPx)
        }
        val popoverY = (currentVisualY - with(density) { 38.dp.toPx() })
            .coerceIn(topSafePx, (containerH - with(density) { 132.dp.toPx() } - bottomNavInsetPx).coerceAtLeast(topSafePx))

        MusicOrbPopover(
            visible = isPopoverExpanded,
            dockSide = dockSide,
            activeVideo = activeTrack,
            controller = controller,
            onCollapse = {
                isPopoverExpanded = false
                interactionVersion++
            },
            modifier = Modifier.offset {
                IntOffset(popoverX.roundToInt(), popoverY.roundToInt())
            }
        )

        // Draggable 46.dp Frosted Liquid Glass Floating Orb with Luminous Ambient Ripple Aura
        val thumbModel = remember(activeTrack.id, activeTrack.uri, activeTrack.filePath) {
            MediaVideoThumbModel(activeTrack.id, activeTrack.uri, activeTrack.filePath)
        }
        val orbFill = if (colors.isDark) Color(0xE016161A) else Color(0xEBF8F9FA)
        val orbBorder = when {
            isDragging -> Color(0x99FF6BA3)
            colors.isDark -> Color(0x47FFFFFF)
            else -> Color(0x30000000)
        }
        val grabScale by animateFloatAsState(
            targetValue = if (isDragging) GlobalMusicOrbPolicy.LONG_PRESS_GRAB_SCALE else 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "musicOrbGrabScale"
        )
        val auraPadDp = 26.dp
        val auraPadPx = with(density) { auraPadDp.toPx() }
        val auraContainerDp = orbSizeDp + auraPadDp * 2

        AmbientMusicOrbRippleAura(
            isPlaying = controller.isPlaying,
            isDragging = isDragging,
            orbSizePx = orbSizePx,
            alpha = animatedAlpha,
            modifier = Modifier
                .offset {
                    IntOffset(
                        (currentVisualX - auraPadPx).roundToInt(),
                        (currentVisualY - auraPadPx).roundToInt()
                    )
                }
                .size(auraContainerDp)
        )

        Surface(
            shape = CircleShape,
            color = orbFill,
            shadowElevation = if (isDragging) 22.dp else 10.dp,
            modifier = Modifier
                .offset { IntOffset(currentVisualX.roundToInt(), currentVisualY.roundToInt()) }
                .size(orbSizeDp)
                .graphicsLayer {
                    scaleX = grabScale
                    scaleY = grabScale
                }
                .alpha(animatedAlpha)
                .border(if (isDragging) 1.6.dp else 1.2.dp, orbBorder, CircleShape)
                .pointerInput(activeTrack.id) {
                    detectTapGestures(
                        onTap = {
                            interactionVersion++
                            isIdleTucked = false
                            isPopoverExpanded = !isPopoverExpanded
                        },
                        onDoubleTap = {
                            interactionVersion++
                            isIdleTucked = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.togglePlayPause()
                        }
                    )
                }
                .pointerInput(activeTrack.id, containerW, containerH, topSafePx, bottomSafePx) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            isDragging = true
                            isIdleTucked = false
                            isPopoverExpanded = false
                            interactionVersion++
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = {
                            val centerX = offsetX.value + orbSizePx * 0.5f
                            val centerY = offsetY.value + orbSizePx * 0.5f
                            val droppedOnDismiss = GlobalMusicOrbPolicy.isInDismissZone(
                                orbCenterXPx = centerX,
                                orbCenterYPx = centerY,
                                containerWidthPx = containerW,
                                containerHeightPx = containerH,
                                dismissCenterBottomOffsetPx = dismissCenterBottomOffsetPx,
                                dismissRadiusPx = dismissRadiusPx
                            )
                            isDragging = false
                            isHoveringDismiss = false
                            interactionVersion++
                            if (droppedOnDismiss) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                controller.closeAndRelease()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val snapped = GlobalMusicOrbPolicy.snapHorizontalEdge(
                                    currentX = offsetX.value,
                                    currentY = offsetY.value,
                                    containerWidthPx = containerW,
                                    containerHeightPx = containerH,
                                    orbSizePx = orbSizePx,
                                    edgePaddingPx = edgePadPx,
                                    topSafePx = topSafePx,
                                    bottomSafePx = bottomSafePx
                                )
                                dockSide = snapped.dockSide
                                val snapSpec = spring<Float>(
                                    dampingRatio = GlobalMusicOrbPolicy.SNAP_DAMPING_RATIO,
                                    stiffness = GlobalMusicOrbPolicy.SNAP_STIFFNESS
                                )
                                scope.launch { offsetX.animateTo(snapped.targetX, snapSpec) }
                                scope.launch { offsetY.animateTo(snapped.targetY, snapSpec) }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            isHoveringDismiss = false
                            val snapped = GlobalMusicOrbPolicy.snapHorizontalEdge(
                                currentX = offsetX.value,
                                currentY = offsetY.value,
                                containerWidthPx = containerW,
                                containerHeightPx = containerH,
                                orbSizePx = orbSizePx,
                                edgePaddingPx = edgePadPx,
                                topSafePx = topSafePx,
                                bottomSafePx = bottomSafePx
                            )
                            dockSide = snapped.dockSide
                            val snapSpec = spring<Float>(
                                dampingRatio = GlobalMusicOrbPolicy.SNAP_DAMPING_RATIO,
                                stiffness = GlobalMusicOrbPolicy.SNAP_STIFFNESS
                            )
                            scope.launch { offsetX.animateTo(snapped.targetX, snapSpec) }
                            scope.launch { offsetY.animateTo(snapped.targetY, snapSpec) }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val nextX = (offsetX.value + dragAmount.x).coerceIn(
                                edgePadPx,
                                (containerW - orbSizePx - edgePadPx).coerceAtLeast(edgePadPx)
                            )
                            val nextY = (offsetY.value + dragAmount.y).coerceIn(
                                topSafePx,
                                (containerH - orbSizePx - with(density) { 18.dp.toPx() }).coerceAtLeast(topSafePx)
                            )
                            scope.launch {
                                offsetX.snapTo(nextX)
                                offsetY.snapTo(nextY)
                            }
                            val centerX = nextX + orbSizePx * 0.5f
                            val centerY = nextY + orbSizePx * 0.5f
                            val nowHoverDismiss = GlobalMusicOrbPolicy.isInDismissZone(
                                orbCenterXPx = centerX,
                                orbCenterYPx = centerY,
                                containerWidthPx = containerW,
                                containerHeightPx = containerH,
                                dismissCenterBottomOffsetPx = dismissCenterBottomOffsetPx,
                                dismissRadiusPx = dismissRadiusPx
                            )
                            if (nowHoverDismiss && !isHoveringDismiss) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isHoveringDismiss = nowHoverDismiss
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(thumbModel)
                        .size(160)
                        .build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = activeTrack.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                        .clip(CircleShape)
                )

                // Translucent tint scrim + live equalizer bars (playing) or pause/headphone glyph
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.56f),
                                    Color.Black.copy(alpha = 0.34f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (controller.isPlaying) {
                        AnimatedOrbEqualizerBars(modifier = Modifier.size(18.dp))
                    } else {
                        Icon(
                            imageVector = if (controller.cameFromVideoSource) Icons.Outlined.Headphones else Icons.Rounded.Pause,
                            contentDescription = "Music Mode Paused",
                            tint = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AmbientMusicOrbRippleAura(
    isPlaying: Boolean,
    isDragging: Boolean,
    orbSizePx: Float,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orbAura")
    val wave1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wave1"
    )
    val wave2 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wave2"
    )
    val dragBoost by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(180),
        label = "dragAuraBoost"
    )

    val auraCyan = Color(0xFF6B8CFF)
    val auraPink = Color(0xFFFF6BA3)

    Canvas(modifier = modifier.alpha(alpha)) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val baseRadius = orbSizePx * 0.5f
        val maxHaloRadius = (size.minDimension * 0.5f).coerceAtLeast(baseRadius + 4f)

        // Core soft ambient neon backdrop glow (wider & brighter on long-press grab)
        val glowRadius = baseRadius * (1.22f + dragBoost * 0.36f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.35f to auraCyan.copy(alpha = 0.24f + dragBoost * 0.22f),
                    0.70f to auraPink.copy(alpha = 0.16f + dragBoost * 0.18f),
                    1.00f to Color.Transparent
                ),
                center = center,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = center
        )

        if (isPlaying || isDragging) {
            val phases = floatArrayOf(wave1 % 1f, wave2 % 1f)
            val strokeColors = arrayOf(auraCyan, auraPink)
            for (i in 0..1) {
                val p = phases[i]
                val ringRadius = baseRadius * (1.02f + dragBoost * 0.14f) +
                    (maxHaloRadius - baseRadius) * p * (0.68f + dragBoost * 0.28f)
                val ringAlpha = ((1f - p) * (0.42f + dragBoost * 0.24f)).coerceIn(0f, 0.72f)
                drawCircle(
                    color = strokeColors[i].copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (1.6f + dragBoost * 1.1f).dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun AnimatedOrbEqualizerBars(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orbEq")
    val bar1 by transition.animateFloat(
        initialValue = 0.32f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq3"
    )

    Canvas(modifier = modifier) {
        val barWidth = size.width / 5.4f
        val gap = barWidth * 0.72f
        val totalW = barWidth * 3f + gap * 2f
        val startX = (size.width - totalW) * 0.5f
        val heights = floatArrayOf(bar1, bar2, bar3)
        val barColors = arrayOf(Color(0xFF38BDF8), Color(0xFFFFFFFF), Color(0xFF60A5FA))

        for (i in 0..2) {
            val h = size.height * heights[i].coerceIn(0.22f, 1f)
            val x = startX + i * (barWidth + gap)
            val y = size.height - h
            drawRoundRect(
                color = barColors[i],
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            )
        }
    }
}
