package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Custom ultra-smooth right-hand draggable fast scrollbar.
 * - Minimalist draggable capsule thumb (width: 5.dp idle, 7.dp dragging; height: 44.dp; CircleShape).
 * - Auto-fades after 1.5s of inactivity.
 * - Supports instant scrubbing and tap-to-jump.
 * - Optional floating blue rounded-square alphabet letter bubble (Color(0xFF3B82F6), size: 44.dp).
 */
@Composable
fun GlassFastScrollbar(
    listState: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    showAlphabetBubble: Boolean = false,
    bubbleTextProvider: ((Int) -> String)? = null
) {
    val firstVisibleIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    val isScrollInProgress = listState.isScrollInProgress

    FastScrollbarImpl(
        firstVisibleIndex = firstVisibleIndex,
        visibleCountProvider = { listState.layoutInfo.visibleItemsInfo.size },
        isScrollInProgress = isScrollInProgress,
        itemCount = itemCount,
        scrollToItem = { listState.scrollToItem(it) },
        topPadding = topPadding,
        bottomPadding = bottomPadding,
        showAlphabetBubble = showAlphabetBubble,
        bubbleTextProvider = bubbleTextProvider,
        modifier = modifier
    )
}

@Composable
fun GlassFastScrollbar(
    gridState: LazyGridState,
    itemCount: Int,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    showAlphabetBubble: Boolean = false,
    bubbleTextProvider: ((Int) -> String)? = null
) {
    val firstVisibleIndex by remember { derivedStateOf { gridState.firstVisibleItemIndex } }
    val isScrollInProgress = gridState.isScrollInProgress

    FastScrollbarImpl(
        firstVisibleIndex = firstVisibleIndex,
        visibleCountProvider = { gridState.layoutInfo.visibleItemsInfo.size },
        isScrollInProgress = isScrollInProgress,
        itemCount = itemCount,
        scrollToItem = { gridState.scrollToItem(it) },
        topPadding = topPadding,
        bottomPadding = bottomPadding,
        showAlphabetBubble = showAlphabetBubble,
        bubbleTextProvider = bubbleTextProvider,
        modifier = modifier
    )
}

@Composable
private fun FastScrollbarImpl(
    firstVisibleIndex: Int,
    visibleCountProvider: () -> Int,
    isScrollInProgress: Boolean,
    itemCount: Int,
    scrollToItem: suspend (Int) -> Unit,
    topPadding: Dp,
    bottomPadding: Dp,
    showAlphabetBubble: Boolean,
    bubbleTextProvider: ((Int) -> String)?,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var isDragging by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(false) }
    var thumbOffsetPx by remember { mutableFloatStateOf(0f) }
    var currentBubbleText by remember { mutableStateOf("") }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }

    val topPaddingPx = with(density) { topPadding.toPx() }
    val bottomPaddingPx = with(density) { bottomPadding.toPx() }
    val thumbHeightDp = 44.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val bubbleSizeDp = 44.dp
    val bubbleSizePx = with(density) { bubbleSizeDp.toPx() }

    val trackHeightPx = (containerHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
    val maxThumbOffset = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)

    // Synchronize thumb position when list scrolls normally (not dragging)
    LaunchedEffect(firstVisibleIndex, containerHeightPx, itemCount, isDragging) {
        if (!isDragging && itemCount > 0 && maxThumbOffset > 0f) {
            val visibleCount = visibleCountProvider().coerceAtLeast(1)
            val maxScroll = (itemCount - visibleCount).coerceAtLeast(1)
            val fraction = (firstVisibleIndex.toFloat() / maxScroll).coerceIn(0f, 1f)
            thumbOffsetPx = fraction * maxThumbOffset
        }
    }

    // Auto-fade timer when idle
    LaunchedEffect(isScrollInProgress, isDragging) {
        if (isScrollInProgress || isDragging) {
            isVisible = true
        } else {
            delay(1500L)
            isVisible = false
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVisible && itemCount > 0) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "scrollbar_alpha"
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 5.dp,
        animationSpec = tween(durationMillis = 150),
        label = "thumb_width"
    )

    val thumbColor = if (!colors.isDark) {
        if (isDragging) Color(0x99000000) else Color(0x66000000)
    } else {
        if (isDragging) Color(0x99FFFFFF) else Color(0x66FFFFFF)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(36.dp) // Touch-friendly strip along right edge
            .onGloballyPositioned { coordinates ->
                containerHeightPx = coordinates.size.height.toFloat()
            }
            .pointerInput(itemCount, maxThumbOffset, topPaddingPx, trackHeightPx) {
                if (itemCount <= 0 || maxThumbOffset <= 0f) return@pointerInput
                awaitEachGesture {
                    try {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        val localY = (down.position.y - topPaddingPx - thumbHeightPx / 2f).coerceIn(0f, maxThumbOffset)
                        thumbOffsetPx = localY
                        val fraction = localY / maxThumbOffset
                        val targetIndex = (fraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
                        currentBubbleText = bubbleTextProvider?.invoke(targetIndex) ?: ""
                        coroutineScope.launch {
                            scrollToItem(targetIndex)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val currentY = (change.position.y - topPaddingPx - thumbHeightPx / 2f).coerceIn(0f, maxThumbOffset)
                            thumbOffsetPx = currentY
                            val frac = currentY / maxThumbOffset
                            val idx = (frac * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
                            currentBubbleText = bubbleTextProvider?.invoke(idx) ?: ""
                            coroutineScope.launch {
                                scrollToItem(idx)
                            }
                        }
                    } finally {
                        isDragging = false
                    }
                }
            }
    ) {
        // Draggable Capsule Thumb
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topPadding, end = 4.dp)
                .offset { IntOffset(x = 0, y = thumbOffsetPx.roundToInt()) }
                .width(thumbWidth)
                .height(thumbHeightDp)
                .alpha(alpha)
                .clip(CircleShape)
                .background(thumbColor)
        )

        // Alphabet Preview Bubble
        AnimatedVisibility(
            visible = isDragging && showAlphabetBubble && currentBubbleText.isNotBlank(),
            enter = fadeIn(tween(150)) + scaleIn(tween(150), transformOrigin = TransformOrigin(1f, 0.5f)),
            exit = fadeOut(tween(200)) + scaleOut(tween(200), transformOrigin = TransformOrigin(1f, 0.5f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    val bubbleY = (topPaddingPx + thumbOffsetPx + (thumbHeightPx - bubbleSizePx) / 2f)
                        .coerceIn(topPaddingPx, (topPaddingPx + trackHeightPx - bubbleSizePx).coerceAtLeast(topPaddingPx))
                    val bubbleX = -(4.dp + thumbWidth + 14.dp).toPx()
                    IntOffset(x = bubbleX.roundToInt(), y = bubbleY.roundToInt())
                }
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(bubbleSizeDp)
                    .shadow(elevation = 6.dp, shape = RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF3B82F6)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentBubbleText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
            }
        }
    }
}
