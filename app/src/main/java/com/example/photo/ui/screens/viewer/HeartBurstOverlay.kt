package com.example.photo.ui.screens.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@Immutable
data class HeartBurstParticleSpec(
    val isHeart: Boolean,
    val angleRad: Float,
    val speedPxPerSec: Float,
    val baseSizeDp: Float,
    val swayFreq: Float,
    val swayAmpDp: Float,
    val tiltDeg: Float,
    val spawnDelayNorm: Float
)

/**
 * Pure zero-allocation mathematical choreography & particle generator for Glimpse's
 * **4-Stage Kinetic Heart Burst (`1,350ms` total)**:
 * 1. Stage 1 (`0ms..220ms`): 3 concentric sonar glow rings + bouncy glossy 3D pink/ruby heart pop
 * 2. Stage 2 (`220ms..480ms`): Quadratic Bezier arc flight + translucent pink ribbon motion trail
 * 3. Stage 3 (`460ms..820ms`): 5 staggered concentric neon-pink heart outlines expanding at anchor
 * 4. Stage 4 (`500ms..1,350ms`): 36 pre-allocated upward-drifting mini hearts & sparkle stars
 */
object HeartBurstMath {
    const val TOTAL_DURATION_MS = 1350
    const val STAGE_1_END = 220f / 1350f // ~0.163
    const val STAGE_2_END = 480f / 1350f // ~0.356
    const val STAGE_3_START = 460f / 1350f // ~0.341
    const val STAGE_3_END = 820f / 1350f // ~0.607
    const val STAGE_4_START = 500f / 1350f // ~0.370
    const val LANDING_HAPTIC_DELAY_MS = 450L

    fun createPreallocatedParticles(count: Int = 36): List<HeartBurstParticleSpec> {
        val list = ArrayList<HeartBurstParticleSpec>(count)
        for (i in 0 until count) {
            // Deterministic pseudo-random spread for reproducible 120fps playback without Random allocs
            val seedA = ((i * 73 + 19) % 100) / 100f
            val seedB = ((i * 41 + 37) % 100) / 100f
            val seedC = ((i * 89 + 11) % 100) / 100f
            // Fan upward and left from bottom-right anchor (-170° to -85°)
            val angleDeg = -85f - seedA * 92f
            val angleRad = (angleDeg * PI / 180.0).toFloat()
            list += HeartBurstParticleSpec(
                isHeart = i % 3 != 2,
                angleRad = angleRad,
                speedPxPerSec = 260f + seedB * 380f,
                baseSizeDp = if (i % 3 != 2) (6f + seedC * 8f) else (4.5f + seedB * 5.5f),
                swayFreq = 2.2f + seedA * 2.6f,
                swayAmpDp = 6f + seedC * 12f,
                tiltDeg = -25f + seedB * 50f,
                spawnDelayNorm = seedC * 0.14f
            )
        }
        return list
    }

    fun evaluateQuadraticBezier(p0: Offset, p1: Offset, p2: Offset, u: Float): Offset {
        val t = u.coerceIn(0f, 1f)
        val oneMinusT = 1f - t
        return Offset(
            x = oneMinusT * oneMinusT * p0.x + 2f * oneMinusT * t * p1.x + t * t * p2.x,
            y = oneMinusT * oneMinusT * p0.y + 2f * oneMinusT * t * p1.y + t * t * p2.y
        )
    }

    /**
     * Pop curve overshooting to `1.25f` around Stage 1 peak using smooth spring-like overshoot.
     */
    fun computeStage1PopScale(localT: Float): Float {
        val u = localT.coerceIn(0f, 1f)
        return when {
            u < 0.65f -> {
                val rise = u / 0.65f
                1.25f * (1f - (1f - rise).pow(3))
            }
            else -> {
                val settle = (u - 0.65f) / 0.35f
                1.25f - 0.25f * settle
            }
        }
    }

    /**
     * Populates [outPath] with a crisp symmetric heart centered at `(centerX, centerY)`
     * with outer bounding half-width/height near [radiusPx]. Zero new `Path` allocations.
     */
    fun buildHeartPath(
        outPath: Path,
        centerX: Float,
        centerY: Float,
        radiusPx: Float
    ) {
        outPath.reset()
        val r = radiusPx.coerceAtLeast(1f)
        val topDipY = centerY - r * 0.28f
        val bottomTipY = centerY + r * 0.92f
        outPath.moveTo(centerX, bottomTipY)
        outPath.cubicTo(
            centerX - r * 1.15f, centerY + r * 0.32f,
            centerX - r * 1.12f, centerY - r * 0.72f,
            centerX, topDipY
        )
        outPath.cubicTo(
            centerX + r * 1.12f, centerY - r * 0.72f,
            centerX + r * 1.15f, centerY + r * 0.32f,
            centerX, bottomTipY
        )
        outPath.close()
    }
}

/**
 * Full-screen 4-Stage Kinetic Heart Burst overlay + Settled Bottom-Right Frosted Liquid Glass Heart Pill.
 */
@Composable
fun HeartBurstOverlay(
    burstToken: Int,
    burstOriginInRoot: Offset?,
    isFavorite: Boolean,
    ambientLightEffectEnabled: Boolean,
    onToggleFavoriteFromPill: () -> Unit,
    modifier: Modifier = Modifier,
    pillBottomPaddingDp: Int = 92,
    showSettledPill: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val progress = remember { Animatable(0f) }

    val particles = remember { HeartBurstMath.createPreallocatedParticles(36) }
    val reusableHeartPath = remember { Path() }
    val reusableTrailPath = remember { Path() }
    val reusableHighlightPath = remember { Path() }

    LaunchedEffect(burstToken, ambientLightEffectEnabled) {
        if (burstToken > 0 && ambientLightEffectEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = HeartBurstMath.TOTAL_DURATION_MS,
                    easing = LinearEasing
                )
            )
            progress.snapTo(0f)
        } else {
            if (burstToken > 0) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            progress.snapTo(0f)
        }
    }

    LaunchedEffect(burstToken, ambientLightEffectEnabled) {
        if (burstToken > 0 && ambientLightEffectEnabled) {
            delay(HeartBurstMath.LANDING_HAPTIC_DELAY_MS)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (ambientLightEffectEnabled && progress.value > 0.001f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = progress.value
                val w = size.width
                val h = size.height
                val origin = burstOriginInRoot ?: Offset(w * 0.5f, h * 0.5f)
                val anchor = Offset(
                    x = (w - 38.dp.toPx()).coerceAtLeast(36.dp.toPx()),
                    y = (h - (pillBottomPaddingDp + 22).dp.toPx()).coerceAtLeast(h * 0.5f)
                )
                val controlPt = Offset(
                    x = maxOf(origin.x, anchor.x) * 0.72f + minOf(origin.x, anchor.x) * 0.28f + 48.dp.toPx(),
                    y = minOf(origin.y, anchor.y) - 96.dp.toPx()
                )

                // Stage 1: Sonar Rings (`0..220ms`)
                if (t <= HeartBurstMath.STAGE_2_END) {
                    val sonarT = (t / HeartBurstMath.STAGE_1_END).coerceIn(0f, 1.35f)
                    for (ringIdx in 0 until 3) {
                        val delayed = (sonarT - ringIdx * 0.16f).coerceIn(0f, 1f)
                        if (delayed > 0f) {
                            val r = (18.dp.toPx() + delayed * 96.dp.toPx())
                            val ringAlpha = (1f - delayed).pow(1.4f) * (0.65f - ringIdx * 0.14f)
                            drawCircle(
                                color = Color(0xFFFF4D8D).copy(alpha = ringAlpha.coerceIn(0f, 1f)),
                                radius = r,
                                center = origin,
                                style = Stroke(width = (3.dp - ringIdx.dp * 0.5f).toPx())
                            )
                        }
                    }
                }

                // Stage 2: Curved Bezier Flight & Pink Ribbon Motion Trail (`0..480ms`)
                if (t <= HeartBurstMath.STAGE_2_END) {
                    val flyingPos: Offset
                    val heartRadiusPx: Float
                    if (t <= HeartBurstMath.STAGE_1_END) {
                        val stage1U = t / HeartBurstMath.STAGE_1_END
                        flyingPos = origin
                        heartRadiusPx = 38.dp.toPx() * HeartBurstMath.computeStage1PopScale(stage1U)
                    } else {
                        val arcU = FastOutSlowInEasing.transform(
                            ((t - HeartBurstMath.STAGE_1_END) / (HeartBurstMath.STAGE_2_END - HeartBurstMath.STAGE_1_END)).coerceIn(0f, 1f)
                        )
                        flyingPos = HeartBurstMath.evaluateQuadraticBezier(origin, controlPt, anchor, arcU)
                        heartRadiusPx = (38.dp.toPx() * (1f - 0.56f * arcU))

                        // Draw tapered pink motion ribbon behind flying heart
                        val steps = 10
                        for (s in 0 until steps) {
                            val uPrev = (arcU - (s + 1) * 0.045f).coerceAtLeast(0f)
                            val uCur = (arcU - s * 0.045f).coerceAtLeast(0f)
                            val pPrev = HeartBurstMath.evaluateQuadraticBezier(origin, controlPt, anchor, uPrev)
                            val pCur = HeartBurstMath.evaluateQuadraticBezier(origin, controlPt, anchor, uCur)
                            val segAlpha = (1f - s.toFloat() / steps) * (1f - arcU * 0.35f) * 0.55f
                            val segWidth = (14.dp.toPx() * (1f - s.toFloat() / steps)).coerceAtLeast(1.5f)
                            drawLine(
                                color = Color(0xFFFF4D8D).copy(alpha = segAlpha.coerceIn(0f, 1f)),
                                start = pPrev,
                                end = pCur,
                                strokeWidth = segWidth
                            )
                        }
                    }
                    drawGlossy3DPinkHeart(
                        path = reusableHeartPath,
                        highlightPath = reusableHighlightPath,
                        center = flyingPos,
                        radiusPx = heartRadiusPx,
                        alpha = 1f
                    )
                }

                // Stage 3: 5 Staggered Concentric Expanding Pink Heart Outlines (`460..820ms`)
                if (t in HeartBurstMath.STAGE_3_START..HeartBurstMath.STAGE_3_END) {
                    val stage3Span = HeartBurstMath.STAGE_3_END - HeartBurstMath.STAGE_3_START
                    val raw3 = (t - HeartBurstMath.STAGE_3_START) / stage3Span
                    for (i in 0 until 5) {
                        val ringU = ((raw3 - i * 0.11f) / 0.56f).coerceIn(0f, 1f)
                        if (ringU > 0f && ringU < 1f) {
                            val eased = FastOutSlowInEasing.transform(ringU)
                            val radius = 16.dp.toPx() + eased * 135.dp.toPx()
                            val strokeW = (3.5.dp - (0.3f * i).dp).toPx()
                            val outlineAlpha = (1f - eased).pow(1.25f) * 0.85f
                            HeartBurstMath.buildHeartPath(reusableHeartPath, anchor.x, anchor.y, radius)
                            drawPath(
                                path = reusableHeartPath,
                                color = (if (i % 2 == 0) Color(0xFFFF6BA3) else Color(0xFFFF2E7E))
                                    .copy(alpha = outlineAlpha),
                                style = Stroke(width = strokeW)
                            )
                        }
                    }
                }

                // Stage 4: Pre-Allocated Mini-Heart & Sparkle Particle Fountain (`500..1350ms`)
                if (t >= HeartBurstMath.STAGE_4_START) {
                    val fountainDurationSec = (HeartBurstMath.TOTAL_DURATION_MS / 1000f) * (1f - HeartBurstMath.STAGE_4_START)
                    val raw4 = ((t - HeartBurstMath.STAGE_4_START) / (1f - HeartBurstMath.STAGE_4_START)).coerceIn(0f, 1f)
                    particles.forEach { p ->
                        val localU = ((raw4 - p.spawnDelayNorm) / (1f - p.spawnDelayNorm)).coerceIn(0f, 1f)
                        if (localU > 0f && localU < 1f) {
                            val elapsedSec = localU * fountainDurationSec
                            val radialDist = p.speedPxPerSec * elapsedSec * (1f - 0.35f * localU)
                            val swayPx = sin(localU * p.swayFreq * PI.toFloat()) * p.swayAmpDp.dp.toPx()
                            val px = anchor.x + cos(p.angleRad) * radialDist + swayPx
                            val py = anchor.y + sin(p.angleRad) * radialDist - 40.dp.toPx() * localU * localU
                            val pAlpha = (if (localU < 0.15f) localU / 0.15f else (1f - localU).pow(1.2f)).coerceIn(0f, 1f)
                            val sizePx = p.baseSizeDp.dp.toPx() * (0.75f + 0.35f * sin(localU * PI.toFloat()))

                            if (p.isHeart) {
                                rotate(degrees = p.tiltDeg * localU, pivot = Offset(px, py)) {
                                    HeartBurstMath.buildHeartPath(reusableHeartPath, px, py, sizePx)
                                    drawPath(
                                        path = reusableHeartPath,
                                        color = Color(0xFFFF5C9D).copy(alpha = pAlpha * 0.92f),
                                        style = Fill
                                    )
                                }
                            } else {
                                // 4-point sparkle star (pre-allocated Path)
                                drawSparkleStar(
                                    path = reusableTrailPath,
                                    center = Offset(px, py),
                                    radiusPx = sizePx,
                                    color = if (p.tiltDeg > 0f) Color(0xFFFFD6E7).copy(alpha = pAlpha) else Color.White.copy(alpha = pAlpha)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Settled Bottom-Right Frosted Liquid Glass Heart Pill while favorite == true
        val pillScale by animateFloatAsState(
            targetValue = if (isFavorite) 1f else 0.72f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "settledHeartPillScale"
        )
        AnimatedVisibility(
            visible = isFavorite && showSettledPill,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.65f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = pillBottomPaddingDp.dp)
        ) {
            val pillBg = if (colors.isDark) {
                Color(0xFF1A1216).copy(alpha = 0.78f)
            } else {
                Color(0xFFFDF2F6).copy(alpha = 0.90f)
            }
            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(1.dp, Color(0xFFFF5C9D).copy(alpha = 0.45f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .clickable(onClick = onToggleFavoriteFromPill)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = "Favorited (Tap to unfavorite)",
                        tint = Color(0xFFFF4D8D),
                        modifier = Modifier.size((18f * pillScale).dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGlossy3DPinkHeart(
    path: Path,
    highlightPath: Path,
    center: Offset,
    radiusPx: Float,
    alpha: Float
) {
    // 1. Soft outer ruby glow
    HeartBurstMath.buildHeartPath(path, center.x, center.y, radiusPx * 1.18f)
    drawPath(
        path = path,
        color = Color(0xFFFF1E6E).copy(alpha = 0.28f * alpha),
        style = Fill
    )

    // 2. Layered 3D shaded ruby-pink core body
    HeartBurstMath.buildHeartPath(path, center.x, center.y, radiusPx)
    drawPath(
        path = path,
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFF8AB8).copy(alpha = alpha),
                Color(0xFFFF387E).copy(alpha = alpha),
                Color(0xFFC80E56).copy(alpha = alpha)
            ),
            center = Offset(center.x - radiusPx * 0.28f, center.y - radiusPx * 0.28f),
            radius = radiusPx * 1.45f
        )
    )

    // 3. Top-left glossy specular highlight crescent
    HeartBurstMath.buildHeartPath(
        outPath = highlightPath,
        centerX = center.x - radiusPx * 0.22f,
        centerY = center.y - radiusPx * 0.22f,
        radiusPx = radiusPx * 0.38f
    )
    drawPath(
        path = highlightPath,
        color = Color.White.copy(alpha = 0.42f * alpha),
        style = Fill
    )
}

private fun DrawScope.drawSparkleStar(
    path: Path,
    center: Offset,
    radiusPx: Float,
    color: Color
) {
    val r = radiusPx.coerceAtLeast(1f)
    val inner = r * 0.28f
    path.reset()
    path.moveTo(center.x, center.y - r)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + r, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + r)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - r, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()
    drawPath(path = path, color = color, style = Fill)
}
