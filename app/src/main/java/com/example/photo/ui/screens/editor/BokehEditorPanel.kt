package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.BokehFlareMode
import com.example.photo.engine.editor.BokehParams
import com.example.photo.engine.editor.BokehShapeMode
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive 120fps Layered GPU Bokeh Preview & Focus Overlay (`103414.jpg`):
 * - Pre-computes ONE cached blurred copy of [baseBitmap] and composites it over the sharp image
 *   with a silky 5-stop feathered `BlendMode.DstOut` mask so dragging `0%..100%`, 1-finger panning,
 *   and 2-finger pinch/rotate run at 120fps with zero per-frame CPU blur recomputation.
 * - Auto-fades the white dashed focus guide ring smoothly 600ms after releasing fingers.
 */
@Composable
fun BokehFocusCanvasOverlay(
    baseBitmap: Bitmap?,
    params: BokehParams,
    isSliderScrubbing: Boolean,
    showPinchHintCoachmark: Boolean,
    onDismissPinchHint: () -> Unit,
    onParamsChange: (BokehParams) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f) }

    val latestParams by rememberUpdatedState(params)
    val latestOnParamsChange by rememberUpdatedState(onParamsChange)

    var cachedBlurBitmap by remember(baseBitmap) { mutableStateOf<Bitmap?>(null) }
    var isTouchingGuide by remember { mutableStateOf(false) }
    var interactionPulse by remember { mutableIntStateOf(0) }
    var guideBright by remember { mutableStateOf(true) }

    LaunchedEffect(baseBitmap) {
        val src = baseBitmap
        if (src == null || src.isRecycled) {
            cachedBlurBitmap = null
            return@LaunchedEffect
        }
        val blur = withContext(Dispatchers.Default) {
            ImageEditorPipeline.createFastBlurBitmap(src, 22f)
        }
        val old = cachedBlurBitmap
        cachedBlurBitmap = blur
        if (old != null && old !== blur && !old.isRecycled) old.recycle()
    }

    DisposableEffect(baseBitmap) {
        onDispose {
            cachedBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedBlurBitmap = null
        }
    }

    LaunchedEffect(isTouchingGuide, isSliderScrubbing, interactionPulse) {
        if (isTouchingGuide || isSliderScrubbing) {
            guideBright = true
        } else {
            guideBright = true
            delay(600L)
            guideBright = false
        }
    }

    val guideAlpha by animateFloatAsState(
        targetValue = if (guideBright) 0.90f else 0.25f,
        animationSpec = tween(240),
        label = "bokeh_guide_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(params.shapeMode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isTouchingGuide = true
                    interactionPulse += 1
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break

                            val zoom = if (pressed >= 2) event.calculateZoom() else 1f
                            val rot = if (pressed >= 2) event.calculateRotation() else 0f
                            val pan = event.calculatePan()

                            if (pan != Offset.Zero || zoom != 1f || rot != 0f) {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val cur = latestParams
                                val nextCx = (cur.centerX + pan.x / w).coerceIn(0.05f, 0.95f)
                                val nextCy = (cur.centerY + pan.y / h).coerceIn(0.05f, 0.95f)
                                val updated = cur
                                    .scaledBy(zoom)
                                    .copy(
                                        enabled = true,
                                        centerX = nextCx,
                                        centerY = nextCy,
                                        rotationDeg = (cur.rotationDeg + rot) % 360f
                                    )
                                latestOnParamsChange(updated)
                                interactionPulse += 1
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } finally {
                        isTouchingGuide = false
                        interactionPulse += 1
                    }
                }
            }
    ) {
        // GPU-composited Feathered Blur Layer (pre-blurred bitmap punched out softly inside focus area)
        val blurBmp = cachedBlurBitmap
        val intensityAlpha = if (params.isActive) (params.blurIntensity / 100f).coerceIn(0f, 1f) else 0f
        if (blurBmp != null && !blurBmp.isRecycled && intensityAlpha > 0.01f) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                val w = size.width
                val h = size.height
                val cx = params.centerX * w
                val cy = params.centerY * h

                drawImage(
                    image = blurBmp.asImageBitmap(),
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(blurBmp.width, blurBmp.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                    alpha = intensityAlpha
                )

                // Silky multi-stop feathered DstOut mask matching DSLR optical falloff (`0.56 -> 1.52`)
                val featherStops = arrayOf(
                    0.00f to Color.Black,
                    0.44f to Color.Black,
                    0.66f to Color.Black.copy(alpha = 0.72f),
                    0.84f to Color.Black.copy(alpha = 0.26f),
                    0.95f to Color.Black.copy(alpha = 0.06f),
                    1.00f to Color.Transparent
                )

                when (params.shapeMode) {
                    BokehShapeMode.CIRCLE -> {
                        val outerR = (params.radiusX.coerceAtLeast(0.06f) * h * 1.48f).coerceAtLeast(24f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = featherStops,
                                center = Offset(cx, cy),
                                radius = outerR
                            ),
                            radius = outerR,
                            center = Offset(cx, cy),
                            blendMode = BlendMode.DstOut
                        )
                    }
                    BokehShapeMode.OVAL -> {
                        val rx = (params.radiusX.coerceAtLeast(0.06f) * w * 1.48f).coerceAtLeast(24f)
                        val ry = (params.radiusY.coerceAtLeast(0.06f) * h * 1.48f).coerceAtLeast(24f)
                        val unitR = min(rx, ry)
                        rotate(degrees = params.rotationDeg, pivot = Offset(cx, cy)) {
                            scale(scaleX = rx / unitR, scaleY = ry / unitR, pivot = Offset(cx, cy)) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colorStops = featherStops,
                                        center = Offset(cx, cy),
                                        radius = unitR
                                    ),
                                    radius = unitR,
                                    center = Offset(cx, cy),
                                    blendMode = BlendMode.DstOut
                                )
                            }
                        }
                    }
                    BokehShapeMode.LINEAR -> {
                        val halfSpan = (params.radiusY.coerceAtLeast(0.05f) * h * 1.48f).coerceAtLeast(24f)
                        val bandStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.08f to Color.Black.copy(alpha = 0.14f),
                            0.24f to Color.Black.copy(alpha = 0.78f),
                            0.38f to Color.Black,
                            0.62f to Color.Black,
                            0.76f to Color.Black.copy(alpha = 0.78f),
                            0.92f to Color.Black.copy(alpha = 0.14f),
                            1.00f to Color.Transparent
                        )
                        rotate(degrees = params.rotationDeg, pivot = Offset(cx, cy)) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = bandStops,
                                    startY = cy - halfSpan,
                                    endY = cy + halfSpan
                                ),
                                topLeft = Offset(-w, cy - halfSpan),
                                size = Size(w * 3f, halfSpan * 2f),
                                blendMode = BlendMode.DstOut
                            )
                        }
                    }
                }

                // Live flare sparkles preview outside focus zone when Star / Circle / Heart selected
                if (params.flareMode != BokehFlareMode.NONE && intensityAlpha > 0.12f) {
                    val flareR = (min(w, h) * 0.024f * (0.45f + intensityAlpha * 0.75f)).coerceIn(8f, 30f)
                    val flareAlpha = (0.28f + intensityAlpha * 0.32f).coerceAtMost(0.65f)
                    val seeds = listOf(
                        0.18f to 0.16f, 0.82f to 0.19f, 0.14f to 0.42f,
                        0.86f to 0.48f, 0.20f to 0.78f, 0.79f to 0.82f
                    )
                    seeds.forEach { (sx, sy) ->
                        val fx = sx * w
                        val fy = sy * h
                        val distToCenterNorm = ((fx - cx) / w) * ((fx - cx) / w) + ((fy - cy) / h) * ((fy - cy) / h)
                        if (distToCenterNorm > (params.radiusX * params.radiusX * 0.85f)) {
                            when (params.flareMode) {
                                BokehFlareMode.CIRCLE_DOTS -> {
                                    drawCircle(
                                        color = Color.White.copy(alpha = flareAlpha * 0.45f),
                                        radius = flareR,
                                        center = Offset(fx, fy)
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = flareAlpha),
                                        radius = flareR,
                                        center = Offset(fx, fy),
                                        style = Stroke(width = 1.4.dp.toPx())
                                    )
                                }
                                BokehFlareMode.STAR -> {
                                    val star = buildPreviewStarPath(fx, fy, flareR * 1.1f, flareR * 0.26f)
                                    drawPath(star, color = Color.White.copy(alpha = flareAlpha))
                                }
                                BokehFlareMode.HEART -> {
                                    val heart = buildPreviewHeartPath(fx, fy, flareR)
                                    drawPath(heart, color = Color(0xFFFFB6D9).copy(alpha = flareAlpha))
                                }
                                BokehFlareMode.NONE -> Unit
                            }
                        }
                    }
                }
            }
        }

        // Auto-fading DSLR Guide Overlay (`0.90f` active -> `0.25f` settled 600ms after lift)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = params.centerX * size.width
            val cy = params.centerY * size.height
            val guideColor = Color.White.copy(alpha = guideAlpha)
            val outerGuide = Color.White.copy(alpha = guideAlpha * 0.42f)
            val stroke = Stroke(width = 1.6.dp.toPx())
            val outerStroke = Stroke(width = 1.3.dp.toPx(), pathEffect = dashEffect)

            when (params.shapeMode) {
                BokehShapeMode.CIRCLE -> {
                    val rPx = params.radiusX * size.height
                    drawCircle(guideColor, radius = rPx, center = Offset(cx, cy), style = stroke)
                    drawCircle(outerGuide, radius = rPx * 1.38f, center = Offset(cx, cy), style = outerStroke)
                }
                BokehShapeMode.OVAL -> {
                    val rx = params.radiusX * size.width
                    val ry = params.radiusY * size.height
                    rotate(degrees = params.rotationDeg, pivot = Offset(cx, cy)) {
                        drawOval(
                            color = guideColor,
                            topLeft = Offset(cx - rx, cy - ry),
                            size = Size(rx * 2f, ry * 2f),
                            style = stroke
                        )
                        drawOval(
                            color = outerGuide,
                            topLeft = Offset(cx - rx * 1.35f, cy - ry * 1.35f),
                            size = Size(rx * 2.7f, ry * 2.7f),
                            style = outerStroke
                        )
                    }
                }
                BokehShapeMode.LINEAR -> {
                    val halfBand = params.radiusY * size.height
                    rotate(degrees = params.rotationDeg, pivot = Offset(cx, cy)) {
                        drawLine(guideColor, Offset(-size.width, cy - halfBand), Offset(size.width * 2f, cy - halfBand), strokeWidth = 1.6.dp.toPx())
                        drawLine(guideColor, Offset(-size.width, cy + halfBand), Offset(size.width * 2f, cy + halfBand), strokeWidth = 1.6.dp.toPx())
                        drawLine(outerGuide, Offset(-size.width, cy - halfBand * 1.4f), Offset(size.width * 2f, cy - halfBand * 1.4f), strokeWidth = 1.3.dp.toPx(), pathEffect = dashEffect)
                        drawLine(outerGuide, Offset(-size.width, cy + halfBand * 1.4f), Offset(size.width * 2f, cy + halfBand * 1.4f), strokeWidth = 1.3.dp.toPx(), pathEffect = dashEffect)
                    }
                }
            }
            drawCircle(Color.White.copy(alpha = guideAlpha), radius = 4.5.dp.toPx(), center = Offset(cx, cy))
        }

        // 1st-Time Interactive Pinch Gesture Coachmark (`100524.jpg`)
        AnimatedVisibility(
            visible = showPinchHintCoachmark,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val inf = rememberInfiniteTransition(label = "bokeh_pinch_hint")
            val pulse by inf.animateFloat(
                initialValue = 0.90f,
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "pinch_pulse"
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (colors.isDark) Color(0xEC14161D) else Color(0xF5FFFFFF),
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Pinch,
                        contentDescription = null,
                        tint = Color(0xFF3B82F6),
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    )
                    Text(
                        text = "Bokeh",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Pinch to zoom in or out to adjust the bokeh area.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = onDismissPinchHint,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF3B82F6),
                            contentColor = Color.White
                        )
                    ) {
                        Text("Got it", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun buildPreviewStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
    val path = Path()
    for (i in 0 until 12) {
        val ang = Math.toRadians(i * 30.0 - 90.0)
        val r = if (i % 2 == 0) outerR else innerR
        val px = cx + (cos(ang) * r).toFloat()
        val py = cy + (sin(ang) * r).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    return path
}

private fun buildPreviewHeartPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy + r * 0.8f)
    cubicTo(cx - r * 1.2f, cy + r * 0.1f, cx - r * 1.05f, cy - r * 0.9f, cx, cy - r * 0.25f)
    cubicTo(cx + r * 1.05f, cy - r * 0.9f, cx + r * 1.2f, cy + r * 0.1f, cx, cy + r * 0.8f)
    close()
}

/**
 * Bottom Controls Panel for `Bokeh` (`100524.jpg`–`100529.jpg`):
 * - Blur intensity slider (`0%..100%`)
 * - 4 Mode selectors (`Circle`, `Oval`, `Linear`, and `No flares` -> `Star` -> `Dots` cycle)
 * - Bottom `✕` / `Bokeh` / `✓` row
 */
@Composable
fun BokehEditorPanel(
    params: BokehParams,
    onParamsChange: (BokehParams) -> Unit,
    onScrubStateChange: (Boolean) -> Unit = {},
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = Color(0xFF3B82F6)
    val latestParams by rememberUpdatedState(params)
    val latestOnParamsChange by rememberUpdatedState(onParamsChange)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Middle Row: Blur Intensity Slider (`0%..100%`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.BlurOn,
                contentDescription = "Blur intensity",
                tint = colors.textSecondary,
                modifier = Modifier.size(19.dp)
            )
            Slider(
                value = params.blurIntensity,
                onValueChange = {
                    onScrubStateChange(true)
                    latestOnParamsChange(latestParams.copy(enabled = true, blurIntensity = it))
                },
                onValueChangeFinished = { onScrubStateChange(false) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = accentBlue,
                    activeTrackColor = accentBlue,
                    inactiveTrackColor = colors.border
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${params.blurIntensity.roundToInt()}%",
                color = accentBlue,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }

        // Bottom 4-Mode Selector (`Circle`, `Oval`, `Linear`, Flare Shape Toggle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BokehShapeMode.entries.forEach { shapeMode ->
                val sel = params.shapeMode == shapeMode
                val icon: ImageVector = when (shapeMode) {
                    BokehShapeMode.CIRCLE -> Icons.Outlined.RadioButtonUnchecked
                    BokehShapeMode.OVAL -> Icons.Outlined.Circle
                    BokehShapeMode.LINEAR -> Icons.Outlined.HorizontalRule
                }
                BokehModeCard(
                    icon = icon,
                    label = shapeMode.label,
                    selected = sel,
                    accent = accentBlue,
                    onClick = { onParamsChange(params.copy(enabled = true, shapeMode = shapeMode)) },
                    modifier = Modifier.weight(1f)
                )
            }

            val flareActive = params.flareMode != BokehFlareMode.NONE
            val flareIcon = when (params.flareMode) {
                BokehFlareMode.NONE -> Icons.Outlined.AutoAwesome
                BokehFlareMode.STAR -> Icons.Outlined.StarOutline
                BokehFlareMode.CIRCLE_DOTS -> Icons.Outlined.Circle
                BokehFlareMode.HEART -> Icons.Outlined.FavoriteBorder
            }
            BokehModeCard(
                icon = flareIcon,
                label = params.flareMode.label,
                selected = flareActive,
                accent = accentBlue,
                onClick = {
                    onParamsChange(params.copy(enabled = true, flareMode = params.flareMode.next()))
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Bottom `✕` / `Bokeh` / `✓` row (`100524.jpg`–`100529.jpg`)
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
                Icon(Icons.Rounded.Close, contentDescription = "Cancel bokeh", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Text(
                text = "Bokeh",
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
                Icon(Icons.Rounded.Check, contentDescription = "Apply bokeh", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun BokehModeCard(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.cardFill)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else colors.border,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accent else colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (selected) accent else colors.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
