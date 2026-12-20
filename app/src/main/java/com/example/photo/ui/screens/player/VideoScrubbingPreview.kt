package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.player.VideoScrubThumbnailProvider
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Floating AMOLED Liquid Glass Thumbnail Scrubbing Card positioned above the seek thumb
 * with vertical portrait adaptation, nearest-keyframe crossfade, and fine-scrubbing caption.
 */
@Composable
fun VideoScrubbingPreviewCard(
    visible: Boolean,
    scrubPositionMs: Long,
    thumbnail: ImageBitmap?,
    thumbCenterX: Float,
    containerWidthPx: Float,
    isPortraitVideo: Boolean,
    isFineScrubbing: Boolean,
    chapterTitle: String? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cardW = if (isPortraitVideo) 76.dp else 152.dp
    val cardH = if (isPortraitVideo) 124.dp else 86.dp
    val cardWidthPx = with(density) { cardW.toPx() }
    val edgeMarginPx = with(density) { 16.dp.toPx() }

    val clampedX = remember(thumbCenterX, cardWidthPx, containerWidthPx) {
        VideoScrubThumbnailProvider.clampPreviewCardOffsetX(
            rawThumbCenterX = thumbCenterX,
            cardWidthPx = cardWidthPx,
            containerWidthPx = containerWidthPx,
            edgeMarginPx = edgeMarginPx
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.offset { IntOffset(x = clampedX.roundToInt(), y = 0) }
            ) {
                val shape = RoundedCornerShape(14.dp)
                val specularBorder = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.06f)
                    )
                )
                Box(
                    modifier = Modifier
                        .size(width = cardW, height = cardH)
                        .clip(shape)
                        .background(Color(0xFF0B0B0E))
                        .border(1.dp, specularBorder, shape)
                ) {
                    Crossfade(
                        targetState = thumbnail,
                        label = "scrub_thumb_crossfade",
                        modifier = Modifier.fillMaxSize()
                    ) { frame ->
                        if (frame != null) {
                            Image(
                                bitmap = frame,
                                contentDescription = "Frame preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(0xFF15151B),
                                                Color(0xFF1D1D25),
                                                Color(0xFF15151B)
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Movie,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = VideoMediaItem.formatDuration(scrubPositionMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                if (!chapterTitle.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xE00B0B0E))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = chapterTitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                    }
                }

                if (isFineScrubbing) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xD90B0B0E))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Fine scrubbing",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * 60fps Interactive Liquid Glass Seek Bar with YouTube-style upward vertical drag fine-scrubbing
 * (`0.25x` precision sensitivity when dragging finger >36dp above track) and interval haptic ticks.
 */
@Composable
fun LiquidGlassSeekBar(
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    keyframeIndexProvider: (Long) -> Int,
    onScrubStart: (initialPosMs: Long, thumbCenterX: Float, widthPx: Float) -> Unit,
    onScrubChange: (posMs: Long, thumbCenterX: Float, fineMode: Boolean) -> Unit,
    onScrubFinish: (finalPosMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val fineThresholdPx = with(density) { 36.dp.toPx() }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val shownPos = if (isScrubbing) scrubPositionMs else positionMs
    val progressFraction = (shownPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnFinish by rememberUpdatedState(onScrubFinish)
    val latestKeyframeIdx by rememberUpdatedState(keyframeIndexProvider)

    val trackHeight by animateDpAsState(if (isScrubbing) 5.dp else 3.5.dp, label = "seek_track_h")
    val thumbSize by animateDpAsState(if (isScrubbing) 17.dp else 13.dp, label = "seek_thumb_sz")

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val w = trackWidthPx.coerceAtLeast(1f)
                    val anchorY = down.position.y
                    var lastX = down.position.x
                    var currentPos = ((down.position.x / w).coerceIn(0f, 1f) * latestDuration).roundToLong()
                    lastHapticBucket = latestKeyframeIdx(currentPos)
                    latestOnStart(currentPos, (currentPos.toFloat() / latestDuration) * w, w)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            latestOnFinish(currentPos)
                            break
                        }
                        change.consume()
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        val upwardDelta = anchorY - change.position.y
                        val isFine = upwardDelta > fineThresholdPx
                        val sensitivity = if (isFine) 0.25f else 1.0f
                        val deltaMs = (dx / w) * latestDuration.toFloat() * sensitivity
                        currentPos = (currentPos + deltaMs.roundToLong()).coerceIn(0L, latestDuration)

                        val nextBucket = latestKeyframeIdx(currentPos)
                        if (nextBucket != -1 && nextBucket != lastHapticBucket) {
                            lastHapticBucket = nextBucket
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        val thumbX = (currentPos.toFloat() / latestDuration.toFloat()) * w
                        latestOnChange(currentPos, thumbX, isFine)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Inactive track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.26f))
        )
        // Active glow track
        Box(
            modifier = Modifier
                .fillMaxWidth(progressFraction)
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White)
        )
        // Frosted Glass Thumb
        val thumbRadiusPx = with(density) { (thumbSize / 2).toPx() }
        val thumbOffsetX = ((progressFraction * trackWidthPx) - thumbRadiusPx)
            .coerceIn(0f, (trackWidthPx - thumbRadiusPx * 2f).coerceAtLeast(0f))
        Box(
            modifier = Modifier
                .offset { IntOffset(x = thumbOffsetX.roundToInt(), y = 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
        )
    }
}
