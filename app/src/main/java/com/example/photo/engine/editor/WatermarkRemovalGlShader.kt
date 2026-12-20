package com.example.photo.engine.editor

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Zero-Copy GPU OpenGL ES Watermark Removal Effect (`WatermarkRemovalGlEffect`).
 *
 * - Keeps every video frame inside the `MediaCodec` -> OpenGL Texture -> `MediaCodec` hardware
 *   surface pipeline (zero per-frame CPU `Bitmap` conversions).
 * - Uploads a single pre-computed `<= 128×128` static RGBA lookup texture (`uWatermarkLut`) once
 *   before encoding starts (`RGB = foreground watermark color F`, `A = opacity α`).
 * - Executes an immediate single-instruction `texture2D` pass-through for `98%+` of pixels outside
 *   `uMaskBounds`, and single-pass reverse alpha-blending + opaque neighbor reconstruction inside
 *   the corner ROI, optionally paced by [ThermalSafeExportSession] on thermal pressure.
 */
@UnstableApi
class WatermarkRemovalGlEffect(
    private val solution: TemporalWatermarkSolution,
    private val thermalSession: ThermalSafeExportSession? = null
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false

    override fun toGlShaderProgram(
        context: Context,
        useHdr: Boolean
    ): GlShaderProgram = WatermarkRemovalGlShaderProgram(useHdr, solution, thermalSession)

    companion object {
        const val STATIC_LUT_DIM: Int = 128

        /**
         * Downscales the solved corner alpha-matte & foreground color into a compact `<= 128×128`
         * static RGBA lookup texture for single-upload GPU uniform sampling (`uWatermarkLut`).
         */
        fun createStaticLutBitmap(
            solution: TemporalWatermarkSolution,
            maxDim: Int = STATIC_LUT_DIM
        ): Bitmap {
            val raw = solution.createMatteBitmap()
            val curMax = max(raw.width, raw.height)
            if (curMax <= maxDim) return raw
            val scale = maxDim.toFloat() / curMax.toFloat()
            val dstW = max(16, (raw.width * scale).roundToInt())
            val dstH = max(16, (raw.height * scale).roundToInt())
            return Bitmap.createScaledBitmap(raw, dstW, dstH, true).also { scaled ->
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
            }
        }
    }
}

@UnstableApi
private class WatermarkRemovalGlShaderProgram(
    useHdr: Boolean,
    private val solution: TemporalWatermarkSolution,
    private val thermalSession: ThermalSafeExportSession?
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private var glProgram: GlProgram? = null
    private var watermarkLutTexId: Int = -1
    private var prevFrameTexId: Int = -1
    private var frameW: Int = 1
    private var frameH: Int = 1
    private var hasPrevFrame: Boolean = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frameW = inputWidth.coerceAtLeast(1)
        frameH = inputHeight.coerceAtLeast(1)
        try {
            if (glProgram == null) {
                glProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_SHADER_GLSL)
            }
            if (watermarkLutTexId <= 0) {
                val lutBmp = WatermarkRemovalGlEffect.createStaticLutBitmap(solution)
                try {
                    watermarkLutTexId = GlUtil.createTexture(lutBmp)
                } finally {
                    if (!lutBmp.isRecycled) lutBmp.recycle()
                }
            }
            allocatePrevFrameTexture(frameW, frameH)
            hasPrevFrame = false
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        return Size(frameW, frameH)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            thermalSession?.maybeThrottleCadence()

            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uWatermarkLut", watermarkLutTexId, 1)
            program.setSamplerTexIdUniform("uPrevSampler", prevFrameTexId, 2)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )

            // Map top-down normalized [0..1] ROI into OpenGL FBO bottom-up [0..1] coordinates
            val u0 = solution.roiLeftNorm
            val u1 = solution.roiRightNorm
            val v0 = (1f - solution.roiBottomNorm).coerceIn(0f, 1f)
            val v1 = (1f - solution.roiTopNorm).coerceIn(min(1f, v0 + 0.002f), 1f)

            program.setFloatsUniform("uMaskBounds", floatArrayOf(u0, v0, u1, v1))
            program.setFloatsUniform("uTexelSize", floatArrayOf(1f / frameW.toFloat(), 1f / frameH.toFloat()))
            program.setFloatUniform("uHasPrevFrame", if (hasPrevFrame) 1f else 0f)
            program.setFloatUniform("uTemporalWeight", TemporalWatermarkSolver.TEMPORAL_CURRENT_WEIGHT)
            program.bindAttributesAndUniforms()

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()

            // Persist cleaned corner ROI region from active FBO for 70/30 temporal coherence on frame N+1
            if (prevFrameTexId > 0) {
                val x0 = (u0 * frameW).roundToInt().coerceIn(0, frameW - 1)
                val y0 = (v0 * frameH).roundToInt().coerceIn(0, frameH - 1)
                val rw = ((u1 - u0) * frameW).roundToInt().coerceIn(1, frameW - x0)
                val rh = ((v1 - v0) * frameH).roundToInt().coerceIn(1, frameH - y0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevFrameTexId)
                GLES20.glCopyTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, x0, y0, x0, y0, rw, rh)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                hasPrevFrame = true
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun flush() {
        super.flush()
        hasPrevFrame = false
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
            glProgram = null
            val toDelete = intArrayOf(watermarkLutTexId, prevFrameTexId).filter { it > 0 }.toIntArray()
            if (toDelete.isNotEmpty()) {
                GLES20.glDeleteTextures(toDelete.size, toDelete, 0)
            }
            watermarkLutTexId = -1
            prevFrameTexId = -1
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun allocatePrevFrameTexture(width: Int, height: Int) {
        if (prevFrameTexId > 0) {
            GLES20.glDeleteTextures(1, intArrayOf(prevFrameTexId), 0)
        }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        prevFrameTexId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevFrameTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    companion object {
        private const val VERTEX_SHADER_GLSL = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER_GLSL = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform sampler2D uWatermarkLut;
            uniform sampler2D uPrevSampler;
            uniform vec4 uMaskBounds;
            uniform vec2 uTexelSize;
            uniform float uHasPrevFrame;
            uniform float uTemporalWeight;
            varying vec2 vTexSamplingCoord;

            vec3 sampleCleanNeighbor(vec2 uv) {
                vec3 acc = vec3(0.0);
                float wSum = 0.0;
                vec2 dirs[8];
                dirs[0] = vec2(-1.0, 0.0);
                dirs[1] = vec2(1.0, 0.0);
                dirs[2] = vec2(0.0, -1.0);
                dirs[3] = vec2(0.0, 1.0);
                dirs[4] = vec2(-0.707, -0.707);
                dirs[5] = vec2(0.707, -0.707);
                dirs[6] = vec2(-0.707, 0.707);
                dirs[7] = vec2(0.707, 0.707);

                vec2 roiSpan = max(uMaskBounds.zw - uMaskBounds.xy, vec2(0.001));
                for (int d = 0; d < 8; d++) {
                    vec2 dir = dirs[d];
                    for (int s = 1; s <= 18; s++) {
                        float stepScale = float(s) * 2.0;
                        vec2 probeUv = clamp(uv + dir * stepScale * uTexelSize, vec2(0.0), vec2(1.0));
                        vec2 probeRoi = vec2(
                            (probeUv.x - uMaskBounds.x) / roiSpan.x,
                            (uMaskBounds.w - probeUv.y) / roiSpan.y
                        );
                        float mAlpha = 0.0;
                        if (probeRoi.x >= 0.0 && probeRoi.x <= 1.0 && probeRoi.y >= 0.0 && probeRoi.y <= 1.0) {
                            mAlpha = texture2D(uWatermarkLut, probeRoi).a;
                        }
                        if (mAlpha <= 0.03) {
                            float w = 1.0 / (float(s) * float(s));
                            acc += texture2D(uTexSampler, probeUv).rgb * w;
                            wSum += w;
                            break;
                        }
                    }
                }
                if (wSum > 0.0) {
                    return acc / wSum;
                }
                return texture2D(uTexSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
            }

            void main() {
                if (vTexSamplingCoord.x < uMaskBounds.x || vTexSamplingCoord.x > uMaskBounds.z ||
                    vTexSamplingCoord.y < uMaskBounds.y || vTexSamplingCoord.y > uMaskBounds.w) {
                    gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord);
                    return;
                }
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                vec2 roiSpan = max(uMaskBounds.zw - uMaskBounds.xy, vec2(0.001));
                vec2 roiUv = vec2(
                    (vTexSamplingCoord.x - uMaskBounds.x) / roiSpan.x,
                    (uMaskBounds.w - vTexSamplingCoord.y) / roiSpan.y
                );
                vec4 lut = texture2D(uWatermarkLut, roiUv);
                if (lut.a <= 0.02) {
                    gl_FragColor = src;
                    return;
                }

                vec3 reconstructed;
                if (lut.a <= 0.92) {
                    float invAlpha = max(1.0 - lut.a, 0.08);
                    reconstructed = clamp((src.rgb - lut.a * lut.rgb) / invAlpha, 0.0, 1.0);
                } else {
                    reconstructed = sampleCleanNeighbor(vTexSamplingCoord);
                    float grain = fract(sin(dot(vTexSamplingCoord * 512.0, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
                    reconstructed = clamp(reconstructed + grain * 0.012, 0.0, 1.0);
                }

                if (uHasPrevFrame > 0.5) {
                    vec3 prevClean = texture2D(uPrevSampler, vTexSamplingCoord).rgb;
                    reconstructed = mix(prevClean, reconstructed, uTemporalWeight);
                }
                gl_FragColor = vec4(reconstructed, src.a);
            }
        """
    }
}
