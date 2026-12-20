package com.example.photo.ui.components

import android.graphics.Paint
import android.graphics.PathMeasure
import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.NormalizedWatermarkBox
import com.example.photo.engine.editor.WatermarkBrushStroke
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object WatermarkEraseAnimationDefaults {
    const val MIN_VISUAL_SWEEP_MS: Long = 900L
    const val CROSSFADE_SETTLE_MS: Int = 260
    val DEFAULT_CORNER_BOUNDS = RectF(0.75f, 0.84f, 0.97f, 0.96f)
}

data class EraseSweepSample(
    val tipX: Float,
    val tipY: Float,
    val tangentDeg: Float,
    val strokeWidthPx: Float,
    val trailPoints: List<Offset>,
    val sweptComposePath: Path,
    val filledCorridorPath: android.graphics.Path
)

/**
 * Pure trajectory & `PathMeasure` geometry helper for the **Live Animated Erasing Brush** sweep.
 */
object WatermarkErasePathBuilder {

    fun resolveTargetBounds(
        maskBox: NormalizedWatermarkBox?,
        manualStrokes: List<WatermarkBrushStroke>
    ): RectF {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE

        maskBox?.let { b ->
            left = min(left, b.left)
            top = min(top, b.top)
            right = max(right, b.right)
            bottom = max(bottom, b.bottom)
        }
        for (stroke in manualStrokes) {
            for ((px, py) in stroke.points) {
                left = min(left, (px - stroke.normalizedRadius).coerceIn(0f, 1f))
                top = min(top, (py - stroke.normalizedRadius).coerceIn(0f, 1f))
                right = max(right, (px + stroke.normalizedRadius).coerceIn(0f, 1f))
                bottom = max(bottom, (py + stroke.normalizedRadius).coerceIn(0f, 1f))
            }
        }
        if (right <= left || bottom <= top) {
            return RectF(WatermarkEraseAnimationDefaults.DEFAULT_CORNER_BOUNDS)
        }
        return RectF(
            left.coerceIn(0.01f, 0.98f),
            top.coerceIn(0.01f, 0.98f),
            right.coerceIn(0.02f, 0.99f),
            bottom.coerceIn(0.02f, 0.99f)
        )
    }

    /**
     * Generates a natural 3-pass continuous S-curve / zig-zag brush path covering the target bounds.
     */
    fun buildZigZagErasePath(boundsPx: RectF): android.graphics.Path {
        val w = max(16f, boundsPx.width())
        val h = max(12f, boundsPx.height())
        val padX = w * 0.08f
        val xL = boundsPx.left - padX
        val xR = boundsPx.right + padX
        val y0 = boundsPx.top + h * 0.22f
        val y1 = boundsPx.top + h * 0.50f
        val y2 = boundsPx.top + h * 0.80f

        return android.graphics.Path().apply {
            moveTo(xL, y0)
            // Sweep 1: Left -> Right with gentle S-arch
            cubicTo(
                xL + w * 0.35f, y0 - h * 0.14f,
                xL + w * 0.65f, y1 + h * 0.06f,
                xR, y0 + h * 0.08f
            )
            // Diagonal turn back across mid band
            cubicTo(
                xR + padX * 0.4f, y1,
                xL + w * 0.62f, y1 - h * 0.10f,
                xL, y1 + h * 0.06f
            )
            // Sweep 3: Left -> Right across lower edge
            cubicTo(
                xL + w * 0.36f, y2 + h * 0.14f,
                xL + w * 0.72f, y2 - h * 0.08f,
                xR, y2
            )
        }
    }

    /**
     * Evaluates the animated brush tip `(x, y)`, trailing micro-sparkles, open swept stroke [Path],
     * and filled stroke corridor [android.graphics.Path] at normalized [progress] (`0f..1f`).
     */
    fun sampleAtProgress(
        boundsPx: RectF,
        progress: Float
    ): EraseSweepSample {
        val p = progress.coerceIn(0f, 1f)
        val fullPath = buildZigZagErasePath(boundsPx)
        val pm = PathMeasure(fullPath, false)
        val totalLen = pm.length.coerceAtLeast(1f)
        val dist = totalLen * p

        val segmentAndroid = android.graphics.Path()
        pm.getSegment(0f, dist, segmentAndroid, true)

        val pos = FloatArray(2)
        val tan = FloatArray(2)
        pm.getPosTan(dist, pos, tan)
        val tangentDeg = (atan2(tan[1].toDouble(), tan[0].toDouble()) * 180.0 / PI).toFloat()

        val trail = ArrayList<Offset>(5)
        for (i in 1..5) {
            val dBack = (dist - totalLen * (i * 0.045f)).coerceAtLeast(0f)
            val tPos = FloatArray(2)
            if (pm.getPosTan(dBack, tPos, null)) {
                trail.add(Offset(tPos[0], tPos[1]))
            }
        }

        val strokeW = max(24f, boundsPx.height() * 0.62f)
        val fillPaint = Paint().apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val filledCorridor = android.graphics.Path()
        fillPaint.getFillPath(segmentAndroid, filledCorridor)

        return EraseSweepSample(
            tipX = pos[0],
            tipY = pos[1],
            tangentDeg = tangentDeg,
            strokeWidthPx = strokeW,
            trailPoints = trail,
            sweptComposePath = segmentAndroid.asComposePath(),
            filledCorridorPath = filledCorridor
        )
    }
}

/**
 * Clips the `After` (clean) layer cleanly during active watermark processing to the union of:
 * 1. The vertical left-to-right progress curtain `[0 .. width * progress]`, AND
 * 2. The swept eraser brush corridor (`filledCorridorPath`) directly over [watermarkBounds],
 * so the user sees the brush physically wiping away the watermark in real time!
 */
fun Modifier.clipProgressiveEraseReveal(
    watermarkBounds: RectF,
    progress: Float
): Modifier = drawWithCache {
    val p = progress.coerceIn(0f, 1f)
    val boundsPx = RectF(
        watermarkBounds.left * size.width,
        watermarkBounds.top * size.height,
        watermarkBounds.right * size.width,
        watermarkBounds.bottom * size.height
    )
    val sample = WatermarkErasePathBuilder.sampleAtProgress(boundsPx, p)
    val curtainRect = android.graphics.Path().apply {
        addRect(0f, 0f, size.width * p, size.height, android.graphics.Path.Direction.CW)
    }
    val combined = android.graphics.Path(curtainRect).apply {
        op(sample.filledCorridorPath, android.graphics.Path.Op.UNION)
    }.asComposePath()

    onDrawWithContent {
        clipPath(combined) {
            this@onDrawWithContent.drawContent()
        }
    }
}

/**
 * 60 FPS GPU Canvas overlay rendering the Frosted Liquid Glass glowing eraser nib, trailing
 * micro-sparkles, active swept aura, and floating progress/thermal pill during `isProcessing`.
 */
@Composable
fun WatermarkEraseAnimationOverlay(
    watermarkBounds: RectF,
    progress: Float,
    statusLabel: String,
    thermalHint: String?,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val p = progress.coerceIn(0f, 1f)
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boundsPx = RectF(
                watermarkBounds.left * size.width,
                watermarkBounds.top * size.height,
                watermarkBounds.right * size.width,
                watermarkBounds.bottom * size.height
            )
            val sample = WatermarkErasePathBuilder.sampleAtProgress(boundsPx, p)

            // Vertical progress curtain sheen moving 0% -> 100%
            val curtainX = (size.width * p).coerceIn(0f, size.width)
            drawLine(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.85f),
                        accentColor.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.85f),
                        Color.Transparent
                    )
                ),
                start = Offset(curtainX, 0f),
                end = Offset(curtainX, size.height),
                strokeWidth = 2.5.dp.toPx()
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.16f)),
                    startX = (curtainX - 28.dp.toPx()).coerceAtLeast(0f),
                    endX = curtainX
                ),
                topLeft = Offset((curtainX - 28.dp.toPx()).coerceAtLeast(0f), 0f),
                size = androidx.compose.ui.geometry.Size(28.dp.toPx().coerceAtMost(curtainX), size.height)
            )

            // Soft cyan-white aura along the active brush sweep path
            if (p > 0.01f) {
                drawPath(
                    path = sample.sweptComposePath,
                    color = accentColor.copy(alpha = 0.24f),
                    style = Stroke(
                        width = sample.strokeWidthPx * 0.48f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 4-5 fading trailing micro-sparkles behind the eraser nib
            sample.trailPoints.forEachIndexed { idx, pt ->
                val fade = (1f - idx * 0.18f).coerceAtLeast(0.15f)
                val angleRad = (idx * 1.15f).toDouble()
                val jitter = Offset(
                    (cos(angleRad) * (idx + 1) * 3.2f).toFloat(),
                    (sin(angleRad) * (idx + 1) * 2.8f).toFloat()
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f * fade),
                    radius = (3.4f - idx * 0.45f).coerceAtLeast(1.2f).dp.toPx(),
                    center = pt + jitter
                )
            }

            // Frosted Liquid Glass circular eraser brush nib (`18.dp` translucent ring + radial glow)
            val tip = Offset(sample.tipX, sample.tipY)
            val glowRadius = 22.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f),
                        accentColor.copy(alpha = 0.42f),
                        Color.Transparent
                    ),
                    center = tip,
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = tip
            )
            val nibRadius = 9.dp.toPx()
            drawCircle(
                color = Color(0x55FFFFFF),
                radius = nibRadius,
                center = tip
            )
            drawCircle(
                color = Color.White,
                radius = nibRadius,
                center = tip,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // Compact floating Frosted Liquid Glass status pill
        Surface(
            shape = CircleShape,
            color = if (isDark) Color(0xCC0D1017) else Color(0xE6FFFFFF),
            border = BorderStroke(1.dp, if (isDark) Color(0x36FFFFFF) else Color(0x24000000)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = statusLabel,
                        color = if (isDark) Color.White else Color(0xFF0F172A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!thermalHint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = thermalHint,
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
