package com.example.photo.ui.screens.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.ai.BurstShotScore
import com.example.photo.engine.ai.BurstStack
import com.example.photo.engine.ai.BurstStackManager
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal object BurstScrubberMath {
    fun resolveIndexForX(
        xPx: Float,
        trackWidthPx: Float,
        itemCount: Int
    ): Int {
        if (itemCount <= 1 || trackWidthPx <= 0f) return 0
        val fraction = (xPx / trackWidthPx).coerceIn(0f, 1f)
        return (fraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
    }

    fun formatScrubBadgeText(
        activeIndex: Int,
        totalCount: Int,
        isBestShot: Boolean
    ): String {
        val clamped = (activeIndex + 1).coerceIn(1, totalCount.coerceAtLeast(1))
        return if (isBestShot) "$clamped / $totalCount • ★ Best Shot" else "$clamped / $totalCount"
    }
}

/**
 * AI Best-Shot Comparison Sheet for a Burst / Near-Duplicate Stack (`N shots`), complete with an
 * interactive iOS-style scrubbing dot pill bar (`BurstScrubberPill`) with haptic ticks and live
 * thumbnail + viewer synchronization.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BurstComparisonSheet(
    stack: BurstStack,
    activeShotId: Long? = null,
    onSelectShot: (ScreenshotItem) -> Unit,
    onScrubToShot: (ScreenshotItem) -> Unit = {},
    onKeepBestAndTrashRest: (bestShotId: Long, trashIds: List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var scores by remember(stack.stackId) { mutableStateOf<List<BurstShotScore>>(emptyList()) }
    var isScoring by remember(stack.stackId) { mutableStateOf(true) }
    var showShareBundleSheet by remember { mutableStateOf(false) }

    val initialSelectedIdx = remember(stack.stackId) {
        stack.items.indexOfFirst { it.id == activeShotId }.coerceAtLeast(0)
    }
    var activeShotIdx by remember(stack.stackId) { mutableIntStateOf(initialSelectedIdx) }

    LaunchedEffect(activeShotId, stack.items) {
        val matched = stack.items.indexOfFirst { it.id == activeShotId }
        if (matched >= 0 && matched != activeShotIdx) {
            activeShotIdx = matched
        }
    }

    LaunchedEffect(stack.stackId) {
        isScoring = true
        // Pre-warm all burst frames so rapid pill scrubbing renders with zero flicker
        withContext(Dispatchers.IO) {
            val models = stack.items.map { shot ->
                shot.vaultFilePath?.let { java.io.File(it) } ?: shot.uri
            }
            AppImageLoader.prewarmViewerModels(context, models)
        }
        scores = BurstStackManager.evaluateBurstScores(context, stack)
        isScoring = false
    }

    LaunchedEffect(activeShotIdx, stack.items.size) {
        if (stack.items.isNotEmpty()) {
            listState.animateScrollToItem(activeShotIdx.coerceIn(0, stack.items.lastIndex))
        }
    }

    val scoreMap = remember(scores) { scores.associateBy { it.itemId } }
    val bestId = remember(scores, stack) {
        scores.firstOrNull { it.isBestShot }?.itemId ?: stack.items.firstOrNull()?.id
    }
    val bestIndex = remember(bestId, stack.items) {
        stack.items.indexOfFirst { it.id == bestId }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Burst Stack • ${stack.count} shots",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (isScoring) {
                            "Scoring eye-open, smile & Laplacian sharpness..."
                        } else {
                            "AI nominated ★ Best Shot for this sequence"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isScoring) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    if (stack.items.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (com.example.photo.ui.components.SmartShareBundleFormatter.shouldShowBundleChooser(stack.items)) {
                                        showShareBundleSheet = true
                                    } else {
                                        com.example.photo.util.ShareHelper.shareImages(context, stack.items.take(1))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share Burst Shots",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(stack.items, key = { _, shot -> shot.id }) { idx, shot ->
                    val score = scoreMap[shot.id]
                    val isBest = shot.id == bestId && !isScoring
                    val isActive = idx == activeShotIdx
                    Column(
                        modifier = Modifier
                            .width(146.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .border(
                                width = when {
                                    isActive -> 2.dp
                                    isBest -> 1.8.dp
                                    else -> 1.dp
                                },
                                color = when {
                                    isActive && isBest -> Color(0xFF22C55E)
                                    isActive -> Color(0xFF38BDF8)
                                    isBest -> Color(0xFF22C55E).copy(alpha = 0.72f)
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                activeShotIdx = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectShot(shot)
                            }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.85f)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(shot.uri)
                                    .crossfade(true)
                                    .size(360)
                                    .build(),
                                contentDescription = shot.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isBest) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xE616A34A))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "★ Best Shot",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }

                        if (score != null) {
                            val pct = (score.compositeScore * 100f).roundToInt().coerceIn(0, 100)
                            val eyeLabel = score.eyeOpenProbability?.let {
                                "Eyes ${(it * 100).roundToInt()}%"
                            } ?: "No face"
                            Text(
                                text = "Score $pct% • $eyeLabel",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = shot.formattedSize,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }

            if (stack.items.size >= 2) {
                BurstScrubberPill(
                    totalCount = stack.items.size,
                    activeIndex = activeShotIdx,
                    bestIndex = bestIndex,
                    isDark = colors.isDark,
                    onIndexChanged = { newIndex ->
                        if (newIndex in stack.items.indices && newIndex != activeShotIdx) {
                            activeShotIdx = newIndex
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onScrubToShot(stack.items[newIndex])
                        }
                    }
                )
            }

            if (bestId != null && stack.items.size >= 2) {
                val trashIds = stack.items.map { it.id }.filter { it != bestId }
                Button(
                    onClick = { onKeepBestAndTrashRest(bestId, trashIds) },
                    enabled = !isScoring && trashIds.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF16A34A),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Keep Best & Move ${trashIds.size} to Trash",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    val activeShareShot = stack.items.getOrNull(activeShotIdx) ?: stack.items.firstOrNull()
    if (showShareBundleSheet && activeShareShot != null) {
        com.example.photo.ui.components.SmartShareBundleSheet(
            groupTitle = "Burst Stack",
            currentItem = activeShareShot,
            bundleItems = stack.items,
            onShareSingle = { single ->
                com.example.photo.util.ShareHelper.shareImages(context, listOf(single))
            },
            onShareBundle = { bundle ->
                com.example.photo.util.ShareHelper.shareImages(context, bundle)
            },
            onDismiss = { showShareBundleSheet = false }
        )
    }
}

/**
 * Interactive Frosted Liquid Glass burst scrubbing dot bar: hold/slide horizontally across dots to
 * preview every shot in the burst sequence with live index pill + crisp tactile haptic ticks.
 */
@Composable
fun BurstScrubberPill(
    totalCount: Int,
    activeIndex: Int,
    bestIndex: Int,
    isDark: Boolean,
    onIndexChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalCount < 2) return
    var isScrubbing by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val latestOnIndexChanged by rememberUpdatedState(onIndexChanged)

    val pillScale by animateFloatAsState(
        targetValue = if (isScrubbing) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "burstScrubberScale"
    )
    val pillBg = if (isDark) Color(0xE614141A) else Color(0xF0FFFFFF)
    val pillBorder = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
    val chipBg = if (isDark) Color(0xEB101218) else Color(0xF51E293B)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AnimatedVisibility(
            visible = isScrubbing,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chipBg)
                    .border(
                        1.dp,
                        if (activeIndex == bestIndex) Color(0xAA22C55E) else Color.White.copy(alpha = 0.20f),
                        CircleShape
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = BurstScrubberMath.formatScrubBadgeText(
                        activeIndex = activeIndex,
                        totalCount = totalCount,
                        isBestShot = activeIndex == bestIndex
                    ),
                    color = if (activeIndex == bestIndex) Color(0xFF4ADE80) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(pillBg)
                .border(1.dp, pillBorder, RoundedCornerShape(14.dp))
                .onSizeChanged { trackWidthPx = it.width }
                .pointerInput(totalCount) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isScrubbing = true
                        try {
                            val firstIdx = BurstScrubberMath.resolveIndexForX(
                                xPx = down.position.x,
                                trackWidthPx = trackWidthPx.toFloat().coerceAtLeast(1f),
                                itemCount = totalCount
                            )
                            latestOnIndexChanged(firstIdx)
                            down.consume()

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    break
                                }
                                val idx = BurstScrubberMath.resolveIndexForX(
                                    xPx = change.position.x,
                                    trackWidthPx = trackWidthPx.toFloat().coerceAtLeast(1f),
                                    itemCount = totalCount
                                )
                                latestOnIndexChanged(idx)
                                change.consume()
                            }
                        } finally {
                            isScrubbing = false
                        }
                    }
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            for (idx in 0 until totalCount) {
                val isActive = idx == activeIndex
                val isBest = idx == bestIndex
                val dotWidth by animateDpAsState(
                    targetValue = if (isActive) 18.dp else 6.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "burstDotWidth_$idx"
                )
                val dotColor = when {
                    isActive && isBest -> Color(0xFF22C55E)
                    isActive -> if (isDark) Color.White else Color(0xFF111827)
                    isBest -> Color(0xFF22C55E).copy(alpha = 0.72f)
                    else -> (if (isDark) Color.White else Color(0xFF111827)).copy(alpha = 0.35f)
                }
                Box(
                    modifier = Modifier
                        .size(width = dotWidth, height = 6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}
