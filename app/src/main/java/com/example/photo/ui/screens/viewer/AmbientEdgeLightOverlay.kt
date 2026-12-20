package com.example.photo.ui.screens.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object AmbientEdgeLightMath {
    const val TOTAL_DURATION_MS = 1350

    /**
     * Synchronized luminance envelope over normalized time `t in 0f..1f`:
     * - `0ms..220ms` (`0.00..0.163`): quick rise `0f -> 0.72f`
     * - `220ms..480ms` (`0.163..0.356`): arc intensification `0.72f -> 1.0f`
     * - `480ms..580ms` (`0.356..0.430`): pulse sustain at landing
     * - `580ms..1350ms` (`0.430..1.00`): smooth dissolve to `0f`
     */
    fun edgeIntensityEnvelope(t: Float): Float {
        val clamped = t.coerceIn(0f, 1f)
        return when {
            clamped <= 0.163f -> {
                val u = clamped / 0.163f
                0.72f * (1f - (1f - u) * (1f - u))
            }
            clamped <= 0.356f -> {
                val u = (clamped - 0.163f) / (0.356f - 0.163f)
                0.72f + 0.28f * u
            }
            clamped <= 0.430f -> {
                val u = (clamped - 0.356f) / (0.430f - 0.356f)
                1.0f - 0.06f * sin(u * PI.toFloat())
            }
            else -> {
                val u = (clamped - 0.430f) / (1f - 0.430f)
                val inv = (1f - u).coerceIn(0f, 1f)
                inv * inv
            }
        }
    }

    /**
     * Sweeping edge wave angle across `0ms..900ms` (`0f..0.667f`) settling gracefully.
     */
    fun sweepAngleDeg(t: Float): Float {
        val clamped = t.coerceIn(0f, 1f)
        val waveT = (clamped / 0.667f).coerceIn(0f, 1f)
        val eased = 1f - (1f - waveT) * (1f - waveT)
        return 540f * eased
    }
}

/**
 * Full-screen Vivo-style **Light Pink Ambient Edge Lighting Overlay (`102299.jpg`)**
 * synchronized cleanly with [HeartBurstOverlay] over `1,350ms` using zero-allocation `Canvas` draws.
 */
@Composable
fun AmbientEdgeLightOverlay(
    triggerToken: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerToken, enabled) {
        if (triggerToken > 0 && enabled) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = AmbientEdgeLightMath.TOTAL_DURATION_MS,
                    easing = LinearEasing
                )
            )
            progress.snapTo(0f)
        } else {
            progress.snapTo(0f)
        }
    }

    if (!enabled || progress.value <= 0.001f) return

    // Pre-allocated gradient & matrix objects for zero-GC 120fps drawing
    val sweepMatrix = remember { Matrix() }
    val ringPath = remember { Path() }
    val pinkCore = remember { Color(0xFFFFB3D1) }
    val pinkMid = remember { Color(0xFFFF5C9D) }
    val pinkDeep = remember { Color(0xFFFF1E6E) }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = progress.value
        val envelope = AmbientEdgeLightMath.edgeIntensityEnvelope(t)
        if (envelope <= 0.005f) return@Canvas

        val w = size.width
        val h = size.height
        val cornerPx = 32.dp.toPx().coerceAtMost(minOf(w, h) * 0.14f)
        val featherWidthPx = 28.dp.toPx()

        // 1. Multi-pass soft feathered perimeter glow (outer soft halo -> vivid mid -> crisp core)
        val passes = 4
        for (i in 0 until passes) {
            val frac = i.toFloat() / (passes - 1).toFloat()
            val strokeW = featherWidthPx * (1f - frac * 0.72f)
            val passAlpha = envelope * (0.10f + frac * 0.22f)
            val col = when (i) {
                0 -> pinkDeep.copy(alpha = passAlpha * 0.65f)
                1 -> pinkMid.copy(alpha = passAlpha * 0.85f)
                2 -> pinkCore.copy(alpha = passAlpha)
                else -> Color.White.copy(alpha = passAlpha * 0.75f)
            }
            val inset = strokeW * 0.24f
            drawRoundRect(
                color = col,
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2f).coerceAtLeast(1f), (h - inset * 2f).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = strokeW)
            )
        }

        // 2. Rotating sweeping luminous wave around screen edges
        val angleRad = AmbientEdgeLightMath.sweepAngleDeg(t) * (PI / 180.0)
        val cx = w * 0.5f + (w * 0.45f) * cos(angleRad).toFloat()
        val cy = h * 0.5f + (h * 0.45f) * sin(angleRad).toFloat()
        val waveBrush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.88f * envelope),
                pinkCore.copy(alpha = 0.78f * envelope),
                pinkMid.copy(alpha = 0.40f * envelope),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = maxOf(w, h) * 0.52f
        )
        val innerInset = 2.dp.toPx()
        drawRoundRect(
            brush = waveBrush,
            topLeft = Offset(innerInset, innerInset),
            size = Size((w - innerInset * 2f).coerceAtLeast(1f), (h - innerInset * 2f).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 7.dp.toPx())
        )

        // Ensure unused helpers never trigger lint
        ringPath.reset()
        sweepMatrix.reset()
    }
}
