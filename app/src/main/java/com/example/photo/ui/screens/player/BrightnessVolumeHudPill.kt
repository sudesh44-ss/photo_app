package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PlayerBrightnessVolumeKind {
    BRIGHTNESS,
    VOLUME
}

data class PlayerBrightnessVolumeHudState(
    val kind: PlayerBrightnessVolumeKind,
    val levelFraction: Float
)

/**
 * Centered AMOLED #000000 Frosted Liquid Glass HUD Pill for Brightness & Media Volume swipes.
 */
@Composable
fun BrightnessVolumeHudPill(
    state: PlayerBrightnessVolumeHudState?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val active = state ?: PlayerBrightnessVolumeHudState(PlayerBrightnessVolumeKind.BRIGHTNESS, 0.5f)
    val maxRange = if (active.kind == PlayerBrightnessVolumeKind.VOLUME) 2.0f else 1.0f
    val clamped = active.levelFraction.coerceIn(0f, maxRange)
    val isBoosted = active.kind == PlayerBrightnessVolumeKind.VOLUME && clamped > 1.005f
    val normalizedBar = (clamped / maxRange).coerceIn(0f, 1f)
    val baseFillFraction = clamped.coerceIn(0f, 1f)
    val boostExtraFraction = (clamped - 1.0f).coerceIn(0f, 1f)

    val animatedBaseFill by animateFloatAsState(
        targetValue = if (active.kind == PlayerBrightnessVolumeKind.VOLUME) {
            baseFillFraction * 0.5f
        } else {
            baseFillFraction
        },
        animationSpec = tween(durationMillis = 70),
        label = "hudBaseFill"
    )
    val animatedBoostFill by animateFloatAsState(
        targetValue = if (isBoosted) boostExtraFraction * 0.5f else 0f,
        animationSpec = tween(durationMillis = 70),
        label = "hudBoostFill"
    )
    val animatedIconLevel by animateFloatAsState(
        targetValue = clamped.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "hudIconLevel"
    )

    val percent = (clamped * 100f).roundToInt().coerceIn(0, 200)
    val readoutText = if (isBoosted) "$percent% Boost" else "$percent%"
    val pillShape = RoundedCornerShape(22.dp)
    val boostGold = Color(0xFFFBBF24)
    val boostAmberGlow = Color(0xFFFDE68A)

    AnimatedVisibility(
        visible = visible && state != null,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.92f, animationSpec = tween(140)),
        exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.94f, animationSpec = tween(220)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .width(214.dp)
                .clip(pillShape)
                .background(Color(0xE80E0E11))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = if (isBoosted) {
                            listOf(boostAmberGlow.copy(alpha = 0.62f), boostGold.copy(alpha = 0.22f))
                        } else {
                            listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.12f))
                        }
                    ),
                    shape = pillShape
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (active.kind == PlayerBrightnessVolumeKind.BRIGHTNESS) {
                        DynamicSunIcon(
                            level = animatedIconLevel,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        MonochromeVolumeIcon(
                            isMuted = percent == 0,
                            level = animatedIconLevel,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = if (active.kind == PlayerBrightnessVolumeKind.BRIGHTNESS) "Brightness" else "Volume",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White.copy(alpha = 0.85f),
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    )
                }
                Text(
                    text = readoutText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (isBoosted) boostAmberGlow else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                )
            }

            // Frosted Liquid Glass bar (0-100% white, 101-200% glowing warm-amber boost segment)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    if (animatedBaseFill > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedBaseFill.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.84f), Color.White)
                                    )
                                )
                        )
                    }
                    if (animatedBoostFill > 0f) {
                        val remainingWidthFraction = (1f - animatedBaseFill).coerceAtLeast(0.001f)
                        val innerBoostFraction = (animatedBoostFill / remainingWidthFraction).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(innerBoostFraction)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(boostAmberGlow, boostGold)
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicSunIcon(
    level: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.5.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val coreRadius = size.minDimension * 0.21f
        val rayInner = size.minDimension * 0.31f
        val rayOuter = size.minDimension * (0.37f + 0.11f * level.coerceIn(0f, 1f))

        drawCircle(
            color = Color.White,
            radius = coreRadius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx)
        )

        for (i in 0 until 8) {
            val rad = (i * 45.0) * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            drawLine(
                color = Color.White,
                start = Offset(cx + cosA * rayInner, cy + sinA * rayInner),
                end = Offset(cx + cosA * rayOuter, cy + sinA * rayOuter),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun MonochromeVolumeIcon(
    isMuted: Boolean,
    level: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.5.dp.toPx()
        val w = size.width
        val h = size.height

        // Speaker body polygon (monochrome 1.5.dp line icon)
        val speakerPath = Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.54f, h * 0.22f)
            lineTo(w * 0.54f, h * 0.78f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.62f)
            close()
        }
        drawPath(
            path = speakerPath,
            color = Color.White,
            style = Stroke(width = strokePx, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        if (isMuted) {
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(w * 0.68f, h * 0.36f),
                end = Offset(w * 0.88f, h * 0.64f),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(w * 0.88f, h * 0.36f),
                end = Offset(w * 0.68f, h * 0.64f),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        } else {
            val arc1Alpha = if (level > 0.05f) 0.9f else 0.3f
            val arc2Alpha = if (level > 0.5f) 0.9f else 0.25f
            drawArc(
                color = Color.White.copy(alpha = arc1Alpha),
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.30f),
                size = androidx.compose.ui.geometry.Size(w * 0.30f, h * 0.40f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = Color.White.copy(alpha = arc2Alpha),
                startAngle = -52f,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = Offset(w * 0.46f, h * 0.18f),
                size = androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.64f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    }
}
