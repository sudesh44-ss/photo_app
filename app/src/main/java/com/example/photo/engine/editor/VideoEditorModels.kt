package com.example.photo.engine.editor

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class VideoEditorTool(val label: String) {
    QUICK_FIX("Quick fix"),
    CROP("Crop"),
    MUSIC("Music"),
    TEXT("Text"),
    ADJUST("Adjust"),
    MOTION("Motion"),
    FILTERS("Filters"),
    EFFECTS("Effects"),
    VOLUME("Volume"),
    SPEED("Speed")
}

enum class VideoCropAspectRatio(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    CUSTOM("Custom", null),
    R9_16("9:16", 9f / 16f),
    R16_9("16:9", 16f / 9f),
    SQUARE("Square", 1f),
    R4_5("4:5", 4f / 5f),
    R5_4("5:4", 5f / 4f),
    R3_4("3:4", 3f / 4f),
    R4_3("4:3", 4f / 3f),
    R2_3("2:3", 2f / 3f),
    R3_2("3:2", 3f / 2f)
}

enum class VideoFilterPreset(val label: String, val isMonochrome: Boolean = false) {
    NONE("None"),
    HONEY("Honey"),
    AURA("Aura"),
    VIVID("Vivid"),
    LINEN("Linen"),
    AMBER("Amber"),
    PLAYA("Playa"),
    ISLA("Isla"),
    THRIFT("Thrift"),
    CLAY("Clay"),
    GLOW("Glow"),
    PALMA("Palma"),
    CANDY("Candy"),
    BAZAAR("Bazaar"),
    DESERT("Desert"),
    BLUSH("Blush"),
    PACIFIC("Pacific"),
    ALPACA("Alpaca"),
    METRO("Metro"),
    REEL("Reel"),
    MODENA("Modena"),
    OLLIE("Ollie"),
    PETAL("Petal"),
    WARM("Warm"),
    // Monochrome / B&W Series (100500.jpg & 100501.jpg)
    WEST("West", isMonochrome = true),
    SILVER("Silver", isMonochrome = true),
    ONYX("Onyx", isMonochrome = true),
    VOGUE("Vogue", isMonochrome = true),
    EIFFEL("Eiffel", isMonochrome = true),
    VISTA("Vista", isMonochrome = true)
}

enum class VideoEffectPreset(val label: String) {
    NONE("None"),
    DUST_MIX("Dust mix"),
    PAPER_TEAR("Paper tear"),
    BW_FILM("B&W film"),
    LOMO("Lomo"),
    LIGHT_LEAK("Light leak"),
    CHROMATIC("Chromatic"),
    FRAMED("Framed"),
    LAYOUTS("Layouts"),
    POSTER("Poster")
}

enum class VideoMotionPreset(val label: String) {
    NONE("None"),
    ZOOM_OUT("Zoom out"),
    ZOOM_IN("Zoom in"),
    PAN_LEFT("Pan left"),
    PAN_AND_ZOOM("Pan & Zoom"),
    PAN_RIGHT("Pan right"),
    BOUNCE_IN("Bounce in"),
    STRETCH_IN("Stretch in"),
    SHAKE("Shake")
}

data class MotionTransformSample(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val translateXFraction: Float = 0f,
    val translateYFraction: Float = 0f
)

enum class MusicMoodFilter(val label: String) {
    ALL("All"),
    BRIGHT("Bright"),
    CHILL("Chill"),
    DRAMATIC("Dramatic"),
    FUNKY("Funky"),
    ROMANTIC("Romantic"),
    INSPIRATIONAL("Inspirational"),
    SAD("Sad")
}

enum class VideoTextAlign {
    CENTER,
    LEFT,
    RIGHT;

    fun next(): VideoTextAlign = when (this) {
        CENTER -> LEFT
        LEFT -> RIGHT
        RIGHT -> CENTER
    }
}

enum class VideoTextBackdropMode(val label: String) {
    FROSTED_PILL("Frosted"),
    SOLID_PILL("Solid"),
    OUTLINE("Outline"),
    NONE("No Fill");

    fun next(): VideoTextBackdropMode = when (this) {
        FROSTED_PILL -> SOLID_PILL
        SOLID_PILL -> OUTLINE
        OUTLINE -> NONE
        NONE -> FROSTED_PILL
    }
}

enum class VideoFontStyle(
    val label: String,
    val letterSpacingSp: Float,
    val weightValue: Int,
    val isItalic: Boolean,
    val allCaps: Boolean,
    val androidFontFamilyName: String
) {
    CLASSIC("Classic", 0.0f, 500, false, false, "sans-serif"),
    ELEGANT("Elegant", 0.5f, 300, true, false, "serif"),
    CASUAL("Casual", 0.2f, 400, false, false, "casual"),
    BOLD("Bold", -0.2f, 800, false, false, "sans-serif"),
    VINTAGE("Vintage", 0.8f, 600, false, false, "serif"),
    MEME("Meme", 0.6f, 900, false, true, "sans-serif-condensed"),
    SCRIPT("Script", 0.3f, 500, true, false, "cursive"),
    MODERN("Modern", 1.2f, 400, false, false, "sans-serif-light"),
    PLAYFUL("Playful", 0.4f, 700, false, false, "casual"),
    TYPE("Type", 0.5f, 500, false, false, "monospace"),
    SERIF("Serif", 0.1f, 600, false, false, "serif"),
    GOTHIC("Gothic", 0.9f, 700, false, false, "sans-serif-condensed"),
    LOUD("Loud", 0.6f, 900, false, true, "sans-serif-black"),
    FANCY("Fancy", 1.4f, 400, true, false, "serif"),
    TECH("Tech", 1.5f, 600, false, true, "monospace"),
    NARROW("Narrow", -0.3f, 600, false, false, "sans-serif-condensed"),
    BOB("Bob", 0.3f, 800, false, false, "casual")
}

data class VideoAudioTrackSpec(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val mood: MusicMoodFilter,
    val genre: String = mood.label,
    val accentColorArgb: Long = 0xFF60A5FAL,
    val uriString: String? = null,
    val isOnDevice: Boolean = false
) {
    val formattedDuration: String
        get() {
            val mins = (durationSec.coerceAtLeast(0) / 60)
            val secs = (durationSec.coerceAtLeast(0) % 60)
            return "$mins:${secs.toString().padStart(2, '0')}"
        }
}

data class VideoTextOverlaySpec(
    val id: Long,
    val text: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.45f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val fontStyle: VideoFontStyle = VideoFontStyle.CLASSIC,
    val alignment: VideoTextAlign = VideoTextAlign.CENTER,
    val backdropMode: VideoTextBackdropMode = VideoTextBackdropMode.FROSTED_PILL,
    val startMs: Long = 0L,
    val endMs: Long = Long.MAX_VALUE
) {
    val hasPillBackground: Boolean
        get() = backdropMode == VideoTextBackdropMode.FROSTED_PILL || backdropMode == VideoTextBackdropMode.SOLID_PILL
}

data class VideoAdjustParams(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val brilliance: Float = 0f,
    val whitePoint: Float = 0f,
    val blackPoint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val skinTone: Float = 0f,
    val blueTone: Float = 0f,
    val vignette: Float = 0f
) {
    val isDefault: Boolean
        get() = abs(brightness) < 0.01f &&
            abs(contrast) < 0.01f &&
            abs(brilliance) < 0.01f &&
            abs(whitePoint) < 0.01f &&
            abs(blackPoint) < 0.01f &&
            abs(highlights) < 0.01f &&
            abs(shadows) < 0.01f &&
            abs(saturation) < 0.01f &&
            abs(warmth) < 0.01f &&
            abs(tint) < 0.01f &&
            abs(skinTone) < 0.01f &&
            abs(blueTone) < 0.01f &&
            abs(vignette) < 0.01f
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFullFrame: Boolean
        get() = abs(left) < 0.005f &&
            abs(top) < 0.005f &&
            abs(right - 1f) < 0.005f &&
            abs(bottom - 1f) < 0.005f

    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    fun clamped(minSize: Float = 0.15f): NormalizedCropRect {
        val safeL = left.coerceIn(0f, 1f - minSize)
        val safeT = top.coerceIn(0f, 1f - minSize)
        val safeR = right.coerceIn(safeL + minSize, 1f)
        val safeB = bottom.coerceIn(safeT + minSize, 1f)
        return NormalizedCropRect(safeL, safeT, safeR, safeB)
    }

    companion object {
        fun fittedForAspectRatio(
            targetRatio: Float?,
            sourceAspect: Float = 16f / 9f
        ): NormalizedCropRect {
            if (targetRatio == null || targetRatio <= 0f || sourceAspect <= 0f) {
                return NormalizedCropRect()
            }
            val relRatio = targetRatio / sourceAspect
            return if (relRatio >= 1f) {
                // Wider than source: keep full width, shrink height
                val h = (1f / relRatio).coerceIn(0.15f, 1f)
                val padY = (1f - h) / 2f
                NormalizedCropRect(left = 0f, top = padY, right = 1f, bottom = 1f - padY)
            } else {
                // Taller than source: keep full height, shrink width
                val w = relRatio.coerceIn(0.15f, 1f)
                val padX = (1f - w) / 2f
                NormalizedCropRect(left = padX, top = 0f, right = 1f - padX, bottom = 1f)
            }
        }
    }
}

data class VideoEditorState(
    val sourceUriString: String,
    val sourceTitle: String,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val isEnhanced: Boolean = false,
    val isStabilized: Boolean = false,
    val isAutoTrimApplied: Boolean = false,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val straightenDegrees: Float = 0f,
    val rotation90Steps: Int = 0,
    val isMirroredHorizontally: Boolean = false,
    val selectedAspectRatio: VideoCropAspectRatio = VideoCropAspectRatio.ORIGINAL,
    val adjustParams: VideoAdjustParams = VideoAdjustParams(),
    val selectedFilter: VideoFilterPreset = VideoFilterPreset.NONE,
    val selectedEffect: VideoEffectPreset = VideoEffectPreset.NONE,
    val selectedMotion: VideoMotionPreset = VideoMotionPreset.NONE,
    val speedMultiplier: Float = 1.0f,
    val originalVolume: Float = 1.0f,
    val isMuted: Boolean = false,
    val selectedMusicTrack: VideoAudioTrackSpec? = null,
    val musicVolume: Float = 0.75f,
    val textOverlays: List<VideoTextOverlaySpec> = emptyList()
) {
    val totalRotationDegrees: Float
        get() = ((rotation90Steps % 4) * 90f) + straightenDegrees

    val effectiveOriginalVolume: Float
        get() = if (isMuted) 0f else originalVolume.coerceIn(0f, 2f)

    val hasTrimChange: Boolean
        get() = durationMs > 0L && (trimStartMs > 20L || trimEndMs < (durationMs - 20L))

    val hasUnsavedChanges: Boolean
        get() = hasTrimChange ||
            isEnhanced ||
            isStabilized ||
            isAutoTrimApplied ||
            !cropRect.isFullFrame ||
            abs(straightenDegrees) >= 0.1f ||
            (rotation90Steps % 4) != 0 ||
            isMirroredHorizontally ||
            !adjustParams.isDefault ||
            selectedFilter != VideoFilterPreset.NONE ||
            selectedEffect != VideoEffectPreset.NONE ||
            selectedMotion != VideoMotionPreset.NONE ||
            abs(speedMultiplier - 1f) >= 0.01f ||
            isMuted ||
            abs(originalVolume - 1f) >= 0.01f ||
            selectedMusicTrack != null ||
            textOverlays.isNotEmpty()

    companion object {
        const val MIN_TRIM_DURATION_MS = 500L

        fun formatClockMs(ms: Long): String {
            val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
            val mins = totalSec / 60
            val secs = totalSec % 60
            val hrs = mins / 60
            return if (hrs > 0) {
                String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins % 60, secs)
            } else {
                String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
            }
        }

        fun normalizeTrimRange(
            startMs: Long,
            endMs: Long,
            durationMs: Long,
            minTrimMs: Long = MIN_TRIM_DURATION_MS
        ): Pair<Long, Long> {
            val safeDur = durationMs.coerceAtLeast(minTrimMs)
            var s = startMs.coerceIn(0L, safeDur - minTrimMs)
            var e = endMs.coerceIn(s + minTrimMs, safeDur)
            if (e - s < minTrimMs) {
                if (s + minTrimMs <= safeDur) e = s + minTrimMs
                else s = (e - minTrimMs).coerceAtLeast(0L)
            }
            return s to e
        }

        /**
         * Converts top-left [0..1] UI crop rect into Media3 OpenGL NDC crop bounds
         * `[left, right, bottom, top]` in `[-1f..1f]`.
         */
        fun toMedia3NdcBounds(crop: NormalizedCropRect): FloatArray {
            val c = crop.clamped()
            val leftNdc = (c.left * 2f - 1f).coerceIn(-1f, 1f)
            val rightNdc = (c.right * 2f - 1f).coerceIn(leftNdc + 0.05f, 1f)
            val bottomNdc = (1f - c.bottom * 2f).coerceIn(-1f, 1f)
            val topNdc = (1f - c.top * 2f).coerceIn(bottomNdc + 0.05f, 1f)
            return floatArrayOf(leftNdc, rightNdc, bottomNdc, topNdc)
        }

        /**
         * Produces a unified 4x5 row-major Android ColorMatrix float array combining
         * Enhance, Filter presets, Brightness, Contrast, Saturation, Warmth, Shadows, Highlights.
         */
        fun formatClockShort(ms: Long): String {
            val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
            val mins = totalSec / 60
            val secs = totalSec % 60
            return "$mins:${secs.toString().padStart(2, '0')}"
        }

        fun computeRulerTickMs(durationMs: Long): List<Long> {
            val safeDur = durationMs.coerceAtLeast(1_000L)
            val totalSec = (safeDur / 1000L).toInt().coerceAtLeast(1)
            val stepSec = when {
                totalSec <= 40 -> 5
                totalSec <= 120 -> 15
                totalSec <= 360 -> 30
                else -> 60
            }
            val ticks = mutableListOf<Long>()
            var s = 0
            while (s <= totalSec && ticks.size < 9) {
                ticks.add(s * 1000L)
                s += stepSec
            }
            if (ticks.lastOrNull() != safeDur && (safeDur - (ticks.lastOrNull() ?: 0L)) >= 2_000L && ticks.size < 10) {
                ticks.add(safeDur)
            }
            return ticks
        }

        val speedPresetTiers: List<Pair<String, Float>> = listOf(
            "¼X" to 0.25f,
            "½X" to 0.5f,
            "1X" to 1.0f,
            "2X" to 2.0f,
            "4X" to 4.0f
        )

        fun buildComposeColorMatrix(
            adjust: VideoAdjustParams,
            filter: VideoFilterPreset,
            isEnhanced: Boolean,
            effect: VideoEffectPreset = VideoEffectPreset.NONE
        ): FloatArray {
            var contrast = (1f +
                adjust.contrast * 0.65f +
                adjust.brilliance * 0.20f +
                adjust.whitePoint * 0.18f +
                adjust.blackPoint * 0.16f +
                (if (isEnhanced) 0.14f else 0f)).coerceAtLeast(0.15f)
            var brightness = adjust.brightness * 64f +
                adjust.brilliance * 22f +
                adjust.whitePoint * 28f -
                adjust.blackPoint * 30f +
                adjust.shadows * 18f -
                adjust.highlights * 12f +
                (if (isEnhanced) 6f else 0f)
            var saturation = (1f +
                adjust.saturation +
                adjust.brilliance * 0.22f +
                (if (isEnhanced) 0.18f else 0f)).coerceAtLeast(0f)
            var redBias = adjust.warmth * 22f + adjust.skinTone * 18f - adjust.blueTone * 8f
            var greenBias = -adjust.tint * 20f + adjust.skinTone * 6f
            var blueBias = -adjust.warmth * 22f + adjust.blueTone * 24f - adjust.skinTone * 10f

            when (filter) {
                VideoFilterPreset.NONE -> Unit
                VideoFilterPreset.HONEY -> { redBias += 22f; greenBias += 10f; blueBias -= 14f; saturation *= 1.15f; contrast *= 1.06f }
                VideoFilterPreset.AURA -> { redBias += 10f; greenBias -= 4f; blueBias += 16f; brightness += 8f; saturation *= 1.10f }
                VideoFilterPreset.VIVID -> { saturation *= 1.42f; contrast *= 1.12f }
                VideoFilterPreset.LINEN -> { brightness += 12f; contrast *= 0.88f; saturation *= 0.80f; redBias += 8f; greenBias += 5f }
                VideoFilterPreset.AMBER -> { redBias += 26f; greenBias += 8f; blueBias -= 22f; contrast *= 1.10f }
                VideoFilterPreset.PLAYA -> { greenBias += 10f; blueBias += 14f; brightness += 6f; saturation *= 1.06f }
                VideoFilterPreset.ISLA -> { redBias += 8f; greenBias += 12f; blueBias += 8f; contrast *= 1.08f; saturation *= 1.18f }
                VideoFilterPreset.THRIFT -> { redBias += 16f; greenBias -= 10f; blueBias += 18f; contrast *= 0.92f; saturation *= 0.88f }
                VideoFilterPreset.CLAY -> { redBias += 18f; greenBias += 4f; blueBias -= 8f; contrast *= 0.90f; saturation *= 0.72f }
                VideoFilterPreset.GLOW -> { brightness += 14f; contrast *= 1.14f; saturation *= 1.12f }
                VideoFilterPreset.PALMA -> { greenBias += 18f; redBias += 6f; blueBias -= 8f; saturation *= 1.24f }
                VideoFilterPreset.CANDY -> { redBias += 14f; blueBias += 14f; brightness += 10f; saturation *= 1.28f }
                VideoFilterPreset.BAZAAR -> { redBias += 20f; greenBias += 4f; blueBias -= 16f; contrast *= 1.18f; saturation *= 1.22f }
                VideoFilterPreset.DESERT -> { redBias += 22f; greenBias += 12f; blueBias -= 18f; contrast *= 0.92f; saturation *= 0.78f }
                VideoFilterPreset.BLUSH -> { redBias += 18f; greenBias -= 4f; blueBias += 10f; brightness += 8f; saturation *= 0.94f }
                VideoFilterPreset.PACIFIC -> { redBias -= 12f; greenBias += 8f; blueBias += 22f; contrast *= 1.12f }
                VideoFilterPreset.ALPACA -> { brightness += 10f; contrast *= 0.86f; saturation *= 0.65f; redBias += 6f; greenBias += 4f }
                VideoFilterPreset.METRO -> { redBias -= 10f; blueBias += 12f; contrast *= 1.22f; saturation *= 0.82f; brightness -= 4f }
                VideoFilterPreset.REEL -> { contrast *= 1.26f; saturation *= 0.70f; brightness -= 6f; redBias += 6f }
                VideoFilterPreset.MODENA -> { redBias += 16f; blueBias -= 10f; contrast *= 1.14f; saturation *= 1.12f }
                VideoFilterPreset.OLLIE -> { greenBias += 10f; blueBias += 12f; brightness += 8f; saturation *= 0.92f }
                VideoFilterPreset.PETAL -> { redBias += 16f; blueBias += 12f; brightness += 12f; saturation *= 0.88f }
                VideoFilterPreset.WARM -> { redBias += 24f; greenBias += 6f; blueBias -= 18f; saturation *= 1.08f }
                VideoFilterPreset.WEST -> { saturation = 0f; contrast *= 1.12f; redBias += 6f; blueBias -= 4f }
                VideoFilterPreset.SILVER -> { saturation = 0f; brightness += 10f; contrast *= 1.06f }
                VideoFilterPreset.ONYX -> { saturation = 0f; contrast *= 1.32f; brightness -= 8f }
                VideoFilterPreset.VOGUE -> { saturation = 0f; contrast *= 1.20f; brightness += 4f }
                VideoFilterPreset.EIFFEL -> { saturation = 0f; contrast *= 0.94f; brightness += 8f; redBias += 4f }
                VideoFilterPreset.VISTA -> { saturation = 0f; contrast *= 1.16f; blueBias += 4f }
            }

            when (effect) {
                VideoEffectPreset.BW_FILM -> { saturation = 0f; contrast *= 1.22f }
                VideoEffectPreset.LOMO -> { contrast *= 1.24f; saturation *= 1.25f; redBias += 10f; blueBias -= 10f }
                VideoEffectPreset.POSTER -> { contrast *= 1.45f; saturation *= 1.30f }
                VideoEffectPreset.LIGHT_LEAK -> { redBias += 14f; greenBias += 6f }
                else -> Unit
            }

            // Luminance coefficients for saturation
            val invSat = 1f - saturation
            val rLum = 0.2126f * invSat
            val gLum = 0.7152f * invSat
            val bLum = 0.0722f * invSat

            val t = (1f - contrast) * 127.5f + brightness
            val sr = rLum + saturation
            val sg = gLum + saturation
            val sb = bLum + saturation

            return floatArrayOf(
                sr * contrast, gLum * contrast, bLum * contrast, 0f, t + redBias,
                rLum * contrast, sg * contrast, bLum * contrast, 0f, t + greenBias,
                rLum * contrast, gLum * contrast, sb * contrast, 0f, t + blueBias,
                0f, 0f, 0f, 1f, 0f
            )
        }

        /**
         * Evaluates continuous camera motion transform for normalized clip progress [0..1],
         * shared by Compose preview graphicsLayer and Media3 MatrixTransformation export.
         */
        fun evaluateMotionTransform(
            preset: VideoMotionPreset,
            progress01: Float
        ): MotionTransformSample {
            val t = progress01.coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t)
            return when (preset) {
                VideoMotionPreset.NONE -> MotionTransformSample()
                VideoMotionPreset.ZOOM_OUT -> {
                    val s = 1.28f - 0.28f * smooth
                    MotionTransformSample(scaleX = s, scaleY = s)
                }
                VideoMotionPreset.ZOOM_IN -> {
                    val s = 1.0f + 0.28f * smooth
                    MotionTransformSample(scaleX = s, scaleY = s)
                }
                VideoMotionPreset.PAN_LEFT -> {
                    MotionTransformSample(scaleX = 1.20f, scaleY = 1.20f, translateXFraction = 0.08f - 0.16f * smooth)
                }
                VideoMotionPreset.PAN_AND_ZOOM -> {
                    val s = 1.12f + 0.20f * smooth
                    MotionTransformSample(scaleX = s, scaleY = s, translateXFraction = -0.06f + 0.12f * smooth, translateYFraction = 0.04f - 0.08f * smooth)
                }
                VideoMotionPreset.PAN_RIGHT -> {
                    MotionTransformSample(scaleX = 1.20f, scaleY = 1.20f, translateXFraction = -0.08f + 0.16f * smooth)
                }
                VideoMotionPreset.BOUNCE_IN -> {
                    val p = (t * 4f).coerceIn(0f, 1f)
                    val damped = 1f + 0.22f * abs(sin(p * Math.PI.toFloat() * 2f)) * (1f - p)
                    MotionTransformSample(scaleX = damped, scaleY = damped)
                }
                VideoMotionPreset.STRETCH_IN -> {
                    val p = (t * 2.5f).coerceIn(0f, 1f)
                    val sx = 1.26f - 0.26f * p
                    val sy = 0.88f + 0.12f * p
                    MotionTransformSample(scaleX = sx, scaleY = sy)
                }
                VideoMotionPreset.SHAKE -> {
                    val tx = 0.022f * sin(t * 28f)
                    val ty = 0.018f * cos(t * 23f)
                    MotionTransformSample(scaleX = 1.10f, scaleY = 1.10f, translateXFraction = tx, translateYFraction = ty)
                }
            }
        }

        /**
         * Converts the 4x5 Compose ColorMatrix into a column-major 4x4 OpenGL RGBA matrix
         * compatible with Media3 RgbMatrix. Note translation offsets are normalized to [0..1].
         */
        fun toGlColorMatrix4x4(rowMajor4x5: FloatArray): FloatArray {
            val r0 = rowMajor4x5[0]; val r1 = rowMajor4x5[1]; val r2 = rowMajor4x5[2]; val r4 = rowMajor4x5[4] / 255f
            val g0 = rowMajor4x5[5]; val g1 = rowMajor4x5[6]; val g2 = rowMajor4x5[7]; val g4 = rowMajor4x5[9] / 255f
            val b0 = rowMajor4x5[10]; val b1 = rowMajor4x5[11]; val b2 = rowMajor4x5[12]; val b4 = rowMajor4x5[14] / 255f
            return floatArrayOf(
                r0, g0, b0, 0f,
                r1, g1, b1, 0f,
                r2, g2, b2, 0f,
                r4, g4, b4, 1f
            )
        }

        val textColorSwatches: List<Long> = listOf(
            // Primaries (100487.jpg)
            0xFFFFFFFFL, // White
            0xFF111111L, // Black
            0xFF3B82F6L, // Blue
            0xFF22C55EL, // Green
            0xFFFACC15L, // Yellow
            0xFFFB923CL, // Orange
            0xFFEF4444L, // Red
            0xFFF472B6L, // Pink
            0xFFA855F7L, // Purple
            // Pastels (100488.jpg)
            0xFFD9F99DL, // Lime
            0xFF93C5FDL, // Periwinkle
            0xFF67E8F9L, // Aqua
            0xFFFED7AAL, // Peach
            0xFFFEF08AL, // Cream
            0xFFFBCFE8L, // Pastel Pink
            0xFFDDD6FEL, // Lavender
            0xFFA7F3D0L, // Mint
            0xFF115E59L, // Teal
            0xFF1D4ED8L  // Cobalt
        )

        val builtInMoodTracks: List<VideoAudioTrackSpec> = listOf(
            VideoAudioTrackSpec("bright_bloom", "Bloom", "Glimpse Studio", 210, MusicMoodFilter.BRIGHT, "Pop", 0xFFF59E0BL),
            VideoAudioTrackSpec("bright_sun", "Sunbeam Drive", "Glimpse Studio", 158, MusicMoodFilter.BRIGHT, "Indie", 0xFF10B981L),
            VideoAudioTrackSpec("chill_breeze", "Evening Breeze", "Glimpse Studio", 192, MusicMoodFilter.CHILL, "Lo-Fi", 0xFF38BDF8L),
            VideoAudioTrackSpec("dramatic_horizon", "Deep Horizon", "Glimpse Studio", 164, MusicMoodFilter.DRAMATIC, "Cinematic", 0xFF6366F1L),
            VideoAudioTrackSpec("funky_pulse", "Street Groove", "Glimpse Studio", 148, MusicMoodFilter.FUNKY, "Funk", 0xFFEC4899L),
            VideoAudioTrackSpec("romantic_glow", "Golden Hour", "Glimpse Studio", 204, MusicMoodFilter.ROMANTIC, "Acoustic", 0xFFFB7185L),
            VideoAudioTrackSpec("insp_rise", "Horizon Climb", "Glimpse Studio", 185, MusicMoodFilter.INSPIRATIONAL, "Ambient", 0xFF22C55EL),
            VideoAudioTrackSpec("sad_rain", "Soft Raindrops", "Glimpse Studio", 176, MusicMoodFilter.SAD, "Piano", 0xFF8B5CF6L)
        )

        /**
         * Generates short ambient stereo PCM WAV bytes for any built-in mood preset
         * so both in-editor audio preview and Media3 Transformer export produce real audio.
         */
        fun synthesizeMoodWavBytes(trackId: String, durationSec: Int = 8, sampleRate: Int = 22050): ByteArray {
            val numSamples = durationSec * sampleRate
            val dataSize = numSamples * 2 // 16-bit mono
            val freqs = when (trackId) {
                "bright_sun" -> floatArrayOf(261.63f, 329.63f, 392.00f, 523.25f)
                "chill_breeze" -> floatArrayOf(220.00f, 261.63f, 329.63f, 392.00f)
                "romantic_glow" -> floatArrayOf(246.94f, 311.13f, 369.99f, 493.88f)
                "insp_rise" -> floatArrayOf(293.66f, 369.99f, 440.00f, 587.33f)
                "funky_pulse" -> floatArrayOf(196.00f, 246.94f, 293.66f, 392.00f)
                "dramatic_horizon" -> floatArrayOf(146.83f, 174.61f, 220.00f, 293.66f)
                else -> floatArrayOf(196.00f, 233.08f, 293.66f, 392.00f)
            }
            val out = ByteArray(44 + dataSize)
            fun writeInt(offset: Int, v: Int) {
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
                out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
                out[offset + 3] = ((v ushr 24) and 0xFF).toByte()
            }
            fun writeShort(offset: Int, v: Int) {
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            // RIFF WAV header
            byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte()).copyInto(out, 0)
            writeInt(4, 36 + dataSize)
            byteArrayOf('W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte()).copyInto(out, 8)
            byteArrayOf('f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte()).copyInto(out, 12)
            writeInt(16, 16) // PCM chunk size
            writeShort(20, 1) // PCM format
            writeShort(22, 1) // Mono
            writeInt(24, sampleRate)
            writeInt(28, sampleRate * 2) // Byte rate
            writeShort(32, 2) // Block align
            writeShort(34, 16) // Bits per sample
            byteArrayOf('d'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte()).copyInto(out, 36)
            writeInt(40, dataSize)

            val twoPi = 2.0 * Math.PI
            for (i in 0 until numSamples) {
                val tSec = i.toDouble() / sampleRate
                val chordIdx = ((tSec / 2.0).toInt()) % freqs.size
                val baseFreq = freqs[chordIdx].toDouble()
                val fifthFreq = baseFreq * 1.5
                val env = 0.5 + 0.5 * sin(twoPi * 0.5 * tSec - Math.PI / 2.0)
                val wave = (0.55 * sin(twoPi * baseFreq * tSec) + 0.35 * sin(twoPi * fifthFreq * tSec) + 0.10 * cos(twoPi * (baseFreq * 2.0) * tSec)) * env
                val sampleInt = (wave * 9500.0).toInt().coerceIn(-32767, 32767)
                writeShort(44 + i * 2, sampleInt)
            }
            return out
        }
    }
}
