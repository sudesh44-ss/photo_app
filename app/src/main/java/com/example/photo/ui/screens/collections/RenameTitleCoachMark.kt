package com.example.photo.ui.screens.collections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * First-time blurred-backdrop spotlight coach mark (`103896.jpg`) shown inside Videos folder
 * when a random/gibberish filename is detected (`hasSeenRandomTitleHint == false`).
 */
@Composable
fun RenameTitleCoachMark(
    visible: Boolean,
    targetBoundsInRoot: Rect?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val arrowProgress = remember { Animatable(0f) }

    LaunchedEffect(visible, targetBoundsInRoot) {
        if (visible && targetBoundsInRoot != null) {
            arrowProgress.snapTo(0f)
            arrowProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
    }

    AnimatedVisibility(
        visible = visible && targetBoundsInRoot != null,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        val target = targetBoundsInRoot ?: return@AnimatedVisibility
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val padPx = with(density) { 8.dp.toPx() }
            val cutoutRect = Rect(
                left = (target.left - padPx).coerceAtLeast(0f),
                top = (target.top - padPx).coerceAtLeast(0f),
                right = (target.right + padPx).coerceAtMost(containerW),
                bottom = (target.bottom + padPx).coerceAtMost(containerH)
            )

            val placeCopyBelowTarget = cutoutRect.center.y < containerH * 0.50f
            val copyAnchorY = if (placeCopyBelowTarget) {
                (cutoutRect.bottom + with(density) { 78.dp.toPx() }).coerceAtMost(containerH * 0.62f)
            } else {
                (cutoutRect.top - with(density) { 210.dp.toPx() }).coerceAtLeast(containerH * 0.22f)
            }

            // Fullscreen dimmed spotlight cutout + animated curved arrow (`103896.jpg`)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.66f))

                val radiusPx = 14.dp.toPx()
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = cutoutRect.topLeft,
                    size = Size(cutoutRect.width, cutoutRect.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.72f),
                    topLeft = cutoutRect.topLeft,
                    size = Size(cutoutRect.width, cutoutRect.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Curved hand-drawn style arrow pointing cleanly toward spotlighted button
                val arrowStart = if (placeCopyBelowTarget) {
                    Offset(containerW * 0.5f, copyAnchorY - 12.dp.toPx())
                } else {
                    Offset(containerW * 0.5f, copyAnchorY + 150.dp.toPx())
                }
                val arrowEnd = Offset(
                    x = cutoutRect.center.x,
                    y = if (placeCopyBelowTarget) cutoutRect.bottom + 8.dp.toPx() else cutoutRect.top - 8.dp.toPx()
                )
                val ctrlX = if (arrowEnd.x < containerW * 0.5f) {
                    (arrowStart.x + arrowEnd.x) * 0.5f - 48.dp.toPx()
                } else {
                    (arrowStart.x + arrowEnd.x) * 0.5f + 48.dp.toPx()
                }
                val ctrlY = (arrowStart.y + arrowEnd.y) * 0.5f

                val fullPath = Path().apply {
                    moveTo(arrowStart.x, arrowStart.y)
                    quadraticTo(ctrlX, ctrlY, arrowEnd.x, arrowEnd.y)
                }
                val segPath = Path()
                val pm = PathMeasure()
                pm.setPath(fullPath, false)
                pm.getSegment(0f, pm.length * arrowProgress.value, segPath, startWithMoveTo = true)

                drawPath(
                    path = segPath,
                    color = Color.White.copy(alpha = 0.92f),
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                if (arrowProgress.value > 0.88f) {
                    val headAngle = atan2(arrowEnd.y - ctrlY, arrowEnd.x - ctrlX)
                    val wingLen = 10.dp.toPx()
                    val spread = (28.0 * PI / 180.0).toFloat()
                    val leftWing = Offset(
                        arrowEnd.x - wingLen * cos(headAngle - spread),
                        arrowEnd.y - wingLen * sin(headAngle - spread)
                    )
                    val rightWing = Offset(
                        arrowEnd.x - wingLen * cos(headAngle + spread),
                        arrowEnd.y - wingLen * sin(headAngle + spread)
                    )
                    val headPath = Path().apply {
                        moveTo(leftWing.x, leftWing.y)
                        lineTo(arrowEnd.x, arrowEnd.y)
                        lineTo(rightWing.x, rightWing.y)
                    }
                    drawPath(
                        path = headPath,
                        color = Color.White.copy(alpha = 0.92f),
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            // Top-left `×` dismiss icon (`103896.jpg`)
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss hint",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            // Hint Title, Body & `Got it` White Pill Button (`103896.jpg`)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, copyAnchorY.roundToInt()) }
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Give it a clean title",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Rename random files to something meaningful to keep your library neat and enhance your viewing experience.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        text = "Got it",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
