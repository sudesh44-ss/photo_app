package com.example.photo.ui.screens.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors

/**
 * Pure zoom/pan math for Quick-Compare Split Lock so either pane mirrors transforms identically
 * when Zoom Sync is enabled.
 */
object CompareSplitTransformMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 6f

    fun calculateNextScale(currentScale: Float, zoomFactor: Float): Float =
        (currentScale * zoomFactor).coerceIn(MIN_SCALE, MAX_SCALE)

    fun calculateNextOffset(
        currentOffset: Offset,
        panDelta: Offset,
        scale: Float,
        maxPanPx: Float = 900f
    ): Offset {
        if (scale <= 1.02f) return Offset.Zero
        val limit = (maxPanPx * (scale - 1f)).coerceAtLeast(120f)
        return Offset(
            x = (currentOffset.x + panDelta.x).coerceIn(-limit, limit),
            y = (currentOffset.y + panDelta.y).coerceIn(-limit, limit)
        )
    }

    fun toggleDoubleTapScale(currentScale: Float): Float =
        if (currentScale > 1.35f) MIN_SCALE else 2.5f
}

/**
 * Side-by-Side / Stacked 2-Photo Split-Lock Inspection Screen with mirrored Zoom/Pan synchronization.
 */
@Composable
fun QuickCompareSplitScreen(
    firstItem: ScreenshotItem?,
    secondItem: ScreenshotItem?,
    onToggleFavorite: (Long) -> Unit,
    onTrashItem: (Long) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var zoomSynced by remember { mutableStateOf(true) }
    var isVerticalStack by remember { mutableStateOf(true) } // Top-bottom ideal in portrait; toggleable to side-by-side

    var syncedScale by remember { mutableFloatStateOf(1f) }
    var syncedOffset by remember { mutableStateOf(Offset.Zero) }

    var leftScale by remember { mutableFloatStateOf(1f) }
    var leftOffset by remember { mutableStateOf(Offset.Zero) }

    var rightScale by remember { mutableFloatStateOf(1f) }
    var rightOffset by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (colors.isDark) Color.Black else colors.background)
    ) {
        // Header Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "Quick-Compare Split",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (zoomSynced) "Pinch or drag either side — both stay synced" else "Independent zoom & pan",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (zoomSynced) Color(0xFF0EA5E9).copy(alpha = 0.20f) else colors.cardFill)
                        .border(
                            1.dp,
                            if (zoomSynced) Color(0xFF38BDF8).copy(alpha = 0.65f) else colors.border,
                            CircleShape
                        )
                        .clickable {
                            zoomSynced = !zoomSynced
                            if (zoomSynced) {
                                syncedScale = leftScale
                                syncedOffset = leftOffset
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (zoomSynced) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                        contentDescription = "Toggle Zoom Sync",
                        tint = if (zoomSynced) Color(0xFF38BDF8) else colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (zoomSynced) "Synced" else "Free",
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = { isVerticalStack = !isVerticalStack },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = if (isVerticalStack) Icons.Rounded.ViewWeek else Icons.Rounded.ViewAgenda,
                        contentDescription = "Switch Split Orientation",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (firstItem == null || secondItem == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select 2 photos to compare side-by-side", color = colors.textSecondary)
            }
            return@Column
        }

        val applyTransformA: (Float, Offset) -> Unit = { zoomFactor, panDelta ->
            if (zoomSynced) {
                syncedScale = CompareSplitTransformMath.calculateNextScale(syncedScale, zoomFactor)
                syncedOffset = CompareSplitTransformMath.calculateNextOffset(syncedOffset, panDelta, syncedScale)
            } else {
                leftScale = CompareSplitTransformMath.calculateNextScale(leftScale, zoomFactor)
                leftOffset = CompareSplitTransformMath.calculateNextOffset(leftOffset, panDelta, leftScale)
            }
        }
        val applyTransformB: (Float, Offset) -> Unit = { zoomFactor, panDelta ->
            if (zoomSynced) {
                syncedScale = CompareSplitTransformMath.calculateNextScale(syncedScale, zoomFactor)
                syncedOffset = CompareSplitTransformMath.calculateNextOffset(syncedOffset, panDelta, syncedScale)
            } else {
                rightScale = CompareSplitTransformMath.calculateNextScale(rightScale, zoomFactor)
                rightOffset = CompareSplitTransformMath.calculateNextOffset(rightOffset, panDelta, rightScale)
            }
        }
        val doubleTapA: () -> Unit = {
            if (zoomSynced) {
                syncedScale = CompareSplitTransformMath.toggleDoubleTapScale(syncedScale)
                if (syncedScale <= 1.02f) syncedOffset = Offset.Zero
            } else {
                leftScale = CompareSplitTransformMath.toggleDoubleTapScale(leftScale)
                if (leftScale <= 1.02f) leftOffset = Offset.Zero
            }
        }
        val doubleTapB: () -> Unit = {
            if (zoomSynced) {
                syncedScale = CompareSplitTransformMath.toggleDoubleTapScale(syncedScale)
                if (syncedScale <= 1.02f) syncedOffset = Offset.Zero
            } else {
                rightScale = CompareSplitTransformMath.toggleDoubleTapScale(rightScale)
                if (rightScale <= 1.02f) rightOffset = Offset.Zero
            }
        }

        val effScaleA = if (zoomSynced) syncedScale else leftScale
        val effOffsetA = if (zoomSynced) syncedOffset else leftOffset
        val effScaleB = if (zoomSynced) syncedScale else rightScale
        val effOffsetB = if (zoomSynced) syncedOffset else rightOffset

        if (isVerticalStack) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
                CompareSplitPane(
                    label = "Shot A",
                    item = firstItem,
                    scale = effScaleA,
                    offset = effOffsetA,
                    onTransform = applyTransformA,
                    onDoubleTap = doubleTapA,
                    onToggleFavorite = { onToggleFavorite(firstItem.id) },
                    onTrash = { onTrashItem(firstItem.id) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                HorizontalDivider(color = Color(0xFF38BDF8).copy(alpha = 0.55f), thickness = 1.5.dp)
                CompareSplitPane(
                    label = "Shot B",
                    item = secondItem,
                    scale = effScaleB,
                    offset = effOffsetB,
                    onTransform = applyTransformB,
                    onDoubleTap = doubleTapB,
                    onToggleFavorite = { onToggleFavorite(secondItem.id) },
                    onTrash = { onTrashItem(secondItem.id) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
                CompareSplitPane(
                    label = "Shot A",
                    item = firstItem,
                    scale = effScaleA,
                    offset = effOffsetA,
                    onTransform = applyTransformA,
                    onDoubleTap = doubleTapA,
                    onToggleFavorite = { onToggleFavorite(firstItem.id) },
                    onTrash = { onTrashItem(firstItem.id) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                VerticalDivider(color = Color(0xFF38BDF8).copy(alpha = 0.55f), thickness = 1.5.dp)
                CompareSplitPane(
                    label = "Shot B",
                    item = secondItem,
                    scale = effScaleB,
                    offset = effOffsetB,
                    onTransform = applyTransformB,
                    onDoubleTap = doubleTapB,
                    onToggleFavorite = { onToggleFavorite(secondItem.id) },
                    onTrash = { onTrashItem(secondItem.id) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun CompareSplitPane(
    label: String,
    item: ScreenshotItem,
    scale: Float,
    offset: Offset,
    onTransform: (zoomFactor: Float, panDelta: Offset) -> Unit,
    onDoubleTap: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(item.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform(zoom, pan)
                }
            }
            .pointerInput(item.id) {
                detectTapGestures(onDoubleTap = { onDoubleTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.filename,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        // Pane Footer Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xC9101218))
                    .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(label, color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = item.filename,
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(120.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC101218))
                        .border(1.dp, Color(0x38FFFFFF), CircleShape)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Pick Best",
                        tint = if (item.isFavorite) Color(0xFFFBBF24) else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC101218))
                        .border(1.dp, Color(0x38FFFFFF), CircleShape)
                        .clickable(onClick = onTrash),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Trash",
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
