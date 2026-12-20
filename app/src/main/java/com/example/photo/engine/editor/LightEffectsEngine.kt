package com.example.photo.engine.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 12 Atmospheric Light Effects matching Glimpse Photo Editor (`100531.jpg`–`100535.jpg`).
 */
enum class LightEffectPreset(val label: String) {
    NONE("None"),
    BLINDS("Blinds"),
    WINDOW_LIGHT("Window light"),
    STARRY_GLOW("Starry glow"),
    SPARKLE("Sparkle"),
    LIGHT_LEAK("Light leak"),
    COLORED_WIND("Colored wind"),
    BRIGHT("Bright"),
    BLUE_GLOW("Blue glow"),
    SUNNY("Sunny"),
    NEON("Neon"),
    STARS("Stars")
}

/**
 * Real on-device `BlendMode.Screen` / additive Canvas renderer for all 12 [LightEffectPreset]s,
 * shared identically across preview, thumbnail cards, and gallery export.
 */
object LightEffectsEngine {

    fun applyLightEffect(
        bitmap: Bitmap,
        preset: LightEffectPreset,
        intensity: Float
    ) {
        if (preset == LightEffectPreset.NONE || intensity <= 0.5f || bitmap.isRecycled) return
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        if (w < 8f || h < 8f) return
        val strength = (intensity / 100f).coerceIn(0f, 1f)
        val canvas = Canvas(bitmap)
        drawLightEffect(canvas, w, h, preset, strength)
    }

    fun renderPreviewThumbnail(
        baseThumb: Bitmap,
        preset: LightEffectPreset
    ): Bitmap {
        val copy = baseThumb.copy(Bitmap.Config.ARGB_8888, true)
        if (preset != LightEffectPreset.NONE) {
            drawLightEffect(Canvas(copy), copy.width.toFloat(), copy.height.toFloat(), preset, 0.82f)
        }
        return copy
    }

    private fun drawLightEffect(
        canvas: Canvas,
        w: Float,
        h: Float,
        preset: LightEffectPreset,
        strength: Float
    ) {
        val screenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        val minDim = min(w, h)
        val maxDim = max(w, h)

        when (preset) {
            LightEffectPreset.NONE -> Unit

            LightEffectPreset.BLINDS -> {
                // Angled Venetian window-blind slats: warm light beams alternating with soft shadow bars
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((125 * strength).roundToInt().coerceIn(0, 175), 8, 10, 16)
                }
                canvas.save()
                canvas.rotate(-22f, w * 0.5f, h * 0.5f)
                val stripeStep = maxDim * 0.13f
                var y = -maxDim * 0.6f
                while (y < maxDim * 1.6f) {
                    canvas.drawRect(-maxDim * 0.4f, y, maxDim * 1.5f, y + stripeStep * 0.48f, shadowPaint)
                    screenPaint.shader = null
                    screenPaint.color = Color.argb((95 * strength).roundToInt().coerceIn(0, 130), 255, 224, 175)
                    canvas.drawRect(-maxDim * 0.4f, y + stripeStep * 0.48f, maxDim * 1.5f, y + stripeStep, screenPaint)
                    y += stripeStep
                }
                canvas.restore()
            }

            LightEffectPreset.WINDOW_LIGHT -> {
                screenPaint.shader = LinearGradient(
                    0f, 0f, w * 0.85f, h * 0.9f,
                    intArrayOf(
                        Color.argb((185 * strength).roundToInt(), 255, 240, 210),
                        Color.argb((90 * strength).roundToInt(), 255, 225, 178),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
                val beam = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.65f, 0f)
                    lineTo(w, h * 0.82f)
                    lineTo(w * 0.20f, h)
                    lineTo(0f, h * 0.45f)
                    close()
                }
                canvas.drawPath(beam, screenPaint)
            }

            LightEffectPreset.STARRY_GLOW -> {
                screenPaint.shader = RadialGradient(
                    w * 0.72f, h * 0.24f, maxDim * 0.75f,
                    intArrayOf(
                        Color.argb((175 * strength).roundToInt(), 255, 240, 215),
                        Color.argb((85 * strength).roundToInt(), 180, 145, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
                drawStarfield(canvas, w, h, strength, count = 22, warmStars = true)
            }

            LightEffectPreset.SPARKLE -> {
                drawStarfield(canvas, w, h, strength, count = 30, warmStars = false)
            }

            LightEffectPreset.LIGHT_LEAK -> {
                screenPaint.shader = LinearGradient(
                    0f, 0f, w * 0.62f, h * 0.35f,
                    intArrayOf(
                        Color.argb((215 * strength).roundToInt(), 255, 92, 48),
                        Color.argb((120 * strength).roundToInt(), 255, 168, 66),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)

                screenPaint.shader = RadialGradient(
                    w * 0.92f, h * 0.82f, maxDim * 0.55f,
                    intArrayOf(
                        Color.argb((165 * strength).roundToInt(), 255, 58, 128),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
            }

            LightEffectPreset.COLORED_WIND -> {
                screenPaint.shader = LinearGradient(
                    0f, h * 0.15f, w, h * 0.85f,
                    intArrayOf(
                        Color.argb((125 * strength).roundToInt(), 255, 82, 168),
                        Color.argb((130 * strength).roundToInt(), 56, 189, 248),
                        Color.argb((125 * strength).roundToInt(), 167, 139, 250),
                        Color.argb((115 * strength).roundToInt(), 52, 211, 153)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
            }

            LightEffectPreset.BRIGHT -> {
                screenPaint.shader = RadialGradient(
                    w * 0.5f, h * 0.45f, maxDim * 0.72f,
                    intArrayOf(
                        Color.argb((145 * strength).roundToInt(), 255, 255, 250),
                        Color.argb((65 * strength).roundToInt(), 255, 250, 235),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
            }

            LightEffectPreset.BLUE_GLOW -> {
                screenPaint.shader = RadialGradient(
                    w * 0.18f, h * 0.25f, maxDim * 0.85f,
                    intArrayOf(
                        Color.argb((175 * strength).roundToInt(), 56, 189, 248),
                        Color.argb((115 * strength).roundToInt(), 37, 99, 235),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
            }

            LightEffectPreset.SUNNY -> {
                screenPaint.shader = RadialGradient(
                    w * 0.86f, h * 0.14f, maxDim * 0.85f,
                    intArrayOf(
                        Color.argb((220 * strength).roundToInt(), 255, 244, 184),
                        Color.argb((145 * strength).roundToInt(), 255, 178, 56),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, screenPaint)
            }

            LightEffectPreset.NEON -> {
                val orbs = listOf(
                    Triple(0.18f, 0.22f, Color.rgb(244, 63, 94)),
                    Triple(0.84f, 0.28f, Color.rgb(34, 211, 238)),
                    Triple(0.24f, 0.78f, Color.rgb(168, 85, 247)),
                    Triple(0.80f, 0.75f, Color.rgb(250, 204, 21)),
                    Triple(0.52f, 0.14f, Color.rgb(52, 211, 153))
                )
                for ((ox, oy, rgb) in orbs) {
                    val rad = minDim * 0.34f
                    screenPaint.shader = RadialGradient(
                        w * ox, h * oy, rad,
                        intArrayOf(
                            Color.argb((175 * strength).roundToInt(), Color.red(rgb), Color.green(rgb), Color.blue(rgb)),
                            Color.TRANSPARENT
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(w * ox, h * oy, rad, screenPaint)
                }
            }

            LightEffectPreset.STARS -> {
                drawStarfield(canvas, w, h, strength, count = 42, warmStars = true)
            }
        }
    }

    private fun drawStarfield(
        canvas: Canvas,
        w: Float,
        h: Float,
        strength: Float,
        count: Int,
        warmStars: Boolean
    ) {
        val rng = Random(100535)
        val minDim = min(w, h)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        repeat(count) { i ->
            val sx = (0.06f + rng.nextFloat() * 0.88f) * w
            val sy = (0.06f + rng.nextFloat() * 0.88f) * h
            val r = minDim * (0.012f + rng.nextFloat() * 0.028f)
            val alpha = ((145 + rng.nextInt(90)) * strength).roundToInt().coerceIn(0, 240)
            paint.color = if (warmStars && i % 2 == 0) {
                Color.argb(alpha, 255, 236, 178)
            } else {
                Color.argb(alpha, 240, 248, 255)
            }

            // 4-point twinkle flare
            val p = Path()
            for (pt in 0 until 8) {
                val angle = Math.toRadians(pt * 45.0)
                val rad = if (pt % 2 == 0) r else r * 0.22f
                val px = sx + (cos(angle) * rad).toFloat()
                val py = sy + (sin(angle) * rad).toFloat()
                if (pt == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            canvas.drawPath(p, paint)
            canvas.drawCircle(sx, sy, r * 0.26f, paint)
        }
    }
}
