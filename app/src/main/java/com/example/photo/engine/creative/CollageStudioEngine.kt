package com.example.photo.engine.creative

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CollageStudioTab(val label: String) {
    MINIMAL("Minimal"),
    FREESTYLE("Freestyle"),
    POSTER("Poster"),
    STITCHING("Stitching")
}

enum class CollageAspectRatio(val label: String, val ratioW: Int, val ratioH: Int) {
    RATIO_3_4("3:4", 3, 4),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_3("4:3", 4, 3),
    RATIO_9_16("9:16", 9, 16),
    RATIO_16_9("16:9", 16, 9);

    val aspectFloat: Float get() = ratioW.toFloat() / ratioH.toFloat()

    fun next(): CollageAspectRatio {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun canvasSizePx(maxLongEdgePx: Int): Pair<Int, Int> {
        return if (ratioW >= ratioH) {
            val w = maxLongEdgePx
            val h = ((maxLongEdgePx.toFloat() / ratioW) * ratioH).roundToInt().coerceAtLeast(320)
            w to h
        } else {
            val h = maxLongEdgePx
            val w = ((maxLongEdgePx.toFloat() / ratioH) * ratioW).roundToInt().coerceAtLeast(320)
            w to h
        }
    }
}

enum class MinimalBorderSubTab(val label: String) {
    BORDERS("Borders"),
    COLOR("Color")
}

data class MinimalLayoutPreset(
    val id: String,
    val label: String,
    val slots: List<CollageSlot>
)

data class CollageSlotCropState(
    val panXNorm: Float = 0f,
    val panYNorm: Float = 0f,
    val zoom: Float = 1f
)

enum class FreestyleBackdropStyle(val label: String, val baseColorArgb: Int) {
    PEACH_HEARTS("Peach Hearts", 0xFFFFE4DF.toInt()),
    SOFT_MARBLE("Marble", 0xFFF3F4F6.toInt()),
    GRID_PAPER("Grid Notes", 0xFFFCFBF7.toInt()),
    MINIMAL_CREAM("Cream", 0xFFF7EFE5.toInt()),
    BLUSH_MIST("Blush Mist", 0xFFFCE7F3.toInt()),
    AMOLED_NOIR("Dark Noir", 0xFF0B0B0F.toInt()),
    CUSTOM_COLOR("Solid Color", 0xFFFFFFFF.toInt())
}

data class FreestyleCardTransform(
    val itemId: Long,
    val centerXNorm: Float,
    val centerYNorm: Float,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0
)

enum class PosterTemplate(
    val label: String,
    val headline: String,
    val subline: String,
    val backgroundArgb: Int,
    val accentTextArgb: Int
) {
    CHIC_100("CHIC 100", "CHIC 100", "001  /  002  /  003", 0xFFF9F7F3.toInt(), 0xFF111827.toInt()),
    MONTHLY_DIARY("Diary", "DECEMBER", "2026  •  ISSUE 12", 0xFFFAF6F0.toInt(), 0xFF1F2937.toInt()),
    POLAROID_STRIP("Polaroid", "MOMENTS", "INSTANT ARCHIVE", 0xFF121318.toInt(), 0xFFF9FAFB.toInt()),
    GALLERY_EXHIBIT("Gallery", "GLIMPSE", "COLLECTION VOL. 04", 0xFFFFFFFF.toInt(), 0xFF0A0A0D.toInt()),
    CINEMA_REEL("35mm Reel", "KODAK 400TX", "CINEMA ROLL", 0xFF0A0A0C.toInt(), 0xFFEAB308.toInt())
}

enum class StitchDirection(val label: String) {
    VERTICAL_CLEAN("Vertical"),
    VERTICAL_FRAMED("V-Framed"),
    HORIZONTAL_CLEAN("Horizontal"),
    FILM_STRIP("Film Strip")
}

object CollageStudioEngine {

    /**
     * Generates multiple distinct Minimal Grid layouts tailored to the exact [photoCount] (`2..9`).
     */
    fun buildMinimalLayoutsForCount(photoCount: Int): List<MinimalLayoutPreset> {
        val count = photoCount.coerceIn(2, 9)
        return when (count) {
            2 -> listOf(
                MinimalLayoutPreset("v_split", "2-Split", listOf(CollageSlot(0f, 0f, 0.5f, 1f), CollageSlot(0.5f, 0f, 1f, 1f))),
                MinimalLayoutPreset("h_split", "2-Stack", listOf(CollageSlot(0f, 0f, 1f, 0.5f), CollageSlot(0f, 0.5f, 1f, 1f))),
                MinimalLayoutPreset("hero_l", "Hero L", listOf(CollageSlot(0f, 0f, 0.65f, 1f), CollageSlot(0.65f, 0f, 1f, 1f))),
                MinimalLayoutPreset("hero_t", "Hero Top", listOf(CollageSlot(0f, 0f, 1f, 0.65f), CollageSlot(0f, 0.65f, 1f, 1f)))
            )

            3 -> listOf(
                MinimalLayoutPreset(
                    "hero_left_3", "Hero L",
                    listOf(CollageSlot(0f, 0f, 0.54f, 1f), CollageSlot(0.54f, 0f, 1f, 0.5f), CollageSlot(0.54f, 0.5f, 1f, 1f))
                ),
                MinimalLayoutPreset(
                    "hero_top_3", "Hero Top",
                    listOf(CollageSlot(0f, 0f, 1f, 0.55f), CollageSlot(0f, 0.55f, 0.5f, 1f), CollageSlot(0.5f, 0.55f, 1f, 1f))
                ),
                MinimalLayoutPreset(
                    "cols_3", "3-Cols",
                    listOf(CollageSlot(0f, 0f, 0.333f, 1f), CollageSlot(0.333f, 0f, 0.667f, 1f), CollageSlot(0.667f, 0f, 1f, 1f))
                ),
                MinimalLayoutPreset(
                    "rows_3", "3-Rows",
                    listOf(CollageSlot(0f, 0f, 1f, 0.333f), CollageSlot(0f, 0.333f, 1f, 0.667f), CollageSlot(0f, 0.667f, 1f, 1f))
                )
            )

            4 -> listOf(
                MinimalLayoutPreset("bento_4", "2x2 Grid", gridSlots(2, 2, 4)),
                MinimalLayoutPreset(
                    "top_3_4", "Hero Top",
                    listOf(
                        CollageSlot(0f, 0f, 1f, 0.56f),
                        CollageSlot(0f, 0.56f, 0.333f, 1f),
                        CollageSlot(0.333f, 0.56f, 0.667f, 1f),
                        CollageSlot(0.667f, 0.56f, 1f, 1f)
                    )
                ),
                MinimalLayoutPreset(
                    "left_3_4", "Hero Left",
                    listOf(
                        CollageSlot(0f, 0f, 0.58f, 1f),
                        CollageSlot(0.58f, 0f, 1f, 0.333f),
                        CollageSlot(0.58f, 0.333f, 1f, 0.667f),
                        CollageSlot(0.58f, 0.667f, 1f, 1f)
                    )
                ),
                MinimalLayoutPreset(
                    "stagger_4", "Stagger",
                    listOf(
                        CollageSlot(0f, 0f, 0.5f, 0.62f),
                        CollageSlot(0.5f, 0f, 1f, 0.38f),
                        CollageSlot(0f, 0.62f, 0.5f, 1f),
                        CollageSlot(0.5f, 0.38f, 1f, 1f)
                    )
                )
            )

            5 -> listOf(
                MinimalLayoutPreset(
                    "top2_bot3", "2 + 3",
                    listOf(
                        CollageSlot(0f, 0f, 0.5f, 0.48f),
                        CollageSlot(0.5f, 0f, 1f, 0.48f),
                        CollageSlot(0f, 0.48f, 0.333f, 1f),
                        CollageSlot(0.333f, 0.48f, 0.667f, 1f),
                        CollageSlot(0.667f, 0.48f, 1f, 1f)
                    )
                ),
                MinimalLayoutPreset(
                    "hero_top_5", "Hero + 4",
                    listOf(
                        CollageSlot(0f, 0f, 1f, 0.5f),
                        CollageSlot(0f, 0.5f, 0.5f, 0.75f),
                        CollageSlot(0.5f, 0.5f, 1f, 0.75f),
                        CollageSlot(0f, 0.75f, 0.5f, 1f),
                        CollageSlot(0.5f, 0.75f, 1f, 1f)
                    )
                ),
                MinimalLayoutPreset(
                    "cols_asym_5", "Bento 5",
                    listOf(
                        CollageSlot(0f, 0f, 0.5f, 0.5f),
                        CollageSlot(0f, 0.5f, 0.5f, 1f),
                        CollageSlot(0.5f, 0f, 1f, 0.333f),
                        CollageSlot(0.5f, 0.333f, 1f, 0.667f),
                        CollageSlot(0.5f, 0.667f, 1f, 1f)
                    )
                )
            )

            6 -> listOf(
                MinimalLayoutPreset("grid_2x3", "2x3 Grid", gridSlots(2, 3, 6)),
                MinimalLayoutPreset("grid_3x2", "3x2 Grid", gridSlots(3, 2, 6)),
                MinimalLayoutPreset(
                    "hero_6", "Hero + 5",
                    listOf(
                        CollageSlot(0f, 0f, 0.667f, 0.667f),
                        CollageSlot(0.667f, 0f, 1f, 0.333f),
                        CollageSlot(0.667f, 0.333f, 1f, 0.667f),
                        CollageSlot(0f, 0.667f, 0.333f, 1f),
                        CollageSlot(0.333f, 0.667f, 0.667f, 1f),
                        CollageSlot(0.667f, 0.667f, 1f, 1f)
                    )
                )
            )

            else -> {
                val asymRows = ArrayList<CollageSlot>(count)
                val row1 = count / 3
                val row2 = (count - row1) / 2
                val row3 = count - row1 - row2
                val rows = listOf(row1.coerceAtLeast(1), row2.coerceAtLeast(1), row3.coerceAtLeast(1))
                var idx = 0
                rows.forEachIndexed { rIdx, colsInRow ->
                    val top = rIdx / 3f
                    val bot = (rIdx + 1) / 3f
                    for (cIdx in 0 until colsInRow) {
                        if (idx >= count) break
                        asymRows.add(CollageSlot(cIdx.toFloat() / colsInRow, top, (cIdx + 1f) / colsInRow, bot))
                        idx++
                    }
                }
                listOf(
                    MinimalLayoutPreset("grid_3x3", "3x3 Grid", gridSlots(3, 3, count)),
                    MinimalLayoutPreset("brick_$count", "Brick", asymRows),
                    MinimalLayoutPreset(
                        "center_$count", "Center",
                        gridSlots(3, 3, count)
                    )
                )
            }
        }
    }

    private fun gridSlots(cols: Int, rows: Int, count: Int): List<CollageSlot> = List(count) { i ->
        val r = i / cols
        val c = i % cols
        CollageSlot(
            left = c.toFloat() / cols,
            top = r.toFloat() / rows,
            right = (c + 1).toFloat() / cols,
            bottom = (r + 1).toFloat() / rows
        )
    }

    fun buildInitialFreestyleCards(items: List<ScreenshotItem>): List<FreestyleCardTransform> {
        val count = items.size.coerceIn(1, 9)
        val cols = if (count <= 4) 2 else 3
        val rows = ((count + cols - 1) / cols).coerceAtLeast(1)
        val baseAngles = floatArrayOf(-8f, 6f, -4f, 9f, -6f, 5f, -9f, 7f, -3f)
        return items.take(9).mapIndexed { index, item ->
            val r = index / cols
            val c = index % cols
            val cx = ((c + 0.5f) / cols).coerceIn(0.22f, 0.78f)
            val cy = ((r + 0.5f) / rows).coerceIn(0.22f, 0.78f)
            FreestyleCardTransform(
                itemId = item.id,
                centerXNorm = cx,
                centerYNorm = cy,
                scale = if (count <= 4) 1f else 0.82f,
                rotationDeg = baseAngles[index % baseAngles.size],
                zIndex = index
            )
        }
    }

    fun buildPosterSlots(template: PosterTemplate, itemCount: Int): List<CollageSlot> {
        val count = itemCount.coerceIn(1, 9)
        return when (template) {
            PosterTemplate.CHIC_100 -> when (count) {
                1 -> listOf(CollageSlot(0.08f, 0.17f, 0.92f, 0.85f))
                2 -> listOf(
                    CollageSlot(0.08f, 0.17f, 0.92f, 0.50f),
                    CollageSlot(0.08f, 0.52f, 0.92f, 0.85f)
                )
                3 -> listOf(
                    CollageSlot(0.08f, 0.17f, 0.56f, 0.85f),
                    CollageSlot(0.58f, 0.17f, 0.92f, 0.50f),
                    CollageSlot(0.58f, 0.52f, 0.92f, 0.85f)
                )
                else -> buildNormalizedGrid(2, (count + 1) / 2, count, 0.08f, 0.17f, 0.92f, 0.85f)
            }

            PosterTemplate.MONTHLY_DIARY -> buildNormalizedGrid(
                cols = if (count <= 2) 1 else 2,
                rows = if (count <= 2) count else (count + 1) / 2,
                count = count,
                padLeft = 0.08f,
                padTop = 0.19f,
                padRight = 0.92f,
                padBottom = 0.86f
            )

            PosterTemplate.POLAROID_STRIP -> buildNormalizedGrid(
                cols = if (count <= 3) 1 else 2,
                rows = if (count <= 3) count else (count + 1) / 2,
                count = count,
                padLeft = 0.10f,
                padTop = 0.15f,
                padRight = 0.90f,
                padBottom = 0.84f
            )

            PosterTemplate.GALLERY_EXHIBIT -> buildNormalizedGrid(
                cols = if (count <= 4) 2 else 3,
                rows = ((count + (if (count <= 4) 1 else 2)) / (if (count <= 4) 2 else 3)),
                count = count,
                padLeft = 0.09f,
                padTop = 0.18f,
                padRight = 0.91f,
                padBottom = 0.84f
            )

            PosterTemplate.CINEMA_REEL -> buildNormalizedGrid(
                cols = 1,
                rows = count.coerceAtMost(4),
                count = count.coerceAtMost(4),
                padLeft = 0.11f,
                padTop = 0.14f,
                padRight = 0.89f,
                padBottom = 0.86f
            )
        }
    }

    private fun buildNormalizedGrid(
        cols: Int,
        rows: Int,
        count: Int,
        padLeft: Float,
        padTop: Float,
        padRight: Float,
        padBottom: Float
    ): List<CollageSlot> {
        val wSpan = padRight - padLeft
        val hSpan = padBottom - padTop
        val gapX = 0.018f
        val gapY = 0.016f
        return List(count) { i ->
            val r = i / cols
            val c = i % cols
            val cw = wSpan / cols
            val ch = hSpan / rows
            CollageSlot(
                left = padLeft + c * cw + gapX * 0.5f,
                top = padTop + r * ch + gapY * 0.5f,
                right = padLeft + (c + 1) * cw - gapX * 0.5f,
                bottom = padTop + (r + 1) * ch - gapY * 0.5f
            )
        }
    }

    fun drawFreestyleBackdrop(
        canvas: Canvas,
        width: Float,
        height: Float,
        style: FreestyleBackdropStyle,
        customColorArgb: Int
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            FreestyleBackdropStyle.CUSTOM_COLOR -> {
                canvas.drawColor(customColorArgb)
            }
            FreestyleBackdropStyle.AMOLED_NOIR -> {
                canvas.drawColor(0xFF0B0B0F.toInt())
                val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x18FFFFFF }
                val step = max(24f, min(width, height) * 0.055f)
                var y = step
                while (y < height) {
                    var x = step
                    while (x < width) {
                        canvas.drawCircle(x, y, 2f, dots)
                        x += step
                    }
                    y += step
                }
            }
            FreestyleBackdropStyle.PEACH_HEARTS -> {
                fillPaint.shader = LinearGradient(
                    0f, 0f, width, height,
                    intArrayOf(0xFFFFEAE5.toInt(), 0xFFFFD6CE.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38FB7185 }
                val step = max(48f, min(width, height) * 0.13f)
                var row = 0
                var y = step * 0.6f
                while (y < height) {
                    var x = if (row % 2 == 0) step * 0.5f else step
                    while (x < width) {
                        drawHeart(canvas, x, y, step * 0.16f, hp)
                        x += step
                    }
                    y += step * 0.9f
                    row++
                }
            }
            FreestyleBackdropStyle.SOFT_MARBLE -> {
                fillPaint.shader = LinearGradient(
                    0f, 0f, width, height,
                    intArrayOf(0xFFF8FAFC.toInt(), 0xFFE5E7EB.toInt(), 0xFFF3F4F6.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, width * 0.004f)
                    color = 0x2694A3B8
                }
                for (k in 0..4) {
                    val p = Path()
                    p.moveTo(0f, height * (0.15f + k * 0.18f))
                    p.cubicTo(
                        width * 0.35f, height * (0.05f + k * 0.2f),
                        width * 0.65f, height * (0.35f + k * 0.14f),
                        width, height * (0.22f + k * 0.17f)
                    )
                    canvas.drawPath(p, veinPaint)
                }
            }
            FreestyleBackdropStyle.GRID_PAPER -> {
                canvas.drawColor(0xFFFCFBF7.toInt())
                val gridPaint = Paint().apply {
                    color = 0x2294A3B8
                    strokeWidth = max(1f, min(width, height) * 0.0015f)
                }
                val step = max(28f, min(width, height) * 0.06f)
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, gridPaint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, gridPaint)
                    y += step
                }
            }
            FreestyleBackdropStyle.MINIMAL_CREAM -> {
                canvas.drawColor(0xFFF7EFE5.toInt())
            }
            FreestyleBackdropStyle.BLUSH_MIST -> {
                fillPaint.shader = LinearGradient(
                    0f, 0f, width, height,
                    intArrayOf(0xFFFCE7F3.toInt(), 0xFFE0E7FF.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, fillPaint)
            }
        }
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val top = cy - r * 0.35f
        val p = Path().apply {
            moveTo(cx, cy + r * 0.72f)
            cubicTo(cx - r * 1.15f, cy + r * 0.08f, cx - r * 0.8f, top - r * 0.55f, cx, top + r * 0.1f)
            cubicTo(cx + r * 0.8f, top - r * 0.55f, cx + r * 1.15f, cy + r * 0.08f, cx, cy + r * 0.72f)
            close()
        }
        canvas.drawPath(p, paint)
    }

    /**
     * Composites a crisp full-resolution bitmap for any of the 4 studio modes (`Minimal`, `Freestyle`, `Poster`, `Stitching`).
     */
    suspend fun renderStudioBitmap(
        context: Context,
        tab: CollageStudioTab,
        items: List<ScreenshotItem>,
        aspectRatio: CollageAspectRatio,
        minimalLayout: MinimalLayoutPreset,
        spacingNorm: Float,
        cornerRadiusNorm: Float,
        minimalColorArgb: Int,
        slotCrops: Map<Int, CollageSlotCropState>,
        freestyleStyle: FreestyleBackdropStyle,
        freestyleCustomColorArgb: Int,
        freestyleCards: List<FreestyleCardTransform>,
        posterTemplate: PosterTemplate,
        stitchDirection: StitchDirection,
        stitchSpacingPxRatio: Float = 0.012f,
        maxLongEdgePx: Int = 2160
    ): Bitmap = withContext(Dispatchers.Default) {
        when (tab) {
            CollageStudioTab.MINIMAL -> renderMinimalBitmap(
                context, items, aspectRatio, minimalLayout, spacingNorm, cornerRadiusNorm,
                minimalColorArgb, slotCrops, maxLongEdgePx
            )
            CollageStudioTab.FREESTYLE -> renderFreestyleBitmap(
                context, items, aspectRatio, freestyleStyle, freestyleCustomColorArgb,
                freestyleCards, maxLongEdgePx
            )
            CollageStudioTab.POSTER -> renderPosterBitmap(
                context, items, posterTemplate, slotCrops, maxLongEdgePx
            )
            CollageStudioTab.STITCHING -> renderStitchingBitmap(
                context, items, stitchDirection, stitchSpacingPxRatio, maxLongEdgePx
            )
        }
    }

    private fun renderMinimalBitmap(
        context: Context,
        items: List<ScreenshotItem>,
        aspectRatio: CollageAspectRatio,
        layout: MinimalLayoutPreset,
        spacingNorm: Float,
        cornerRadiusNorm: Float,
        bgArgb: Int,
        slotCrops: Map<Int, CollageSlotCropState>,
        maxLongEdgePx: Int
    ): Bitmap {
        val (cw, ch) = aspectRatio.canvasSizePx(maxLongEdgePx)
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgArgb)

        val minDim = min(cw, ch).toFloat()
        val gap = spacingNorm.coerceIn(0f, 0.05f) * minDim
        val corner = cornerRadiusNorm.coerceIn(0f, 0.09f) * minDim
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val decodeCap = max(560, (max(cw, ch) * 0.72f).roundToInt())

        layout.slots.forEachIndexed { idx, slot ->
            val item = items.getOrNull(idx) ?: return@forEachIndexed
            val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, decodeCap, item.id)
                ?: return@forEachIndexed
            try {
                val rect = RectF(
                    slot.left * cw + gap,
                    slot.top * ch + gap,
                    slot.right * cw - gap,
                    slot.bottom * ch - gap
                )
                if (rect.width() > 4f && rect.height() > 4f) {
                    val crop = slotCrops[idx] ?: CollageSlotCropState()
                    drawBitmapInSlot(canvas, bmp, rect, corner, crop, paint)
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        return out
    }

    private fun renderFreestyleBitmap(
        context: Context,
        items: List<ScreenshotItem>,
        aspectRatio: CollageAspectRatio,
        style: FreestyleBackdropStyle,
        customColorArgb: Int,
        cards: List<FreestyleCardTransform>,
        maxLongEdgePx: Int
    ): Bitmap {
        val (cw, ch) = aspectRatio.canvasSizePx(maxLongEdgePx)
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawFreestyleBackdrop(canvas, cw.toFloat(), ch.toFloat(), style, customColorArgb)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val itemMap = items.associateBy { it.id }
        val sortedCards = cards.sortedBy { it.zIndex }
        val baseCardW = cw * 0.36f
        val framePad = max(10f, baseCardW * 0.04f)
        val frameBottomExtra = framePad * 2.1f
        val decodeCap = max(480, (max(cw, ch) * 0.55f).roundToInt())

        for (card in sortedCards) {
            val item = itemMap[card.itemId] ?: continue
            val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, decodeCap, item.id)
                ?: continue
            try {
                val imgAspect = (bmp.width.toFloat() / max(1, bmp.height).toFloat()).coerceIn(0.6f, 1.75f)
                val photoW = baseCardW * card.scale
                val photoH = photoW / imgAspect
                val cardW = photoW + framePad * 2f
                val cardH = photoH + framePad + frameBottomExtra
                val cx = card.centerXNorm * cw
                val cy = card.centerYNorm * ch

                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(card.rotationDeg)

                val cardRect = RectF(-cardW * 0.5f, -cardH * 0.5f, cardW * 0.5f, cardH * 0.5f)
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    setShadowLayer(framePad * 1.4f, 0f, framePad * 0.45f, 0x44000000)
                }
                canvas.drawRoundRect(cardRect, framePad * 0.65f, framePad * 0.65f, shadowPaint)

                val photoRect = RectF(
                    -photoW * 0.5f,
                    -cardH * 0.5f + framePad,
                    photoW * 0.5f,
                    -cardH * 0.5f + framePad + photoH
                )
                drawBitmapInSlot(canvas, bmp, photoRect, framePad * 0.3f, CollageSlotCropState(), paint)
                canvas.restore()
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        return out
    }

    private fun renderPosterBitmap(
        context: Context,
        items: List<ScreenshotItem>,
        template: PosterTemplate,
        slotCrops: Map<Int, CollageSlotCropState>,
        maxLongEdgePx: Int
    ): Bitmap {
        val (cw, ch) = CollageAspectRatio.RATIO_3_4.canvasSizePx(maxLongEdgePx)
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(template.backgroundArgb)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val slots = buildPosterSlots(template, items.size)
        val decodeCap = max(560, (max(cw, ch) * 0.68f).roundToInt())

        // Cinema sprocket holes along side borders for 35mm Reel
        if (template == PosterTemplate.CINEMA_REEL) {
            val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5E7EB.toInt() }
            val holeW = cw * 0.036f
            val holeH = holeW * 1.35f
            val step = ch * 0.068f
            var y = step * 0.5f
            while (y < ch - holeH) {
                canvas.drawRoundRect(RectF(cw * 0.032f, y, cw * 0.032f + holeW, y + holeH), 6f, 6f, holePaint)
                canvas.drawRoundRect(RectF(cw * 0.968f - holeW, y, cw * 0.968f, y + holeH), 6f, 6f, holePaint)
                y += step
            }
        }

        // Magazine / Editorial Masthead Header
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.accentTextArgb
            textAlign = Paint.Align.CENTER
            textSize = cw * 0.072f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        canvas.drawText(template.headline, cw * 0.5f, ch * 0.105f, headerPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (template.accentTextArgb and 0x00FFFFFF) or 0xAA000000.toInt()
            textAlign = Paint.Align.CENTER
            textSize = cw * 0.025f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = 0.2f
        }
        canvas.drawText(template.subline, cw * 0.5f, ch * 0.915f, subPaint)

        slots.forEachIndexed { idx, slot ->
            val item = items.getOrNull(idx) ?: return@forEachIndexed
            val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, decodeCap, item.id)
                ?: return@forEachIndexed
            try {
                val rect = RectF(slot.left * cw, slot.top * ch, slot.right * cw, slot.bottom * ch)
                val corner = if (template == PosterTemplate.POLAROID_STRIP) cw * 0.015f else cw * 0.008f
                val crop = slotCrops[idx] ?: CollageSlotCropState()
                drawBitmapInSlot(canvas, bmp, rect, corner, crop, paint)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        return out
    }

    private fun renderStitchingBitmap(
        context: Context,
        items: List<ScreenshotItem>,
        direction: StitchDirection,
        spacingRatio: Float,
        maxLongEdgePx: Int
    ): Bitmap {
        val bitmaps = items.mapNotNull { item ->
            ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 1400, item.id)
        }
        if (bitmaps.isEmpty()) {
            return Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val isHorizontal = direction == StitchDirection.HORIZONTAL_CLEAN
        val isFramed = direction == StitchDirection.VERTICAL_FRAMED || direction == StitchDirection.FILM_STRIP
        val isFilm = direction == StitchDirection.FILM_STRIP

        return try {
            if (!isHorizontal) {
                val outW = min(maxLongEdgePx, 1280)
                val padX = if (isFilm) (outW * 0.08f) else if (isFramed) (outW * 0.04f) else 0f
                val gapY = if (isFramed) (outW * spacingRatio.coerceIn(0.008f, 0.05f)) else 0f
                val innerW = (outW - padX * 2f).coerceAtLeast(100f)
                val scaledHeights = bitmaps.map { b ->
                    ((innerW / max(1, b.width)) * b.height).roundToInt().coerceAtLeast(80)
                }
                val totalH = (scaledHeights.sum() + gapY * (bitmaps.size + 1)).roundToInt().coerceAtMost(8192)
                val out = Bitmap.createBitmap(outW, totalH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                canvas.drawColor(if (isFilm) 0xFF0A0A0D.toInt() else 0xFFFFFFFF.toInt())

                var curY = gapY
                bitmaps.forEachIndexed { idx, bmp ->
                    val dh = scaledHeights[idx]
                    val rect = RectF(padX, curY, padX + innerW, curY + dh)
                    if (curY < totalH) {
                        canvas.drawBitmap(bmp, null, rect, paint)
                    }
                    curY += dh + gapY
                }
                if (isFilm) {
                    val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD1D5DB.toInt() }
                    val holeW = padX * 0.48f
                    val holeH = holeW * 1.4f
                    var hy = holeH
                    while (hy < totalH - holeH) {
                        canvas.drawRoundRect(RectF(padX * 0.25f, hy, padX * 0.25f + holeW, hy + holeH), 4f, 4f, holePaint)
                        canvas.drawRoundRect(RectF(outW - padX * 0.75f, hy, outW - padX * 0.27f, hy + holeH), 4f, 4f, holePaint)
                        hy += holeH * 2.1f
                    }
                }
                out
            } else {
                val outH = 1080
                val scaledWidths = bitmaps.map { b ->
                    ((outH.toFloat() / max(1, b.height)) * b.width).roundToInt().coerceAtLeast(80)
                }
                val totalW = scaledWidths.sum().coerceAtMost(8192)
                val out = Bitmap.createBitmap(totalW, outH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                canvas.drawColor(Color.BLACK)
                var curX = 0f
                bitmaps.forEachIndexed { idx, bmp ->
                    val dw = scaledWidths[idx]
                    val rect = RectF(curX, 0f, curX + dw, outH.toFloat())
                    canvas.drawBitmap(bmp, null, rect, paint)
                    curX += dw
                }
                out
            }
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun drawBitmapInSlot(
        canvas: Canvas,
        bmp: Bitmap,
        dest: RectF,
        cornerRadius: Float,
        crop: CollageSlotCropState,
        paint: Paint
    ) {
        val saveCount = canvas.save()
        if (cornerRadius > 0.5f) {
            val clip = Path().apply { addRoundRect(dest, cornerRadius, cornerRadius, Path.Direction.CW) }
            canvas.clipPath(clip)
        } else {
            canvas.clipRect(dest)
        }
        val baseScale = max(dest.width() / max(1, bmp.width), dest.height() / max(1, bmp.height))
        val scale = baseScale * crop.zoom.coerceIn(1f, 3.5f)
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val maxPanX = ((drawW - dest.width()) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((drawH - dest.height()) * 0.5f).coerceAtLeast(0f)
        val tx = dest.centerX() - drawW * 0.5f + crop.panXNorm.coerceIn(-1f, 1f) * maxPanX
        val ty = dest.centerY() - drawH * 0.5f + crop.panYNorm.coerceIn(-1f, 1f) * maxPanY

        val m = Matrix().apply {
            setScale(scale, scale)
            postTranslate(tx, ty)
        }
        canvas.drawBitmap(bmp, m, paint)
        canvas.restoreToCount(saveCount)
    }

    suspend fun saveCollageToGallery(
        context: Context,
        bitmap: Bitmap
    ): CreatedMediaResult? = withContext(Dispatchers.IO) {
        val displayName = "Glimpse_Collage_${System.currentTimeMillis()}.png"
        val relDir = "${Environment.DIRECTORY_PICTURES}/Glimpse_Collages"
        val outUri = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                cv.clear()
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Glimpse_Collages")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, displayName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } catch (_: Exception) {
            null
        } ?: return@withContext null

        CreatedMediaResult(outUri, displayName, "image/png", outUri)
    }
}
