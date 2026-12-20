package com.example.photo.engine.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class DoodleMarkSubTab(val label: String) {
    DOODLE("Doodle"),
    MARK("Mark")
}

/**
 * 8 Freehand Doodle Brushes (`100539.jpg`).
 */
enum class DoodleBrushStyle(val label: String) {
    SOLID_PEN("Solid Pen"),
    DASHED_MARKER("Dashed Marker"),
    HIGHLIGHTER("Highlighter"),
    SPARKLE_TRAIL("Sparkle Trail"),
    NEON_GLOW("Neon Glow"),
    CUSTOM_TEXT_PATH("Custom Text"),
    PINK_HEARTS("Pink Hearts"),
    STARRY_CLOUD("Starry Cloud")
}

data class DoodleStroke(
    val id: Long,
    val style: DoodleBrushStyle,
    val colorArgb: Int,
    val strokeWidthNorm: Float,
    val isEraser: Boolean = false,
    val customText: String = "",
    val points: List<NormalizedPoint>
)

/**
 * 7 Geometric Callout Mark Shapes (`100540.jpg`).
 */
enum class MarkShapeType(val label: String) {
    LINE("Line"),
    ARROW("Arrow"),
    SQUARE("Square"),
    ROUNDED_RECT("Rounded Rectangle"),
    CIRCLE("Circle"),
    TRIANGLE("Triangle"),
    STAR("Star")
}

data class MarkShapeAnnotation(
    val id: Long,
    val type: MarkShapeType,
    val colorArgb: Int,
    val strokeWidthNorm: Float = 0.012f,
    val centerXNorm: Float = 0.5f,
    val centerYNorm: Float = 0.5f,
    val widthNorm: Float = 0.34f,
    val heightNorm: Float = 0.24f,
    val rotationDeg: Float = 0f
)

/**
 * Unified native-canvas renderer for both interactive Compose overlay previews and
 * full-resolution exported bitmaps for all 8 Doodle brushes (plus Eraser) and 7 Mark vector shapes.
 */
object DoodleMarkEngine {

    fun applyDoodleAndMarks(
        bitmap: Bitmap,
        doodleStrokes: List<DoodleStroke>,
        markShapes: List<MarkShapeAnnotation>
    ) {
        if ((doodleStrokes.isEmpty() && markShapes.isEmpty()) || bitmap.isRecycled) return
        val w = bitmap.width
        val h = bitmap.height
        val canvas = Canvas(bitmap)

        val visibleDoodles = doodleStrokes.filter { it.points.isNotEmpty() }
        if (visibleDoodles.any { !it.isEraser }) {
            val layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                val layerCanvas = Canvas(layer)
                drawDoodleStrokesOnCanvas(layerCanvas, w.toFloat(), h.toFloat(), visibleDoodles)
                canvas.drawBitmap(layer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } finally {
                if (!layer.isRecycled) layer.recycle()
            }
        }

        if (markShapes.isNotEmpty()) {
            drawMarkShapesOnCanvas(canvas, w.toFloat(), h.toFloat(), markShapes)
        }
    }

    fun drawDoodleStrokesOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        strokes: List<DoodleStroke>
    ) {
        if (strokes.isEmpty() || width <= 1f || height <= 1f) return
        val minDim = min(width, height)
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val strokePx = (stroke.strokeWidthNorm * minDim).coerceAtLeast(3f)
            val path = buildSmoothPath(stroke.points, width, height)

            if (stroke.isEraser) {
                val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = strokePx * 1.4f
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                if (stroke.points.size == 1) {
                    val p = stroke.points[0]
                    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    }
                    canvas.drawCircle(p.x * width, p.y * height, strokePx * 0.7f, dotPaint)
                } else {
                    canvas.drawPath(path, erasePaint)
                }
                continue
            }

            when (stroke.style) {
                DoodleBrushStyle.SOLID_PEN -> {
                    val p = strokePaint(stroke.colorArgb, strokePx)
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx, p)
                }

                DoodleBrushStyle.DASHED_MARKER -> {
                    val p = strokePaint(stroke.colorArgb, strokePx).apply {
                        pathEffect = DashPathEffect(floatArrayOf(strokePx * 2.1f, strokePx * 1.35f), 0f)
                    }
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx, p)
                }

                DoodleBrushStyle.HIGHLIGHTER -> {
                    val p = strokePaint(stroke.colorArgb, strokePx * 1.7f).apply {
                        alpha = 112
                        strokeCap = Paint.Cap.SQUARE
                    }
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx * 1.7f, p)
                }

                DoodleBrushStyle.NEON_GLOW -> {
                    val outer = strokePaint(stroke.colorArgb, strokePx * 2.5f).apply { alpha = 44 }
                    val mid = strokePaint(stroke.colorArgb, strokePx * 1.55f).apply { alpha = 108 }
                    val core = strokePaint(Color.WHITE, (strokePx * 0.52f).coerceAtLeast(2f)).apply { alpha = 242 }
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx * 2.5f, outer)
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx * 1.55f, mid)
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx * 0.52f, core)
                }

                DoodleBrushStyle.SPARKLE_TRAIL -> {
                    val trail = strokePaint(stroke.colorArgb, (strokePx * 0.55f).coerceAtLeast(2f)).apply {
                        alpha = 150
                    }
                    drawPathOrDot(canvas, path, stroke.points, width, height, strokePx * 0.55f, trail)
                    drawStampedParticlesAlongPath(
                        canvas = canvas,
                        path = path,
                        fallbackPt = stroke.points.first(),
                        width = width,
                        height = height,
                        stepPx = max(14f, strokePx * 2.1f),
                        seed = stroke.id
                    ) { px, py, rng, idx ->
                        val r = strokePx * (0.55f + rng.nextFloat() * 0.7f)
                        val jx = px + (rng.nextFloat() - 0.5f) * strokePx * 1.6f
                        val jy = py + (rng.nextFloat() - 0.5f) * strokePx * 1.6f
                        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = if (idx % 3 == 0) Color.WHITE else stroke.colorArgb
                            alpha = 230
                        }
                        canvas.drawPath(buildFourPointStar(jx, jy, r, r * 0.28f), starPaint)
                    }
                }

                DoodleBrushStyle.CUSTOM_TEXT_PATH -> {
                    val phrase = stroke.customText.trim().ifBlank { "Glimpse" }
                    val textSizePx = max(16f, strokePx * 2.1f)
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        textSize = textSizePx
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        setShadowLayer(textSizePx * 0.14f, 0f, 1.5f, 0x88000000.toInt())
                    }
                    val pm = PathMeasure(path, false)
                    val len = pm.length
                    if (len < textSizePx * 0.6f && stroke.points.isNotEmpty()) {
                        val pt = stroke.points.first()
                        canvas.drawText(phrase, pt.x * width, pt.y * height, tp)
                    } else {
                        val singleW = tp.measureText("$phrase   ").coerceAtLeast(textSizePx)
                        val repeatCount = (len / singleW).toInt().coerceIn(1, 24)
                        val repeated = buildString {
                            repeat(repeatCount) {
                                if (it > 0) append("   ")
                                append(phrase)
                            }
                        }
                        canvas.drawTextOnPath(repeated, path, 0f, textSizePx * 0.32f, tp)
                    }
                }

                DoodleBrushStyle.PINK_HEARTS -> {
                    val heartBaseColor = if (stroke.colorArgb == Color.WHITE) 0xFFFB7185.toInt() else stroke.colorArgb
                    drawStampedParticlesAlongPath(
                        canvas = canvas,
                        path = path,
                        fallbackPt = stroke.points.first(),
                        width = width,
                        height = height,
                        stepPx = max(18f, strokePx * 2.3f),
                        seed = stroke.id
                    ) { px, py, rng, idx ->
                        val size = strokePx * (0.85f + rng.nextFloat() * 0.55f)
                        val rot = (rng.nextFloat() - 0.5f) * 32f
                        val jx = px + (rng.nextFloat() - 0.5f) * strokePx * 0.9f
                        val jy = py + (rng.nextFloat() - 0.5f) * strokePx * 0.9f
                        val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = if (idx % 4 == 0) 0xFFF472B6.toInt() else heartBaseColor
                            alpha = 235
                        }
                        canvas.save()
                        canvas.rotate(rot, jx, jy)
                        canvas.drawPath(buildHeartPath(jx, jy, size), hp)
                        canvas.restore()
                    }
                }

                DoodleBrushStyle.STARRY_CLOUD -> {
                    val puffColor = stroke.colorArgb
                    drawStampedParticlesAlongPath(
                        canvas = canvas,
                        path = path,
                        fallbackPt = stroke.points.first(),
                        width = width,
                        height = height,
                        stepPx = max(16f, strokePx * 1.9f),
                        seed = stroke.id
                    ) { px, py, rng, idx ->
                        val puffR = strokePx * (0.8f + rng.nextFloat() * 0.5f)
                        val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = puffColor
                            alpha = 72
                        }
                        canvas.drawCircle(px, py, puffR, puffPaint)
                        if (idx % 2 == 0) {
                            val starR = strokePx * (0.38f + rng.nextFloat() * 0.35f)
                            val sx = px + (rng.nextFloat() - 0.5f) * strokePx * 1.4f
                            val sy = py + (rng.nextFloat() - 0.5f) * strokePx * 1.4f
                            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.FILL
                                color = Color.WHITE
                                alpha = 235
                            }
                            canvas.drawPath(buildFivePointStar(sx, sy, starR, starR * 0.44f), sp)
                        }
                    }
                }
            }
        }
    }

    fun drawMarkShapesOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        shapes: List<MarkShapeAnnotation>
    ) {
        if (shapes.isEmpty() || width <= 1f || height <= 1f) return
        val minDim = min(width, height)
        for (shape in shapes) {
            val cx = shape.centerXNorm * width
            val cy = shape.centerYNorm * height
            val halfW = (shape.widthNorm * width * 0.5f).coerceAtLeast(14f)
            val halfH = (shape.heightNorm * height * 0.5f).coerceAtLeast(14f)
            val strokePx = (shape.strokeWidthNorm * minDim).coerceAtLeast(3.5f)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = shape.colorArgb
                strokeWidth = strokePx
            }

            canvas.save()
            canvas.rotate(shape.rotationDeg, cx, cy)
            canvas.translate(cx, cy)

            when (shape.type) {
                MarkShapeType.LINE -> {
                    canvas.drawLine(-halfW, halfH, halfW, -halfH, paint)
                }

                MarkShapeType.ARROW -> {
                    val sx = -halfW
                    val sy = halfH
                    val ex = halfW
                    val ey = -halfH
                    canvas.drawLine(sx, sy, ex, ey, paint)
                    val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    val headLen = min(halfW, halfH).coerceAtLeast(18f) * 0.48f
                    val spread = 0.52 // ~30 deg
                    val x1 = ex - headLen * cos(angle - spread).toFloat()
                    val y1 = ey - headLen * sin(angle - spread).toFloat()
                    val x2 = ex - headLen * cos(angle + spread).toFloat()
                    val y2 = ey - headLen * sin(angle + spread).toFloat()
                    val headPath = Path().apply {
                        moveTo(x1, y1)
                        lineTo(ex, ey)
                        lineTo(x2, y2)
                    }
                    canvas.drawPath(headPath, paint)
                }

                MarkShapeType.SQUARE -> {
                    canvas.drawRect(-halfW, -halfH, halfW, halfH, paint)
                }

                MarkShapeType.ROUNDED_RECT -> {
                    val rad = min(halfW, halfH) * 0.3f
                    canvas.drawRoundRect(RectF(-halfW, -halfH, halfW, halfH), rad, rad, paint)
                }

                MarkShapeType.CIRCLE -> {
                    canvas.drawOval(RectF(-halfW, -halfH, halfW, halfH), paint)
                }

                MarkShapeType.TRIANGLE -> {
                    val tri = Path().apply {
                        moveTo(0f, -halfH)
                        lineTo(halfW, halfH)
                        lineTo(-halfW, halfH)
                        close()
                    }
                    canvas.drawPath(tri, paint)
                }

                MarkShapeType.STAR -> {
                    val outerR = min(halfW, halfH)
                    val innerR = outerR * 0.44f
                    val star = buildFivePointStar(0f, 0f, outerR, innerR)
                    canvas.drawPath(star, paint)
                }
            }
            canvas.restore()
        }
    }

    private fun strokePaint(colorArgb: Int, strokePx: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = colorArgb
        strokeWidth = strokePx
    }

    private fun drawPathOrDot(
        canvas: Canvas,
        path: Path,
        points: List<NormalizedPoint>,
        width: Float,
        height: Float,
        strokePx: Float,
        paint: Paint
    ) {
        if (points.size == 1) {
            val dot = Paint(paint).apply { style = Paint.Style.FILL }
            canvas.drawCircle(points[0].x * width, points[0].y * height, strokePx * 0.5f, dot)
        } else {
            canvas.drawPath(path, paint)
        }
    }

    private fun buildSmoothPath(points: List<NormalizedPoint>, width: Float, height: Float): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val p0x = points[0].x * width
        val p0y = points[0].y * height
        path.moveTo(p0x, p0y)
        if (points.size == 2) {
            path.lineTo(points[1].x * width, points[1].y * height)
            return path
        }
        for (i in 1 until points.size - 1) {
            val curX = points[i].x * width
            val curY = points[i].y * height
            val nextX = points[i + 1].x * width
            val nextY = points[i + 1].y * height
            path.quadTo(curX, curY, (curX + nextX) * 0.5f, (curY + nextY) * 0.5f)
        }
        val last = points.last()
        path.lineTo(last.x * width, last.y * height)
        return path
    }

    private inline fun drawStampedParticlesAlongPath(
        canvas: Canvas,
        path: Path,
        fallbackPt: NormalizedPoint,
        width: Float,
        height: Float,
        stepPx: Float,
        seed: Long,
        drawAt: (Float, Float, Random, Int) -> Unit
    ) {
        val rng = Random(seed)
        val pm = PathMeasure(path, false)
        val total = pm.length
        if (total < 2f) {
            drawAt(fallbackPt.x * width, fallbackPt.y * height, rng, 0)
            return
        }
        val pos = FloatArray(2)
        var d = 0f
        var idx = 0
        while (d <= total) {
            if (pm.getPosTan(d, pos, null)) {
                drawAt(pos[0], pos[1], rng, idx++)
            }
            d += stepPx
        }
    }

    private fun buildFourPointStar(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
        val p = Path()
        for (i in 0 until 8) {
            val rad = if (i % 2 == 0) outerR else innerR
            val ang = i * (PI / 4.0) - PI / 2.0
            val x = cx + (cos(ang) * rad).toFloat()
            val y = cy + (sin(ang) * rad).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private fun buildFivePointStar(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
        val p = Path()
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) outerR else innerR
            val ang = i * (PI / 5.0) - PI / 2.0
            val x = cx + (cos(ang) * rad).toFloat()
            val y = cy + (sin(ang) * rad).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private fun buildHeartPath(cx: Float, cy: Float, r: Float): Path {
        val top = cy - r * 0.35f
        return Path().apply {
            moveTo(cx, cy + r * 0.72f)
            cubicTo(cx - r * 1.15f, cy + r * 0.08f, cx - r * 0.8f, top - r * 0.55f, cx, top + r * 0.1f)
            cubicTo(cx + r * 0.8f, top - r * 0.55f, cx + r * 1.15f, cy + r * 0.08f, cx, cy + r * 0.72f)
            close()
        }
    }
}
