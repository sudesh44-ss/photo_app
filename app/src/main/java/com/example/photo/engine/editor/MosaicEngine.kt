package com.example.photo.engine.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 10 Mosaic Privacy & Creative Pattern Brushes (`100533.jpg`, `100534.jpg`, `100536.jpg`).
 */
enum class MosaicBrushStyle(
    val label: String,
    val isPrivacyEffect: Boolean
) {
    GAUSSIAN_BLUR("Smooth Blur", true),
    SQUARE_PIXELATE("Pixelate", true),
    FROSTED_GLASS("Frosted", true),
    SPARKLE_NEBULA("Nebula Blur", true),
    NEWSPAPER("Newspaper", false),
    PINK_HEARTS("Hearts", false),
    BLUE_CLOUDS("Clouds", false),
    FLORAL_CREAM("Floral", false),
    STARRY_SKY("Starry", false),
    BOTANICAL_LEAF("Botanical", false)
}

data class MosaicStroke(
    val id: Long,
    val style: MosaicBrushStyle,
    val strokeWidthNorm: Float,
    val isEraser: Boolean = false,
    val points: List<NormalizedPoint>
)

/**
 * Renders masked privacy blur, pixelation, frosted glass, and creative pattern brushes onto bitmaps,
 * honoring sequential [MosaicStroke.isEraser] strokes cleanly so erasing restores underlying pixels.
 */
object MosaicEngine {

    fun applyMosaicStrokes(
        bitmap: Bitmap,
        strokes: List<MosaicStroke>,
        blurProvider: (Bitmap, Float) -> Bitmap
    ) {
        val visibleCount = strokes.count { !it.isEraser && it.points.isNotEmpty() }
        if (visibleCount == 0 || bitmap.isRecycled) return

        val w = bitmap.width
        val h = bitmap.height
        val minDim = min(w, h).toFloat()
        val canvas = Canvas(bitmap)

        // Maintain sequential composite masks per MosaicBrushStyle so erase strokes punch holes properly
        val layerMasks = HashMap<MosaicBrushStyle, Bitmap>()
        try {
            for (stroke in strokes) {
                if (stroke.points.isEmpty()) continue
                val strokePx = (stroke.strokeWidthNorm * minDim).coerceIn(10f, minDim * 0.22f)
                val path = buildSmoothPath(stroke.points, w.toFloat(), h.toFloat())

                if (stroke.isEraser) {
                    val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = strokePx
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    }
                    layerMasks.values.forEach { maskBmp ->
                        Canvas(maskBmp).drawPath(path, erasePaint)
                    }
                } else {
                    val maskBmp = layerMasks.getOrPut(stroke.style) {
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setHasAlpha(true) }
                    }
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = if (stroke.style == MosaicBrushStyle.SQUARE_PIXELATE) Paint.Cap.SQUARE else Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = strokePx
                        color = Color.WHITE
                    }
                    Canvas(maskBmp).drawPath(path, strokePaint)
                }
            }

            val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }

            layerMasks.forEach { (style, maskBmp) ->
                val fillLayer = generateMosaicSourceLayer(bitmap, style, blurProvider)
                val maskedComposite = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setHasAlpha(true) }
                try {
                    val mc = Canvas(maskedComposite)
                    mc.drawBitmap(maskBmp, 0f, 0f, null)
                    mc.drawBitmap(fillLayer, 0f, 0f, srcInPaint)
                    canvas.drawBitmap(maskedComposite, 0f, 0f, null)
                } finally {
                    if (!maskedComposite.isRecycled) maskedComposite.recycle()
                    if (!fillLayer.isRecycled) fillLayer.recycle()
                    if (!maskBmp.isRecycled) maskBmp.recycle()
                }
            }
        } catch (_: Throwable) {
            layerMasks.values.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun buildSmoothPath(points: List<NormalizedPoint>, w: Float, h: Float): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val p0 = points.first()
        path.moveTo(p0.x * w, p0.y * h)
        if (points.size == 1) {
            path.lineTo(p0.x * w + 0.5f, p0.y * h + 0.5f)
            return path
        }
        var prevX = p0.x * w
        var prevY = p0.y * h
        for (i in 1 until points.size) {
            val cx = points[i].x * w
            val cy = points[i].y * h
            val midX = (prevX + cx) * 0.5f
            val midY = (prevY + cy) * 0.5f
            path.quadTo(prevX, prevY, midX, midY)
            prevX = cx
            prevY = cy
        }
        val last = points.last()
        path.lineTo(last.x * w, last.y * h)
        return path
    }

    fun generateMosaicSourceLayer(
        source: Bitmap,
        style: MosaicBrushStyle,
        blurProvider: (Bitmap, Float) -> Bitmap
    ): Bitmap {
        val w = source.width
        val h = source.height
        val out = when (style) {
            MosaicBrushStyle.GAUSSIAN_BLUR -> {
                blurProvider(source, 24f)
            }
            MosaicBrushStyle.SQUARE_PIXELATE -> {
                val cols = (w / 22).coerceAtLeast(8)
                val rows = (h / 22).coerceAtLeast(8)
                val tiny = Bitmap.createScaledBitmap(source, cols, rows, false)
                Bitmap.createScaledBitmap(tiny, w, h, false).also { tiny.recycle() }
            }
            MosaicBrushStyle.FROSTED_GLASS -> {
                val blurred = blurProvider(source, 16f)
                val mutable = if (blurred.isMutable && blurred.config == Bitmap.Config.ARGB_8888) blurred
                else blurred.copy(Bitmap.Config.ARGB_8888, true).also { blurred.recycle() }
                val c = Canvas(mutable)
                c.drawColor(Color.argb(65, 240, 245, 255))
                val noisePaint = Paint().apply { color = Color.argb(30, 255, 255, 255) }
                val rng = Random(100533)
                repeat((w * h / 450).coerceIn(80, 900)) {
                    c.drawRect(rng.nextFloat() * w, rng.nextFloat() * h, rng.nextFloat() * w + 2f, rng.nextFloat() * h + 2f, noisePaint)
                }
                mutable
            }
            MosaicBrushStyle.SPARKLE_NEBULA -> {
                val blurred = blurProvider(source, 20f)
                val mutable = if (blurred.isMutable && blurred.config == Bitmap.Config.ARGB_8888) blurred
                else blurred.copy(Bitmap.Config.ARGB_8888, true).also { blurred.recycle() }
                val c = Canvas(mutable)
                c.drawColor(Color.argb(55, 65, 35, 110))
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 255, 248, 220) }
                val rng = Random(100536)
                repeat(90) {
                    val x = rng.nextFloat() * w
                    val y = rng.nextFloat() * h
                    val r = 2f + rng.nextFloat() * (min(w, h) * 0.012f)
                    c.drawCircle(x, y, r, p)
                }
                mutable
            }
            MosaicBrushStyle.NEWSPAPER -> {
                // Halftone monochrome newsprint dot-matrix sampled from source luminance
                val cell = (min(w, h) / 48).coerceIn(8, 20)
                val newsBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(newsBmp)
                c.drawColor(Color.rgb(236, 231, 218))
                val srcPx = IntArray(w * h)
                source.getPixels(srcPx, 0, w, 0, 0, w, h)
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.FILL
                    color = Color.rgb(32, 32, 36)
                }
                val half = cell * 0.5f
                var y = 0
                while (y < h) {
                    val sy = (y + cell / 2).coerceAtMost(h - 1)
                    val rowOff = sy * w
                    var x = 0
                    while (x < w) {
                        val sx = (x + cell / 2).coerceAtMost(w - 1)
                        val px = srcPx[rowOff + sx]
                        val lum = (0.299f * ((px shr 16) and 0xFF) +
                            0.587f * ((px shr 8) and 0xFF) +
                            0.114f * (px and 0xFF)) / 255f
                        val radius = ((1f - lum) * half * 0.94f).coerceIn(1f, half * 0.95f)
                        c.drawCircle(x + half, y + half, radius, dotPaint)
                        x += cell
                    }
                    y += cell
                }
                newsBmp
            }
            MosaicBrushStyle.PINK_HEARTS -> createPatternBitmap(w, h, Color.rgb(252, 228, 236)) { c, step, paint ->
                paint.color = Color.rgb(244, 114, 182)
                val r = step * 0.22f
                var row = 0
                var y = step * 0.5f
                while (y < h) {
                    var x = step * (if (row % 2 == 0) 0.5f else 1.0f)
                    while (x < w) {
                        val hp = Path().apply {
                            moveTo(x, y + r * 0.7f)
                            cubicTo(x - r * 1.1f, y + r * 0.1f, x - r, y - r * 0.8f, x, y - r * 0.25f)
                            cubicTo(x + r, y - r * 0.8f, x + r * 1.1f, y + r * 0.1f, x, y + r * 0.7f)
                            close()
                        }
                        c.drawPath(hp, paint)
                        x += step
                    }
                    row++
                    y += step * 0.85f
                }
            }
            MosaicBrushStyle.BLUE_CLOUDS -> createPatternBitmap(w, h, Color.rgb(191, 219, 254)) { c, step, paint ->
                paint.color = Color.argb(230, 255, 255, 255)
                var row = 0
                var y = step * 0.55f
                while (y < h) {
                    var x = step * (if (row % 2 == 0) 0.55f else 1.05f)
                    while (x < w) {
                        val r = step * 0.22f
                        c.drawCircle(x - r * 0.7f, y, r * 0.75f, paint)
                        c.drawCircle(x, y - r * 0.25f, r, paint)
                        c.drawCircle(x + r * 0.7f, y, r * 0.7f, paint)
                        x += step * 1.25f
                    }
                    row++
                    y += step
                }
            }
            MosaicBrushStyle.FLORAL_CREAM -> createPatternBitmap(w, h, Color.rgb(254, 249, 239)) { c, step, paint ->
                var row = 0
                var y = step * 0.5f
                while (y < h) {
                    var x = step * (if (row % 2 == 0) 0.5f else 0.95f)
                    while (x < w) {
                        val pr = step * 0.16f
                        paint.color = Color.rgb(251, 146, 178)
                        for (k in 0 until 5) {
                            val ang = Math.toRadians(k * 72.0)
                            c.drawCircle(x + (cos(ang) * pr).toFloat(), y + (sin(ang) * pr).toFloat(), pr * 0.65f, paint)
                        }
                        paint.color = Color.rgb(250, 204, 21)
                        c.drawCircle(x, y, pr * 0.5f, paint)
                        x += step * 1.15f
                    }
                    row++
                    y += step
                }
            }
            MosaicBrushStyle.STARRY_SKY -> createPatternBitmap(w, h, Color.rgb(18, 24, 52)) { c, step, paint ->
                paint.color = Color.rgb(250, 204, 21)
                var row = 0
                var y = step * 0.5f
                while (y < h) {
                    var x = step * (if (row % 2 == 0) 0.5f else 0.95f)
                    while (x < w) {
                        val sr = step * 0.22f
                        val sp = Path().apply {
                            for (i in 0 until 10) {
                                val ang = Math.toRadians(i * 36.0 - 90.0)
                                val rad = if (i % 2 == 0) sr else sr * 0.42f
                                val px = x + (cos(ang) * rad).toFloat()
                                val py = y + (sin(ang) * rad).toFloat()
                                if (i == 0) moveTo(px, py) else lineTo(px, py)
                            }
                            close()
                        }
                        c.drawPath(sp, paint)
                        x += step * 1.1f
                    }
                    row++
                    y += step * 0.95f
                }
            }
            MosaicBrushStyle.BOTANICAL_LEAF -> createPatternBitmap(w, h, Color.rgb(220, 238, 224)) { c, step, paint ->
                paint.color = Color.rgb(34, 120, 74)
                var row = 0
                var y = step * 0.5f
                while (y < h) {
                    var x = step * (if (row % 2 == 0) 0.5f else 1.0f)
                    while (x < w) {
                        val lr = step * 0.26f
                        val leaf = Path().apply {
                            moveTo(x - lr * 0.7f, y + lr * 0.5f)
                            quadTo(x - lr * 0.3f, y - lr * 0.7f, x + lr * 0.7f, y - lr * 0.5f)
                            quadTo(x + lr * 0.3f, y + lr * 0.7f, x - lr * 0.7f, y + lr * 0.5f)
                            close()
                        }
                        c.drawPath(leaf, paint)
                        x += step * 1.15f
                    }
                    row++
                    y += step
                }
            }
        }
        return out.apply { setHasAlpha(true) }
    }

    private fun createPatternBitmap(
        w: Int,
        h: Int,
        bgColor: Int,
        drawTile: (Canvas, Float, Paint) -> Unit
    ): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgColor)
        val step = (min(w, h) / 10f).coerceIn(28f, 92f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawTile(c, step, paint)
        return bmp
    }
}
