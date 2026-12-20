package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurCircular
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.editor.MosaicBrushStyle
import com.example.photo.engine.editor.MosaicEngine
import com.example.photo.engine.editor.MosaicStroke
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 120fps Offscreen-Composited Mosaic Canvas (`103416.jpg` & `103415.jpg`):
 * - Pre-computes & caches style effect layers (`Smooth Blur`, `Pixelate`, `Frosted`, `Nebula Blur`,
 *   luminance `Newspaper`, `Hearts`, `Clouds`, `Floral`, `Starry`, `Botanical`).
 * - Draws brush strokes inside per-style `saveLayer`s using `BlendMode.SrcIn` (+ `BlendMode.Clear`
 *   for subsequent eraser strokes), keeping untouched background pixels 100% transparent so the canvas
 *   never turns black and every brush (including `Pixelate`) paints live under the user's finger.
 */
@Composable
fun MosaicPaintCanvasOverlay(
    baseBitmap: Bitmap?,
    committedStrokes: List<MosaicStroke>,
    activeStyle: MosaicBrushStyle,
    brushWidthNorm: Float,
    isEraserMode: Boolean,
    zoomScale: Float = 1f,
    panOffset: Offset = Offset.Zero,
    onZoomPanChange: (Float, Offset) -> Unit = { _, _ -> },
    onStrokeCompleted: (MosaicStroke) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var livePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    val latestStyle by rememberUpdatedState(activeStyle)
    val latestWidthNorm by rememberUpdatedState(brushWidthNorm)
    val latestEraser by rememberUpdatedState(isEraserMode)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestOnZoomPan by rememberUpdatedState(onZoomPanChange)
    val latestOnComplete by rememberUpdatedState(onStrokeCompleted)

    val cachedStyleLayers = remember(baseBitmap) { mutableStateMapOf<MosaicBrushStyle, Bitmap>() }
    val neededStyles = remember(committedStrokes, activeStyle) {
        (committedStrokes.filterNot { it.isEraser }.map { it.style } + activeStyle).distinct()
    }

    LaunchedEffect(baseBitmap, neededStyles) {
        val src = baseBitmap
        if (src == null || src.isRecycled) return@LaunchedEffect
        for (style in neededStyles) {
            if (!cachedStyleLayers.containsKey(style) || cachedStyleLayers[style]?.isRecycled == true) {
                val layer = withContext(Dispatchers.Default) {
                    MosaicEngine.generateMosaicSourceLayer(src, style, ImageEditorPipeline::createFastBlurBitmap)
                }
                cachedStyleLayers[style] = layer
            }
        }
    }

    DisposableEffect(baseBitmap) {
        onDispose {
            cachedStyleLayers.values.forEach { if (!it.isRecycled) it.recycle() }
            cachedStyleLayers.clear()
        }
    }

    val liveStroke = remember(livePoints, activeStyle, brushWidthNorm, isEraserMode) {
        livePoints.takeIf { it.isNotEmpty() }?.let { pts ->
            MosaicStroke(
                id = -1L,
                style = activeStyle,
                strokeWidthNorm = brushWidthNorm,
                isEraser = isEraserMode,
                points = pts
            )
        }
    }
    val allStrokes = remember(committedStrokes, liveStroke) {
        if (liveStroke != null) committedStrokes + liveStroke else committedStrokes
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
        val w = size.width
        val h = size.height
        val minDim = min(w, h)
        if (w <= 1f || h <= 1f) return@Canvas

        // Determine active styles in order of appearance
        val activeStylesInOrder = allStrokes
            .filterNot { it.isEraser || it.points.isEmpty() }
            .map { it.style }
            .distinct()

        val bounds = Rect(0f, 0f, w, h)
        val layerPaint = Paint()

        for (style in activeStylesInOrder) {
            val layerBmp = cachedStyleLayers[style]?.takeIf { !it.isRecycled } ?: continue
            drawIntoCanvas { canvas ->
                canvas.saveLayer(bounds, layerPaint)
                try {
                    for (stroke in allStrokes) {
                        if (stroke.points.isEmpty()) continue
                        val strokePx = (stroke.strokeWidthNorm * minDim).coerceIn(10f, minDim * 0.22f)
                        if (stroke.isEraser) {
                            drawMosaicPath(
                                points = stroke.points,
                                w = w,
                                h = h,
                                color = Color.Transparent,
                                strokePx = strokePx,
                                cap = StrokeCap.Round,
                                blendMode = BlendMode.Clear
                            )
                        } else if (stroke.style == style) {
                            val cap = if (style == MosaicBrushStyle.SQUARE_PIXELATE) StrokeCap.Square else StrokeCap.Round
                            drawMosaicPath(
                                points = stroke.points,
                                w = w,
                                h = h,
                                color = Color.Black,
                                strokePx = strokePx,
                                cap = cap,
                                blendMode = BlendMode.SrcOver
                            )
                        }
                    }

                    drawImage(
                        image = layerBmp.asImageBitmap(),
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(layerBmp.width, layerBmp.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                        filterQuality = if (style == MosaicBrushStyle.SQUARE_PIXELATE) FilterQuality.None else FilterQuality.Low,
                        blendMode = BlendMode.SrcIn
                    )
                } finally {
                    canvas.restore()
                }
            }
        }

        // Subtle live brush cursor indicator while dragging Eraser or active stroke
        if (livePoints.isNotEmpty() && isEraserMode) {
            val pt = livePoints.last()
            val rPx = ((brushWidthNorm * minDim).coerceIn(10f, minDim * 0.22f)) * 0.5f
            drawCircle(
                color = Color(0x88EF4444),
                radius = rPx,
                center = Offset(pt.x * w, pt.y * h),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxW, boxH) {
                    awaitBrushDrawOrZoomPan(
                        boxW = boxW,
                        boxH = boxH,
                        getZoom = { latestZoom },
                        getPan = { latestPan },
                        onZoomPanChange = latestOnZoomPan,
                        onStartPoint = { pt -> livePoints = listOf(pt) },
                        onMovePoint = { pt -> livePoints = livePoints + pt },
                        onCommitStroke = { cancelledForPinch ->
                            val pts = livePoints
                            if (!cancelledForPinch && pts.isNotEmpty()) {
                                val stroke = MosaicStroke(
                                    id = System.nanoTime(),
                                    style = latestStyle,
                                    strokeWidthNorm = latestWidthNorm,
                                    isEraser = latestEraser,
                                    points = pts
                                )
                                Snapshot.withMutableSnapshot {
                                    latestOnComplete(stroke)
                                    livePoints = emptyList()
                                }
                            } else {
                                livePoints = emptyList()
                            }
                        },
                        onCancelStroke = { livePoints = emptyList() }
                    )
                }
        )
    }
}

private fun DrawScope.drawMosaicPath(
    points: List<NormalizedPoint>,
    w: Float,
    h: Float,
    color: Color,
    strokePx: Float,
    cap: StrokeCap,
    blendMode: BlendMode
) {
    if (points.size == 1) {
        val p = points.first()
        drawCircle(
            color = color,
            radius = strokePx * 0.5f,
            center = Offset(p.x * w, p.y * h),
            blendMode = blendMode
        )
        return
    }
    val path = Path().apply {
        var prevX = points[0].x * w
        var prevY = points[0].y * h
        moveTo(prevX, prevY)
        for (i in 1 until points.size) {
            val cx = points[i].x * w
            val cy = points[i].y * h
            quadraticTo(prevX, prevY, (prevX + cx) * 0.5f, (prevY + cy) * 0.5f)
            prevX = cx
            prevY = cy
        }
        val last = points.last()
        lineTo(last.x * w, last.y * h)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokePx,
            cap = cap,
            join = StrokeJoin.Round
        ),
        blendMode = blendMode
    )
}

/**
 * Bottom Controls Panel for `Mosaic` (`100533.jpg`, `100534.jpg`, `100536.jpg`):
 * - Top Row: Stroke Undo (`↶`) + Redo (`↷`) on left, Before/After Compare (`◫`) hold button on right
 * - Middle Row: Segmented Brush (`✎`) / Eraser (`⌫`) toggle + Stroke Thickness Slider
 * - 4-Column Grid of all 10 Privacy Blur & Creative Pattern Brushes
 * - Bottom Row: `✕` / `Mosaic` / `✓`
 */
@Composable
fun MosaicEditorPanel(
    selectedStyle: MosaicBrushStyle,
    brushWidthNorm: Float,
    isEraserMode: Boolean,
    canUndoStroke: Boolean,
    canRedoStroke: Boolean,
    onSelectStyle: (MosaicBrushStyle) -> Unit,
    onBrushWidthChange: (Float) -> Unit,
    onToggleEraser: (Boolean) -> Unit,
    onUndoStroke: () -> Unit,
    onRedoStroke: () -> Unit,
    onCompareHoldChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row A: Undo / Redo + Before/After Compare (`100534.jpg`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onUndoStroke,
                    enabled = canUndoStroke,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo mosaic stroke",
                        tint = if (canUndoStroke) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onRedoStroke,
                    enabled = canRedoStroke,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo mosaic stroke",
                        tint = if (canRedoStroke) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Segmented Brush / Eraser Toggle + Thickness Slider (`100534.jpg`)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { onToggleEraser(false) },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (!isEraserMode) accentBlue else colors.cardFill)
                        .border(1.dp, if (!isEraserMode) accentBlue else colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Brush,
                        contentDescription = "Brush mode",
                        tint = if (!isEraserMode) Color.White else colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { onToggleEraser(true) },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isEraserMode) accentBlue else colors.cardFill)
                        .border(1.dp, if (isEraserMode) accentBlue else colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                        contentDescription = "Eraser mode",
                        tint = if (isEraserMode) Color.White else colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Slider(
                    value = brushWidthNorm,
                    onValueChange = onBrushWidthChange,
                    valueRange = 0.025f..0.14f,
                    colors = SliderDefaults.colors(
                        thumbColor = accentBlue,
                        activeTrackColor = accentBlue,
                        inactiveTrackColor = colors.border
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = CircleShape,
                color = colors.cardFill,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(36.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onCompareHoldChange(true)
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                onCompareHoldChange(false)
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Compare,
                        contentDescription = "Hold to compare",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Row B: 4-Column Grid of Privacy Blur + Creative Pattern Brushes (`100533.jpg`, `100536.jpg`)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(MosaicBrushStyle.entries, key = { it.name }) { style ->
                val sel = style == selectedStyle && !isEraserMode
                val icon = iconForMosaicStyle(style)
                val badgeTint = tintForMosaicStyle(style, accentBlue)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill)
                        .border(
                            width = if (sel) 1.5.dp else 1.dp,
                            color = if (sel) accentBlue else colors.border,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            onToggleEraser(false)
                            onSelectStyle(style)
                        }
                        .padding(vertical = 7.dp, horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = style.label,
                        tint = if (sel) accentBlue else badgeTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = style.label,
                        color = if (sel) accentBlue else colors.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Row C: `✕` / `Mosaic` / `✓`
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel mosaic", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Text(
                text = "Mosaic",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            )

            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accentBlue)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply mosaic", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun iconForMosaicStyle(style: MosaicBrushStyle): ImageVector = when (style) {
    MosaicBrushStyle.GAUSSIAN_BLUR -> Icons.Outlined.BlurOn
    MosaicBrushStyle.SQUARE_PIXELATE -> Icons.Outlined.GridView
    MosaicBrushStyle.FROSTED_GLASS -> Icons.Outlined.BlurCircular
    MosaicBrushStyle.SPARKLE_NEBULA -> Icons.Outlined.AutoAwesome
    MosaicBrushStyle.NEWSPAPER -> Icons.Outlined.Newspaper
    MosaicBrushStyle.PINK_HEARTS -> Icons.Outlined.FavoriteBorder
    MosaicBrushStyle.BLUE_CLOUDS -> Icons.Outlined.CloudQueue
    MosaicBrushStyle.FLORAL_CREAM -> Icons.Outlined.LocalFlorist
    MosaicBrushStyle.STARRY_SKY -> Icons.Outlined.StarOutline
    MosaicBrushStyle.BOTANICAL_LEAF -> Icons.Outlined.Eco
}

private fun tintForMosaicStyle(style: MosaicBrushStyle, accent: Color): Color = when (style) {
    MosaicBrushStyle.GAUSSIAN_BLUR,
    MosaicBrushStyle.SQUARE_PIXELATE,
    MosaicBrushStyle.FROSTED_GLASS,
    MosaicBrushStyle.SPARKLE_NEBULA -> accent
    MosaicBrushStyle.NEWSPAPER -> Color(0xFF9CA3AF)
    MosaicBrushStyle.PINK_HEARTS -> Color(0xFFF472B6)
    MosaicBrushStyle.BLUE_CLOUDS -> Color(0xFF60A5FA)
    MosaicBrushStyle.FLORAL_CREAM -> Color(0xFFFBBF24)
    MosaicBrushStyle.STARRY_SKY -> Color(0xFFA78BFA)
    MosaicBrushStyle.BOTANICAL_LEAF -> Color(0xFF34D399)
}
