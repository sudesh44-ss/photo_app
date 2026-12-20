package com.example.photo.engine.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class BokehShapeMode(val label: String) {
    CIRCLE("Circle"),
    OVAL("Oval"),
    LINEAR("Linear")
}

enum class BokehFlareMode(val label: String) {
    NONE("No flares"),
    STAR("Star"),
    CIRCLE_DOTS("Circle"),
    HEART("Heart");

    fun next(): BokehFlareMode = when (this) {
        NONE -> STAR
        STAR -> CIRCLE_DOTS
        CIRCLE_DOTS -> HEART
        HEART -> NONE
    }
}

/**
 * Interactive depth-blur & lens flare state for Glimpse's `Bokeh` tool (`100524.jpg`–`100529.jpg`).
 */
data class BokehParams(
    val enabled: Boolean = false,
    val shapeMode: BokehShapeMode = BokehShapeMode.CIRCLE,
    val flareMode: BokehFlareMode = BokehFlareMode.NONE,
    val blurIntensity: Float = 55f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.45f,
    val radiusX: Float = 0.28f,
    val radiusY: Float = 0.34f,
    val rotationDeg: Float = 0f
) {
    val isActive: Boolean
        get() = enabled && blurIntensity > 0.5f

    fun scaledBy(factor: Float): BokehParams {
        val safe = factor.coerceIn(0.65f, 1.45f)
        return copy(
            radiusX = (radiusX * safe).coerceIn(0.08f, 0.78f),
            radiusY = (radiusY * safe).coerceIn(0.08f, 0.78f)
        )
    }
}

/**
 * Pure depth-mask math and real on-device Bokeh Blur + Specular Lens Flare (`Star` / `Dots`) renderer.
 */
object BokehBlurEngine {

    /**
     * Computes sharp foreground weight `[0f..1f]` at normalized image coordinate `(xNorm, yNorm)`:
     * - `1f`: inside sharp in-focus zone
     * - smooth falloff across transition band
     * - `0f`: full blurred bokeh background
     */
    fun computeFocusWeight(
        xNorm: Float,
        yNorm: Float,
        params: BokehParams,
        imageAspect: Float = 1f
    ): Float {
        val dx = xNorm - params.centerX
        val dy = yNorm - params.centerY
        val safeAspect = imageAspect.coerceAtLeast(0.1f)

        val dist = when (params.shapeMode) {
            BokehShapeMode.CIRCLE -> {
                val r = params.radiusX.coerceAtLeast(0.06f)
                val adjDx = dx * safeAspect
                hypot(adjDx, dy) / r
            }
            BokehShapeMode.OVAL -> {
                val rad = Math.toRadians((-params.rotationDeg).toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val rx = params.radiusX.coerceAtLeast(0.06f)
                val ry = params.radiusY.coerceAtLeast(0.06f)
                val rotX = dx * cosA - dy * sinA
                val rotY = dx * sinA + dy * cosA
                hypot(rotX / rx, rotY / ry)
            }
            BokehShapeMode.LINEAR -> {
                val rad = Math.toRadians((-params.rotationDeg).toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val rotY = dx * sinA + dy * cosA
                val halfBand = params.radiusY.coerceAtLeast(0.05f)
                abs(rotY) / halfBand
            }
        }

        // Silky multi-stop DSLR optical falloff: crisp inner core (<= 0.56), smooth S-curve feather (0.56..1.52)
        val t = ((dist - 0.56f) / 0.96f).coerceIn(0f, 1f)
        val smooth = t * t * t * (t * (t * 6f - 15f) + 10f)
        return (1f - smooth).coerceIn(0f, 1f)
    }

    fun applyBokeh(
        bitmap: Bitmap,
        params: BokehParams,
        blurBitmapProvider: (Bitmap, Float) -> Bitmap
    ) {
        if (!params.isActive || bitmap.isRecycled) return
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return

        val radius = (params.blurIntensity / 100f * 26f).coerceIn(1f, 26f)
        val blurred = blurBitmapProvider(bitmap, radius)

        val sharpPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        bitmap.getPixels(sharpPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
        if (!blurred.isRecycled) blurred.recycle()

        val aspect = w.toFloat() / max(1, h).toFloat()
        val invW = 1f / w.toFloat()
        val invH = 1f / h.toFloat()

        // Optional highlight seed collection for Star / Circle Dot flares
        val needFlares = params.flareMode != BokehFlareMode.NONE
        val step = max(12, min(w, h) / 14)
        val flareCenters = if (needFlares) ArrayList<Triple<Float, Float, Int>>(28) else null

        for (y in 0 until h) {
            val yNorm = y * invH
            val rowOff = y * w
            val canSampleFlareY = needFlares && (y % step == step / 2)
            for (x in 0 until w) {
                val xNorm = x * invW
                val fg = computeFocusWeight(xNorm, yNorm, params, aspect)
                if (fg < 0.99f) {
                    val sp = sharpPx[rowOff + x]
                    val bp = blurPx[rowOff + x]
                    val bg = 1f - fg
                    val r = (((sp shr 16) and 0xFF) * fg + ((bp shr 16) and 0xFF) * bg).roundToInt()
                    val g = (((sp shr 8) and 0xFF) * fg + ((bp shr 8) and 0xFF) * bg).roundToInt()
                    val b = ((sp and 0xFF) * fg + (bp and 0xFF) * bg).roundToInt()
                    sharpPx[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

                    if (canSampleFlareY && (x % step == step / 2) && fg < 0.35f && (flareCenters?.size ?: 99) < 28) {
                        val lum = (0.299f * ((bp shr 16) and 0xFF) + 0.587f * ((bp shr 8) and 0xFF) + 0.114f * (bp and 0xFF)) / 255f
                        if (lum >= 0.70f) {
                            flareCenters?.add(Triple(x.toFloat(), y.toFloat(), bp))
                        }
                    }
                }
            }
        }
        bitmap.setPixels(sharpPx, 0, w, 0, 0, w, h)

        if (flareCenters != null && flareCenters.isNotEmpty()) {
            val canvas = Canvas(bitmap)
            val baseRadius = (min(w, h) * 0.022f * (0.4f + params.blurIntensity / 120f)).coerceIn(8f, 52f)
            val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, baseRadius * 0.10f)
            }
            for ((fx, fy, tintColor) in flareCenters) {
                val r = ((tintColor shr 16) and 0xFF).coerceAtLeast(180)
                val g = ((tintColor shr 8) and 0xFF).coerceAtLeast(170)
                val b = (tintColor and 0xFF).coerceAtLeast(160)
                val alphaFill = (72 + (params.blurIntensity * 0.45f).toInt()).coerceIn(60, 145)
                val discColor = Color.argb(alphaFill, r, g, b)

                when (params.flareMode) {
                    BokehFlareMode.CIRCLE_DOTS -> {
                        flarePaint.shader = RadialGradient(
                            fx, fy, baseRadius,
                            intArrayOf(
                                Color.argb((alphaFill * 0.45f).toInt(), r, g, b),
                                discColor,
                                Color.TRANSPARENT
                            ),
                            floatArrayOf(0f, 0.78f, 1f),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawCircle(fx, fy, baseRadius, flarePaint)
                        flarePaint.shader = null
                        strokePaint.color = Color.argb((alphaFill + 35).coerceAtMost(210), 255, 255, 255)
                        canvas.drawCircle(fx, fy, baseRadius * 0.88f, strokePaint)
                    }
                    BokehFlareMode.STAR -> {
                        flarePaint.shader = null
                        flarePaint.color = discColor
                        val starPath = buildSixPointStarPath(fx, fy, outerR = baseRadius * 1.15f, innerR = baseRadius * 0.24f)
                        canvas.drawPath(starPath, flarePaint)
                        flarePaint.color = Color.argb(190, 255, 255, 255)
                        canvas.drawCircle(fx, fy, baseRadius * 0.20f, flarePaint)
                    }
                    BokehFlareMode.HEART -> {
                        flarePaint.shader = null
                        flarePaint.color = Color.argb(alphaFill, max(r, 240), (g * 0.85f).toInt().coerceAtLeast(145), (b * 0.92f).toInt().coerceAtLeast(165))
                        val heartPath = buildHeartPath(fx, fy, radius = baseRadius * 1.05f)
                        canvas.drawPath(heartPath, flarePaint)
                        strokePaint.color = Color.argb((alphaFill + 30).coerceAtMost(215), 255, 228, 240)
                        canvas.drawPath(heartPath, strokePaint)
                    }
                    BokehFlareMode.NONE -> Unit
                }
            }
        }
    }

    private fun buildHeartPath(cx: Float, cy: Float, radius: Float): Path {
        val path = Path()
        val r = radius.coerceAtLeast(4f)
        path.moveTo(cx, cy + r * 0.82f)
        path.cubicTo(
            cx - r * 1.25f, cy + r * 0.12f,
            cx - r * 1.10f, cy - r * 0.92f,
            cx, cy - r * 0.28f
        )
        path.cubicTo(
            cx + r * 1.10f, cy - r * 0.92f,
            cx + r * 1.25f, cy + r * 0.12f,
            cx, cy + r * 0.82f
        )
        path.close()
        return path
    }

    private fun buildSixPointStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
        val path = Path()
        val points = 12
        for (i in 0 until points) {
            val angle = Math.toRadians((i * 30.0) - 90.0)
            val rad = if (i % 2 == 0) outerR else innerR
            val px = cx + (cos(angle) * rad).toFloat()
            val py = cy + (sin(angle) * rad).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }
}
