package com.example.photo.engine.editor

/**
 * Primary bottom navigation tabs for Glimpse Pro Image & Screenshot Editor.
 */
enum class EditorTab(val label: String) {
    AUTO("Auto"),
    CROP("Framing"),
    ADJUST("Adjust"),
    BEAUTY("Beauty"),
    BOKEH("Bokeh"),
    LIGHT_EFFECTS("Light effects"),
    MOSAIC("Mosaic"),
    DOODLE("Doodle"),
    ACTIONS("Actions"),
    MARKUP("Markup"),
    FILTERS("Filters")
}

/**
 * Aspect ratio presets in the Framing / Crop strip (`100544.jpg`, `100545.jpg`).
 */
enum class CropAspectRatio(val label: String, val ratio: Float?) {
    FREEFORM("Freestyle", null),
    ORIGINAL("Original", 0f), // Resolved dynamically against source image dimensions
    SQUARE("1:1", 1f),
    FIVE_FOUR("5:4", 5f / 4f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_TWO("3:2", 3f / 2f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    FOUR_FIVE("4:5", 4f / 5f),
    THREE_FOUR("3:4", 3f / 4f),
    TWO_THREE("2:3", 2f / 3f),
    NINE_SIXTEEN("9:16", 9f / 16f),
    SEVEN_FIVE("7:5", 7f / 5f),
    FIVE_SEVEN("5:7", 5f / 7f);

    companion object {
        val framingPresets: List<CropAspectRatio> = listOf(
            FREEFORM,
            ORIGINAL,
            SQUARE,
            FOUR_THREE,
            THREE_FOUR,
            SIXTEEN_NINE,
            NINE_SIXTEEN,
            THREE_TWO,
            TWO_THREE,
            SEVEN_FIVE,
            FIVE_SEVEN
        )
    }

    /**
     * Converts pixel aspect ratio (widthPx / heightPx) into normalized [0..1] crop coordinate space
     * for an image with [sourceImageAspect] = widthPx / heightPx.
     */
    fun normalizedRatioForImage(sourceImageAspect: Float): Float? {
        val raw = ratio ?: return null
        val safeSrcAspect = sourceImageAspect.coerceAtLeast(0.05f)
        val desiredPixelAspect = if (this == ORIGINAL || raw <= 0f) safeSrcAspect else raw
        return (desiredPixelAspect / safeSrcAspect).coerceIn(0.08f, 12.5f)
    }
}

enum class AutoEnhancePreset(val label: String) {
    NONE("Reset"),
    ENHANCE("Enhance"),
    DYNAMIC("Dynamic"),
    AI_ENHANCE("AI Enhance")
}

enum class SkyStylePreset(val label: String) {
    NONE("None"),
    CLEAR_BLUE("Clear Blue"),
    GOLDEN_SUNSET("Golden Sunset"),
    DRAMATIC_DUSK("Dramatic Dusk"),
    PASTEL("Pastel")
}

/**
 * Complete catalog of 21 calibrated LUT ColorMatrix presets matching 99347.jpg.
 */
enum class FilterPreset(val label: String) {
    ORIGINAL("Original"),
    LITE("Lite"),
    PLAYA("Playa"),
    HONEY("Honey"),
    ISLA("Isla"),
    DESERT("Desert"),
    CLAY("Clay"),
    PALMA("Palma"),
    BLUSH("Blush"),
    ALPACA("Alpaca"),
    MODENA("Modena"),
    WEST("West"),
    METRO("Metro"),
    REEL("Reel"),
    BAZAAR("Bazaar"),
    OLLIE("Ollie"),
    ONYX("Onyx"),
    EIFFEL("Eiffel"),
    VOGUE("Vogue"),
    VISTA("Vista"),
    ASTRO("Astro");

    fun colorMatrix20(): FloatArray = when (this) {
        ORIGINAL -> identityMatrix20()
        LITE -> buildMatrix(brightness = 12f, contrast = 1.06f, sat = 0.94f, warm = 4f)
        PLAYA -> buildMatrix(brightness = 8f, contrast = 1.04f, sat = 1.12f, warm = 18f, tint = 4f)
        HONEY -> buildMatrix(brightness = 6f, contrast = 1.08f, sat = 1.16f, warm = 26f)
        ISLA -> buildMatrix(brightness = 4f, contrast = 1.05f, sat = 1.06f, warm = -10f, tint = 10f)
        DESERT -> buildMatrix(brightness = 5f, contrast = 1.12f, sat = 0.92f, warm = 22f)
        CLAY -> buildMatrix(brightness = 2f, contrast = 1.10f, sat = 0.85f, warm = 14f, tint = -6f)
        PALMA -> buildMatrix(brightness = 6f, contrast = 1.07f, sat = 1.18f, warm = 6f, tint = -10f)
        BLUSH -> buildMatrix(brightness = 9f, contrast = 0.98f, sat = 0.96f, warm = 12f, tint = 16f)
        ALPACA -> buildMatrix(brightness = 4f, contrast = 0.95f, sat = 0.72f, warm = 10f)
        MODENA -> buildMatrix(brightness = -4f, contrast = 1.18f, sat = 0.88f, warm = -6f, tint = 6f)
        WEST -> buildMatrix(brightness = 3f, contrast = 1.14f, sat = 1.10f, warm = 16f)
        METRO -> buildMatrix(brightness = -2f, contrast = 1.16f, sat = 0.82f, warm = -14f)
        REEL -> buildMatrix(brightness = 0f, contrast = 1.20f, sat = 0.90f, warm = 8f, tint = -8f)
        BAZAAR -> buildMatrix(brightness = 4f, contrast = 1.12f, sat = 1.25f, warm = 14f)
        OLLIE -> buildMatrix(brightness = 8f, contrast = 0.96f, sat = 0.78f, warm = -8f)
        ONYX -> buildMatrix(brightness = -4f, contrast = 1.28f, sat = 0.0f)
        EIFFEL -> buildMatrix(brightness = 6f, contrast = 1.14f, sat = 0.0f, warm = 6f)
        VOGUE -> buildMatrix(brightness = 2f, contrast = 1.36f, sat = 0.0f)
        VISTA -> buildMatrix(brightness = 5f, contrast = 1.10f, sat = 1.22f, warm = -16f)
        ASTRO -> buildMatrix(brightness = -10f, contrast = 1.30f, sat = 1.15f, warm = -24f, tint = 12f)
    }

    fun blendedMatrix20(intensity: Float): FloatArray {
        val alpha = intensity.coerceIn(0f, 1f)
        val target = colorMatrix20()
        val id = identityMatrix20()
        return FloatArray(20) { i -> id[i] + (target[i] - id[i]) * alpha }
    }

    companion object {
        fun identityMatrix20(): FloatArray = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )

        fun buildMatrix(
            brightness: Float = 0f,
            contrast: Float = 1f,
            sat: Float = 1f,
            warm: Float = 0f,
            tint: Float = 0f
        ): FloatArray {
            val invSat = 1f - sat
            val rw = 0.213f * invSat
            val gw = 0.715f * invSat
            val bw = 0.072f * invSat

            val offset = 128f * (1f - contrast) + brightness
            val m = FloatArray(20)
            m[0] = (rw + sat) * contrast
            m[1] = gw * contrast
            m[2] = bw * contrast
            m[3] = 0f
            m[4] = offset + warm

            m[5] = rw * contrast
            m[6] = (gw + sat) * contrast
            m[7] = bw * contrast
            m[8] = 0f
            m[9] = offset + tint * 0.6f

            m[10] = rw * contrast
            m[11] = gw * contrast
            m[12] = (bw + sat) * contrast
            m[13] = 0f
            m[14] = offset - warm * 0.9f + tint * 0.4f

            m[15] = 0f
            m[16] = 0f
            m[17] = 0f
            m[18] = 1f
            m[19] = 0f
            return m
        }
    }
}

/**
 * Every individual tool across all 6 editor tabs, powering direct selection and Search Tool jump.
 */
enum class EditorToolId(
    val title: String,
    val tab: EditorTab,
    val keywords: String = "",
    val isSliderControl: Boolean = false
) {
    // Auto (3)
    AUTO_ENHANCE("Enhance", EditorTab.AUTO, "auto balanced exposure color"),
    AUTO_DYNAMIC("Dynamic", EditorTab.AUTO, "auto hdr vivid contrast pop"),
    AUTO_AI_ENHANCE("AI Enhance", EditorTab.AUTO, "auto readability crisp smart"),

    // Crop (7)
    CROP_FREE("Crop", EditorTab.CROP, "frame aspect ratio trim"),
    CROP_STRAIGHTEN("Straighten", EditorTab.CROP, "level horizon tilt angle", isSliderControl = true),
    CROP_ROTATE("Rotate", EditorTab.CROP, "turn 90 orientation"),
    CROP_PERSPECTIVE("Perspective", EditorTab.CROP, "keystone 4 corner document skew"),
    CROP_AUTO_FRAME("Auto Frame", EditorTab.CROP, "smart face subject crop"),
    CROP_MIRROR("Mirror", EditorTab.CROP, "flip horizontal"),
    CROP_FLIP_VERTICAL("Flip V", EditorTab.CROP, "flip vertical mirror upside down"),

    // Adjust (15 Core Photo Controls + Extended Tone Controls; 100541.jpg–100543.jpg)
    ADJ_AUTO("Auto", EditorTab.ADJUST, "auto adjust enhance histogram level", isSliderControl = false),
    ADJ_EXPOSURE("Exposure", EditorTab.ADJUST, "exposure ev light stops", isSliderControl = true),
    ADJ_BRIGHTNESS("Brightness", EditorTab.ADJUST, "exposure light", isSliderControl = true),
    ADJ_CONTRAST("Contrast", EditorTab.ADJUST, "punch range", isSliderControl = true),
    ADJ_HIGHLIGHTS("Highlights", EditorTab.ADJUST, "bright sky recovery", isSliderControl = true),
    ADJ_SHADOWS("Shade", EditorTab.ADJUST, "shadows dark recovery lift shade", isSliderControl = true),
    ADJ_SATURATION("Saturation", EditorTab.ADJUST, "vibrance color", isSliderControl = true),
    ADJ_VIBRANCE("Vibrance", EditorTab.ADJUST, "vibrance natural color boost", isSliderControl = true),
    ADJ_WARMTH("Color temp", EditorTab.ADJUST, "warmth temperature kelvin yellow blue color temp", isSliderControl = true),
    ADJ_TONE("Tone", EditorTab.ADJUST, "hdr dynamic range compression", isSliderControl = true),
    ADJ_SHARPNESS("Sharpness", EditorTab.ADJUST, "sharpen crisp detail", isSliderControl = true),
    ADJ_FADING("Fading", EditorTab.ADJUST, "fade matte vintage lift blacks", isSliderControl = true),
    ADJ_VIGNETTE("Vignette", EditorTab.ADJUST, "edge darken spotlight", isSliderControl = true),
    ADJ_ENHANCE("Enhance", EditorTab.ADJUST, "enhance clarity local contrast punch", isSliderControl = true),
    ADJ_DEHAZE("Dehaze", EditorTab.ADJUST, "dehaze haze fog clarity atmosphere", isSliderControl = true),
    ADJ_PORTRAIT_LIGHT("Portrait Light", EditorTab.ADJUST, "face relight illumination", isSliderControl = true),
    ADJ_WHITE_POINT("White point", EditorTab.ADJUST, "whites bright", isSliderControl = true),
    ADJ_BLACK_POINT("Black point", EditorTab.ADJUST, "blacks crush", isSliderControl = true),
    ADJ_TINT("Tint", EditorTab.ADJUST, "green magenta white balance", isSliderControl = true),
    ADJ_SKIN_TONE("Skin tone", EditorTab.ADJUST, "portrait natural face color", isSliderControl = true),
    ADJ_BLUE_TONE("Blue tone", EditorTab.ADJUST, "sky ocean blue cyan", isSliderControl = true),
    ADJ_SKY_STYLES("Sky styles", EditorTab.ADJUST, "sunset dusk clear pastel sky", isSliderControl = true),
    ADJ_LIGHT_LEAKS("Light leaks", EditorTab.ADJUST, "film flare anamorphic", isSliderControl = true),
    ADJ_GRAIN("Grain", EditorTab.ADJUST, "film texture noise", isSliderControl = true),
    ADJ_HALATION("Halation", EditorTab.ADJUST, "red glow bloom film", isSliderControl = true),
    ADJ_NOISE("Noise", EditorTab.ADJUST, "denoise smooth clean", isSliderControl = true),

    // Actions (9)
    ACT_MAGIC_ERASER("Magic Eraser", EditorTab.ACTIONS, "remove object watermark text inpaint"),
    ACT_WATERMARK_REMOVER("Watermark Remover", EditorTab.ACTIONS, "gemini meta ai chatgpt claude remove watermark brush clean"),
    ACT_UNBLUR("Unblur", EditorTab.ACTIONS, "deblur focus text sharpness", isSliderControl = true),
    ACT_TOUCH_UP("Touch Up", EditorTab.ACTIONS, "blemish smooth brush"),
    ACT_MOVE("Move", EditorTab.ACTIONS, "lift reposition subject"),
    ACT_PORTRAIT_BLUR("Portrait blur", EditorTab.ACTIONS, "bokeh background depth selfie", isSliderControl = true),
    ACT_POP("Pop", EditorTab.ACTIONS, "clarity micro contrast punch", isSliderControl = true),
    ACT_SHARPEN("Sharpen", EditorTab.ACTIONS, "edge crisp detail", isSliderControl = true),
    ACT_DENOISE("Denoise", EditorTab.ACTIONS, "clean smooth grain removal", isSliderControl = true),

    // Markup (5)
    MK_PEN("Pen", EditorTab.MARKUP, "draw annotate freehand"),
    MK_HIGHLIGHTER("Highlighter", EditorTab.MARKUP, "marker transparent highlight"),
    MK_REDACT("Redact", EditorTab.MARKUP, "hide privacy black mosaic pixelate censor"),
    MK_ERASER("Eraser", EditorTab.MARKUP, "erase remove markup stroke brush"),
    MK_TEXT("Text", EditorTab.MARKUP, "caption label note"),

    // Beauty, Bokeh, Light Effects, Mosaic & Doodle/Mark
    BEAUTY_RETOUCH("Beauty", EditorTab.BEAUTY, "face smooth skin acne eyes slim nose chin forehead mouth"),
    BOKEH_LENS("Bokeh", EditorTab.BOKEH, "blur background circle oval linear star heart flare depth"),
    LIGHT_EFFECTS_BROWSE("Light effects", EditorTab.LIGHT_EFFECTS, "blinds window leak sparkle neon stars sunny blue glow"),
    MOSAIC_BRUSH("Mosaic", EditorTab.MOSAIC, "privacy blur pixelate frosted censor brush eraser pattern"),
    DOODLE_DRAW("Doodle", EditorTab.DOODLE, "doodle brush pen eraser sparkle neon hearts clouds text path"),
    MARK_SHAPES("Mark", EditorTab.DOODLE, "mark shape line arrow square rounded circle triangle star"),

    // Filters Group Shortcut
    FILTERS_BROWSE("Filters & LUTs", EditorTab.FILTERS, "lite playa honey isla desert onyx vogue vista astro");

    companion object {
        fun searchTools(query: String): List<SearchableToolEntry> {
            val toolEntries = entries.map {
                SearchableToolEntry(
                    toolId = it,
                    title = it.title,
                    tab = it.tab,
                    subtitle = it.tab.label,
                    keywords = it.keywords,
                    filterPreset = null
                )
            }
            val filterEntries = FilterPreset.entries.filter { it != FilterPreset.ORIGINAL }.map { preset ->
                SearchableToolEntry(
                    toolId = FILTERS_BROWSE,
                    title = preset.label,
                    tab = EditorTab.FILTERS,
                    subtitle = "Filter preset",
                    keywords = "filter lut ${preset.label.lowercase()}",
                    filterPreset = preset
                )
            }
            val all = toolEntries + filterEntries
            val clean = query.trim().lowercase()
            if (clean.isEmpty()) return all
            return all
                .filter { entry ->
                    entry.title.lowercase().contains(clean) ||
                        entry.subtitle.lowercase().contains(clean) ||
                        entry.keywords.lowercase().contains(clean)
                }
                .sortedByDescending { entry ->
                    when {
                        entry.title.lowercase().startsWith(clean) -> 3
                        entry.title.lowercase().contains(clean) -> 2
                        else -> 1
                    }
                }
        }
    }
}

data class SearchableToolEntry(
    val toolId: EditorToolId,
    val title: String,
    val tab: EditorTab,
    val subtitle: String,
    val keywords: String,
    val filterPreset: FilterPreset? = null
)

data class NormalizedPoint(val x: Float, val y: Float)

enum class CropHandle {
    NONE, TL, TR, BR, BL, TOP, RIGHT, BOTTOM, LEFT, MOVE
}

data class CropRectNorm(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFull: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f

    val width: Float get() = (right - left).coerceIn(0.05f, 1f)
    val height: Float get() = (bottom - top).coerceIn(0.05f, 1f)

    fun clamped(): CropRectNorm {
        val l = left.coerceIn(0f, 0.90f)
        val t = top.coerceIn(0f, 0.90f)
        val r = right.coerceIn((l + 0.08f).coerceAtMost(1f), 1f)
        val b = bottom.coerceIn((t + 0.08f).coerceAtMost(1f), 1f)
        return CropRectNorm(l, t, r, b)
    }

    fun constrainedToRatio(targetAspect: Float?): CropRectNorm {
        val c = clamped()
        if (targetAspect == null || targetAspect <= 0f) return c
        val cx = (c.left + c.right) * 0.5f
        val cy = (c.top + c.bottom) * 0.5f
        val curW = c.width
        val curH = c.height
        val newW: Float
        val newH: Float
        if (curW / curH > targetAspect) {
            newH = curH
            newW = (curH * targetAspect).coerceAtMost(1f)
        } else {
            newW = curW
            newH = (curW / targetAspect).coerceAtMost(1f)
        }
        val halfW = newW * 0.5f
        val halfH = newH * 0.5f
        var l = cx - halfW
        var r = cx + halfW
        var t = cy - halfH
        var b = cy + halfH
        if (l < 0f) { r -= l; l = 0f }
        if (r > 1f) { l -= (r - 1f); r = 1f }
        if (t < 0f) { b -= t; t = 0f }
        if (b > 1f) { t -= (b - 1f); b = 1f }
        return CropRectNorm(l.coerceIn(0f, 0.92f), t.coerceIn(0f, 0.92f), r.coerceIn(0.08f, 1f), b.coerceIn(0.08f, 1f))
    }

    companion object {
        private const val MIN_SPAN = 0.08f

        fun detectHandle(
            crop: CropRectNorm,
            nx: Float,
            ny: Float,
            hitRadius: Float = 0.075f
        ): CropHandle {
            val r2 = hitRadius * hitRadius
            val corners = listOf(
                CropHandle.TL to (crop.left to crop.top),
                CropHandle.TR to (crop.right to crop.top),
                CropHandle.BR to (crop.right to crop.bottom),
                CropHandle.BL to (crop.left to crop.bottom)
            )
            var bestHandle = CropHandle.NONE
            var bestDist2 = Float.MAX_VALUE
            for ((handle, pt) in corners) {
                val dx = pt.first - nx
                val dy = pt.second - ny
                val d2 = dx * dx + dy * dy
                if (d2 <= r2 && d2 < bestDist2) {
                    bestDist2 = d2
                    bestHandle = handle
                }
            }
            if (bestHandle != CropHandle.NONE) return bestHandle

            val midX = (crop.left + crop.right) * 0.5f
            val midY = (crop.top + crop.bottom) * 0.5f
            val edges = listOf(
                CropHandle.TOP to (midX to crop.top),
                CropHandle.RIGHT to (crop.right to midY),
                CropHandle.BOTTOM to (midX to crop.bottom),
                CropHandle.LEFT to (crop.left to midY)
            )
            for ((handle, pt) in edges) {
                val dx = pt.first - nx
                val dy = pt.second - ny
                val d2 = dx * dx + dy * dy
                val edgeBandHit = when (handle) {
                    CropHandle.TOP, CropHandle.BOTTOM -> kotlin.math.abs(dy) <= hitRadius * 0.85f && nx in (crop.left..crop.right)
                    CropHandle.LEFT, CropHandle.RIGHT -> kotlin.math.abs(dx) <= hitRadius * 0.85f && ny in (crop.top..crop.bottom)
                    else -> false
                }
                if ((d2 <= r2 || edgeBandHit) && d2 < bestDist2) {
                    bestDist2 = d2
                    bestHandle = handle
                }
            }
            if (bestHandle != CropHandle.NONE) return bestHandle

            if (nx in crop.left..crop.right && ny in crop.top..crop.bottom) {
                return CropHandle.MOVE
            }

            // Fallback to nearest corner outside the crop box
            return corners.minByOrNull { (_, pt) ->
                val dx = pt.first - nx
                val dy = pt.second - ny
                dx * dx + dy * dy
            }?.first ?: CropHandle.BR
        }

        fun applyDrag(
            crop: CropRectNorm,
            handle: CropHandle,
            dx: Float,
            dy: Float,
            targetAspect: Float?
        ): CropRectNorm {
            if (handle == CropHandle.NONE) return crop
            if (handle == CropHandle.MOVE) {
                val clampedDx = dx.coerceIn(-crop.left, 1f - crop.right)
                val clampedDy = dy.coerceIn(-crop.top, 1f - crop.bottom)
                return CropRectNorm(
                    left = crop.left + clampedDx,
                    top = crop.top + clampedDy,
                    right = crop.right + clampedDx,
                    bottom = crop.bottom + clampedDy
                )
            }

            val nextRaw = when (handle) {
                CropHandle.TL -> crop.copy(
                    left = (crop.left + dx).coerceIn(0f, crop.right - MIN_SPAN),
                    top = (crop.top + dy).coerceIn(0f, crop.bottom - MIN_SPAN)
                )
                CropHandle.TR -> crop.copy(
                    right = (crop.right + dx).coerceIn(crop.left + MIN_SPAN, 1f),
                    top = (crop.top + dy).coerceIn(0f, crop.bottom - MIN_SPAN)
                )
                CropHandle.BR -> crop.copy(
                    right = (crop.right + dx).coerceIn(crop.left + MIN_SPAN, 1f),
                    bottom = (crop.bottom + dy).coerceIn(crop.top + MIN_SPAN, 1f)
                )
                CropHandle.BL -> crop.copy(
                    left = (crop.left + dx).coerceIn(0f, crop.right - MIN_SPAN),
                    bottom = (crop.bottom + dy).coerceIn(crop.top + MIN_SPAN, 1f)
                )
                CropHandle.TOP -> crop.copy(
                    top = (crop.top + dy).coerceIn(0f, crop.bottom - MIN_SPAN)
                )
                CropHandle.BOTTOM -> crop.copy(
                    bottom = (crop.bottom + dy).coerceIn(crop.top + MIN_SPAN, 1f)
                )
                CropHandle.LEFT -> crop.copy(
                    left = (crop.left + dx).coerceIn(0f, crop.right - MIN_SPAN)
                )
                CropHandle.RIGHT -> crop.copy(
                    right = (crop.right + dx).coerceIn(crop.left + MIN_SPAN, 1f)
                )
                else -> crop
            }
            return if (targetAspect != null && targetAspect > 0f) {
                nextRaw.constrainedToRatio(targetAspect)
            } else {
                nextRaw.clamped()
            }
        }
    }
}

/**
 * Normalized 4-corner keystone quad in 0f..1f image coordinates.
 */
data class PerspectiveQuad(
    val tl: NormalizedPoint = NormalizedPoint(0f, 0f),
    val tr: NormalizedPoint = NormalizedPoint(1f, 0f),
    val br: NormalizedPoint = NormalizedPoint(1f, 1f),
    val bl: NormalizedPoint = NormalizedPoint(0f, 1f)
) {
    val isIdentity: Boolean
        get() = kotlin.math.abs(tl.x) < 0.004f && kotlin.math.abs(tl.y) < 0.004f &&
            kotlin.math.abs(tr.x - 1f) < 0.004f && kotlin.math.abs(tr.y) < 0.004f &&
            kotlin.math.abs(br.x - 1f) < 0.004f && kotlin.math.abs(br.y - 1f) < 0.004f &&
            kotlin.math.abs(bl.x) < 0.004f && kotlin.math.abs(bl.y - 1f) < 0.004f
}

enum class StrokeMode {
    PEN,
    HIGHLIGHTER,
    REDACT_BLACK,
    REDACT_PIXELATE,
    MAGIC_ERASE_MASK,
    TOUCH_UP_MASK
}

data class EditorStroke(
    val id: Long,
    val mode: StrokeMode,
    val colorArgb: Int,
    val strokeWidthNorm: Float,
    val points: List<NormalizedPoint>
) {
    companion object {
        /**
         * Returns only the strokes whose polylines stay farther than `hitRadius + strokeWidth/2`
         * from every sampled point in [eraserPath].
         */
        fun eraseStrokesNear(
            strokes: List<EditorStroke>,
            eraserPath: List<NormalizedPoint>,
            hitRadiusNorm: Float
        ): List<EditorStroke> {
            if (strokes.isEmpty() || eraserPath.isEmpty()) return strokes
            return strokes.filterNot { stroke ->
                val threshold = hitRadiusNorm + stroke.strokeWidthNorm * 0.5f
                val thresh2 = threshold * threshold
                stroke.points.any { sp ->
                    eraserPath.any { ep ->
                        val dx = sp.x - ep.x
                        val dy = sp.y - ep.y
                        dx * dx + dy * dy <= thresh2
                    }
                }
            }
        }
    }
}

enum class TextBubbleStyle(val label: String) {
    PLAIN("Plain"),
    ROUNDED_SPEECH("Speech"),
    TAG_CALLOUT("Tag"),
    THOUGHT_CLOUD("Cloud"),
    COMIC_BURST("Burst"),
    OVAL_BUBBLE("Oval"),
    DASHED_BUBBLE("Dashed")
}

enum class PhotoTextFont(
    val label: String,
    val androidFamily: String,
    val weightValue: Int,
    val isItalic: Boolean = false,
    val letterSpacingSp: Float = 0f
) {
    SANS("Sans", "sans-serif", 600),
    SERIF("Serif", "serif", 500),
    HANDWRITTEN("Handwritten", "cursive", 500),
    SCRIPT("Script", "serif-monospace", 600, isItalic = true),
    BOLD_DISPLAY("Bold", "sans-serif-black", 900, letterSpacingSp = 0.6f),
    MONOSPACE("Mono", "monospace", 500),
    ROUNDED("Rounded", "sans-serif-medium", 700),
    CONDENSED("Condensed", "sans-serif-condensed", 700),
    PLAYFUL("Playful", "casual", 700)
}

data class EditorTextAnnotation(
    val id: Long,
    val text: String,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.5f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val fontScale: Float = 1f,
    val rotationDeg: Float = 0f,
    val hasBackdrop: Boolean = true,
    val bubbleStyle: TextBubbleStyle = TextBubbleStyle.ROUNDED_SPEECH,
    val fontStyle: PhotoTextFont = PhotoTextFont.SANS
)

data class MovePatchOp(
    val sourceRect: CropRectNorm,
    val targetCenterX: Float,
    val targetCenterY: Float,
    val scale: Float = 1f
)

/**
 * Immutable non-destructive edit stack state supporting instant Undo/Redo and full-res export.
 */
data class EditorState(
    // Geometry & Framing
    val cropRect: CropRectNorm = CropRectNorm(),
    val aspectRatio: CropAspectRatio = CropAspectRatio.FREEFORM,
    val straightenDeg: Float = 0f,
    val rotationQuarterTurns: Int = 0,
    val mirrorHorizontal: Boolean = false,
    val mirrorVertical: Boolean = false,
    val verticalTilt: Float = 0f,
    val horizontalSkew: Float = 0f,
    val perspectiveQuad: PerspectiveQuad = PerspectiveQuad(),

    // Auto preset
    val autoPreset: AutoEnhancePreset = AutoEnhancePreset.NONE,

    // Adjust (15 core controls + extended film/selective sliders; -100..100 for bipolar sliders)
    val adjustAutoEnabled: Boolean = false,
    val exposure: Float = 0f,
    val portraitLight: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val tone: Float = 0f,
    val whitePoint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val blackPoint: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val skinTone: Float = 0f,
    val blueTone: Float = 0f,
    val sharpness: Float = 0f,
    val fading: Float = 0f,
    val vignette: Float = 0f,
    val enhanceAmount: Float = 0f,
    val dehazeAmount: Float = 0f,
    val skyStyle: SkyStylePreset = SkyStylePreset.NONE,
    val skyStyleStrength: Float = 0f,
    val lightLeaks: Float = 0f,
    val grain: Float = 0f,
    val halation: Float = 0f,
    val noiseReduction: Float = 0f,

    // Actions (8 tools)
    val magicEraseStrokes: List<EditorStroke> = emptyList(),
    val unblurAmount: Float = 0f,
    val touchUpStrokes: List<EditorStroke> = emptyList(),
    val moveOps: List<MovePatchOp> = emptyList(),
    val portraitBlurAmount: Float = 0f,
    val popAmount: Float = 0f,
    val sharpenAmount: Float = 0f,
    val denoiseAmount: Float = 0f,

    // Markup, Doodle Freehand & Geometric Marks
    val markupStrokes: List<EditorStroke> = emptyList(),
    val textAnnotations: List<EditorTextAnnotation> = emptyList(),
    val doodleStrokes: List<DoodleStroke> = emptyList(),
    val markShapes: List<MarkShapeAnnotation> = emptyList(),

    // Beauty (19 facial retouching controls) & Interactive Bokeh Lens Blur
    val beautyParams: BeautyParams = BeautyParams(),
    val bokehParams: BokehParams = BokehParams(),

    // Light Effects (12 overlays) & Privacy/Pattern Mosaic Brush
    val lightEffectPreset: LightEffectPreset = LightEffectPreset.NONE,
    val lightEffectIntensity: Float = 80f,
    val mosaicStrokes: List<MosaicStroke> = emptyList(),

    // Filters (21 presets)
    val filterPreset: FilterPreset = FilterPreset.ORIGINAL,
    val filterIntensity: Float = 1f
) {
    val isModified: Boolean
        get() = this != EditorState()

    val rotationAngle: Float
        get() = ((rotationQuarterTurns % 4 + 4) % 4) * 90f + straightenDeg

    fun sliderValue(tool: EditorToolId): Float = when (tool) {
        EditorToolId.CROP_STRAIGHTEN -> straightenDeg
        EditorToolId.ADJ_EXPOSURE -> exposure
        EditorToolId.ADJ_PORTRAIT_LIGHT -> portraitLight
        EditorToolId.ADJ_BRIGHTNESS -> brightness
        EditorToolId.ADJ_CONTRAST -> contrast
        EditorToolId.ADJ_TONE -> tone
        EditorToolId.ADJ_WHITE_POINT -> whitePoint
        EditorToolId.ADJ_HIGHLIGHTS -> highlights
        EditorToolId.ADJ_SHADOWS -> shadows
        EditorToolId.ADJ_BLACK_POINT -> blackPoint
        EditorToolId.ADJ_SATURATION -> saturation
        EditorToolId.ADJ_VIBRANCE -> vibrance
        EditorToolId.ADJ_WARMTH -> warmth
        EditorToolId.ADJ_TINT -> tint
        EditorToolId.ADJ_SKIN_TONE -> skinTone
        EditorToolId.ADJ_BLUE_TONE -> blueTone
        EditorToolId.ADJ_SHARPNESS -> sharpness
        EditorToolId.ADJ_FADING -> fading
        EditorToolId.ADJ_VIGNETTE -> vignette
        EditorToolId.ADJ_ENHANCE -> enhanceAmount
        EditorToolId.ADJ_DEHAZE -> dehazeAmount
        EditorToolId.ADJ_SKY_STYLES -> skyStyleStrength
        EditorToolId.ADJ_LIGHT_LEAKS -> lightLeaks
        EditorToolId.ADJ_GRAIN -> grain
        EditorToolId.ADJ_HALATION -> halation
        EditorToolId.ADJ_NOISE -> noiseReduction
        EditorToolId.ACT_UNBLUR -> unblurAmount
        EditorToolId.ACT_PORTRAIT_BLUR -> portraitBlurAmount
        EditorToolId.ACT_POP -> popAmount
        EditorToolId.ACT_SHARPEN -> sharpenAmount
        EditorToolId.ACT_DENOISE -> denoiseAmount
        else -> 0f
    }

    fun sliderRange(tool: EditorToolId): ClosedFloatingPointRange<Float> = when (tool) {
        EditorToolId.CROP_STRAIGHTEN -> -45f..45f
        EditorToolId.ADJ_PORTRAIT_LIGHT,
        EditorToolId.ADJ_SKY_STYLES,
        EditorToolId.ADJ_LIGHT_LEAKS,
        EditorToolId.ADJ_GRAIN,
        EditorToolId.ADJ_HALATION,
        EditorToolId.ADJ_NOISE,
        EditorToolId.ACT_UNBLUR,
        EditorToolId.ACT_PORTRAIT_BLUR,
        EditorToolId.ACT_POP,
        EditorToolId.ACT_SHARPEN,
        EditorToolId.ACT_DENOISE -> 0f..100f
        else -> -100f..100f
    }

    fun withSliderValue(tool: EditorToolId, value: Float): EditorState {
        val range = sliderRange(tool)
        val v = value.coerceIn(range.start, range.endInclusive)
        return when (tool) {
            EditorToolId.CROP_STRAIGHTEN -> copy(straightenDeg = v)
            EditorToolId.ADJ_EXPOSURE -> copy(exposure = v)
            EditorToolId.ADJ_PORTRAIT_LIGHT -> copy(portraitLight = v)
            EditorToolId.ADJ_BRIGHTNESS -> copy(brightness = v)
            EditorToolId.ADJ_CONTRAST -> copy(contrast = v)
            EditorToolId.ADJ_TONE -> copy(tone = v)
            EditorToolId.ADJ_WHITE_POINT -> copy(whitePoint = v)
            EditorToolId.ADJ_HIGHLIGHTS -> copy(highlights = v)
            EditorToolId.ADJ_SHADOWS -> copy(shadows = v)
            EditorToolId.ADJ_BLACK_POINT -> copy(blackPoint = v)
            EditorToolId.ADJ_SATURATION -> copy(saturation = v)
            EditorToolId.ADJ_VIBRANCE -> copy(vibrance = v)
            EditorToolId.ADJ_WARMTH -> copy(warmth = v)
            EditorToolId.ADJ_TINT -> copy(tint = v)
            EditorToolId.ADJ_SKIN_TONE -> copy(skinTone = v)
            EditorToolId.ADJ_BLUE_TONE -> copy(blueTone = v)
            EditorToolId.ADJ_SHARPNESS -> copy(sharpness = v)
            EditorToolId.ADJ_FADING -> copy(fading = v)
            EditorToolId.ADJ_VIGNETTE -> copy(vignette = v)
            EditorToolId.ADJ_ENHANCE -> copy(enhanceAmount = v)
            EditorToolId.ADJ_DEHAZE -> copy(dehazeAmount = v)
            EditorToolId.ADJ_SKY_STYLES -> copy(
                skyStyle = if (skyStyle == SkyStylePreset.NONE && v > 0f) SkyStylePreset.CLEAR_BLUE else skyStyle,
                skyStyleStrength = v
            )
            EditorToolId.ADJ_LIGHT_LEAKS -> copy(lightLeaks = v)
            EditorToolId.ADJ_GRAIN -> copy(grain = v)
            EditorToolId.ADJ_HALATION -> copy(halation = v)
            EditorToolId.ADJ_NOISE -> copy(noiseReduction = v)
            EditorToolId.ACT_UNBLUR -> copy(unblurAmount = v)
            EditorToolId.ACT_PORTRAIT_BLUR -> copy(portraitBlurAmount = v)
            EditorToolId.ACT_POP -> copy(popAmount = v)
            EditorToolId.ACT_SHARPEN -> copy(sharpenAmount = v)
            EditorToolId.ACT_DENOISE -> copy(denoiseAmount = v)
            else -> this
        }
    }

    /**
     * 1-tap calibrated Auto Adjust balancing Exposure, Contrast, Highlights, Shade, Vibrance & Enhance (`100541.jpg`).
     */
    fun toggleAdjustAuto(): EditorState = if (adjustAutoEnabled) {
        copy(
            adjustAutoEnabled = false,
            exposure = 0f,
            contrast = 0f,
            highlights = 0f,
            shadows = 0f,
            vibrance = 0f,
            enhanceAmount = 0f
        )
    } else {
        copy(
            adjustAutoEnabled = true,
            exposure = 8f,
            contrast = 14f,
            highlights = -12f,
            shadows = 16f,
            vibrance = 18f,
            enhanceAmount = 22f
        )
    }

    fun withAutoPreset(preset: AutoEnhancePreset): EditorState = when (preset) {
        AutoEnhancePreset.NONE -> copy(
            autoPreset = AutoEnhancePreset.NONE,
            brightness = 0f,
            contrast = 0f,
            tone = 0f,
            highlights = 0f,
            shadows = 0f,
            saturation = 0f,
            popAmount = 0f,
            sharpenAmount = 0f
        )
        AutoEnhancePreset.ENHANCE -> copy(
            autoPreset = preset,
            brightness = 10f,
            contrast = 14f,
            tone = 12f,
            highlights = -12f,
            shadows = 18f,
            saturation = 10f
        )
        AutoEnhancePreset.DYNAMIC -> copy(
            autoPreset = preset,
            brightness = 6f,
            contrast = 26f,
            tone = 24f,
            highlights = -20f,
            shadows = 28f,
            saturation = 22f,
            popAmount = 32f
        )
        AutoEnhancePreset.AI_ENHANCE -> copy(
            autoPreset = preset,
            brightness = 12f,
            contrast = 20f,
            tone = 18f,
            highlights = -14f,
            shadows = 22f,
            saturation = 12f,
            popAmount = 24f,
            sharpenAmount = 22f,
            denoiseAmount = 16f
        )
    }
}

data class AskInterpretationResult(
    val updatedState: EditorState,
    val targetTab: EditorTab,
    val targetTool: EditorToolId?,
    val statusMessage: String
)

/**
 * Deterministic natural-language command mapper powering the left bottom "Ask" AI Edit Assistant.
 */
object AskCommandInterpreter {
    val quickPrompts = listOf(
        "Auto enhance",
        "Warm sunset",
        "Blur background",
        "B&W Noir",
        "Crop 1:1",
        "Sharpen text"
    )

    fun interpret(command: String, current: EditorState): AskInterpretationResult {
        val q = command.trim().lowercase()
        return when {
            q.contains("1:1") || q.contains("square") || (q.contains("crop") && !q.contains("document")) -> {
                val squareCrop = current.cropRect.constrainedToRatio(CropAspectRatio.SQUARE.ratio)
                AskInterpretationResult(
                    updatedState = current.copy(aspectRatio = CropAspectRatio.SQUARE, cropRect = squareCrop),
                    targetTab = EditorTab.CROP,
                    targetTool = EditorToolId.CROP_FREE,
                    statusMessage = "Snapped crop frame to 1:1 Square aspect ratio."
                )
            }
            q.contains("sunset") || (q.contains("warm") && !q.contains("brighter")) -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        filterPreset = FilterPreset.HONEY,
                        filterIntensity = 0.85f,
                        warmth = (current.warmth + 26f).coerceIn(-100f, 100f),
                        skyStyle = SkyStylePreset.GOLDEN_SUNSET,
                        skyStyleStrength = 52f
                    ),
                    targetTab = EditorTab.ADJUST,
                    targetTool = EditorToolId.ADJ_WARMTH,
                    statusMessage = "Applied Warm Sunset tone with Honey LUT & golden sky gradient."
                )
            }
            q.contains("brighter") && q.contains("warm") -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        brightness = (current.brightness + 22f).coerceIn(-100f, 100f),
                        warmth = (current.warmth + 20f).coerceIn(-100f, 100f),
                        shadows = (current.shadows + 18f).coerceIn(-100f, 100f)
                    ),
                    targetTab = EditorTab.ADJUST,
                    targetTool = EditorToolId.ADJ_WARMTH,
                    statusMessage = "Boosted brightness (+22) and warmth (+20)."
                )
            }
            q.contains("redact") || q.contains("privacy") || q.contains("hide") || q.contains("number") || q.contains("censor") -> {
                AskInterpretationResult(
                    updatedState = current,
                    targetTab = EditorTab.MARKUP,
                    targetTool = EditorToolId.MK_REDACT,
                    statusMessage = "Redact tool ready — swipe over sensitive text to obscure it."
                )
            }
            q.contains("eraser") || q.contains("erase") || q.contains("remove") || q.contains("watermark") || q.contains("clean object") -> {
                AskInterpretationResult(
                    updatedState = current,
                    targetTab = EditorTab.ACTIONS,
                    targetTool = EditorToolId.ACT_MAGIC_ERASER,
                    statusMessage = "Magic Eraser ready — brush over unwanted objects to remove them."
                )
            }
            q.contains("blur background") || q.contains("portrait") || q.contains("bokeh") -> {
                AskInterpretationResult(
                    updatedState = current.copy(portraitBlurAmount = 65f, portraitLight = 28f),
                    targetTab = EditorTab.ACTIONS,
                    targetTool = EditorToolId.ACT_PORTRAIT_BLUR,
                    statusMessage = "Applied natural portrait bokeh (65%) & subtle portrait light."
                )
            }
            q.contains("document") || q.contains("whiteboard") || q.contains("perspective") || q.contains("straighten") -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        contrast = (current.contrast + 22f).coerceIn(-100f, 100f),
                        whitePoint = (current.whitePoint + 18f).coerceIn(-100f, 100f),
                        sharpenAmount = (current.sharpenAmount + 28f).coerceIn(0f, 100f)
                    ),
                    targetTab = EditorTab.CROP,
                    targetTool = EditorToolId.CROP_PERSPECTIVE,
                    statusMessage = "Boosted page contrast & opened 4-corner Perspective flatten handles."
                )
            }
            q.contains("readability") || q.contains("text") || q.contains("unblur") || q.contains("sharp") -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        unblurAmount = 55f,
                        contrast = 26f,
                        whitePoint = 18f,
                        popAmount = 25f
                    ),
                    targetTab = EditorTab.ACTIONS,
                    targetTool = EditorToolId.ACT_UNBLUR,
                    statusMessage = "Applied Unblur & crisp contrast for maximum text readability."
                )
            }
            q.contains("low light") || q.contains("dark") || q.contains("night") || q.contains("bright") -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        brightness = 28f,
                        shadows = 45f,
                        tone = 22f,
                        denoiseAmount = 32f
                    ),
                    targetTab = EditorTab.ADJUST,
                    targetTool = EditorToolId.ADJ_SHADOWS,
                    statusMessage = "Lifted shadows, raised exposure & smoothed low-light noise."
                )
            }
            q.contains("b&w") || q.contains("black and white") || q.contains("mono") || q.contains("noir") -> {
                AskInterpretationResult(
                    updatedState = current.copy(filterPreset = FilterPreset.ONYX, filterIntensity = 1f, saturation = -100f),
                    targetTab = EditorTab.FILTERS,
                    targetTool = EditorToolId.FILTERS_BROWSE,
                    statusMessage = "Applied crisp monochrome Onyx contrast filter."
                )
            }
            q.contains("film") || q.contains("grain") || q.contains("vintage") -> {
                AskInterpretationResult(
                    updatedState = current.copy(
                        filterPreset = FilterPreset.HONEY,
                        warmth = 22f,
                        grain = 34f,
                        halation = 24f,
                        vignette = 18f
                    ),
                    targetTab = EditorTab.ADJUST,
                    targetTool = EditorToolId.ADJ_GRAIN,
                    statusMessage = "Applied Honey LUT with subtle film grain & warm halation."
                )
            }
            else -> {
                AskInterpretationResult(
                    updatedState = current.withAutoPreset(AutoEnhancePreset.AI_ENHANCE),
                    targetTab = EditorTab.AUTO,
                    targetTool = EditorToolId.AUTO_AI_ENHANCE,
                    statusMessage = "Applied balanced AI Enhance across exposure, tone, and clarity."
                )
            }
        }
    }
}
