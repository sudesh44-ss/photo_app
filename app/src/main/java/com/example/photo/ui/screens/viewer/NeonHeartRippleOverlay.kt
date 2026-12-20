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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@Immutable
data class NeonHeartParticleSpec(
    val isHeart: Boolean,
    val angleRad: Float,
    val upwardSpeedPxPerSec: Float,
    val sizeDp: Float,
    val swayFreq: Float,
    val swayAmpDp: Float,
    val rotationDeg: Float,
    val spawnTimeMs: Float
)

/**
 * Pure zero-allocation mathematical timeline & particle table for Glimpse's
 * **5-Stage Concentric Neon Heart Ripple & Micro-Heart Burst (`Screenshot (6)–(16)`)**:
 * - Stage 1 (`0ms – 180ms`): 3D glossy pink-magenta heart (`#FF2E7E -> #FF7EB3`) spring bounce (`0.2x -> 1.18x -> 1.0x`) + sparkles
 * - Stage 2 (`150ms – 550ms`): 4 staggered (`70ms`) concentric neon-pink heart ripples expanding `1.0x -> 3.0x`
 * - Stage 3 (`320ms – 900ms`): ~40 pre-allocated glossy micro-hearts & particles fountain upward
 * - Stage 4 (`750ms – 1,350ms`): Ambient full-viewport upward drift & soft alpha dissolve (`-> 0f`)
 * - Stage 5 (`250ms+`): Settled Frosted Liquid Glass `❤️ Liked` badge at bottom-right
 */
object NeonHeartRippleMath {
    const val TOTAL_DURATION_MS = 1_350
    const val STAGE_1_END_MS = 180f
    const val STAGE_2_START_MS = 150f
    const val STAGE_2_END_MS = 550f
    const val RIPPLE_COUNT = 4
    const val RIPPLE_STAGGER_MS = 70f
    const val STAGE_3_START_MS = 320f
    const val STAGE_4_FADE_START_MS = 750f
    const val STAGE_5_PILL_DELAY_MS = 250L
    const val PARTICLE_COUNT = 40

    fun evaluateCenterHeartScale(elapsedMs: Float): Float {
        if (elapsedMs <= 0f) return 0.2f
        val u = (elapsedMs / STAGE_1_END_MS).coerceIn(0f, 1f)
        return when {
            u < 0.62f -> {
                val k = u / 0.62f
                0.2f + (1.18f - 0.2f) * FastOutSlowInEasing.transform(k)
            }
            else -> {
                val k = (u - 0.62f) / 0.38f
                1.18f - (0.18f * FastOutSlowInEasing.transform(k))
            }
        }
    }

    fun evaluateRippleProgress(elapsedMs: Float, rippleIndex: Int): Float? {
        val start = STAGE_2_START_MS + rippleIndex * RIPPLE_STAGGER_MS
        val span = (STAGE_2_END_MS - STAGE_2_START_MS - (RIPPLE_COUNT - 1) * RIPPLE_STAGGER_MS * 0.55f)
            .coerceAtLeast(140f)
        val raw = (elapsedMs - start) / span
        if (raw <= 0f || raw >= 1f) return null
        return FastOutSlowInEasing.transform(raw)
    }

    fun createFountainParticles(count: Int = PARTICLE_COUNT): List<NeonHeartParticleSpec> {
        val list = ArrayList<NeonHeartParticleSpec>(count)
        for (i in 0 until count) {
            val s1 = ((i * 67 + 13) % 100) / 100f
            val s2 = ((i * 37 + 29) % 100) / 100f
            val s3 = ((i * 83 + 7) % 100) / 100f
            // Fan broadly upward across screen (-152° to -28°)
            val angleDeg = -28f - s1 * 124f
            list += NeonHeartParticleSpec(
                isHeart = i % 4 != 3,
                angleRad = (angleDeg * PI / 180.0).toFloat(),
                upwardSpeedPxPerSec = 310f + s2 * 520f,
                sizeDp = if (i % 4 != 3) (6f + s3 * 8f) else (4.5f + s2 * 5f),
                swayFreq = 2.0f + s1 * 2.8f,
                swayAmpDp = 7f + s3 * 14f,
                rotationDeg = -24f + s2 * 48f,
                spawnTimeMs = STAGE_3_START_MS + s3 * 180f
            )
        }
        return list
    }
}

/**
 * Full-screen non-blocking `120fps` Canvas overlay implementing the 5-Stage Concentric Neon Heart Ripple
 * & Micro-Heart Burst. Strictly pass-through for gestures (pinch-zoom, horizontal swipe, drag-to-dismiss).
 */
@Composable
fun NeonHeartRippleOverlay(
    burstToken: Int,
    burstOriginInRoot: Offset?,
    isFavorite: Boolean,
    enabled: Boolean,
    onToggleFavoriteFromPill: () -> Unit,
    showSettledPill: Boolean = true,
    pillBottomPaddingDp: Int = 28,
    collectorState: HeartCollectorState? = null,
    collectorBottomPaddingDp: Int = pillBottomPaddingDp + 48,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val timelineProgress = remember { Animatable(0f) }
    val particles = remember { NeonHeartRippleMath.createFountainParticles() }
    val magneticSlots = remember {
        Array(NeonHeartRippleMath.PARTICLE_COUNT) { MagneticHeartParticle() }
    }
    var magneticElapsedMs by remember { mutableFloatStateOf(0f) }
    var isMagneticLoopActive by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var overlayTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }

    val coreHeartPath = remember { Path() }
    val highlightHeartPath = remember { Path() }
    val rippleHeartPath = remember { Path() }
    val microHeartPath = remember { Path() }
    val sparklePath = remember { Path() }

    var badgeDelayReady by remember { mutableStateOf(isFavorite) }

    LaunchedEffect(burstToken, enabled, collectorState) {
        if (burstToken > 0 && enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (collectorState == null) {
                isMagneticLoopActive = false
                magneticElapsedMs = 0f
                timelineProgress.snapTo(0f)
                timelineProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = NeonHeartRippleMath.TOTAL_DURATION_MS,
                        easing = LinearEasing
                    )
                )
                timelineProgress.snapTo(0f)
            } else {
                timelineProgress.snapTo(0f)
                collectorState.beginBurst(burstToken)
                val wPx = containerSize.width.toFloat().coerceAtLeast(1080f)
                val hPx = containerSize.height.toFloat().coerceAtLeast(1920f)
                val fallbackOrigin = Offset(
                    x = wPx * 0.5f,
                    y = hPx * 0.48f
                )
                val origin = burstOriginInRoot?.let { it - overlayTopLeftInRoot } ?: fallbackOrigin
                HeartCollectorMath.initializeParticles(
                    slots = magneticSlots,
                    specs = particles,
                    origin = origin,
                    density = density.density
                )
                isMagneticLoopActive = true
                magneticElapsedMs = 0f
                var lastFrameNanos = 0L
                while (true) {
                    var continueLoop = true
                    withFrameNanos { frameNanos ->
                        val dtSec = if (lastFrameNanos == 0L) {
                            0.016f
                        } else {
                            ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                        }
                        lastFrameNanos = frameNanos
                        magneticElapsedMs += dtSec * 1000f

                        val curW = containerSize.width.toFloat().coerceAtLeast(1080f)
                        val curH = containerSize.height.toFloat().coerceAtLeast(1920f)
                        val curFallbackOrigin = Offset(
                            x = curW * 0.5f,
                            y = curH * 0.48f
                        )
                        val stepOrigin = burstOriginInRoot?.let { it - overlayTopLeftInRoot } ?: curFallbackOrigin
                        val restingTarget = HeartCollectorMath.computeDockRestingCenterPx(
                            screenWidthPx = curW,
                            screenHeightPx = curH,
                            density = density.density,
                            bottomPaddingDp = collectorBottomPaddingDp.toFloat()
                        )
                        val rawDockRoot = collectorState.dockCenterInRoot
                        val targetLocal = if (rawDockRoot != null) {
                            rawDockRoot - overlayTopLeftInRoot
                        } else {
                            restingTarget
                        }

                        var anyPending = false
                        for (i in magneticSlots.indices) {
                            val slot = magneticSlots[i]
                            val absorbedNow = HeartCollectorMath.stepMagneticParticle(
                                slot = slot,
                                origin = stepOrigin,
                                dockCenterXPx = targetLocal.x,
                                dockCenterYPx = targetLocal.y,
                                density = density.density,
                                elapsedMs = magneticElapsedMs,
                                dtSec = dtSec
                            )
                            if (absorbedNow) {
                                collectorState.onParticleAbsorbed(burstToken)
                            }
                            if (!slot.absorbed || slot.absorbFlash > 0.001f) {
                                anyPending = true
                            }
                        }

                        if ((magneticElapsedMs >= 650f && !anyPending) || magneticElapsedMs >= 1_950f) {
                            continueLoop = false
                        }
                    }
                    if (!continueLoop) break
                }
                isMagneticLoopActive = false
                magneticElapsedMs = 0f
            }
        } else {
            isMagneticLoopActive = false
            magneticElapsedMs = 0f
            timelineProgress.snapTo(0f)
        }
    }

    LaunchedEffect(isFavorite, burstToken, enabled) {
        if (!isFavorite || !enabled) {
            badgeDelayReady = false
        } else {
            if (burstToken > 0) {
                badgeDelayReady = false
                delay(NeonHeartRippleMath.STAGE_5_PILL_DELAY_MS)
            }
            badgeDelayReady = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlayTopLeftInRoot = coords.positionInRoot()
                }
            }
    ) {
        val activeElapsedMs = when {
            !enabled -> 0f
            collectorState != null && isMagneticLoopActive -> magneticElapsedMs
            collectorState == null && timelineProgress.value > 0.001f ->
                timelineProgress.value * NeonHeartRippleMath.TOTAL_DURATION_MS
            else -> 0f
        }
        if (enabled && activeElapsedMs > 0.5f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val elapsedMs = activeElapsedMs
                val w = size.width
                val h = size.height
                val fallbackOrigin = if (collectorState != null) {
                    Offset(x = w * 0.5f, y = h * 0.48f)
                } else {
                    Offset(
                        x = (w - 54.dp.toPx()).coerceAtLeast(w * 0.5f),
                        y = (h - (pillBottomPaddingDp + 34).dp.toPx()).coerceAtLeast(h * 0.5f)
                    )
                }
                val origin = burstOriginInRoot?.let { it - overlayTopLeftInRoot } ?: fallbackOrigin

                // Stage 1 (0..180ms + gentle hold decay until 460ms): 3D Glossy Pink-Magenta Heart + Sparkles
                if (elapsedMs <= 460f) {
                    val scale = NeonHeartRippleMath.evaluateCenterHeartScale(elapsedMs)
                    val fadeOut = if (elapsedMs <= 280f) {
                        1f
                    } else {
                        (1f - (elapsedMs - 280f) / 180f).coerceIn(0f, 1f)
                    }
                    val radiusPx = 38.dp.toPx() * scale
                    drawNeonGlossy3DHeart(
                        bodyPath = coreHeartPath,
                        highlightPath = highlightHeartPath,
                        center = origin,
                        radiusPx = radiusPx,
                        alpha = fadeOut
                    )

                    // White micro-sparkles around initial heart pop
                    if (elapsedMs <= 240f) {
                        val spU = (elapsedMs / 240f).coerceIn(0f, 1f)
                        val spAlpha = (1f - spU).pow(1.2f)
                        for (sIdx in 0 until 6) {
                            val angle = (sIdx * 60f - 15f) * PI.toFloat() / 180f
                            val dist = (26.dp.toPx() + spU * 42.dp.toPx())
                            val pt = Offset(origin.x + cos(angle) * dist, origin.y + sin(angle) * dist)
                            drawNeonSparkleStar(
                                path = sparklePath,
                                center = pt,
                                radiusPx = (5.dp.toPx() * (1f - spU * 0.45f)),
                                color = Color.White.copy(alpha = 0.9f * spAlpha)
                            )
                        }
                    }
                }

                // Stage 2 (150ms..550ms): 4 Staggered Concentric Neon-Pink Heart Ripples (`1.0x -> 3.0x`)
                if (elapsedMs in NeonHeartRippleMath.STAGE_2_START_MS..NeonHeartRippleMath.STAGE_2_END_MS) {
                    val baseR = 36.dp.toPx()
                    for (rIdx in 0 until NeonHeartRippleMath.RIPPLE_COUNT) {
                        val rippleU = NeonHeartRippleMath.evaluateRippleProgress(elapsedMs, rIdx) ?: continue
                        val rippleRadius = baseR * (1f + 2.0f * rippleU)
                        val rippleAlpha = (1f - rippleU).pow(1.3f) * (0.92f - rIdx * 0.12f)
                        HeartBurstMath.buildHeartPath(rippleHeartPath, origin.x, origin.y, rippleRadius)

                        // Soft outer neon pink radial halo
                        drawPath(
                            path = rippleHeartPath,
                            color = Color(0xFFFF4D94).copy(alpha = (rippleAlpha * 0.34f).coerceIn(0f, 1f)),
                            style = Stroke(
                                width = 10.dp.toPx() * (1f - rippleU * 0.55f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        // Sharp luminous neon-pink ripple rim
                        drawPath(
                            path = rippleHeartPath,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFF4D94).copy(alpha = rippleAlpha.coerceIn(0f, 1f)),
                                    Color(0xFFFF99C2).copy(alpha = rippleAlpha.coerceIn(0f, 1f))
                                ),
                                start = Offset(origin.x - rippleRadius, origin.y - rippleRadius),
                                end = Offset(origin.x + rippleRadius, origin.y + rippleRadius)
                            ),
                            style = Stroke(
                                width = 2.8.dp.toPx() * (1f - rippleU * 0.45f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                // Stages 3 & 4: When Collector Dock is active, particles curve magnetically toward dock;
                // otherwise fall back to open-air upward fountain drift.
                if (collectorState != null && isMagneticLoopActive) {
                    for (slot in magneticSlots) {
                        if (slot.absorbFlash > 0.01f) {
                            val flashR = 6.dp.toPx() * (1.35f - slot.absorbFlash * 0.4f)
                            drawNeonSparkleStar(
                                path = sparklePath,
                                center = Offset(slot.absorbX, slot.absorbY),
                                radiusPx = flashR,
                                color = Color(0xFFFF99C2).copy(alpha = (slot.absorbFlash * 0.92f).coerceIn(0f, 1f))
                            )
                        }
                        if (!slot.active || slot.absorbed || slot.alpha <= 0.01f) continue
                        val px = slot.xPx
                        val py = slot.yPx
                        val pRadius = (slot.sizeDp.dp.toPx() * 0.55f) * slot.scale
                        val pAlpha = slot.alpha.coerceIn(0f, 1f)
                        if (px in -60f..(w + 60f) && py in -80f..(h + 60f)) {
                            if (slot.isHeart) {
                                rotate(
                                    degrees = slot.rotationDeg + slot.ageSec * 22f,
                                    pivot = Offset(px, py)
                                ) {
                                    HeartBurstMath.buildHeartPath(microHeartPath, px, py, pRadius)
                                    drawPath(
                                        path = microHeartPath,
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFFF99C2).copy(alpha = pAlpha),
                                                Color(0xFFFF2E7E).copy(alpha = pAlpha)
                                            ),
                                            center = Offset(px - pRadius * 0.25f, py - pRadius * 0.25f),
                                            radius = pRadius * 1.4f
                                        ),
                                        style = Fill
                                    )
                                }
                            } else {
                                drawNeonSparkleStar(
                                    path = sparklePath,
                                    center = Offset(px, py),
                                    radiusPx = pRadius,
                                    color = Color(0xFFFF99C2).copy(alpha = pAlpha * 0.92f)
                                )
                            }
                        }
                    }
                } else if (collectorState == null && elapsedMs >= NeonHeartRippleMath.STAGE_3_START_MS) {
                    val stageSpanMs = NeonHeartRippleMath.TOTAL_DURATION_MS - NeonHeartRippleMath.STAGE_3_START_MS
                    val driftFadeGlobal = if (elapsedMs < NeonHeartRippleMath.STAGE_4_FADE_START_MS) {
                        1f
                    } else {
                        (1f - (elapsedMs - NeonHeartRippleMath.STAGE_4_FADE_START_MS) /
                            (NeonHeartRippleMath.TOTAL_DURATION_MS - NeonHeartRippleMath.STAGE_4_FADE_START_MS))
                            .coerceIn(0f, 1f)
                    }

                    for (p in particles) {
                        if (elapsedMs < p.spawnTimeMs) continue
                        val lifeSec = ((elapsedMs - p.spawnTimeMs) / 1000f).coerceAtLeast(0f)
                        val lifeNorm = ((elapsedMs - p.spawnTimeMs) / stageSpanMs).coerceIn(0f, 1f)
                        val pAlpha = ((lifeNorm / 0.14f).coerceIn(0f, 1f)) * driftFadeGlobal

                        val travelPx = p.upwardSpeedPxPerSec * lifeSec
                        val swayPx = sin(lifeSec * p.swayFreq * PI.toFloat()) * p.swayAmpDp.dp.toPx()
                        val px = origin.x + cos(p.angleRad) * travelPx + swayPx
                        val py = origin.y + sin(p.angleRad) * travelPx
                        val pRadius = (p.sizeDp.dp.toPx() * 0.55f) * (1.05f - lifeNorm * 0.22f)

                        if (px in -40f..(w + 40f) && py in -60f..(h + 40f) && pAlpha > 0.01f) {
                            if (p.isHeart) {
                                rotate(
                                    degrees = p.rotationDeg + lifeNorm * 14f,
                                    pivot = Offset(px, py)
                                ) {
                                    HeartBurstMath.buildHeartPath(microHeartPath, px, py, pRadius)
                                    drawPath(
                                        path = microHeartPath,
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFFF99C2).copy(alpha = pAlpha),
                                                Color(0xFFFF2E7E).copy(alpha = pAlpha)
                                            ),
                                            center = Offset(px - pRadius * 0.25f, py - pRadius * 0.25f),
                                            radius = pRadius * 1.4f
                                        ),
                                        style = Fill
                                    )
                                }
                            } else {
                                drawNeonSparkleStar(
                                    path = sparklePath,
                                    center = Offset(px, py),
                                    radiusPx = pRadius,
                                    color = Color(0xFFFF99C2).copy(alpha = pAlpha * 0.9f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stage 5 (250ms+): Settled Frosted Liquid Glass `❤️ Liked` Pill at bottom-right
        val pillScale by animateFloatAsState(
            targetValue = if (isFavorite && badgeDelayReady) 1f else 0.72f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "neonSettledLikedScale"
        )
        AnimatedVisibility(
            visible = enabled && isFavorite && badgeDelayReady && showSettledPill,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.68f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = pillBottomPaddingDp.dp)
        ) {
            val pillBg = if (colors.isDark) {
                Color(0xFF1C1C22).copy(alpha = 0.74f)
            } else {
                Color(0xFFF8F9FA).copy(alpha = 0.85f)
            }
            val textColor = if (colors.isDark) Color.White else Color(0xFF111827)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pillBg,
                border = BorderStroke(1.dp, Color(0xFFFF4D94).copy(alpha = 0.48f)),
                shadowElevation = 10.dp,
                modifier = Modifier.clickable(onClick = onToggleFavoriteFromPill)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = "Liked (Tap to unlike)",
                        tint = Color(0xFFFF2E7E),
                        modifier = Modifier.size((17f * pillScale).dp)
                    )
                    Text(
                        text = "Liked",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = textColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawNeonGlossy3DHeart(
    bodyPath: Path,
    highlightPath: Path,
    center: Offset,
    radiusPx: Float,
    alpha: Float
) {
    // Outer soft magenta glow halo
    HeartBurstMath.buildHeartPath(bodyPath, center.x, center.y, radiusPx * 1.24f)
    drawPath(
        path = bodyPath,
        color = Color(0xFFFF2E7E).copy(alpha = 0.28f * alpha),
        style = Fill
    )

    // 3D pink-magenta gradient core (`#FF2E7E -> #FF7EB3`)
    HeartBurstMath.buildHeartPath(bodyPath, center.x, center.y, radiusPx)
    drawPath(
        path = bodyPath,
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFF7EB3).copy(alpha = alpha),
                Color(0xFFFF2E7E).copy(alpha = alpha),
                Color(0xFFC20E58).copy(alpha = alpha)
            ),
            center = Offset(center.x - radiusPx * 0.26f, center.y - radiusPx * 0.26f),
            radius = radiusPx * 1.48f
        ),
        style = Fill
    )

    // Specular glossy white top-left highlight
    HeartBurstMath.buildHeartPath(
        outPath = highlightPath,
        centerX = center.x - radiusPx * 0.23f,
        centerY = center.y - radiusPx * 0.23f,
        radiusPx = radiusPx * 0.36f
    )
    drawPath(
        path = highlightPath,
        color = Color.White.copy(alpha = 0.45f * alpha),
        style = Fill
    )
}

private fun DrawScope.drawNeonSparkleStar(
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
