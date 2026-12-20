package com.example.photo.ui.screens.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/**
 * Computes the bubble-local X coordinate of the upward-pointing triangular beak tip,
 * anchored near the right edge of the target pill and clamped within safe bounds of the bubble.
 */
internal fun computeCoachmarkPointerTipX(
    targetRightPx: Float,
    bubbleLeftPx: Float,
    bubbleWidthPx: Float,
    cornerRadiusPx: Float,
    beakWidthPx: Float,
    insetFromTargetRightPx: Float
): Float {
    val halfBeak = beakWidthPx / 2f
    val minTipX = cornerRadiusPx + halfBeak + 4f
    val maxTipX = (bubbleWidthPx - cornerRadiusPx - halfBeak - 4f).coerceAtLeast(minTipX)
    val desiredTipX = (targetRightPx - insetFromTargetRightPx) - bubbleLeftPx
    return desiredTipX.coerceIn(minTipX, maxTipX)
}

/**
 * Custom rounded speech-bubble shape with an integrated upward-pointing triangular beak.
 */
internal fun buildFoldersInsightsBubbleShape(
    cornerRadiusPx: Float,
    beakWidthPx: Float,
    beakHeightPx: Float,
    pointerTipX: Float
): GenericShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val topY = beakHeightPx.coerceAtMost(h * 0.35f)
    val r = cornerRadiusPx.coerceIn(0f, minOf(w, (h - topY)) / 2f)
    val halfBeak = beakWidthPx / 2f
    val clampedTipX = pointerTipX.coerceIn(r + halfBeak + 2f, (w - r - halfBeak - 2f).coerceAtLeast(r + halfBeak + 2f))

    moveTo(r, topY)
    lineTo((clampedTipX - halfBeak).coerceAtLeast(r), topY)
    lineTo(clampedTipX, 0f)
    lineTo((clampedTipX + halfBeak).coerceAtMost(w - r), topY)
    lineTo(w - r, topY)
    arcTo(
        rect = Rect(w - 2f * r, topY, w, topY + 2f * r),
        startAngleDegrees = -90f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    lineTo(w, h - r)
    arcTo(
        rect = Rect(w - 2f * r, h - 2f * r, w, h),
        startAngleDegrees = 0f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    lineTo(r, h)
    arcTo(
        rect = Rect(0f, h - 2f * r, 2f * r, h),
        startAngleDegrees = 90f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    lineTo(0f, topY + r)
    arcTo(
        rect = Rect(0f, topY, 2f * r, topY + 2f * r),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    close()
}

/**
 * 1st-time spotlight scrim + Frosted Liquid Glass upward-pointing speech-bubble coachmark
 * pointing directly at the "Folders & Insights" pill on Scan & Library Access.
 */
@Composable
fun FoldersInsightsCoachmarkOverlay(
    visible: Boolean,
    targetBounds: Rect?,
    containerWidthPx: Int,
    onOpenFolders: () -> Unit,
    onDismissTour: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f

    AnimatedVisibility(
        visible = visible && targetBounds != null && containerWidthPx > 0,
        enter = fadeIn(tween(240)) + scaleIn(
            initialScale = 0.94f,
            transformOrigin = TransformOrigin(0.75f, 0.4f),
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ),
        exit = fadeOut(tween(180)) + scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(180)
        ),
        modifier = modifier.fillMaxSize()
    ) {
        val bounds = targetBounds ?: return@AnimatedVisibility
        val infiniteTransition = rememberInfiniteTransition(label = "foldersSpotlightPulse")
        val glowAlpha by infiniteTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "spotlightGlowAlpha"
        )

        val padPx = with(density) { 4.dp.toPx() }
        val cutoutCornerPx = with(density) { 28.dp.toPx() }
        val ringStrokePx = with(density) { 1.75.dp.toPx() }
        val horizontalMarginPx = with(density) { 20.dp.toPx() }
        val bubbleWidthPx = (containerWidthPx - horizontalMarginPx * 2f).coerceAtLeast(1f)
        val bubbleCornerPx = with(density) { 20.dp.toPx() }
        val beakWidthPx = with(density) { 22.dp.toPx() }
        val beakHeightPx = with(density) { 14.dp.toPx() }
        val insetFromRightPx = with(density) { 56.dp.toPx() }
        val verticalGapPx = with(density) { 10.dp.toPx() }

        val pointerTipX = computeCoachmarkPointerTipX(
            targetRightPx = bounds.right,
            bubbleLeftPx = horizontalMarginPx,
            bubbleWidthPx = bubbleWidthPx,
            cornerRadiusPx = bubbleCornerPx,
            beakWidthPx = beakWidthPx,
            insetFromTargetRightPx = insetFromRightPx
        )

        val bubbleShape = buildFoldersInsightsBubbleShape(
            cornerRadiusPx = bubbleCornerPx,
            beakWidthPx = beakWidthPx,
            beakHeightPx = beakHeightPx,
            pointerTipX = pointerTipX
        )

        val emeraldAccent = if (isDarkSurface) Color(0xFF34D399) else Color(0xFF16A34A)
        val bubbleSurface = if (isDarkSurface) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF161B24).copy(alpha = 0.96f),
                    Color(0xFF0E1218).copy(alpha = 0.97f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFFFFFFFF).copy(alpha = 0.98f),
                    Color(0xFFF4F7F6).copy(alpha = 0.98f)
                )
            )
        }
        val bubbleBorder = if (isDarkSurface) {
            Brush.verticalGradient(
                listOf(
                    emeraldAccent.copy(alpha = 0.52f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    emeraldAccent.copy(alpha = 0.42f),
                    Color(0xFF0F172A).copy(alpha = 0.10f)
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bounds) {
                    detectTapGestures { offset ->
                        val cutoutTapArea = Rect(
                            left = bounds.left - padPx,
                            top = bounds.top - padPx,
                            right = bounds.right + padPx,
                            bottom = bounds.bottom + padPx
                        )
                        if (cutoutTapArea.contains(offset)) {
                            onOpenFolders()
                        }
                    }
                }
        ) {
            // Dimmed scrim with rounded clear cutout + pulsing frosted highlight ring
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.58f))

                val cutoutLeft = bounds.left - padPx
                val cutoutTop = bounds.top - padPx
                val cutoutWidth = bounds.width + padPx * 2f
                val cutoutHeight = bounds.height + padPx * 2f

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(cutoutLeft, cutoutTop),
                    size = Size(cutoutWidth, cutoutHeight),
                    cornerRadius = CornerRadius(cutoutCornerPx, cutoutCornerPx),
                    blendMode = BlendMode.Clear
                )

                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            emeraldAccent.copy(alpha = glowAlpha),
                            Color.White.copy(alpha = glowAlpha * 0.72f),
                            emeraldAccent.copy(alpha = glowAlpha)
                        )
                    ),
                    topLeft = Offset(cutoutLeft, cutoutTop),
                    size = Size(cutoutWidth, cutoutHeight),
                    cornerRadius = CornerRadius(cutoutCornerPx, cutoutCornerPx),
                    style = Stroke(width = ringStrokePx)
                )
            }

            // Upward-pointing Frosted Liquid Glass speech-bubble card below "Folders & Insights"
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = horizontalMarginPx.roundToInt(),
                            y = (bounds.bottom + verticalGapPx).roundToInt()
                        )
                    }
                    .width(with(density) { bubbleWidthPx.toDp() })
                    .shadow(
                        elevation = 18.dp,
                        shape = bubbleShape,
                        ambientColor = Color.Black.copy(alpha = 0.40f),
                        spotColor = Color.Black.copy(alpha = 0.40f)
                    )
                    .clip(bubbleShape)
                    .background(bubbleSurface)
                    .border(width = 1.dp, brush = bubbleBorder, shape = bubbleShape)
                    .clickable(enabled = true, onClick = {})
                    .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(emeraldAccent.copy(alpha = if (isDarkSurface) 0.16f else 0.12f))
                        .border(
                            width = 1.dp,
                            color = emeraldAccent.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "NEW • FOLDER CONTROL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = emeraldAccent
                        ),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Scan & Classify Non-Screenshots",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Open Folders & Insights to toggle scanning for Camera, WhatsApp, and other device folders—and automatically organize them into AI categories.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = colors.textSecondary
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismissTour,
                        shape = CircleShape,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isDarkSurface) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Got it",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = onOpenFolders,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = emeraldAccent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "Open Folders",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
