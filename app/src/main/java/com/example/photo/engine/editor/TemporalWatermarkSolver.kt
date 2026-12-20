package com.example.photo.engine.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Packed GPU-ready temporal watermark model extracted from up to 16 evenly distributed
 * `<= 256×256` corner ROI crops (`< 10 MB` RAM):
 * - [matteTexturePixels] (`RGBA_8888`):
 *   - `A = 0`: clean pixel outside watermark (GPU passes source frame through 100% untouched)
 *   - `A in 3..235`: semi-transparent stamp (`RGB = F`, `A = alpha * 255`) solved per frame via
 *     `I_clean = (I_watermarked - alpha * F) / (1 - alpha)`
 *   - `A >= 236`: opaque static logo cleaned via GPU directional Laplace/Biharmonic + `70/30` temporal lock.
 */
data class TemporalWatermarkSolution(
    val roiLeftNorm: Float,
    val roiTopNorm: Float,
    val roiRightNorm: Float,
    val roiBottomNorm: Float,
    val roiWidth: Int,
    val roiHeight: Int,
    val matteTexturePixels: IntArray,
    val isTranslucentWatermark: Boolean,
    val isSmoothBackground: Boolean
) {
    fun createMatteBitmap(): Bitmap =
        Bitmap.createBitmap(matteTexturePixels, roiWidth, roiHeight, Bitmap.Config.ARGB_8888)
}

/**
 * Multi-Frame Temporal Watermark & Reverse Alpha-Matte Solver (`TemporalWatermarkSolver`).
 */
object TemporalWatermarkSolver {

    const val SAMPLE_FRAME_COUNT: Int = 16
    const val MAX_ROI_TEXTURE_DIM: Int = 256
    const val TEMPORAL_CURRENT_WEIGHT: Float = 0.70f

    /**
     * Exact reverse alpha-blending formula:
     * `I_clean = clamp((I_watermarked - alpha * F) / (1 - alpha), 0, 255)`.
     */
    fun applyReverseAlphaDeblend(
        watermarkedArgb: Int,
        foregroundArgb: Int,
        alpha: Float
    ): Int = VideoWatermarkCleaner.applyReverseAlphaDeblend(watermarkedArgb, foregroundArgb, alpha)

    /**
     * Blends `70%` current frame reconstruction with `30%` previous frame across masked opaque pixels.
     */
    fun blendTemporalCoherentRoi(
        currentRoiPixels: IntArray,
        previousRoiPixels: IntArray?,
        mask: BooleanArray,
        currentWeight: Float = TEMPORAL_CURRENT_WEIGHT
    ): IntArray = VideoWatermarkCleaner.blendTemporalCoherentRoi(
        currentRoiPixels = currentRoiPixels,
        previousRoiPixels = previousRoiPixels,
        mask = mask,
        currentWeight = currentWeight
    )

    /**
     * Packs alpha matte ($\alpha \in [0, 0.92]$ for translucent, $1.0$ for opaque, $0$ outside mask)
     * and foreground stamp color ($F$) into a GPU texture pixel buffer (`ARGB_8888`).
     */
    internal fun packMatteTexturePixels(
        matte: TemporalAlphaMatteModel,
        forceOpaqueInpaint: Boolean = false,
        strengthFraction: Float = 1f
    ): IntArray {
        val count = matte.roiWidth * matte.roiHeight
        val out = IntArray(count)
        val clampedStrength = strengthFraction.coerceIn(0.25f, 1.25f)
        for (i in 0 until count) {
            if (!matte.mask[i]) {
                out[i] = 0x00000000
            } else if (!forceOpaqueInpaint && matte.isTranslucentWatermark && matte.alphaMap[i] in 0.08f..0.92f) {
                val aByte = ((matte.alphaMap[i] * clampedStrength) * 255f).roundToInt().coerceIn(8, 235)
                val fg = matte.foregroundArgb[i] and 0x00FFFFFF
                out[i] = (aByte shl 24) or fg
            } else {
                // Opaque watermark region (`A = 255`): handled by GPU inpaint + 70/30 temporal coherence
                val fg = matte.foregroundArgb[i] and 0x00FFFFFF
                out[i] = (0xFF shl 24) or fg
            }
        }
        return out
    }

    /**
     * Samples 16 evenly spaced frames, cropping each immediately to `<= 256×256` ROI bounds so peak
     * memory stays well below `< 10 MB`, solves the per-pixel alpha matte ($\alpha$) and foreground ($F$),
     * and packs the GPU uploadable matte texture.
     */
    suspend fun solveForVideo(
        context: Context,
        videoUri: Uri,
        filePath: String,
        specs: VideoSourceSpecs,
        maskSpec: WatermarkMaskSpec?,
        manualStrokes: List<WatermarkBrushStroke> = emptyList(),
        forceOpaqueInpaint: Boolean = false,
        strengthFraction: Float = 1f,
        featherRadiusPx: Int = OnDeviceWatermarkRemover.FEATHER_BORDER_PX
    ): TemporalWatermarkSolution? = withContext(Dispatchers.Default) {
        val w = specs.width.coerceAtLeast(64)
        val h = specs.height.coerceAtLeast(64)

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        maskSpec?.normalizedBox?.let { b ->
            minX = min(minX, b.left); minY = min(minY, b.top)
            maxX = max(maxX, b.right); maxY = max(maxY, b.bottom)
        }
        for (s in manualStrokes) {
            for ((px, py) in s.points) {
                minX = min(minX, (px - s.normalizedRadius).coerceIn(0f, 1f))
                minY = min(minY, (py - s.normalizedRadius).coerceIn(0f, 1f))
                maxX = max(maxX, (px + s.normalizedRadius).coerceIn(0f, 1f))
                maxY = max(maxY, (py + s.normalizedRadius).coerceIn(0f, 1f))
            }
        }
        if (maxX <= minX || maxY <= minY) return@withContext null

        val pad = featherRadiusPx.coerceIn(2, 20) + 12
        val boxL = (minX * w).roundToInt().coerceIn(0, w - 1)
        val boxT = (minY * h).roundToInt().coerceIn(0, h - 1)
        val boxR = (maxX * w).roundToInt().coerceIn(boxL + 1, w)
        val boxB = (maxY * h).roundToInt().coerceIn(boxT + 1, h)

        val rawRoiW = min(w, max(128, (boxR - boxL) + pad * 2))
        val rawRoiH = min(h, max(96, (boxB - boxT) + pad * 2))
        val cx = (boxL + boxR) / 2
        val cy = (boxT + boxB) / 2
        val roiX0 = (cx - rawRoiW / 2).coerceIn(0, (w - rawRoiW).coerceAtLeast(0))
        val roiY0 = (cy - rawRoiH / 2).coerceIn(0, (h - rawRoiH).coerceAtLeast(0))

        // Cap GPU matte texture resolution at <= 256x256 while preserving exact normalized ROI frame rectangle
        val scale = min(1f, MAX_ROI_TEXTURE_DIM.toFloat() / max(rawRoiW, rawRoiH).toFloat())
        val texW = max(32, (rawRoiW * scale).roundToInt())
        val texH = max(32, (rawRoiH * scale).roundToInt())

        val roiLeftNorm = (roiX0.toFloat() / w.toFloat()).coerceIn(0f, 1f)
        val roiTopNorm = (roiY0.toFloat() / h.toFloat()).coerceIn(0f, 1f)
        val roiRightNorm = ((roiX0 + rawRoiW).toFloat() / w.toFloat()).coerceIn(roiLeftNorm + 0.01f, 1f)
        val roiBottomNorm = ((roiY0 + rawRoiH).toFloat() / h.toFloat()).coerceIn(roiTopNorm + 0.01f, 1f)

        val mask = OnDeviceWatermarkRemover.rasterizeRoiMask(
            roiX0 = (roiLeftNorm * (w * scale)).roundToInt(),
            roiY0 = (roiTopNorm * (h * scale)).roundToInt(),
            roiW = texW,
            roiH = texH,
            imgW = max(32, (w * scale).roundToInt()),
            imgH = max(32, (h * scale).roundToInt()),
            autoMask = maskSpec?.normalizedBox,
            manualStrokes = manualStrokes
        )
        if (mask.none { it }) return@withContext null

        val sampledRois = ArrayList<IntArray>(SAMPLE_FRAME_COUNT)
        val retriever = MediaMetadataRetriever()
        try {
            if (filePath.isNotBlank() && File(filePath).exists()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(context, videoUri)
            }
            val stepMs = max(200L, specs.durationMs / SAMPLE_FRAME_COUNT)
            for (idx in 0 until SAMPLE_FRAME_COUNT) {
                val timeUs = min(specs.durationMs * 1000L, idx * stepMs * 1000L)
                val fullFrame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: continue
                try {
                    val fw = fullFrame.width.coerceAtLeast(1)
                    val fh = fullFrame.height.coerceAtLeast(1)
                    val fx0 = (roiLeftNorm * fw).roundToInt().coerceIn(0, fw - 1)
                    val fy0 = (roiTopNorm * fh).roundToInt().coerceIn(0, fh - 1)
                    val frw = ((roiRightNorm - roiLeftNorm) * fw).roundToInt().coerceIn(1, fw - fx0)
                    val frh = ((roiBottomNorm - roiTopNorm) * fh).roundToInt().coerceIn(1, fh - fy0)
                    val crop = Bitmap.createBitmap(fullFrame, fx0, fy0, frw, frh)
                    val roiScaled = if (crop.width == texW && crop.height == texH) {
                        crop
                    } else {
                        Bitmap.createScaledBitmap(crop, texW, texH, true).also {
                            if (it !== crop && !crop.isRecycled) crop.recycle()
                        }
                    }
                    val roiPx = IntArray(texW * texH)
                    roiScaled.getPixels(roiPx, 0, texW, 0, 0, texW, texH)
                    if (!roiScaled.isRecycled) roiScaled.recycle()
                    sampledRois.add(roiPx)
                } finally {
                    if (!fullFrame.isRecycled) fullFrame.recycle()
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }
        if (sampledRois.isEmpty()) return@withContext null

        val matteModel = VideoWatermarkCleaner.solveTemporalAlphaAndMatte(sampledRois, mask, texW, texH)
        val borderStats = OnDeviceWatermarkRemover.analyzeBorderTexture(
            pixels = sampledRois.first(),
            mask = mask,
            donorExclusionMask = BooleanArray(texW * texH),
            width = texW,
            height = texH
        )
        val packedMatte = packMatteTexturePixels(
            matte = matteModel,
            forceOpaqueInpaint = forceOpaqueInpaint,
            strengthFraction = strengthFraction
        )

        TemporalWatermarkSolution(
            roiLeftNorm = roiLeftNorm,
            roiTopNorm = roiTopNorm,
            roiRightNorm = roiRightNorm,
            roiBottomNorm = roiBottomNorm,
            roiWidth = texW,
            roiHeight = texH,
            matteTexturePixels = packedMatte,
            isTranslucentWatermark = !forceOpaqueInpaint && matteModel.isTranslucentWatermark,
            isSmoothBackground = borderStats.isSmoothOrGradient
        )
    }
}
