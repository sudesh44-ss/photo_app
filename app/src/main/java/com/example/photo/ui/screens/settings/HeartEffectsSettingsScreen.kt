package com.example.photo.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.photo.ui.components.GlassCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

fun formatHeartEffectsSummary(
    ambientLightEnabled: Boolean,
    neonHeartRippleEnabled: Boolean
): String = when {
    ambientLightEnabled && neonHeartRippleEnabled -> "Ambient glow & Neon ripples active"
    ambientLightEnabled -> "Ambient light effect: On"
    neonHeartRippleEnabled -> "Neon heart ripple: On"
    else -> "Both animations paused"
}

@Composable
fun HeartEffectsSettingsScreen(
    ambientLightEffectEnabled: Boolean,
    neonHeartRippleEnabled: Boolean,
    onToggleAmbientLight: (Boolean) -> Unit,
    onToggleNeonHeartRipple: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Like & Heart Effects",
            onBackClick = onBackClick
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.subScreenBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "heart_preview") {
                HeartEffectsLivePreviewCard(
                    ambientEnabled = ambientLightEffectEnabled,
                    neonEnabled = neonHeartRippleEnabled
                )
            }

            item(key = "ambient_toggle") {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Ambient light effect",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Light pink screen edge glow and heart burst animation when liking media",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                        GlassToggle(
                            checked = ambientLightEffectEnabled,
                            onCheckedChange = onToggleAmbientLight
                        )
                    }
                }
            }

            item(key = "neon_toggle") {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Neon heart ripple effect",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "3D glossy heart with concentric neon waves & floating micro-hearts on like",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                        GlassToggle(
                            checked = neonHeartRippleEnabled,
                            onCheckedChange = onToggleNeonHeartRipple
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeartEffectsLivePreviewCard(
    ambientEnabled: Boolean,
    neonEnabled: Boolean
) {
    val colors = LocalAppColors.current
    var replayNonce by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(ambientEnabled, neonEnabled, replayNonce) {
        if (!ambientEnabled && !neonEnabled) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1_850, easing = LinearEasing)
            )
            delay(550L)
        }
    }

    val p = progress.value

    GlassCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = ambientEnabled || neonEnabled) { replayNonce++ },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(216.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 2.dp.toPx()
                    val outerRadius = 20.dp.toPx()
                    drawRoundRect(
                        color = if (colors.isDark) Color.White.copy(alpha = 0.28f) else colors.textPrimary.copy(alpha = 0.24f),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = Size(size.width - strokeW, size.height - strokeW),
                        cornerRadius = CornerRadius(outerRadius, outerRadius),
                        style = Stroke(width = strokeW)
                    )

                    val screenPad = 6.dp.toPx()
                    val screenW = size.width - screenPad * 2f
                    val screenH = size.height - screenPad * 2f
                    drawRoundRect(
                        color = Color(0xFF06070B),
                        topLeft = Offset(screenPad, screenPad),
                        size = Size(screenW, screenH),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                    )

                    // Sample Photo Card inside mini-phone
                    val cardPad = screenPad + 7.dp.toPx()
                    val cardW = screenW - 14.dp.toPx()
                    val cardH = screenH - 42.dp.toPx()
                    val cardTop = screenPad + 20.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF1D2842), Color(0xFF322346), Color(0xFF111420)),
                            startY = cardTop,
                            endY = cardTop + cardH
                        ),
                        topLeft = Offset(cardPad, cardTop),
                        size = Size(cardW, cardH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                    // Subtle mountain/horizon silhouette inside photo card
                    val horizonPath = Path().apply {
                        val baseY = cardTop + cardH * 0.78f
                        moveTo(cardPad + 8.dp.toPx(), baseY)
                        lineTo(cardPad + cardW * 0.36f, cardTop + cardH * 0.52f)
                        lineTo(cardPad + cardW * 0.58f, cardTop + cardH * 0.68f)
                        lineTo(cardPad + cardW * 0.78f, cardTop + cardH * 0.46f)
                        lineTo(cardPad + cardW - 8.dp.toPx(), baseY)
                        close()
                    }
                    drawPath(horizonPath, color = Color.White.copy(alpha = 0.14f))

                    val cx = size.width / 2f
                    val cy = cardTop + cardH * 0.46f

                    // Layer 1: Ambient Light Effect (luminous pink edge glow + soft burst)
                    if (ambientEnabled) {
                        val edgeEnv = sin(p.coerceIn(0f, 1f) * PI).toFloat().coerceIn(0f, 1f)
                        val glowColor = Color(0xFFFF4D8D)
                        drawRoundRect(
                            color = glowColor.copy(alpha = 0.18f * edgeEnv),
                            topLeft = Offset(screenPad + 2.dp.toPx(), screenPad + 2.dp.toPx()),
                            size = Size(screenW - 4.dp.toPx(), screenH - 4.dp.toPx()),
                            cornerRadius = CornerRadius(13.dp.toPx(), 13.dp.toPx()),
                            style = Stroke(width = 8.dp.toPx())
                        )
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(glowColor.copy(alpha = 0.45f * edgeEnv), Color.Transparent),
                                center = Offset(cx, screenPad),
                                radius = screenW * 0.7f
                            ),
                            topLeft = Offset(screenPad, screenPad),
                            size = Size(screenW, screenH),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                        )
                        drawRoundRect(
                            color = Color(0xFFF472B6).copy(alpha = 0.75f * edgeEnv),
                            topLeft = Offset(screenPad + 1.5.dp.toPx(), screenPad + 1.5.dp.toPx()),
                            size = Size(screenW - 3.dp.toPx(), screenH - 3.dp.toPx()),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Layer 2: Neon Heart Ripple Effect (concentric neon waves + 3D glossy heart + floating micro-hearts)
                    if (neonEnabled) {
                        for (ring in 0 until 3) {
                            val ringPhase = ((p - ring * 0.14f) / 0.78f).coerceIn(0f, 1f)
                            if (ringPhase > 0.01f && ringPhase < 0.99f) {
                                val ringRadius = lerp(12.dp.toPx(), 48.dp.toPx(), FastOutSlowInEasing.transform(ringPhase))
                                val ringAlpha = (1f - ringPhase).coerceIn(0f, 1f) * 0.85f
                                drawHeartOutline(
                                    center = Offset(cx, cy),
                                    radius = ringRadius,
                                    color = if (ring % 2 == 0) Color(0xFFFF2E7A).copy(alpha = ringAlpha)
                                    else Color(0xFFFB7185).copy(alpha = ringAlpha),
                                    strokeWidth = 2.2.dp.toPx()
                                )
                            }
                        }

                        // Floating micro-hearts drifting upward
                        val particleOffsets = listOf(-18f to 0.12f, 16f to 0.20f, -9f to 0.30f, 20f to 0.38f)
                        particleOffsets.forEach { (dxDp, startP) ->
                            val lp = ((p - startP) / 0.65f).coerceIn(0f, 1f)
                            if (lp > 0.01f && lp < 0.99f) {
                                val py = cy - lerp(6.dp.toPx(), 54.dp.toPx(), lp)
                                val px = cx + dxDp.dp.toPx() + sin(lp * PI * 2f).toFloat() * 4.dp.toPx()
                                drawFilledHeart(
                                    center = Offset(px, py),
                                    radius = lerp(4.5.dp.toPx(), 3.dp.toPx(), lp),
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color(0xFFFF85B3).copy(alpha = 1f - lp),
                                            Color(0xFFFF2E7A).copy(alpha = 1f - lp)
                                        )
                                    )
                                )
                            }
                        }
                    }

                    // Central Heart Burst (rendered for either/both active modes; muted outline when both off)
                    if (ambientEnabled || neonEnabled) {
                        val popScale = when {
                            p < 0.18f -> lerp(0.3f, 1.18f, FastOutSlowInEasing.transform(p / 0.18f))
                            p < 0.36f -> lerp(1.18f, 0.96f, (p - 0.18f) / 0.18f)
                            p < 0.82f -> 0.96f
                            else -> lerp(0.96f, 0.25f, (p - 0.82f) / 0.18f)
                        }
                        val heartAlpha = (sin(p * PI).toFloat() * 1.4f).coerceIn(0f, 1f)
                        val r = 15.dp.toPx() * popScale
                        if (neonEnabled) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFFFF2E7A).copy(alpha = 0.42f * heartAlpha), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = r * 2.1f
                                ),
                                radius = r * 2.1f,
                                center = Offset(cx, cy)
                            )
                        }
                        drawFilledHeart(
                            center = Offset(cx, cy),
                            radius = r,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFF9EC7).copy(alpha = heartAlpha),
                                    Color(0xFFFF2E7A).copy(alpha = heartAlpha),
                                    Color(0xFFBE185D).copy(alpha = heartAlpha)
                                ),
                                start = Offset(cx - r, cy - r),
                                end = Offset(cx + r, cy + r)
                            )
                        )
                    } else {
                        drawHeartOutline(
                            center = Offset(cx, cy),
                            radius = 14.dp.toPx(),
                            color = Color.White.copy(alpha = 0.32f),
                            strokeWidth = 1.8.dp.toPx()
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (ambientEnabled || neonEnabled) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = Color(0xFFF472B6),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = if (ambientEnabled || neonEnabled) {
                        "Tap preview to replay active heart & edge lighting effects"
                    } else {
                        "Enable either toggle below to preview live like effects"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun buildHeartPath(center: Offset, radius: Float): Path {
    val path = Path()
    val topDipY = center.y - radius * 0.28f
    path.moveTo(center.x, center.y + radius * 0.85f)
    path.cubicTo(
        center.x - radius * 1.15f, center.y + radius * 0.25f,
        center.x - radius * 1.05f, center.y - radius * 0.72f,
        center.x, topDipY
    )
    path.cubicTo(
        center.x + radius * 1.05f, center.y - radius * 0.72f,
        center.x + radius * 1.15f, center.y + radius * 0.25f,
        center.x, center.y + radius * 0.85f
    )
    path.close()
    return path
}

private fun DrawScope.drawFilledHeart(center: Offset, radius: Float, brush: Brush) {
    if (radius <= 0.5f) return
    drawPath(path = buildHeartPath(center, radius), brush = brush)
}

private fun DrawScope.drawHeartOutline(center: Offset, radius: Float, color: Color, strokeWidth: Float) {
    if (radius <= 0.5f) return
    drawPath(
        path = buildHeartPath(center, radius),
        color = color,
        style = Stroke(width = strokeWidth)
    )
}
