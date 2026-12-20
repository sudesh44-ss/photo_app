package com.example.photo.engine.editor

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Complete 19-control Facial Retouching catalog matching Glimpse's Beauty Suite (`100521.jpg`–`100523.jpg`).
 */
enum class BeautyTool(
    val label: String,
    val isBipolar: Boolean = false
) {
    AUTO("Auto", isBipolar = false),
    SMOOTH("Smooth", isBipolar = false),
    WHITENING("Whitening", isBipolar = false),
    SKIN_TONE("Skin tone", isBipolar = true),
    TRIM("Trim", isBipolar = true),
    SLIMMING("Slimming", isBipolar = false),
    FACE_RESHAPING("Face reshaping", isBipolar = true),
    SHORT_FACE("Short face", isBipolar = false),
    CHIN("Chin", isBipolar = true),
    ACNE("Acne", isBipolar = false),
    BIG_EYES("Big eyes", isBipolar = false),
    EYE_SPAN("Eye span", isBipolar = true),
    BRIGHT_EYES("Bright eyes", isBipolar = false),
    DARK_CIRCLES("Dark circles", isBipolar = false),
    FOREHEAD("Forehead", isBipolar = true),
    NOSE_RESHAPING("Nose reshaping", isBipolar = true),
    THIN_NOSE("Thin nose", isBipolar = false),
    LIFT_NOSE("Lift nose", isBipolar = false),
    MOUTH("Mouth", isBipolar = true);

    val sliderRange: ClosedFloatingPointRange<Float>
        get() = if (isBipolar) -50f..50f else 0f..100f

    val isGeometricWarp: Boolean
        get() = when (this) {
            TRIM, SLIMMING, FACE_RESHAPING, SHORT_FACE, CHIN,
            BIG_EYES, EYE_SPAN, FOREHEAD, NOSE_RESHAPING, THIN_NOSE, LIFT_NOSE, MOUTH -> true
            else -> false
        }
}

/**
 * Immutable non-destructive facial retouching state across all 19 controls.
 */
data class BeautyParams(
    val autoEnabled: Boolean = false,
    val values: Map<BeautyTool, Float> = emptyMap()
) {
    operator fun get(tool: BeautyTool): Float =
        if (tool == BeautyTool.AUTO) {
            if (autoEnabled) 100f else 0f
        } else {
            values[tool] ?: 0f
        }

    fun withValue(tool: BeautyTool, newValue: Float): BeautyParams {
        if (tool == BeautyTool.AUTO) return toggleAuto()
        val clamped = newValue.coerceIn(tool.sliderRange.start, tool.sliderRange.endInclusive)
        val mutable = values.toMutableMap()
        if (abs(clamped) < 0.5f) {
            mutable.remove(tool)
        } else {
            mutable[tool] = clamped
        }
        return copy(values = mutable)
    }

    fun toggleAuto(): BeautyParams {
        return if (!autoEnabled) {
            val currentValues = values
            val merged = currentValues.toMutableMap().apply {
                put(BeautyTool.SMOOTH, max(currentValues[BeautyTool.SMOOTH] ?: 0f, 44f))
                put(BeautyTool.WHITENING, max(currentValues[BeautyTool.WHITENING] ?: 0f, 20f))
                put(BeautyTool.BRIGHT_EYES, max(currentValues[BeautyTool.BRIGHT_EYES] ?: 0f, 36f))
                put(BeautyTool.DARK_CIRCLES, max(currentValues[BeautyTool.DARK_CIRCLES] ?: 0f, 42f))
                put(BeautyTool.ACNE, max(currentValues[BeautyTool.ACNE] ?: 0f, 34f))
                put(BeautyTool.SLIMMING, max(currentValues[BeautyTool.SLIMMING] ?: 0f, 16f))
            }
            copy(autoEnabled = true, values = merged)
        } else {
            copy(autoEnabled = false, values = emptyMap())
        }
    }

    val hasActiveEdits: Boolean
        get() = autoEnabled || values.values.any { abs(it) >= 0.5f }

    val hasSkinOrEyeEdits: Boolean
        get() = (this[BeautyTool.SMOOTH] >= 0.5f) ||
            (this[BeautyTool.ACNE] >= 0.5f) ||
            (this[BeautyTool.WHITENING] >= 0.5f) ||
            (abs(this[BeautyTool.SKIN_TONE]) >= 0.5f) ||
            (this[BeautyTool.DARK_CIRCLES] >= 0.5f) ||
            (this[BeautyTool.BRIGHT_EYES] >= 0.5f)

    val hasGeometryEdits: Boolean
        get() = values.entries.any { (tool, v) -> tool.isGeometricWarp && abs(v) >= 0.5f }
}

/**
 * Normalized `[0..1]` ML Kit face bounding box and landmark anchors used by [BeautyEngine].
 */
data class DetectedFaceGeometry(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val leftEye: NormalizedPoint,
    val rightEye: NormalizedPoint,
    val noseBase: NormalizedPoint,
    val mouthCenter: NormalizedPoint,
    val leftCheek: NormalizedPoint,
    val rightCheek: NormalizedPoint,
    val chinPoint: NormalizedPoint,
    val foreheadPoint: NormalizedPoint
) {
    val width: Float get() = (right - left).coerceAtLeast(0.02f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.02f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * On-device ML Kit landmark-guided facial retouching engine:
 * - Bilateral edge-preserving skin smoothing & blemish reduction (`Smooth`, `Acne`, `Whitening`, `Skin tone`)
 * - Targeted under-eye lift (`Dark circles`) & iris micro-clarity (`Bright eyes`)
 * - Smooth bilinear radial / MLS local displacement grid (`Slimming`, `Trim`, `Face reshaping`, `Big eyes`, etc.)
 */
object BeautyEngine {

    fun applyBeauty(
        bitmap: Bitmap,
        params: BeautyParams,
        detectedFaces: List<DetectedFaceGeometry>
    ) {
        if (!params.hasActiveEdits || bitmap.isRecycled) return
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return

        val faces = if (detectedFaces.isNotEmpty()) {
            detectedFaces
        } else {
            // Subtle center-portrait fallback when photo contains no ML Kit face match
            listOf(defaultFallbackFaceGeometry())
        }

        if (params.hasGeometryEdits) {
            applyGeometricWarpingPass(bitmap, params, faces)
        }
        if (params.hasSkinOrEyeEdits) {
            applySkinAndEyePass(bitmap, params, faces)
        }
    }

    internal fun defaultFallbackFaceGeometry(): DetectedFaceGeometry = DetectedFaceGeometry(
        left = 0.34f,
        top = 0.22f,
        right = 0.66f,
        bottom = 0.62f,
        leftEye = NormalizedPoint(0.43f, 0.37f),
        rightEye = NormalizedPoint(0.57f, 0.37f),
        noseBase = NormalizedPoint(0.50f, 0.46f),
        mouthCenter = NormalizedPoint(0.50f, 0.53f),
        leftCheek = NormalizedPoint(0.40f, 0.46f),
        rightCheek = NormalizedPoint(0.60f, 0.46f),
        chinPoint = NormalizedPoint(0.50f, 0.60f),
        foreheadPoint = NormalizedPoint(0.50f, 0.27f)
    )

    private fun applyGeometricWarpingPass(
        bitmap: Bitmap,
        params: BeautyParams,
        faces: List<DetectedFaceGeometry>
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val srcPx = IntArray(w * h)
        bitmap.getPixels(srcPx, 0, w, 0, 0, w, h)
        val outPx = srcPx.copyOf()

        val bigEyes = (params[BeautyTool.BIG_EYES] / 100f).coerceIn(0f, 1f)
        val eyeSpan = (params[BeautyTool.EYE_SPAN] / 50f).coerceIn(-1f, 1f)
        val slim = ((params[BeautyTool.SLIMMING] / 100f) + (params[BeautyTool.TRIM] / 100f) * 0.6f).coerceIn(-0.6f, 1.3f)
        val reshape = (params[BeautyTool.FACE_RESHAPING] / 50f).coerceIn(-1f, 1f)
        val shortFace = (params[BeautyTool.SHORT_FACE] / 100f).coerceIn(0f, 1f)
        val chin = (params[BeautyTool.CHIN] / 50f).coerceIn(-1f, 1f)
        val forehead = (params[BeautyTool.FOREHEAD] / 50f).coerceIn(-1f, 1f)
        val noseReshape = (params[BeautyTool.NOSE_RESHAPING] / 50f).coerceIn(-1f, 1f)
        val thinNose = (params[BeautyTool.THIN_NOSE] / 100f).coerceIn(0f, 1f)
        val liftNose = (params[BeautyTool.LIFT_NOSE] / 100f).coerceIn(0f, 1f)
        val mouth = (params[BeautyTool.MOUTH] / 50f).coerceIn(-1f, 1f)

        for (face in faces) {
            val fw = face.width * w
            val fh = face.height * h
            val minX = max(1, ((face.left - face.width * 0.16f) * w).toInt())
            val maxX = min(w - 2, ((face.right + face.width * 0.16f) * w).toInt())
            val minY = max(1, ((face.top - face.height * 0.16f) * h).toInt())
            val maxY = min(h - 2, ((face.bottom + face.height * 0.16f) * h).toInt())

            val lex = face.leftEye.x * w
            val ley = face.leftEye.y * h
            val rex = face.rightEye.x * w
            val rey = face.rightEye.y * h
            val eyeR = fw * 0.145f

            val lcx = face.leftCheek.x * w
            val lcy = (face.leftCheek.y + face.height * 0.08f) * h
            val rcx = face.rightCheek.x * w
            val rcy = (face.rightCheek.y + face.height * 0.08f) * h
            val jawR = fw * 0.36f

            val nx = face.noseBase.x * w
            val ny = face.noseBase.y * h
            val noseR = fw * 0.17f

            val mx = face.mouthCenter.x * w
            val my = face.mouthCenter.y * h
            val mouthR = fw * 0.19f

            val cx = face.chinPoint.x * w
            val cy = face.chinPoint.y * h
            val chinR = fw * 0.28f

            val fx = face.foreheadPoint.x * w
            val fy = face.foreheadPoint.y * h
            val fhxR = fw * 0.32f

            val midX = face.centerX * w

            for (y in minY..maxY) {
                val fyFloat = y.toFloat()
                val rowOff = y * w
                for (x in minX..maxX) {
                    val fxFloat = x.toFloat()
                    var sx = fxFloat
                    var sy = fyFloat

                    // Big eyes radial expand (inverse warp pulls sample inward)
                    if (bigEyes > 0.005f) {
                        val dL = hypot(fxFloat - lex, fyFloat - ley)
                        if (dL < eyeR && dL > 0.5f) {
                            val k = (1f - dL / eyeR)
                            val pull = bigEyes * 0.22f * k * k
                            sx -= (fxFloat - lex) * pull
                            sy -= (fyFloat - ley) * pull
                        }
                        val dR = hypot(fxFloat - rex, fyFloat - rey)
                        if (dR < eyeR && dR > 0.5f) {
                            val k = (1f - dR / eyeR)
                            val pull = bigEyes * 0.22f * k * k
                            sx -= (fxFloat - rex) * pull
                            sy -= (fyFloat - rey) * pull
                        }
                    }

                    // Eye span horizontal shift
                    if (abs(eyeSpan) > 0.01f) {
                        val spanR = eyeR * 1.2f
                        val dL = hypot(fxFloat - lex, fyFloat - ley)
                        if (dL < spanR) {
                            val k = 1f - dL / spanR
                            sx += eyeSpan * (fw * 0.032f) * k * k
                        }
                        val dR = hypot(fxFloat - rex, fyFloat - rey)
                        if (dR < spanR) {
                            val k = 1f - dR / spanR
                            sx -= eyeSpan * (fw * 0.032f) * k * k
                        }
                    }

                    // Cheek / jaw slimming + Face reshaping (pulls contour outward in inverse warp => slims image)
                    val combinedSlim = (slim * 0.055f + reshape * 0.040f)
                    if (abs(combinedSlim) > 0.002f) {
                        val dLC = hypot(fxFloat - lcx, (fyFloat - lcy) * 0.85f)
                        if (dLC < jawR) {
                            val k = 1f - dLC / jawR
                            val dirX = if (midX >= fxFloat) -1f else 1f
                            sx += dirX * combinedSlim * fw * k * k
                        }
                        val dRC = hypot(fxFloat - rcx, (fyFloat - rcy) * 0.85f)
                        if (dRC < jawR) {
                            val k = 1f - dRC / jawR
                            val dirX = if (midX <= fxFloat) 1f else -1f
                            sx += dirX * combinedSlim * fw * k * k
                        }
                    }

                    // Chin / Short face vertical contour
                    if (abs(chin) > 0.01f || shortFace > 0.01f) {
                        val dC = hypot(fxFloat - cx, fyFloat - cy)
                        if (dC < chinR) {
                            val k = 1f - dC / chinR
                            val shiftY = (-chin * 0.045f + shortFace * 0.040f) * fh * k * k
                            sy += shiftY
                        }
                    }

                    // Forehead height balancing
                    if (abs(forehead) > 0.01f) {
                        val dF = hypot(fxFloat - fx, fyFloat - fy)
                        if (dF < fhxR) {
                            val k = 1f - dF / fhxR
                            sy += forehead * 0.035f * fh * k * k
                        }
                    }

                    // Thin nose & Nose reshaping & Lift nose
                    if (thinNose > 0.01f || abs(noseReshape) > 0.01f || liftNose > 0.01f) {
                        val dN = hypot((fxFloat - nx) * 1.15f, fyFloat - ny)
                        if (dN < noseR) {
                            val k = 1f - dN / noseR
                            val pinch = (thinNose * 0.16f - noseReshape * 0.10f) * k * k
                            sx += (fxFloat - nx) * pinch
                            sy += liftNose * 0.035f * fh * k * k
                        }
                    }

                    // Mouth scale & subtle lift
                    if (abs(mouth) > 0.01f) {
                        val dM = hypot((fxFloat - mx) * 0.9f, fyFloat - my)
                        if (dM < mouthR) {
                            val k = 1f - dM / mouthR
                            val mScale = mouth * 0.14f * k * k
                            sx -= (fxFloat - mx) * mScale
                            sy -= (fyFloat - my) * mScale
                        }
                    }

                    if (sx != fxFloat || sy != fyFloat) {
                        outPx[rowOff + x] = sampleBilinear(srcPx, w, h, sx, sy)
                    }
                }
            }
        }
        bitmap.setPixels(outPx, 0, w, 0, 0, w, h)
    }

    private fun applySkinAndEyePass(
        bitmap: Bitmap,
        params: BeautyParams,
        faces: List<DetectedFaceGeometry>
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val out = src.copyOf()

        val smooth = ((params[BeautyTool.SMOOTH] + params[BeautyTool.ACNE] * 0.7f) / 140f).coerceIn(0f, 1f)
        val whiten = (params[BeautyTool.WHITENING] / 100f).coerceIn(0f, 1f)
        val skinTone = (params[BeautyTool.SKIN_TONE] / 50f).coerceIn(-1f, 1f)
        val darkCircles = (params[BeautyTool.DARK_CIRCLES] / 100f).coerceIn(0f, 1f)
        val brightEyes = (params[BeautyTool.BRIGHT_EYES] / 100f).coerceIn(0f, 1f)

        val step = if (smooth > 0.45f) 3 else 2

        for (face in faces) {
            val fcx = face.centerX * w
            val fcy = (face.centerY + face.height * 0.02f) * h
            val rx = (face.width * w * 0.48f).coerceAtLeast(12f)
            val ry = (face.height * h * 0.56f).coerceAtLeast(16f)

            val minX = max(step, (fcx - rx).toInt())
            val maxX = min(w - 1 - step, (fcx + rx).toInt())
            val minY = max(step, (fcy - ry).toInt())
            val maxY = min(h - 1 - step, (fcy + ry).toInt())

            val lex = face.leftEye.x * w
            val ley = face.leftEye.y * h
            val rex = face.rightEye.x * w
            val rey = face.rightEye.y * h
            val eyeClearR = face.width * w * 0.085f
            val underEyeOffsetY = face.height * h * 0.065f
            val underEyeRx = face.width * w * 0.11f
            val underEyeRy = face.height * h * 0.045f

            val mx = face.mouthCenter.x * w
            val my = face.mouthCenter.y * h
            val mouthClearRx = face.width * w * 0.16f
            val mouthClearRy = face.height * h * 0.075f

            for (y in minY..maxY) {
                val rowOff = y * w
                for (x in minX..maxX) {
                    val ovalD = hypot((x - fcx) / rx, (y - fcy) / ry)
                    if (ovalD >= 1f) continue
                    val ovalWeight = (1f - ((ovalD - 0.65f) / 0.35f)).coerceIn(0f, 1f)

                    val px = src[rowOff + x]
                    var r = ((px shr 16) and 0xFF).toFloat()
                    var g = ((px shr 8) and 0xFF).toFloat()
                    var b = (px and 0xFF).toFloat()

                    val dLeftEye = hypot(x - lex, y - ley)
                    val dRightEye = hypot(x - rex, y - rey)
                    val inEye = dLeftEye < eyeClearR || dRightEye < eyeClearR
                    val inMouth = abs(x - mx) < mouthClearRx && abs(y - my) < mouthClearRy

                    // Protect eyes & mouth from skin blur
                    if (!inEye && !inMouth && (smooth > 0.01f || whiten > 0.01f || abs(skinTone) > 0.01f)) {
                        // Gentle skin-chrominance gate (still permissive across fair to deep skin tones)
                        val isSkinLike = r >= g * 0.85f && r >= b * 0.78f
                        val skinW = if (isSkinLike) ovalWeight else ovalWeight * 0.25f

                        if (smooth > 0.01f && skinW > 0.02f) {
                            var sumR = r
                            var sumG = g
                            var sumB = b
                            var sumW = 1f
                            val sigma = 22f + smooth * 26f
                            for (dy in -step..step step step) {
                                val nRow = (y + dy) * w
                                for (dx in -step..step step step) {
                                    if (dx == 0 && dy == 0) continue
                                    val np = src[nRow + x + dx]
                                    val nr = ((np shr 16) and 0xFF).toFloat()
                                    val ng = ((np shr 8) and 0xFF).toFloat()
                                    val nb = (np and 0xFF).toFloat()
                                    val diff = abs(nr - r) + abs(ng - g) + abs(nb - b)
                                    val wt = exp(-diff / sigma)
                                    sumR += nr * wt
                                    sumG += ng * wt
                                    sumB += nb * wt
                                    sumW += wt
                                }
                            }
                            val smR = sumR / sumW
                            val smG = sumG / sumW
                            val smB = sumB / sumW
                            val mix = (smooth * 0.78f * skinW).coerceIn(0f, 0.85f)
                            r = r * (1f - mix) + smR * mix
                            g = g * (1f - mix) + smG * mix
                            b = b * (1f - mix) + smB * mix
                        }

                        if (whiten > 0.01f) {
                            val lift = whiten * 22f * skinW
                            r += lift
                            g += lift
                            b += lift * 1.04f
                        }

                        if (abs(skinTone) > 0.01f) {
                            val toneBias = skinTone * 16f * skinW
                            r += toneBias * 0.9f
                            g += toneBias * 0.25f
                            b -= toneBias * 0.65f
                        }
                    }

                    // Under-eye dark circles lift
                    if (darkCircles > 0.01f) {
                        val duL = hypot((x - lex) / underEyeRx, (y - (ley + underEyeOffsetY)) / underEyeRy)
                        val duR = hypot((x - rex) / underEyeRx, (y - (rey + underEyeOffsetY)) / underEyeRy)
                        val dMin = min(duL, duR)
                        if (dMin < 1f) {
                            val uw = (1f - dMin) * darkCircles
                            r += uw * 22f
                            g += uw * 18f
                            b += uw * 12f
                        }
                    }

                    // Bright eyes micro-contrast & iris catchlight pop
                    if (brightEyes > 0.01f && (dLeftEye < eyeClearR * 0.9f || dRightEye < eyeClearR * 0.9f)) {
                        val ew = (1f - min(dLeftEye, dRightEye) / (eyeClearR * 0.9f)).coerceIn(0f, 1f) * brightEyes
                        val lum = (r * 0.299f + g * 0.587f + b * 0.114f)
                        val boost = if (lum > 75f) 1f + ew * 0.20f else 1f - ew * 0.08f
                        r = ((r - 128f) * (1f + ew * 0.25f) + 128f) * boost
                        g = ((g - 128f) * (1f + ew * 0.25f) + 128f) * boost
                        b = ((b - 128f) * (1f + ew * 0.25f) + 128f) * (boost * 1.03f)
                    }

                    val ir = r.roundToInt().coerceIn(0, 255)
                    val ig = g.roundToInt().coerceIn(0, 255)
                    val ib = b.roundToInt().coerceIn(0, 255)
                    out[rowOff + x] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                }
            }
        }
        bitmap.setPixels(out, 0, w, 0, 0, w, h)
    }

    private fun sampleBilinear(src: IntArray, w: Int, h: Int, x: Float, y: Float): Int {
        val x0 = x.toInt().coerceIn(0, w - 2)
        val y0 = y.toInt().coerceIn(0, h - 2)
        val fx = (x - x0).coerceIn(0f, 1f)
        val fy = (y - y0).coerceIn(0f, 1f)

        val p00 = src[y0 * w + x0]
        val p10 = src[y0 * w + x0 + 1]
        val p01 = src[(y0 + 1) * w + x0]
        val p11 = src[(y0 + 1) * w + x0 + 1]

        fun ch(shift: Int): Int {
            val c00 = (p00 shr shift) and 0xFF
            val c10 = (p10 shr shift) and 0xFF
            val c01 = (p01 shr shift) and 0xFF
            val c11 = (p11 shr shift) and 0xFF
            val top = c00 + (c10 - c00) * fx
            val bot = c01 + (c11 - c01) * fx
            return (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
