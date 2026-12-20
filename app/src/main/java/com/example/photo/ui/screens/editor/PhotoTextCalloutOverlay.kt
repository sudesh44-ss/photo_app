package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.EditorTextAnnotation
import com.example.photo.engine.editor.PhotoTextFont
import com.example.photo.engine.editor.TextBubbleStyle
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PhotoTextSubTab(val label: String) {
    STYLE("Style"),
    FONTS("Fonts")
}

private val curatedCalloutColors = listOf(
    0xFF000000.toInt(), // Black
    0xFF71717A.toInt(), // Grey
    0xFFFFFFFF.toInt(), // White
    0xFFFF7F50.toInt(), // Coral
    0xFFEC4899.toInt(), // Pink
    0xFFF9A8D4.toInt(), // Blush
    0xFFF97316.toInt(), // Orange
    0xFFFACC15.toInt(), // Yellow
    0xFFFEF3C7.toInt(), // Cream
    0xFFD6B98C.toInt(), // Tan
    0xFF92400E.toInt(), // Brown
    0xFF65A30D.toInt()  // Olive
)

/**
 * Interactive canvas overlay for Speech-Bubble Text Overlays (`100537.jpg`, `100538.jpg`):
 * - Displays `"Tap to enter"` inside custom callout shape with 3 handles:
 *   Top-Left `✕` Delete, Top-Right `⧉` Duplicate, Bottom-Right `↻` Drag Scale+Rotate
 * - When Eyedropper mode is active, dragging across [sourceBitmap] shows a live sampled loupe & updates active text color!
 */
@Composable
fun PhotoTextCalloutCanvasOverlay(
    annotations: List<EditorTextAnnotation>,
    selectedId: Long?,
    isEyedropperActive: Boolean,
    sourceBitmap: Bitmap?,
    onSelectText: (Long) -> Unit,
    onEditTextTap: (EditorTextAnnotation) -> Unit,
    onDuplicateText: (EditorTextAnnotation) -> Unit,
    onDeleteText: (Long) -> Unit,
    onUpdateAnnotation: (EditorTextAnnotation) -> Unit,
    onEyedropperSampled: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var loupeOffset by remember { mutableStateOf<Offset?>(null) }
    var loupeColor by remember { mutableIntStateOf(0xFFFFFFFF.toInt()) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        annotations.forEach { txt ->
            val latestTxt by rememberUpdatedState(txt)
            val isSelected = txt.id == (selectedId ?: annotations.lastOrNull()?.id)
            val cx = txt.xNorm * boxW
            val cy = txt.yNorm * boxH
            val bubbleW = (196f * txt.fontScale).dp
            val bubbleH = (92f * txt.fontScale).dp

            Box(
                modifier = Modifier
                    .offset {
                        val approxW = bubbleW.toPx().roundToInt()
                        val approxH = bubbleH.toPx().roundToInt()
                        IntOffset((cx - approxW / 2f).roundToInt(), (cy - approxH / 2f).roundToInt())
                    }
                    .graphicsLayer {
                        rotationZ = txt.rotationDeg
                    }
                    .pointerInput(txt.id, boxW, boxH) {
                        var curX = latestTxt.xNorm
                        var curY = latestTxt.yNorm
                        detectDragGestures(
                            onDragStart = {
                                curX = latestTxt.xNorm
                                curY = latestTxt.yNorm
                                onSelectText(txt.id)
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                // Rotate local drag delta back into canvas world coordinates so dragging feels natural even when rotated
                                val rad = latestTxt.rotationDeg * (PI / 180.0)
                                val cosA = cos(rad).toFloat()
                                val sinA = sin(rad).toFloat()
                                val worldDx = drag.x * cosA - drag.y * sinA
                                val worldDy = drag.x * sinA + drag.y * cosA
                                curX = (curX + worldDx / boxW).coerceIn(0.06f, 0.94f)
                                curY = (curY + worldDy / boxH).coerceIn(0.06f, 0.94f)
                                onUpdateAnnotation(
                                    latestTxt.copy(
                                        xNorm = curX,
                                        yNorm = curY
                                    )
                                )
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(width = bubbleW, height = bubbleH)
                        .clickable {
                            if (isSelected) onEditTextTap(latestTxt) else onSelectText(txt.id)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Speech Bubble / Callout Background Geometry (`104071.jpg`, `104072.jpg`) — inset so handles stay outside!
                    if (txt.bubbleStyle != TextBubbleStyle.PLAIN && txt.hasBackdrop) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            val path = buildComposeCalloutPath(size, txt.bubbleStyle)
                            drawPath(path, Color(0xCC12141A))
                            drawPath(
                                path = path,
                                color = Color(txt.colorArgb),
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = if (txt.bubbleStyle == TextBubbleStyle.DASHED_BUBBLE) {
                                        PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                    } else null
                                )
                            )
                        }
                    }

                    Text(
                        text = txt.text.ifBlank { "Tap to enter" },
                        color = Color(txt.colorArgb).copy(alpha = if (txt.text.isBlank()) 0.78f else 1f),
                        fontSize = (15f * txt.fontScale).coerceIn(11f, 36f).sp,
                        fontFamily = composeFontFamilyFor(txt.fontStyle),
                        fontWeight = FontWeight(txt.fontStyle.weightValue.coerceIn(100, 900)),
                        fontStyle = if (txt.fontStyle.isItalic) FontStyle.Italic else FontStyle.Normal,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                    )

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                                .border(1.25.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                        )

                        // Top-Left `✕` Delete Handle (`100537.jpg`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xEE14161D))
                                .border(1.dp, Color.White, CircleShape)
                                .clickable { onDeleteText(txt.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Delete text", tint = Color.White, modifier = Modifier.size(14.dp))
                        }

                        // Top-Right `⧉` Duplicate Handle (`100537.jpg`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xEE14161D))
                                .border(1.dp, Color.White, CircleShape)
                                .clickable { onDuplicateText(latestTxt) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate text", tint = Color.White, modifier = Modifier.size(13.dp))
                        }

                        // Bottom-Right `↻` Rotate & Resize Drag Handle (`100537.jpg`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3B82F6))
                                .border(1.dp, Color.White, CircleShape)
                                .pointerInput(txt.id) {
                                    var curScale = latestTxt.fontScale
                                    var curRot = latestTxt.rotationDeg
                                    detectDragGestures(
                                        onDragStart = {
                                            curScale = latestTxt.fontScale
                                            curRot = latestTxt.rotationDeg
                                        },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val delta = (drag.x + drag.y) * 0.005f
                                            curScale = (curScale + delta).coerceIn(0.6f, 2.8f)
                                            val rotDelta = (drag.x - drag.y) * 0.25f
                                            curRot = (curRot + rotDelta) % 360f
                                            onUpdateAnnotation(latestTxt.copy(fontScale = curScale, rotationDeg = curRot))
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rotate and resize", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Canvas Pixel Eyedropper (`100537.jpg`)
        if (isEyedropperActive && sourceBitmap != null && !sourceBitmap.isRecycled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(sourceBitmap, boxW, boxH) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                loupeOffset = offset
                                val sampled = sampleBitmapPixel(sourceBitmap, offset.x / boxW, offset.y / boxH)
                                loupeColor = sampled
                                onEyedropperSampled(sampled, false)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val offset = change.position
                                loupeOffset = offset
                                val sampled = sampleBitmapPixel(sourceBitmap, offset.x / boxW, offset.y / boxH)
                                loupeColor = sampled
                                onEyedropperSampled(sampled, false)
                            },
                            onDragEnd = {
                                onEyedropperSampled(loupeColor, true)
                                loupeOffset = null
                            },
                            onDragCancel = { loupeOffset = null }
                        )
                    }
            ) {
                loupeOffset?.let { pt ->
                    Surface(
                        shape = CircleShape,
                        color = Color(loupeColor),
                        border = BorderStroke(3.dp, Color.White),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .offset { IntOffset((pt.x - 24.dp.toPx()).roundToInt(), (pt.y - 56.dp.toPx()).roundToInt()) }
                            .size(44.dp)
                    ) {}
                }
            }
        }
    }
}

/**
 * Speech-Bubble `Style` (7 callout shapes) + `Fonts` (9 typography cards) + Spectrum Wheel + Eyedropper Panel (`100537.jpg` & `100538.jpg`).
 */
@Composable
fun PhotoTextCalloutPanel(
    selectedAnnotation: EditorTextAnnotation?,
    isEyedropperActive: Boolean,
    onToggleEyedropper: () -> Unit,
    onSelectColor: (Int) -> Unit,
    onSelectBubbleStyle: (TextBubbleStyle) -> Unit,
    onSelectFont: (PhotoTextFont) -> Unit,
    onAddNewTextBox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = Color(0xFF3B82F6)
    var subTab by remember { mutableStateOf(PhotoTextSubTab.STYLE) }
    var showSpectrumRow by remember { mutableStateOf(false) }
    var spectrumHue by remember { mutableFloatStateOf(210f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showSpectrumRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.hsv(spectrumHue, 0.9f, 0.95f))
                        .border(1.5.dp, colors.textPrimary, CircleShape)
                )
                Slider(
                    value = spectrumHue,
                    onValueChange = { hue ->
                        spectrumHue = hue
                        onSelectColor(Color.hsv(hue, 0.9f, 0.96f).toArgb())
                    },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.hsv(spectrumHue, 0.9f, 0.96f),
                        activeTrackColor = Color.hsv(spectrumHue, 0.9f, 0.96f)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Row A: Color Spectrum Wheel + Eyedropper + Curated Swatches (`100537.jpg`)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                // Custom Color Spectrum Wheel (`100537.jpg`)
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                            )
                        )
                        .border(1.5.dp, if (showSpectrumRow) colors.textPrimary else colors.border, CircleShape)
                        .clickable { showSpectrumRow = !showSpectrumRow }
                )
            }

            item {
                // Eyedropper (`💉`) Canvas Color Picker (`100537.jpg`)
                IconButton(
                    onClick = onToggleEyedropper,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (isEyedropperActive) accentBlue else colors.cardFill)
                        .border(1.dp, if (isEyedropperActive) accentBlue else colors.border, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Colorize,
                        contentDescription = "Eyedropper color picker",
                        tint = if (isEyedropperActive) Color.White else colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            items(curatedCalloutColors) { argb ->
                val sel = selectedAnnotation?.colorArgb == argb
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (sel) 2.5.dp else 1.dp,
                            color = if (sel) accentBlue else colors.border,
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(argb) }
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.cardFill,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.clickable(onClick = onAddNewTextBox)
                ) {
                    Text(
                        text = "+ Text",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Row B: Active Sub-Tab (`Style` 7 Callouts vs `Fonts` 9 Typography Cards)
        when (subTab) {
            PhotoTextSubTab.STYLE -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(TextBubbleStyle.entries, key = { it.name }) { style ->
                        val sel = selectedAnnotation?.bubbleStyle == style
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill)
                                .border(1.dp, if (sel) accentBlue else colors.border, RoundedCornerShape(12.dp))
                                .clickable { onSelectBubbleStyle(style) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Canvas(modifier = Modifier.size(width = 40.dp, height = 24.dp)) {
                                if (style == TextBubbleStyle.PLAIN) {
                                    drawRoundRect(colors.textSecondary.copy(alpha = 0.35f), style = Stroke(1.2.dp.toPx()))
                                } else {
                                    val p = buildComposeCalloutPath(size, style)
                                    drawPath(
                                        p,
                                        color = if (sel) accentBlue else colors.textPrimary,
                                        style = Stroke(
                                            width = 1.5.dp.toPx(),
                                            pathEffect = if (style == TextBubbleStyle.DASHED_BUBBLE) {
                                                PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                                            } else null
                                        )
                                    )
                                }
                            }
                            Text(
                                text = style.label,
                                fontSize = 10.sp,
                                color = if (sel) accentBlue else colors.textSecondary,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            PhotoTextSubTab.FONTS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(PhotoTextFont.entries, key = { it.name }) { font ->
                        val sel = selectedAnnotation?.fontStyle == font
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill)
                                .border(1.dp, if (sel) accentBlue else colors.border, RoundedCornerShape(12.dp))
                                .clickable { onSelectFont(font) }
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "Aa",
                                fontFamily = composeFontFamilyFor(font),
                                fontWeight = FontWeight(font.weightValue.coerceIn(100, 900)),
                                fontStyle = if (font.isItalic) FontStyle.Italic else FontStyle.Normal,
                                color = if (sel) accentBlue else colors.textPrimary,
                                fontSize = 14.sp
                            )
                            Text(
                                text = font.label,
                                color = if (sel) accentBlue else colors.textSecondary,
                                fontSize = 9.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Row C: `Style` | `Fonts` Toggle Pill (`100537.jpg` & `100538.jpg`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PhotoTextSubTab.entries.forEach { tab ->
                    val sel = subTab == tab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) accentBlue else Color.Transparent)
                            .clickable { subTab = tab }
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (sel) Color.White else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun sampleBitmapPixel(bitmap: Bitmap, xNorm: Float, yNorm: Float): Int {
    val px = (xNorm.coerceIn(0f, 0.999f) * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
    val py = (yNorm.coerceIn(0f, 0.999f) * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
    return bitmap.getPixel(px, py)
}

private fun composeFontFamilyFor(font: PhotoTextFont): FontFamily = when (font) {
    PhotoTextFont.SERIF -> FontFamily.Serif
    PhotoTextFont.HANDWRITTEN, PhotoTextFont.SCRIPT, PhotoTextFont.PLAYFUL -> FontFamily.Cursive
    PhotoTextFont.MONOSPACE -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

private fun buildComposeCalloutPath(size: Size, style: TextBubbleStyle): Path {
    val w = size.width
    val h = size.height
    val path = Path()
    when (style) {
        TextBubbleStyle.PLAIN -> {
            val r = minOf(w, h) * 0.20f
            path.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, r, r))
        }
        TextBubbleStyle.ROUNDED_SPEECH -> {
            val r = minOf(w, h) * 0.28f
            val bodyH = h * 0.78f
            val body = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, bodyH, r, r))
            }
            val tail = Path().apply {
                // Slightly overlap into the body so PathOperation.Union produces ONE seamless contour
                moveTo(w * 0.26f, bodyH - r * 0.35f)
                lineTo(w * 0.20f, h)
                lineTo(w * 0.44f, bodyH - r * 0.35f)
                close()
            }
            return Path.combine(PathOperation.Union, body, tail)
        }
        TextBubbleStyle.DASHED_BUBBLE -> {
            val r = minOf(w, h) * 0.26f
            path.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, r, r))
        }
        TextBubbleStyle.TAG_CALLOUT -> {
            val notch = minOf(w * 0.16f, h * 0.45f)
            path.moveTo(notch, 0f)
            path.lineTo(w - notch * 0.35f, 0f)
            path.lineTo(w, h * 0.5f)
            path.lineTo(w - notch * 0.35f, h)
            path.lineTo(notch, h)
            path.lineTo(0f, h * 0.5f)
            path.close()
        }
        TextBubbleStyle.OVAL_BUBBLE -> {
            path.addOval(Rect(0f, 0f, w, h))
        }
        TextBubbleStyle.THOUGHT_CLOUD -> {
            val cx = w * 0.5f
            val cy = h * 0.5f
            // Solid central core unioned with 8 rounded outer lobes -> ZERO internal overlapping circles!
            var unified = Path().apply {
                addOval(Rect(cx - w * 0.34f, cy - h * 0.30f, cx + w * 0.34f, cy + h * 0.30f))
            }
            val bumps = 8
            val radX = minOf(w, h) * 0.28f
            val radY = minOf(w, h) * 0.25f
            for (i in 0 until bumps) {
                val ang = 2.0 * PI * i / bumps
                val bx = cx + (cos(ang) * w * 0.30f).toFloat()
                val by = cy + (sin(ang) * h * 0.26f).toFloat()
                val lobe = Path().apply {
                    addOval(Rect(bx - radX, by - radY, bx + radX, by + radY))
                }
                unified = Path.combine(PathOperation.Union, unified, lobe)
            }
            return unified
        }
        TextBubbleStyle.COMIC_BURST -> {
            val spikes = 16
            val cx = w * 0.5f
            val cy = h * 0.5f
            for (i in 0 until spikes) {
                val ang = 2.0 * PI * i / spikes
                val mul = if (i % 2 == 0) 0.5f else 0.37f
                val px = cx + (cos(ang) * w * mul).toFloat()
                val py = cy + (sin(ang) * h * mul).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
        }
    }
    return path
}
