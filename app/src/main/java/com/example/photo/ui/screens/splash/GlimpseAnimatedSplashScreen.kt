package com.example.photo.ui.screens.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class SplashMicroSparkleSpec(
    val angleRad: Float,
    val maxRadiusDp: Float,
    val baseRadiusDp: Float,
    val delayFraction: Float,
    val tintIndex: Int
)

/**
 * Pure, unit-testable timing & interpolation curves for Glimpse's **6-Stage Kinetic Frosted Glass
 * Splash Screen (`2,000ms` choreography + `280ms` crossfade)**:
 * - `0.0s` (`0.00`): Spark Ignition (sonar rings + 4-point cyan/ice-blue star spark + micro-sparkles)
 * - `0.4s` (`0.20`): Layer Bloom & Rise (translucent periwinkle/cobalt rounded glass cards emerge)
 * - `0.8s` (`0.40`): Kinetic Glass Fan (3 layers fan smoothly into `-14°`, `0°`, `+14°` depth)
 * - `1.2s` (`0.60`): Starburst Pulse (radiant cross-flare + magenta/blue aura + haptic tick)
 * - `1.6s` (`0.80`): Brand Reveal (`Glimpse` gradient typography + `AI Media Vault` slide up `12dp -> 0dp`)
 * - `2.0s` (`1.00`): Settle & Ready (calm breathing glow + smooth `280ms` fadeOut)
 */
object GlimpseSplashChoreography {
    const val TOTAL_CHOREOGRAPHY_MS = 2000
    const val FADE_OUT_MS = 280
    const val HAPTIC_STARBURST_DELAY_MS = 1200L

    const val STAGE_SPARK = 0.00f
    const val STAGE_BLOOM = 0.20f
    const val STAGE_FAN = 0.40f
    const val STAGE_STARBURST = 0.60f
    const val STAGE_BRAND = 0.80f
    const val STAGE_SETTLE = 1.00f

    val LAYER_TARGET_ANGLES = floatArrayOf(-14f, 0f, 14f)

    fun layerBloomFraction(t: Float): Float {
        val u = ((t - STAGE_BLOOM) / (STAGE_FAN - STAGE_BLOOM)).coerceIn(0f, 1f)
        return 1f - (1f - u).pow(3)
    }

    fun layerFanRotationDeg(layerIndex: Int, t: Float): Float {
        val target = LAYER_TARGET_ANGLES[layerIndex.coerceIn(0, 2)]
        val u = ((t - STAGE_FAN) / (STAGE_STARBURST - STAGE_FAN)).coerceIn(0f, 1f)
        val eased = 1f - (1f - u).pow(3)
        return target * eased
    }

    fun starburstPulseIntensity(t: Float): Float {
        if (t < STAGE_STARBURST) return 0f
        val local = ((t - STAGE_STARBURST) / 0.24f).coerceIn(0f, 1f)
        return sin(local * PI.toFloat()).coerceIn(0f, 1f)
    }

    fun brandRevealFraction(t: Float): Float {
        val u = ((t - STAGE_BRAND) / 0.16f).coerceIn(0f, 1f)
        return 1f - (1f - u).pow(3)
    }

    fun createMicroSparkles(count: Int = 16): List<SplashMicroSparkleSpec> {
        val out = ArrayList<SplashMicroSparkleSpec>(count)
        for (i in 0 until count) {
            val a = ((i * 22.5f) + ((i * 17) % 13)) * (PI.toFloat() / 180f)
            val dist = 42f + ((i * 31) % 68).toFloat()
            val rad = 1.4f + ((i * 19) % 22) / 10f
            val delay = (i % 5) * 0.035f
            out += SplashMicroSparkleSpec(
                angleRad = a,
                maxRadiusDp = dist,
                baseRadiusDp = rad,
                delayFraction = delay,
                tintIndex = i % 3
            )
        }
        return out
    }

    /**
     * Populates a crisp concave 4-point diamond star centered at [center] with outer arm reach
     * [outerRadiusPx] and inner waist [innerWaistPx] without allocating any new `Path`.
     */
    fun buildFourPointStarPath(
        outPath: Path,
        center: Offset,
        outerRadiusPx: Float,
        innerWaistPx: Float
    ) {
        outPath.reset()
        val r = outerRadiusPx.coerceAtLeast(1f)
        val w = innerWaistPx.coerceIn(0.5f, r * 0.65f)
        outPath.moveTo(center.x, center.y - r)
        outPath.quadraticTo(center.x + w, center.y - w, center.x + r, center.y)
        outPath.quadraticTo(center.x + w, center.y + w, center.x, center.y + r)
        outPath.quadraticTo(center.x - w, center.y + w, center.x - r, center.y)
        outPath.quadraticTo(center.x - w, center.y - w, center.x, center.y - r)
        outPath.close()
    }
}

/**
 * 6-Stage Zero-Allocation Kinetic Frosted Glass Splash Screen (`Screenshot_20261214_080621.jpg`).
 * Covers the viewport cleanly with `#000000` AMOLED backdrop (transparent system bars) and
 * crossfades into Home after `2,000ms` without white flashes or layout jumps.
 */
@Composable
fun GlimpseAnimatedSplashScreen(
    visible: Boolean,
    replayTrigger: Int = 0,
    onAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var internalVisible by remember { mutableStateOf(visible) }

    val sparkles = remember { GlimpseSplashChoreography.createMicroSparkles(16) }
    val cardPath = remember { Path() }
    val starPath = remember { Path() }

    val cardSizePx = with(density) { 104.dp.toPx() }
    val cardCornerPx = with(density) { 22.dp.toPx() }
    var lastPreparedSizePx by remember { mutableStateOf(-1f) }
    if (lastPreparedSizePx != cardSizePx) {
        lastPreparedSizePx = cardSizePx
        cardPath.reset()
        val half = cardSizePx * 0.5f
        cardPath.addRoundRect(
            RoundRect(
                rect = Rect(-half, -half, half, half),
                cornerRadius = CornerRadius(cardCornerPx, cardCornerPx)
            )
        )
    }

    // Calm breathing aura during Stage 6 Settle
    val infiniteTransition = rememberInfiniteTransition(label = "splashSettleBreathe")
    val settleBreathe by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breatheScale"
    )

    LaunchedEffect(visible, replayTrigger) {
        if (!visible) {
            internalVisible = false
            return@LaunchedEffect
        }
        internalVisible = true
        var finishedCleanly = false
        try {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = GlimpseSplashChoreography.TOTAL_CHOREOGRAPHY_MS,
                    easing = LinearEasing
                )
            )
            delay(120L)
            internalVisible = false
            delay(GlimpseSplashChoreography.FADE_OUT_MS.toLong())
            finishedCleanly = true
        } finally {
            if (finishedCleanly) {
                onAnimationFinished()
            }
        }
    }

    LaunchedEffect(visible, replayTrigger) {
        if (visible) {
            delay(GlimpseSplashChoreography.HAPTIC_STARBURST_DELAY_MS)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val cyanSpark = remember { Color(0xFF7DE8FF) }
    val iceBlue = remember { Color(0xFFA7C7FF) }
    val periwinkle = remember { Color(0xFF6B8CFF) }
    val cobalt = remember { Color(0xFF4E6EF2) }
    val magentaAura = remember { Color(0xFFC054FF) }

    AnimatedVisibility(
        visible = internalVisible,
        exit = fadeOut(animationSpec = tween(GlimpseSplashChoreography.FADE_OUT_MS)),
        modifier = modifier.fillMaxSize()
    ) {
        val t = progress.value
        val brandReveal = GlimpseSplashChoreography.brandRevealFraction(t)
        val slideUpPx = with(density) { (12.dp * (1f - brandReveal)).toPx().roundToInt() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.size(260.dp)) {
                    if (size.width <= 1f || size.height <= 1f) return@Canvas
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val center = Offset(cx, cy)

                    // 1. Soft Ambient Radial Aura (Blue + Magenta burst in Stage 4, calm breathing at Stage 6)
                    val burstPulse = GlimpseSplashChoreography.starburstPulseIntensity(t)
                    val baseAuraRadius = (112.dp.toPx() * if (t >= GlimpseSplashChoreography.STAGE_BRAND) settleBreathe else (0.65f + 0.35f * t))
                        .coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                periwinkle.copy(alpha = (0.28f + burstPulse * 0.24f).coerceIn(0f, 1f)),
                                magentaAura.copy(alpha = (0.10f + burstPulse * 0.22f).coerceIn(0f, 1f)),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseAuraRadius
                        ),
                        radius = baseAuraRadius,
                        center = center
                    )

                    // 2. Stage 1 (`0.0s..0.4s`): Sonar Ignition Rings & Micro-Sparkles
                    if (t < 0.75f) {
                        val ringPhase = (t / 0.65f).coerceIn(0f, 1f)
                        for (ringIdx in 0 until 3) {
                            val localU = ((ringPhase - ringIdx * 0.14f) / 0.72f).coerceIn(0f, 1f)
                            if (localU > 0f && localU < 1f) {
                                val r = 14.dp.toPx() + localU * 108.dp.toPx()
                                val a = (1f - localU).pow(1.5f) * 0.55f
                                drawCircle(
                                    color = cyanSpark.copy(alpha = a),
                                    radius = r,
                                    center = center,
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                            }
                        }

                        sparkles.forEach { sp ->
                            val su = ((t - sp.delayFraction) / 0.52f).coerceIn(0f, 1f)
                            if (su > 0f && su < 1f) {
                                val distPx = sp.maxRadiusDp.dp.toPx() * (1f - (1f - su).pow(2))
                                val sx = cx + cos(sp.angleRad) * distPx
                                val sy = cy + sin(sp.angleRad) * distPx
                                val sAlpha = sin(su * PI.toFloat()).coerceIn(0f, 1f) * 0.85f
                                val color = when (sp.tintIndex) {
                                    0 -> Color.White
                                    1 -> cyanSpark
                                    else -> iceBlue
                                }
                                drawCircle(
                                    color = color.copy(alpha = sAlpha),
                                    radius = sp.baseRadiusDp.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }

                    // 3. Ambient Halo Rings during Stage 3–6 (`0.8s..2.0s`)
                    if (t >= GlimpseSplashChoreography.STAGE_FAN) {
                        val haloAlpha = (((t - GlimpseSplashChoreography.STAGE_FAN) / 0.25f).coerceIn(0f, 1f)) * 0.16f
                        drawCircle(
                            color = iceBlue.copy(alpha = haloAlpha),
                            radius = 78.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawCircle(
                            color = periwinkle.copy(alpha = haloAlpha * 0.75f),
                            radius = 96.dp.toPx(),
                            center = center,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                    }

                    // 4. Stage 2 & 3 (`0.4s..0.8s+`): 3 Layered Translucent Frosted Glass Cards (`-14°`, `0°`, `+14°`)
                    val bloom = GlimpseSplashChoreography.layerBloomFraction(t)
                    if (bloom > 0.01f) {
                        val cardOffsetsDp = floatArrayOf(-5f, 0f, 5f)
                        val layerAlphas = floatArrayOf(0.32f, 0.44f, 0.58f)
                        for (layer in 0 until 3) {
                            val angle = GlimpseSplashChoreography.layerFanRotationDeg(layer, t)
                            val scaleVal = (0.58f + 0.42f * bloom) * (0.94f + layer * 0.03f)
                            val yShiftPx = cardOffsetsDp[layer].dp.toPx() * bloom + (16.dp.toPx() * (1f - bloom))
                            val alpha = layerAlphas[layer] * bloom

                            translate(left = cx, top = cy + yShiftPx) {
                                rotate(degrees = angle, pivot = Offset.Zero) {
                                    scale(scale = scaleVal, pivot = Offset.Zero) {
                                        drawPath(
                                            path = cardPath,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    iceBlue.copy(alpha = alpha),
                                                    periwinkle.copy(alpha = alpha * 0.90f),
                                                    cobalt.copy(alpha = alpha * 0.82f)
                                                ),
                                                start = Offset(-cardSizePx * 0.5f, -cardSizePx * 0.5f),
                                                end = Offset(cardSizePx * 0.5f, cardSizePx * 0.5f)
                                            )
                                        )
                                        drawPath(
                                            path = cardPath,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.72f * bloom),
                                                    cyanSpark.copy(alpha = 0.35f * bloom),
                                                    Color.White.copy(alpha = 0.14f * bloom)
                                                ),
                                                start = Offset(-cardSizePx * 0.5f, -cardSizePx * 0.5f),
                                                end = Offset(cardSizePx * 0.5f, cardSizePx * 0.5f)
                                            ),
                                            style = Stroke(width = 1.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Stage 4 (`1.2s`): Radiant Cyan-White Starburst Cross-Flare
                    if (burstPulse > 0.01f) {
                        val armLen = (92.dp.toPx() * (0.4f + 0.6f * burstPulse)).coerceAtLeast(1f)
                        val strokeW = (2.5.dp.toPx() * burstPulse).coerceAtLeast(0.5f)
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.9f * burstPulse), Color.Transparent),
                                startX = cx - armLen,
                                endX = cx + armLen
                            ),
                            start = Offset(cx - armLen, cy),
                            end = Offset(cx + armLen, cy),
                            strokeWidth = strokeW
                        )
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, cyanSpark.copy(alpha = 0.9f * burstPulse), Color.Transparent),
                                startY = cy - armLen,
                                endY = cy + armLen
                            ),
                            start = Offset(cx, cy - armLen),
                            end = Offset(cx, cy + armLen),
                            strokeWidth = strokeW
                        )
                    }

                    // 6. Central 4-Point Concave Star Emblem:
                    // Ignites bright cyan/white (Stage 1..4), then settles cleanly into its dark-cutout emblem form inside the glass stack (Stage 5..6)
                    val sparkScale = when {
                        t < GlimpseSplashChoreography.STAGE_BLOOM -> {
                            val su = (t / GlimpseSplashChoreography.STAGE_BLOOM).coerceIn(0f, 1f)
                            0.35f + 0.85f * (1f - (1f - su).pow(2))
                        }
                        t < GlimpseSplashChoreography.STAGE_STARBURST -> 1.0f
                        t < GlimpseSplashChoreography.STAGE_BRAND -> 1.0f + 0.22f * burstPulse
                        else -> 1.0f
                    }
                    val cutoutMix = ((t - GlimpseSplashChoreography.STAGE_STARBURST) /
                        (GlimpseSplashChoreography.STAGE_BRAND - GlimpseSplashChoreography.STAGE_STARBURST))
                        .coerceIn(0f, 1f)

                    val starOuter = 22.dp.toPx() * sparkScale
                    val starWaist = 5.4.dp.toPx() * sparkScale
                    GlimpseSplashChoreography.buildFourPointStarPath(starPath, center, starOuter, starWaist)

                    drawStarEmblemLayer(
                        starPath = starPath,
                        center = center,
                        cutoutMix = cutoutMix,
                        cyanSpark = cyanSpark,
                        iceBlue = iceBlue
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Stage 5 (`1.6s` — Brand Reveal): Bold Ice-Blue/White Gradient Typography + Muted Subtitle
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset(0, slideUpPx) }
                        .graphicsLayer { alpha = brandReveal }
                ) {
                    Text(
                        text = "Glimpse",
                        style = TextStyle(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.White, Color(0xFFB8DAFF), Color(0xFF7DB2FF))
                            ),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AI Media Vault",
                        color = Color(0xFF9CA3B4),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.6.sp
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawStarEmblemLayer(
    starPath: Path,
    center: Offset,
    cutoutMix: Float,
    cyanSpark: Color,
    iceBlue: Color
) {
    if (cutoutMix < 0.99f) {
        val brightAlpha = (1f - cutoutMix).coerceIn(0f, 1f)
        val starRadius = 28.dp.toPx().coerceAtLeast(1f)
        drawPath(
            path = starPath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = brightAlpha),
                    cyanSpark.copy(alpha = brightAlpha * 0.88f)
                ),
                center = center,
                radius = starRadius
            )
        )
    }
    if (cutoutMix > 0.01f) {
        drawPath(
            path = starPath,
            color = Color(0xFF060812).copy(alpha = 0.94f * cutoutMix)
        )
        drawPath(
            path = starPath,
            color = iceBlue.copy(alpha = 0.65f * cutoutMix),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}
