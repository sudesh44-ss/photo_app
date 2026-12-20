package com.example.photo.ui.screens.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.RepeatOne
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.db.dao.VideoBookmarkEntity
import com.example.photo.engine.player.AbLoopRange
import com.example.photo.engine.player.LoopAndBookmarksController
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterMath
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * YouTube-Style Segmented Chapter Seekbar with crisp `2.dp` chapter boundary gaps,
 * boundary haptic ticks on scrub, and `0.25x` upward-drag fine scrubbing.
 * Falls back cleanly to [LiquidGlassSeekBar] when [chapters] is empty.
 */
@Composable
fun ChapterSegmentedSeekBar(
    positionMs: Long,
    durationMs: Long,
    chapters: List<VideoChapter>,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    keyframeIndexProvider: (Long) -> Int,
    onScrubStart: (initialPosMs: Long, thumbCenterX: Float, widthPx: Float) -> Unit,
    onScrubChange: (posMs: Long, thumbCenterX: Float, fineMode: Boolean) -> Unit,
    onScrubFinish: (finalPosMs: Long) -> Unit,
    abLoopRange: AbLoopRange = AbLoopRange(),
    bookmarks: List<VideoBookmarkEntity> = emptyList(),
    onBookmarkClick: (VideoBookmarkEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (chapters.isEmpty()) {
        var flatWidthPx by remember { mutableFloatStateOf(1f) }
        Box(
            modifier = modifier.onSizeChanged { flatWidthPx = it.width.toFloat().coerceAtLeast(1f) },
            contentAlignment = Alignment.CenterStart
        ) {
            LiquidGlassSeekBar(
                positionMs = positionMs,
                durationMs = durationMs,
                isScrubbing = isScrubbing,
                scrubPositionMs = scrubPositionMs,
                keyframeIndexProvider = keyframeIndexProvider,
                onScrubStart = onScrubStart,
                onScrubChange = onScrubChange,
                onScrubFinish = onScrubFinish,
                modifier = Modifier.fillMaxWidth()
            )
            SeekbarLoopAndBookmarkMarkers(
                durationMs = durationMs,
                trackWidthPx = flatWidthPx,
                abLoopRange = abLoopRange,
                bookmarks = bookmarks,
                onBookmarkClick = onBookmarkClick
            )
        }
        return
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val fineThresholdPx = with(density) { 36.dp.toPx() }
    val gapPx = with(density) { 2.dp.toPx() }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val shownPos = if (isScrubbing) scrubPositionMs else positionMs
    val progressFraction = (shownPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val activeChapterIdx = VideoChapterMath.findActiveChapterIndex(chapters, shownPos)

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var lastHapticChapter by remember { mutableIntStateOf(-1) }
    var lastHapticKeyframe by remember { mutableIntStateOf(-1) }

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestChapters by rememberUpdatedState(chapters)
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnFinish by rememberUpdatedState(onScrubFinish)
    val latestKeyframeIdx by rememberUpdatedState(keyframeIndexProvider)

    val trackHeight by animateDpAsState(if (isScrubbing) 5.5.dp else 4.dp, label = "ch_track_h")
    val thumbSize by animateDpAsState(if (isScrubbing) 17.dp else 13.dp, label = "ch_thumb_sz")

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
                    lastHapticChapter = VideoChapterMath.findActiveChapterIndex(latestChapters, currentPos)
                    lastHapticKeyframe = latestKeyframeIdx(currentPos)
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

                        val nextChapter = VideoChapterMath.findActiveChapterIndex(latestChapters, currentPos)
                        val nextKeyframe = latestKeyframeIdx(currentPos)
                        if (nextChapter != -1 && nextChapter != lastHapticChapter) {
                            lastHapticChapter = nextChapter
                            lastHapticKeyframe = nextKeyframe
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (nextKeyframe != -1 && nextKeyframe != lastHapticKeyframe) {
                            lastHapticKeyframe = nextKeyframe
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        val thumbX = (currentPos.toFloat() / latestDuration.toFloat()) * w
                        latestOnChange(currentPos, thumbX, isFine)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight + 2.dp)
        ) {
            val totalW = size.width
            val baseH = trackHeight.toPx()
            val cy = size.height * 0.5f
            val corner = CornerRadius(baseH * 0.5f, baseH * 0.5f)
            val halfGap = gapPx * 0.5f
            val scrubPx = progressFraction * totalW

            chapters.forEachIndexed { idx, ch ->
                val rawStartX = (ch.startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) * totalW
                val rawEndX = if (idx == chapters.lastIndex) {
                    totalW
                } else {
                    (chapters[idx + 1].startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) * totalW
                }

                val segLeft = if (idx == 0) 0f else (rawStartX + halfGap).coerceAtMost(totalW)
                val segRight = if (idx == chapters.lastIndex) totalW else (rawEndX - halfGap).coerceAtLeast(segLeft)
                val segWidth = (segRight - segLeft).coerceAtLeast(1f)
                val isActiveSeg = isScrubbing && idx == activeChapterIdx
                val segH = if (isActiveSeg) baseH * 1.35f else baseH
                val topY = cy - segH * 0.5f

                // Unfilled segment track
                drawRoundRect(
                    color = if (isActiveSeg) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.25f),
                    topLeft = Offset(segLeft, topY),
                    size = Size(segWidth, segH),
                    cornerRadius = corner
                )

                // Elapsed fill inside this segment
                val fillRight = scrubPx.coerceIn(segLeft, segRight)
                val fillW = (fillRight - segLeft).coerceAtLeast(0f)
                if (fillW > 0.5f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(segLeft, topY),
                        size = Size(fillW, segH),
                        cornerRadius = corner
                    )
                }
            }
        }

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
        SeekbarLoopAndBookmarkMarkers(
            durationMs = durationMs,
            trackWidthPx = trackWidthPx,
            abLoopRange = abLoopRange,
            bookmarks = bookmarks,
            onBookmarkClick = onBookmarkClick
        )
    }
}

@Composable
private fun SeekbarLoopAndBookmarkMarkers(
    durationMs: Long,
    trackWidthPx: Float,
    abLoopRange: AbLoopRange,
    bookmarks: List<VideoBookmarkEntity>,
    onBookmarkClick: (VideoBookmarkEntity) -> Unit
) {
    if (durationMs <= 0L || trackWidthPx <= 1f) return
    val density = LocalDensity.current
    val halfPinPx = with(density) { 5.dp.toPx() }

    abLoopRange.pointAMs?.let { aMs ->
        val aFrac = LoopAndBookmarksController.computeMarkerFraction(aMs, durationMs)
        val ax = (aFrac * trackWidthPx - halfPinPx).coerceIn(0f, (trackWidthPx - halfPinPx * 2f).coerceAtLeast(0f))
        Box(
            modifier = Modifier
                .offset { IntOffset(ax.roundToInt(), 0) }
                .size(width = 3.dp, height = 16.dp)
                .clip(CircleShape)
                .background(Color(0xFF38BDF8))
        )
    }
    abLoopRange.pointBMs?.let { bMs ->
        val bFrac = LoopAndBookmarksController.computeMarkerFraction(bMs, durationMs)
        val bx = (bFrac * trackWidthPx - halfPinPx).coerceIn(0f, (trackWidthPx - halfPinPx * 2f).coerceAtLeast(0f))
        Box(
            modifier = Modifier
                .offset { IntOffset(bx.roundToInt(), 0) }
                .size(width = 3.dp, height = 16.dp)
                .clip(CircleShape)
                .background(Color(0xFF34D399))
        )
    }
    bookmarks.forEach { bm ->
        val frac = LoopAndBookmarksController.computeMarkerFraction(bm.timestampMs, durationMs)
        val px = (frac * trackWidthPx - halfPinPx).coerceIn(0f, (trackWidthPx - halfPinPx * 2f).coerceAtLeast(0f))
        Box(
            modifier = Modifier
                .offset { IntOffset(px.roundToInt(), 0) }
                .size(10.dp)
                .graphicsLayer { rotationZ = 45f }
                .background(Color(0xFFFACC15))
                .border(1.dp, Color.Black.copy(alpha = 0.65f))
                .clickable { onBookmarkClick(bm) }
        )
    }
}

/**
 * Interactive single-line pill rendered beside timestamps showing `"Chapter Title >"`
 * and opening the responsive [ChaptersDrawerSheet] on tap.
 */
@Composable
fun InlineActiveChapterPill(
    chapterTitle: String,
    isLoopingChapter: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (isLoopingChapter) Color(0x333B82F6) else Color.White.copy(alpha = 0.14f)
            )
            .border(
                0.75.dp,
                if (isLoopingChapter) Color(0x8860A5FA) else Color.White.copy(alpha = 0.22f),
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isLoopingChapter) {
            Icon(
                imageVector = Icons.Outlined.RepeatOne,
                contentDescription = "Looping chapter",
                tint = Color(0xFF60A5FA),
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = chapterTitle,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Open chapters",
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp)
        )
    }
}
