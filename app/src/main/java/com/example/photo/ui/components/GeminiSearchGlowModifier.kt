package com.example.photo.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Pure configuration and choreography timing constants for the 3-Stage
 * Right-to-Left Google Gemini / AI Mode signature focus lighting effect.
 */
object GeminiSearchLightingConfig {
    const val STAGE1_AURORA_FADE_MS: Int = 350
    const val STAGE2_BEAM_DELAY_MS: Int = 150
    const val STAGE2_BEAM_SWEEP_MS: Int = 400
    const val STAGE3_PERIMETER_REVEAL_MS: Int = 420
    const val STAGE3_AMBIENT_DRIFT_MS: Int = 6000
    const val UNFOCUS_FADE_OUT_MS: Int = 250

    const val BEAM_START_X: Float = 1.15f
    const val BEAM_END_X: Float = -0.15f

    const val DARK_AURORA_MAX_ALPHA: Float = 0.40f
    const val LIGHT_AURORA_MAX_ALPHA: Float = 0.22f

    // #FBBC04 Amber -> #EA4335 Red -> #34A853 Green -> #4285F4 Blue -> #9B72CB Violet
    val AURORA_COLORS: List<Color> = listOf(
        Color(0xFFFBBC04),
        Color(0xFFEA4335),
        Color(0xFF34A853),
        Color(0xFF4285F4),
        Color(0xFF9B72CB)
    )

    // Perimeter sweep colors ordered around capsule (top-right blue -> left green/amber -> bottom red/violet -> blue)
    val PERIMETER_SWEEP_COLORS: IntArray = intArrayOf(
        Color(0xFF4285F4).toArgb(),
        Color(0xFF9B72CB).toArgb(),
        Color(0xFFEA4335).toArgb(),
        Color(0xFFFBBC04).toArgb(),
        Color(0xFF34A853).toArgb(),
        Color(0xFF4285F4).toArgb()
    )

    val BEAM_STREAK_COLORS: List<Color> = listOf(
        Color.Transparent,
        Color(0xFF38BDF8),
        Color(0xFF4285F4),
        Color(0xFFA855F7),
        Color.Transparent
    )

    fun computeBeamX(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        return BEAM_START_X + (BEAM_END_X - BEAM_START_X) * clamped
    }

    fun auroraMaxAlphaForTheme(isDark: Boolean): Float =
        if (isDark) DARK_AURORA_MAX_ALPHA else LIGHT_AURORA_MAX_ALPHA
}

/**
 * Stage 2 & Stage 3 GPU-cached lighting modifier around the Search Pill (`100681.jpg` -> `100682.jpg`):
 * - Allocates all native Android `Paint`, `BlurMaskFilter`, `SweepGradient`, and `Matrix` instances
 *   inside `Modifier.drawWithCache` (zero per-frame object allocations at 120FPS).
 * - Sweeps a glowing cyan-blue-violet energy streak from right edge (`1.15f`) to left edge (`-0.15f`).
 * - Reveals the `2.dp` crisp rainbow perimeter stroke + `14.dp` outer bloom right-to-left,
 *   maintains a gentle `6000ms` ambient phase drift while focused, and fades out in `250ms` when unfocused.
 */
fun Modifier.geminiFocusLighting(
    isFocused: Boolean,
    cornerRadius: Dp = 28.dp
): Modifier = composed {
    val visibilityAlpha = remember { Animatable(0f) }
    val beamProgress = remember { Animatable(0f) }
    val haloReveal = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "geminiHaloAmbient")
    val ambientPhaseDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = GeminiSearchLightingConfig.STAGE3_AMBIENT_DRIFT_MS,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "geminiHaloPhase"
    )

    LaunchedEffect(isFocused) {
        if (isFocused) {
            visibilityAlpha.snapTo(1f)
            beamProgress.snapTo(0f)
            haloReveal.snapTo(0f)

            launch {
                kotlinx.coroutines.delay(GeminiSearchLightingConfig.STAGE2_BEAM_DELAY_MS.toLong())
                beamProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = GeminiSearchLightingConfig.STAGE2_BEAM_SWEEP_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            launch {
                kotlinx.coroutines.delay((GeminiSearchLightingConfig.STAGE2_BEAM_DELAY_MS + 90).toLong())
                haloReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = GeminiSearchLightingConfig.STAGE3_PERIMETER_REVEAL_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            }
        } else {
            visibilityAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = GeminiSearchLightingConfig.UNFOCUS_FADE_OUT_MS,
                    easing = FastOutSlowInEasing
                )
            )
            beamProgress.snapTo(0f)
            haloReveal.snapTo(0f)
        }
    }

    this.drawWithCache {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rx = cornerRadius.toPx().coerceAtMost(h * 0.5f)
        val outerBlurPx = 14.dp.toPx()
        val beamBlurPx = 18.dp.toPx()
        val strokePx = 2.dp.toPx()

        val sweepShader = SweepGradient(
            cx,
            cy,
            GeminiSearchLightingConfig.PERIMETER_SWEEP_COLORS,
            null
        )
        val shaderMatrix = Matrix()

        val outerHaloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 6.dp.toPx()
            maskFilter = BlurMaskFilter(outerBlurPx, BlurMaskFilter.Blur.NORMAL)
            shader = sweepShader
        }

        val crispStrokePaint = Paint().apply {
            style = PaintingStyle.Stroke
            strokeWidth = strokePx
        }

        val beamNativePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            maskFilter = BlurMaskFilter(beamBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
        val beamStreakColorsArgb = intArrayOf(
            Color.Transparent.toArgb(),
            Color(0xFF38BDF8).toArgb(),
            Color(0xFF4285F4).toArgb(),
            Color(0xFFA855F7).toArgb(),
            Color.Transparent.toArgb()
        )
        val beamWidthPx = w * 0.34f

        onDrawWithContent {
            val alphaNow = visibilityAlpha.value
            if (alphaNow > 0.005f) {
                shaderMatrix.setRotate(ambientPhaseDeg, cx, cy)
                sweepShader.setLocalMatrix(shaderMatrix)

                val revealFrac = haloReveal.value.coerceIn(0f, 1f)
                val revealLeftPx = w * (1f - revealFrac)

                // Outer bloom halo behind pill border, revealed right -> left
                if (revealFrac > 0.01f) {
                    outerHaloPaint.alpha = (alphaNow * 190f * revealFrac).toInt().coerceIn(0, 255)
                    drawIntoCanvas { canvas ->
                        canvas.save()
                        canvas.nativeCanvas.clipRect(
                            revealLeftPx - outerBlurPx,
                            -outerBlurPx,
                            w + outerBlurPx,
                            h + outerBlurPx
                        )
                        canvas.nativeCanvas.drawRoundRect(
                            0f,
                            0f,
                            w,
                            h,
                            rx,
                            rx,
                            outerHaloPaint
                        )
                        canvas.restore()
                    }
                }
            }

            drawContent()

            val alphaNowAfter = visibilityAlpha.value
            if (alphaNowAfter <= 0.005f) return@onDrawWithContent

            val revealFrac = haloReveal.value.coerceIn(0f, 1f)
            val revealLeftPx = w * (1f - revealFrac)

            // Crisp 2.dp multi-color perimeter border revealed right -> left
            if (revealFrac > 0.01f) {
                crispStrokePaint.asFrameworkPaint().apply {
                    shader = sweepShader
                    alpha = (alphaNowAfter * 255f * revealFrac).toInt().coerceIn(0, 255)
                }
                drawIntoCanvas { canvas ->
                    canvas.save()
                    canvas.nativeCanvas.clipRect(revealLeftPx, -strokePx, w + strokePx, h + strokePx)
                    canvas.drawRoundRect(
                        strokePx * 0.5f,
                        strokePx * 0.5f,
                        w - strokePx * 0.5f,
                        h - strokePx * 0.5f,
                        rx,
                        rx,
                        crispStrokePaint
                    )
                    canvas.restore()
                }
            }

            // Stage 2: High-intensity right-to-left energy streak across pill axis
            val bp = beamProgress.value
            if (bp in 0.01f..0.99f) {
                val beamCenterX = w * GeminiSearchLightingConfig.computeBeamX(bp)
                val startX = beamCenterX - beamWidthPx * 0.5f
                val endX = beamCenterX + beamWidthPx * 0.5f
                val beamFadeEnvelope = kotlin.math.sin(bp * Math.PI).toFloat().coerceIn(0f, 1f)
                beamNativePaint.alpha = (alphaNowAfter * 235f * beamFadeEnvelope).toInt().coerceIn(0, 255)
                beamNativePaint.shader = android.graphics.LinearGradient(
                    startX,
                    cy,
                    endX,
                    cy,
                    beamStreakColorsArgb,
                    null,
                    android.graphics.Shader.TileMode.CLAMP
                )
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(
                        startX,
                        -4.dp.toPx(),
                        endX,
                        h + 4.dp.toPx(),
                        rx,
                        rx,
                        beamNativePaint
                    )
                }
            }
        }
    }
}

/**
 * Stage 1 Bottom-Edge Ambient Aurora Wash (`100683.jpg`):
 * Soft multi-stop Google/Gemini aurora fading smoothly into AMOLED `#000000` (or subtle `0.22f`
 * veil in Light Mode) along the lower viewport edge while the Search input holds cursor focus.
 */
@Composable
fun GeminiBottomAuroraWash(
    isFocused: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val maxAlpha = GeminiSearchLightingConfig.auroraMaxAlphaForTheme(isDark)
    val animatedAlpha by animateFloatAsState(
        targetValue = if (isFocused) maxAlpha else 0f,
        animationSpec = tween(
            durationMillis = if (isFocused) {
                GeminiSearchLightingConfig.STAGE1_AURORA_FADE_MS
            } else {
                GeminiSearchLightingConfig.UNFOCUS_FADE_OUT_MS
            },
            easing = FastOutSlowInEasing
        ),
        label = "geminiBottomAuroraAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .drawWithCache {
                val horizontalAurora = Brush.horizontalGradient(
                    colors = GeminiSearchLightingConfig.AURORA_COLORS,
                    startX = 0f,
                    endX = size.width
                )
                val topFeatherFade = Brush.verticalGradient(
                    colors = listOf(
                        if (isDark) Color.Black else Color.White,
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.72f
                )
                onDrawBehind {
                    if (animatedAlpha > 0.005f) {
                        drawRect(
                            brush = horizontalAurora,
                            alpha = animatedAlpha * 0.72f
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF4285F4).copy(alpha = animatedAlpha),
                                    Color(0xFF9B72CB).copy(alpha = animatedAlpha * 0.65f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.72f, size.height),
                                radius = size.width * 0.65f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFEA4335).copy(alpha = animatedAlpha * 0.85f),
                                    Color(0xFFFBBC04).copy(alpha = animatedAlpha * 0.55f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.28f, size.height),
                                radius = size.width * 0.55f
                            )
                        )
                        drawRect(brush = topFeatherFade)
                    }
                }
            }
    )
}
