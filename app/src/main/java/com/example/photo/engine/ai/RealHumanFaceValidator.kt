package com.example.photo.engine.ai

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OcrBoxMetrics(
    val overlapAreaRatio: Float = 0f,
    val overlappingWordCount: Int = 0
)

data class VisualRealismMetrics(
    val flatPixelRatio: Float,
    val neonPixelRatio: Float,
    val skinToneRatio: Float,
    val avgChroma: Float,
    val isRealHuman: Boolean,
    val rejectionReason: String? = null
)

data class SemanticHumanCheckResult(
    val isRealHuman: Boolean,
    val realHumanSimilarity: Float,
    val maxNonHumanSimilarity: Float,
    val dominantNonHumanIndex: Int,
    val marginUsed: Float
)

data class CheekTextureMetrics(
    val uniqueToneRatio: Float,
    val sobelEdgeSharpness: Float,
    val laplacianVariance: Float,
    val isNaturalHumanSkin: Boolean,
    val rejectionReason: String? = null
)

data class YcbcrChromaMetrics(
    val skinPixelRatio: Float,
    val meanHsvSaturation: Float,
    val isNaturalMelaninChroma: Boolean,
    val rejectionReason: String? = null
)

data class FiveLayerFaceDecision(
    val isRealHuman: Boolean,
    val failedLayer: Int? = null,
    val rejectionReason: String? = null,
    val suggestedVisualTopic: String? = null
)

/**
 * Four-Layer Real Human Face Filter rejecting text-only screenshots, UI banners,
 * Pokémon, anime, 2D illustrations, and posters before any identity embedding runs,
 * plus luminance-channel CLAHE lighting normalization on `112x112` aligned crops.
 */
object RealHumanFaceValidator {

    const val MIN_FACE_BOX_PX = 64f
    const val MIN_STRICT_ASPECT_RATIO = 0.68f
    const val MAX_STRICT_ASPECT_RATIO = 1.35f
    const val MAX_YAW_DEG = 42f
    const val MAX_ROLL_DEG = 35f

    const val MAX_OCR_OVERLAP_RATIO = 0.15f
    const val MAX_OCR_OVERLAPPING_WORDS = 2

    const val MAX_CARTOON_FLAT_PIXEL_RATIO = 0.58f
    const val MAX_NEON_SATURATION_RATIO = 0.25f
    const val MIN_NEON_HSV_SAT = 0.82f
    const val MIN_HUMAN_SKIN_PIXEL_RATIO = 0.22f

    // 5-Layer Anti-2D / Anti-3D / Anti-Statue Real-Human Face Gate constants
    const val DEFAULT_SEMANTIC_HUMAN_MARGIN = 0.02f
    const val STRICT_NO_EXIF_SEMANTIC_HUMAN_MARGIN = 0.045f
    const val MAX_EYE_TO_FACE_OVAL_AREA_RATIO = 0.115f
    const val STRICT_NO_EXIF_EYE_RATIO = 0.105f
    const val MIN_CGI_CHEEK_LAPLACIAN_VAR = 6.5f
    const val STRICT_NO_EXIF_CHEEK_LAPLACIAN_VAR = 8.5f
    const val MIN_UNIQUE_CHEEK_TONE_RATIO = 0.08f
    const val MAX_FLAT_CEL_SHADING_TONE_THRESHOLD = 0.11f
    const val MIN_CEL_SOBEL_EDGE_RATIO = 0.14f
    const val MIN_YCBCR_MELANIN_SKIN_RATIO = 0.62f
    const val MIN_MEAN_HSV_SATURATION = 0.12f

    const val HUMAN_PHOTO_PROMPT = "real photograph of a living human person"
    const val NON_HUMAN_ILLUSTRATION_PROMPT = "statue sculpture pencil sketch drawing anime cartoon"
    val NON_HUMAN_ANCHOR_PROMPTS = listOf(
        "2d anime manga cel shaded cartoon character face",
        "3d pixar disney cgi animated character render portrait",
        "3d video game character digital render face",
        "stone marble bronze statue sculpture bust",
        "pencil charcoal hand drawn sketch illustration portrait"
    )

    private val WHITESPACE_REGEX = Regex("\\s+")

    fun countOcrWords(rawText: String?): Int {
        if (rawText.isNullOrBlank()) return 0
        return rawText.trim().split(WHITESPACE_REGEX).count { token ->
            token.any { ch -> ch.isLetterOrDigit() }
        }
    }

    /**
     * Gate 1 & Gate 2:
     * - Rejects bounding boxes < 64x64 px or outside aspect ratio `0.68..1.35`.
     * - Rejects when overlapping OCR text covers `> 15%` OR `>= 2` words intersect the box.
     * - Requires all 5 landmarks (`leftEye`, `rightEye`, `nose`, `mouthLeft`, `mouthRight`)
     *   within strict pose bounds (`|yaw| <= 42 deg`, `|roll| <= 35 deg`) and valid human proportions.
     */
    fun validateGeometryPoseAndOcr(
        candidate: DetectedFaceCandidate,
        ocrMetrics: OcrBoxMetrics = OcrBoxMetrics()
    ): Boolean {
        val box = candidate.box
        if (box.width < MIN_FACE_BOX_PX || box.height < MIN_FACE_BOX_PX) return false
        val aspect = box.width / box.height
        if (aspect !in MIN_STRICT_ASPECT_RATIO..MAX_STRICT_ASPECT_RATIO) return false

        if (ocrMetrics.overlapAreaRatio > MAX_OCR_OVERLAP_RATIO ||
            ocrMetrics.overlappingWordCount >= MAX_OCR_OVERLAPPING_WORDS
        ) {
            return false
        }

        if (abs(candidate.headEulerAngleY) > MAX_YAW_DEG) return false
        if (abs(candidate.headEulerAngleZ) > MAX_ROLL_DEG) return false

        val leX = candidate.leftEyeX ?: return false
        val leY = candidate.leftEyeY ?: return false
        val reX = candidate.rightEyeX ?: return false
        val reY = candidate.rightEyeY ?: return false
        val nX = candidate.noseX ?: return false
        val nY = candidate.noseY ?: return false
        val mlX = candidate.mouthLeftX ?: return false
        val mlY = candidate.mouthLeftY ?: return false
        val mrX = candidate.mouthRightX ?: return false
        val mrY = candidate.mouthRightY ?: return false

        val eyeSpan = abs(reX - leX)
        val eyeSpanRatio = eyeSpan / box.width
        if (eyeSpanRatio !in 0.18f..0.72f) return false

        val eyeMidY = (leY + reY) * 0.5f
        val eyeMidYRatio = (eyeMidY - box.top) / box.height
        if (eyeMidYRatio !in 0.14f..0.60f) return false

        val mouthMidY = (mlY + mrY) * 0.5f
        if (nY <= min(leY, reY) + box.height * 0.03f) return false
        if (mouthMidY <= nY + box.height * 0.03f) return false

        val eyeToMouth = abs(mouthMidY - eyeMidY)
        val eyeToMouthRatio = eyeToMouth / eyeSpan.coerceAtLeast(1f)
        if (eyeToMouthRatio !in 0.45f..1.85f) return false

        val mouthWidth = abs(mrX - mlX)
        val mouthToEyeSpan = mouthWidth / eyeSpan.coerceAtLeast(1f)
        if (mouthToEyeSpan !in 0.25f..1.65f) return false

        // Nose should sit roughly between inner cheek bounds vertically above mouth
        if (nX < box.left - box.width * 0.05f || nX > box.right + box.width * 0.05f) return false
        return true
    }

    /**
     * Gate 3A: Pixel-level Anime / Pokémon / 2D Illustration & Flat UI Rejection.
     * Evaluates adjacent-luminance flat shading, neon HSV saturation spikes, and natural skin/tonal range.
     */
    fun analyzeCropVisualRealism(pixels: IntArray, width: Int, height: Int): VisualRealismMetrics {
        if (width < 16 || height < 16 || pixels.size < width * height) {
            return VisualRealismMetrics(1f, 0f, 0f, 0f, isRealHuman = false, rejectionReason = "tiny_crop")
        }

        val lumas = IntArray(width * height)
        var neonCount = 0
        var skinCount = 0
        var innerSampleCount = 0
        var extremeMonoCount = 0
        var chromaSum = 0.0

        val innerMinX = width / 6
        val innerMaxX = (width * 5) / 6
        val innerMinY = height / 6
        val innerMaxY = (height * 5) / 6

        for (y in 0 until height) {
            val rowOff = y * width
            for (x in 0 until width) {
                val idx = rowOff + x
                val px = pixels[idx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val luma = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
                lumas[idx] = luma

                val sat = if (maxC > 0) (maxC - minC).toFloat() / maxC.toFloat() else 0f
                val valF = maxC.toFloat() / 255f
                if (sat > MIN_NEON_HSV_SAT && valF > 0.25f) {
                    neonCount++
                }
                chromaSum += (maxC - minC)
                if (luma > 224 || luma < 36) extremeMonoCount++

                if (x in innerMinX until innerMaxX && y in innerMinY until innerMaxY) {
                    innerSampleCount++
                    val cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b
                    val cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b
                    if (cb in 74.0..130.0 && cr in 131.0..176.0) {
                        skinCount++
                    }
                }
            }
        }

        var pairCount = 0
        var flatCount = 0
        for (y in 0 until height - 1) {
            val rowOff = y * width
            for (x in 0 until width - 1) {
                val l = lumas[rowOff + x]
                if (abs(l - lumas[rowOff + x + 1]) <= 2) flatCount++
                if (abs(l - lumas[rowOff + width + x]) <= 2) flatCount++
                pairCount += 2
            }
        }

        val total = (width * height).toFloat()
        val flatRatio = if (pairCount > 0) flatCount.toFloat() / pairCount.toFloat() else 1f
        val neonRatio = neonCount.toFloat() / total
        val skinRatio = if (innerSampleCount > 0) skinCount.toFloat() / innerSampleCount.toFloat() else 0f
        val avgChroma = (chromaSum / total.toDouble()).toFloat()
        val extremeFraction = extremeMonoCount.toFloat() / total

        val reason = when {
            flatRatio > MAX_CARTOON_FLAT_PIXEL_RATIO -> "flat_shading_cartoon"
            neonRatio > MAX_NEON_SATURATION_RATIO -> "neon_saturation_anime"
            avgChroma < 8.0f && extremeFraction > 0.72f -> "monochrome_text_ui"
            avgChroma < 12.0f && skinRatio < MIN_HUMAN_SKIN_PIXEL_RATIO -> "monochrome_statue_or_sketch"
            skinRatio < MIN_HUMAN_SKIN_PIXEL_RATIO -> "insufficient_human_skin_tone"
            else -> null
        }

        return VisualRealismMetrics(
            flatPixelRatio = flatRatio,
            neonPixelRatio = neonRatio,
            skinToneRatio = skinRatio,
            avgChroma = avgChroma,
            isRealHuman = reason == null,
            rejectionReason = reason
        )
    }

    fun isBitmapRealHumanFace(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return false
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return analyzeCropVisualRealism(pixels, w, h).isRealHuman
    }

    /**
     * Gate 3B: MobileCLIP Zero-Shot Human vs. Illustration decision helper.
     */
    fun isSemanticRealHuman(
        imageEmbedding: FloatArray,
        humanPromptEmbedding: FloatArray,
        illustrationPromptEmbedding: FloatArray
    ): Boolean {
        if (imageEmbedding.isEmpty() || humanPromptEmbedding.isEmpty() || illustrationPromptEmbedding.isEmpty()) {
            return true
        }
        val humanScore = SemanticVisionEngine.cosineSimilarity(imageEmbedding, humanPromptEmbedding)
        val nonHumanScore = SemanticVisionEngine.cosineSimilarity(imageEmbedding, illustrationPromptEmbedding)
        return humanScore >= nonHumanScore
    }

    /**
     * Gate 4: Applies Luminance-Channel CLAHE (Contrast Limited Adaptive Histogram Equalization,
     * 8x8 tile grid, clip limit `2.5f`) to an aligned pixel buffer while preserving RGB color ratios.
     */
    fun applyClaheLuminancePixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        tilesX: Int = 8,
        tilesY: Int = 8,
        clipLimitRatio: Float = 2.5f
    ): IntArray {
        if (width < 16 || height < 16 || pixels.size < width * height) return pixels

        val count = width * height
        val yChannel = IntArray(count)
        for (i in 0 until count) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            yChannel[i] = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
        }

        val gridX = tilesX.coerceIn(2, 16)
        val gridY = tilesY.coerceIn(2, 16)
        val tileW = width.toFloat() / gridX.toFloat()
        val tileH = height.toFloat() / gridY.toFloat()
        val luts = Array(gridY) { Array(gridX) { IntArray(256) } }

        for (ty in 0 until gridY) {
            val yStart = (ty * tileH).roundToInt().coerceIn(0, height - 1)
            val yEnd = if (ty == gridY - 1) height else ((ty + 1) * tileH).roundToInt().coerceIn(yStart + 1, height)
            for (tx in 0 until gridX) {
                val xStart = (tx * tileW).roundToInt().coerceIn(0, width - 1)
                val xEnd = if (tx == gridX - 1) width else ((tx + 1) * tileW).roundToInt().coerceIn(xStart + 1, width)

                val hist = IntArray(256)
                var tilePixels = 0
                for (yy in yStart until yEnd) {
                    val off = yy * width
                    for (xx in xStart until xEnd) {
                        hist[yChannel[off + xx]]++
                        tilePixels++
                    }
                }
                if (tilePixels == 0) continue

                val clipLimit = max(1, ((tilePixels.toFloat() / 256f) * clipLimitRatio).roundToInt())
                var excess = 0
                for (b in 0 until 256) {
                    if (hist[b] > clipLimit) {
                        excess += hist[b] - clipLimit
                        hist[b] = clipLimit
                    }
                }
                val redist = excess / 256
                val rem = excess % 256
                for (b in 0 until 256) {
                    hist[b] += redist + if (b < rem) 1 else 0
                }

                val lut = luts[ty][tx]
                var cdf = 0
                var firstNonZeroCdf = -1
                for (b in 0 until 256) {
                    cdf += hist[b]
                    if (cdf > 0 && firstNonZeroCdf == -1) firstNonZeroCdf = cdf
                    val denom = (tilePixels - (if (firstNonZeroCdf > 0) firstNonZeroCdf else 0)).coerceAtLeast(1)
                    val mapped = if (firstNonZeroCdf == -1) b else {
                        (((cdf - firstNonZeroCdf).toFloat() / denom.toFloat()) * 255f).roundToInt().coerceIn(0, 255)
                    }
                    lut[b] = mapped
                }
            }
        }

        val out = IntArray(count)
        for (y in 0 until height) {
            val gy = ((y + 0.5f) / tileH) - 0.5f
            val ty0 = gy.toInt().coerceIn(0, gridY - 1)
            val ty1 = (ty0 + 1).coerceIn(0, gridY - 1)
            val wy = (gy - ty0).coerceIn(0f, 1f)
            val rowOff = y * width

            for (x in 0 until width) {
                val gx = ((x + 0.5f) / tileW) - 0.5f
                val tx0 = gx.toInt().coerceIn(0, gridX - 1)
                val tx1 = (tx0 + 1).coerceIn(0, gridX - 1)
                val wx = (gx - tx0).coerceIn(0f, 1f)

                val idx = rowOff + x
                val oldY = yChannel[idx]
                val v00 = luts[ty0][tx0][oldY].toFloat()
                val v10 = luts[ty0][tx1][oldY].toFloat()
                val v01 = luts[ty1][tx0][oldY].toFloat()
                val v11 = luts[ty1][tx1][oldY].toFloat()
                val top = v00 + (v10 - v00) * wx
                val bot = v01 + (v11 - v01) * wx
                val newY = (top + (bot - top) * wy).roundToInt().coerceIn(0, 255)

                val px = pixels[idx]
                val a = px ushr 24
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val deltaY = (newY - oldY)
                // Preserve chromatic balance softly while adjusting luminance (blend 75% CLAHE + 25% original)
                val blendedDelta = (deltaY * 0.75f).roundToInt()
                val nr = (r + blendedDelta).coerceIn(0, 255)
                val ng = (g + blendedDelta).coerceIn(0, 255)
                val nb = (b + blendedDelta).coerceIn(0, 255)
                out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return out
    }

    fun applyClaheToBitmap(bitmap: Bitmap): Bitmap {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val raw = IntArray(w * h)
        bitmap.getPixels(raw, 0, w, 0, 0, w, h)
        val normalized = applyClaheLuminancePixels(raw, w, h)
        return Bitmap.createBitmap(normalized, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Extracts a `1.4x` padded bounding-box crop around a face so MobileCLIP sees hair, ears,
     * clothing collars, or 2D/3D rendering cues needed for Gate 1.
     */
    fun extract14xPaddedFaceBitmap(source: Bitmap, box: PixelBox): Bitmap {
        if (source.isRecycled || source.width <= 1 || source.height <= 1) return source
        val padW = box.width * 0.20f
        val padH = box.height * 0.20f
        val left = (box.left - padW).roundToInt().coerceIn(0, source.width - 2)
        val top = (box.top - padH).roundToInt().coerceIn(0, source.height - 2)
        val right = (box.right + padW).roundToInt().coerceIn(left + 2, source.width)
        val bottom = (box.bottom + padH).roundToInt().coerceIn(top + 2, source.height)
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }

    /**
     * Layer 1 (MobileCLIP 1.4x Crop Semantic Gate):
     * Rejects whenever any non-human anchor (2D anime, 3D Pixar/CGI, 3D game, statue, sketch)
     * scores `>= RealHumanSimilarity - marginOffset`.
     */
    fun isSemanticRealHumanMultiAnchor(
        faceEmbedding14x: FloatArray,
        realHumanAnchor: FloatArray,
        nonHumanAnchors: List<FloatArray>,
        hasCameraExif: Boolean = true
    ): SemanticHumanCheckResult {
        val margin = if (hasCameraExif) DEFAULT_SEMANTIC_HUMAN_MARGIN else STRICT_NO_EXIF_SEMANTIC_HUMAN_MARGIN
        if (faceEmbedding14x.isEmpty() || realHumanAnchor.isEmpty() || nonHumanAnchors.isEmpty()) {
            return SemanticHumanCheckResult(true, 1f, 0f, -1, margin)
        }
        val realSim = SemanticVisionEngine.cosineSimilarity(faceEmbedding14x, realHumanAnchor)
        var maxNonHuman = -1f
        var bestIdx = -1
        for ((i, anchor) in nonHumanAnchors.withIndex()) {
            if (anchor.size != faceEmbedding14x.size) continue
            val sim = SemanticVisionEngine.cosineSimilarity(faceEmbedding14x, anchor)
            if (sim > maxNonHuman) {
                maxNonHuman = sim
                bestIdx = i
            }
        }
        val passed = maxNonHuman < (realSim - margin)
        return SemanticHumanCheckResult(
            isRealHuman = passed,
            realHumanSimilarity = realSim,
            maxNonHumanSimilarity = maxNonHuman.coerceAtLeast(0f),
            dominantNonHumanIndex = bestIdx,
            marginUsed = margin
        )
    }

    /**
     * Layer 2 (Cheek ROI Micro-Texture, Cel-Shading & 3D CGI Smoothness Gate):
     * - Detects flat 2D cel-shaded anime via quantized unique luminance tone ratio & sharp Sobel contours.
     * - Detects overly smooth plastic 3D CGI / Pixar / game renders on sharp high-res crops
     *   when inner cheek Laplacian micro-variance drops below `6.5f` (or `8.5f` without EXIF).
     */
    fun analyzeCheekMicroTexture(
        pixels: IntArray,
        width: Int,
        height: Int,
        cheekBox: PixelBox? = null,
        hasCameraExif: Boolean = true
    ): CheekTextureMetrics {
        if (width < 24 || height < 24 || pixels.size < width * height) {
            return CheekTextureMetrics(0f, 0f, 0f, isNaturalHumanSkin = false, rejectionReason = "tiny_cheek_crop")
        }
        val minX = cheekBox?.left?.roundToInt()?.coerceIn(1, width - 3) ?: (width / 4)
        val maxX = cheekBox?.right?.roundToInt()?.coerceIn(minX + 4, width - 1) ?: ((width * 3) / 4)
        val minY = cheekBox?.top?.roundToInt()?.coerceIn(1, height - 3) ?: (height / 3)
        val maxY = cheekBox?.bottom?.roundToInt()?.coerceIn(minY + 4, height - 1) ?: ((height * 3) / 4)

        val lumas = IntArray(width * height)
        for (i in 0 until width * height) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            lumas[i] = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
        }

        val toneBuckets = HashSet<Int>()
        var roiSamples = 0
        var sharpSobelCount = 0
        var lapSum = 0.0
        var lapSqSum = 0.0

        for (y in minY until maxY) {
            val row = y * width
            for (x in minX until maxX) {
                val center = lumas[row + x]
                // 64 quantized tonal levels (4-step) capture realistic continuous micro-shading vs flat bands
                toneBuckets.add(center / 4)

                val gx = abs(
                    -lumas[(y - 1) * width + (x - 1)] + lumas[(y - 1) * width + (x + 1)] -
                        2 * lumas[row + (x - 1)] + 2 * lumas[row + (x + 1)] -
                        lumas[(y + 1) * width + (x - 1)] + lumas[(y + 1) * width + (x + 1)]
                )
                val gy = abs(
                    -lumas[(y - 1) * width + (x - 1)] - 2 * lumas[(y - 1) * width + x] - lumas[(y - 1) * width + (x + 1)] +
                        lumas[(y + 1) * width + (x - 1)] + 2 * lumas[(y + 1) * width + x] + lumas[(y + 1) * width + (x + 1)]
                )
                if ((gx + gy) >= 135) {
                    sharpSobelCount++
                }

                val lap = (
                    lumas[(y - 1) * width + x] +
                        lumas[(y + 1) * width + x] +
                        lumas[row + x - 1] +
                        lumas[row + x + 1] -
                        4 * center
                    ).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                roiSamples++
            }
        }

        if (roiSamples <= 0) {
            return CheekTextureMetrics(0f, 0f, 0f, isNaturalHumanSkin = false, rejectionReason = "empty_cheek_roi")
        }

        val uniqueToneRatio = (toneBuckets.size.toFloat() / 64f).coerceIn(0f, 1f)
        val sobelSharpRatio = sharpSobelCount.toFloat() / roiSamples.toFloat()
        val lapMean = lapSum / roiSamples
        val lapVar = ((lapSqSum / roiSamples) - (lapMean * lapMean)).coerceAtLeast(0.0).toFloat()
        val minLapThreshold = if (hasCameraExif) MIN_CGI_CHEEK_LAPLACIAN_VAR else STRICT_NO_EXIF_CHEEK_LAPLACIAN_VAR

        val reason = when {
            uniqueToneRatio < MIN_UNIQUE_CHEEK_TONE_RATIO ||
                (uniqueToneRatio < MAX_FLAT_CEL_SHADING_TONE_THRESHOLD && sobelSharpRatio >= MIN_CEL_SOBEL_EDGE_RATIO) ->
                "cel_shaded_2d_anime_skin"
            width >= MIN_FACE_BOX_PX.toInt() && lapVar < minLapThreshold ->
                "over_smooth_3d_cgi_skin"
            else -> null
        }

        return CheekTextureMetrics(
            uniqueToneRatio = uniqueToneRatio,
            sobelEdgeSharpness = sobelSharpRatio,
            laplacianVariance = lapVar,
            isNaturalHumanSkin = reason == null,
            rejectionReason = reason
        )
    }

    /**
     * Layer 3 (Biological Eye-to-Face Proportion Gate via ML Kit FaceContour):
     * Rejects stylized anime / Pixar characters whose eyes occupy `> 11.5%` of the face oval area.
     */
    fun passesBiologicalEyeRatioGate(
        eyeToFaceOvalAreaRatio: Float?,
        hasCameraExif: Boolean = true
    ): Boolean {
        if (eyeToFaceOvalAreaRatio == null) return true
        val maxAllowed = if (hasCameraExif) MAX_EYE_TO_FACE_OVAL_AREA_RATIO else STRICT_NO_EXIF_EYE_RATIO
        return eyeToFaceOvalAreaRatio <= maxAllowed
    }

    /**
     * Layer 4 (YCbCr Natural Melanin Chrominance & HSV Saturation Gate):
     * Requires `>= 62%` of inner face pixels inside natural human skin chrominance
     * (`Cb in [76, 128]`, `Cr in [132, 175]`) AND mean HSV saturation `>= 0.12f`
     * to reject marble/stone statues, monochrome sketches, and neon CGI characters.
     */
    fun analyzeYcbcrSkinAndHsv(
        pixels: IntArray,
        width: Int,
        height: Int,
        minSkinRatio: Float = MIN_YCBCR_MELANIN_SKIN_RATIO,
        minMeanHsvSat: Float = MIN_MEAN_HSV_SATURATION
    ): YcbcrChromaMetrics {
        if (width < 16 || height < 16 || pixels.size < width * height) {
            return YcbcrChromaMetrics(0f, 0f, isNaturalMelaninChroma = false, rejectionReason = "tiny_chroma_crop")
        }
        val minX = width / 5
        val maxX = (width * 4) / 5
        val minY = height / 4
        val maxY = (height * 4) / 5

        var sampleCount = 0
        var skinCount = 0
        var satSum = 0.0

        for (y in minY until maxY) {
            val rowOff = y * width
            for (x in minX until maxX) {
                val px = pixels[rowOff + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b
                val cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b
                if (cb in 76.0..128.0 && cr in 132.0..175.0) {
                    skinCount++
                }

                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val sat = if (maxC > 0) (maxC - minC).toDouble() / maxC.toDouble() else 0.0
                satSum += sat
                sampleCount++
            }
        }
        if (sampleCount == 0) {
            return YcbcrChromaMetrics(0f, 0f, isNaturalMelaninChroma = false, rejectionReason = "empty_chroma_roi")
        }
        val skinRatio = skinCount.toFloat() / sampleCount.toFloat()
        val meanSat = (satSum / sampleCount.toDouble()).toFloat()

        val reason = when {
            meanSat < minMeanHsvSat -> "grayscale_statue_or_sketch"
            skinRatio < minSkinRatio -> "non_melanin_synthetic_character"
            else -> null
        }
        return YcbcrChromaMetrics(
            skinPixelRatio = skinRatio,
            meanHsvSaturation = meanSat,
            isNaturalMelaninChroma = reason == null,
            rejectionReason = reason
        )
    }

    /**
     * Unified 5-Layer Real-Human Face Gate (plus Gate 5 EXIF Source Calibration):
     * Evaluates semantic anchor separation (`1.4x` crop), cheek skin micro-texture (2D & 3D CGI),
     * biological eye-to-face ratio, and YCbCr + HSV melanin chrominance.
     */
    fun evaluateFiveLayerFaceGate(
        pixels: IntArray,
        width: Int,
        height: Int,
        eyeToFaceOvalAreaRatio: Float? = null,
        hasCameraExif: Boolean = true,
        faceEmbedding14x: FloatArray = FloatArray(0),
        realHumanAnchor: FloatArray = FloatArray(0),
        nonHumanAnchors: List<FloatArray> = emptyList()
    ): FiveLayerFaceDecision {
        // Layer 1: MobileCLIP 1.4x padded crop vs Real Human + 5 Non-Human Anchors
        if (faceEmbedding14x.isNotEmpty() && realHumanAnchor.isNotEmpty() && nonHumanAnchors.isNotEmpty()) {
            val l1 = isSemanticRealHumanMultiAnchor(
                faceEmbedding14x = faceEmbedding14x,
                realHumanAnchor = realHumanAnchor,
                nonHumanAnchors = nonHumanAnchors,
                hasCameraExif = hasCameraExif
            )
            if (!l1.isRealHuman) {
                return FiveLayerFaceDecision(
                    isRealHuman = false,
                    failedLayer = 1,
                    rejectionReason = "semantic_non_human_anchor_${l1.dominantNonHumanIndex}",
                    suggestedVisualTopic = if (l1.dominantNonHumanIndex in 0..2) "Anime & Characters" else null
                )
            }
        }

        // Layer 3: Biological Eye-to-Face Proportion Gate
        if (!passesBiologicalEyeRatioGate(eyeToFaceOvalAreaRatio, hasCameraExif = hasCameraExif)) {
            return FiveLayerFaceDecision(
                isRealHuman = false,
                failedLayer = 3,
                rejectionReason = "oversized_stylized_eyes",
                suggestedVisualTopic = "Anime & Characters"
            )
        }

        // Layer 2: Cheek ROI Skin Micro-Texture & Smooth 3D CGI Rejection
        val l2 = analyzeCheekMicroTexture(pixels, width, height, hasCameraExif = hasCameraExif)
        if (!l2.isNaturalHumanSkin) {
            return FiveLayerFaceDecision(
                isRealHuman = false,
                failedLayer = 2,
                rejectionReason = l2.rejectionReason,
                suggestedVisualTopic = "Anime & Characters"
            )
        }

        // Layer 4: YCbCr Melanin Chrominance & HSV Saturation Gate
        val l4 = analyzeYcbcrSkinAndHsv(pixels, width, height)
        if (!l4.isNaturalMelaninChroma) {
            return FiveLayerFaceDecision(
                isRealHuman = false,
                failedLayer = 4,
                rejectionReason = l4.rejectionReason,
                suggestedVisualTopic = if (l4.rejectionReason == "non_melanin_synthetic_character") "Anime & Characters" else null
            )
        }

        return FiveLayerFaceDecision(isRealHuman = true)
    }
}
