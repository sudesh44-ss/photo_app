package com.example.photo.engine.editor

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PerspectiveAdjustMode(val label: String) {
    FOUR_CORNER_PINS("4-Corner Pins"),
    VERTICAL_TILT("Vertical"),
    HORIZONTAL_SKEW("Horizontal")
}

data class AutoHorizonResult(
    val straightenDegrees: Float,
    val confidence: Float,
    val appliedAutoCorrection: Boolean
)

data class AutoPerspectiveResult(
    val verticalTilt: Float,
    val horizontalSkew: Float,
    val quad: PerspectiveQuad,
    val confidence: Float
)

/**
 * 100% On-Device Computer Vision Horizon Leveling & Keystone Perspective Engine.
 *
 * - Analyzes dominant Sobel gradient angles across a bounded preview bitmap (`<= 240px`),
 *   folding both near-horizontal and near-vertical structural edges modulo 90° into `[-45°, +45°]`
 *   with Gaussian histogram smoothing to detect horizon / building tilt at 0.1° precision.
 * - Computes exact inscribed edge-fill zoom for any arbitrary rectangle aspect ratio + rotation angle
 *   so rotating never reveals black corners (`cos(|theta|) + max(W/H, H/W) * sin(|theta|)`).
 * - Maps `Vertical Tilt` and `Horizontal Skew` (`-45..+45`) smoothly into normalized `PerspectiveQuad`
 *   keystones compatible with `Matrix.setPolyToPoly`.
 */
object HorizonAndPerspectiveEngine {

    private const val ANALYSIS_MAX_DIM = 240
    private const val MIN_EDGE_MAGNITUDE = 42f
    private const val HIST_BIN_STEP_DEG = 0.25f
    private const val MAX_STRAIGHTEN_DEG = 45f

    /**
     * Computes exact minimum uniform scale factor required so rotating a [width] × [height]
     * rectangle by [degrees] keeps the entire output viewport filled with zero black corners.
     */
    fun computeInscribedRotationScale(
        width: Int,
        height: Int,
        degrees: Float
    ): Float {
        val absDeg = abs(degrees).coerceIn(0f, MAX_STRAIGHTEN_DEG)
        if (absDeg < 0.05f || width <= 0 || height <= 0) return 1f
        val rad = absDeg * (PI / 180.0)
        val c = cos(rad)
        val s = sin(rad)
        val w = width.toDouble()
        val h = height.toDouble()
        val scaleW = c + (h / w) * s
        val scaleH = c + (w / h) * s
        return max(scaleW, scaleH).toFloat().coerceIn(1f, 2.5f)
    }

    /**
     * Pure JVM-testable Sobel gradient angle detector.
     * Takes edge gradient vectors `(gx, gy)` and estimates the dominant structural tilt
     * correction angle in `[-45f, +45f]` rounded to `0.1°`.
     */
    fun estimateStraightenAngleFromGradients(
        gxList: FloatArray,
        gyList: FloatArray
    ): AutoHorizonResult {
        val n = min(gxList.size, gyList.size)
        if (n < 12) return AutoHorizonResult(0f, 0f, false)

        // Histogram spanning [-45°, +45°] in 0.25° bins (361 bins)
        val binCount = ((MAX_STRAIGHTEN_DEG * 2f) / HIST_BIN_STEP_DEG).roundToInt() + 1
        val hist = FloatArray(binCount)
        var totalWeight = 0f

        for (i in 0 until n) {
            val gx = gxList[i]
            val gy = gyList[i]
            val mag = hypot(gx, gy)
            if (mag < MIN_EDGE_MAGNITUDE) continue

            // Edge tangent angle is perpendicular to gradient vector (-gx, gy) -> atan2(gx, -gy) or line angle
            var tangentDeg = atan2(-gx.toDouble(), gy.toDouble()) * (180.0 / PI)
            // Fold modulo 90 deg into [-45, +45] so both horizontal horizons & vertical walls agree!
            while (tangentDeg > 45.0) tangentDeg -= 90.0
            while (tangentDeg < -45.0) tangentDeg += 90.0

            val idxF = ((tangentDeg.toFloat() + MAX_STRAIGHTEN_DEG) / HIST_BIN_STEP_DEG)
            val idx = idxF.roundToInt().coerceIn(0, binCount - 1)
            val w = mag.coerceAtMost(350f)
            hist[idx] += w
            totalWeight += w
        }

        if (totalWeight <= 1e-3f) return AutoHorizonResult(0f, 0f, false)

        // Smooth histogram with [1, 2, 3, 2, 1] kernel so minor quantization noise disappears
        val smoothed = FloatArray(binCount)
        for (i in 0 until binCount) {
            var acc = 0f
            for (k in -2..2) {
                val neighbor = (i + k).coerceIn(0, binCount - 1)
                val wt = when (abs(k)) {
                    0 -> 3f
                    1 -> 2f
                    else -> 1f
                }
                acc += hist[neighbor] * wt
            }
            smoothed[i] = acc
        }

        var peakIdx = binCount / 2
        var peakVal = -1f
        for (i in 0 until binCount) {
            if (smoothed[i] > peakVal) {
                peakVal = smoothed[i]
                peakIdx = i
            }
        }

        val detectedLineAngle = -MAX_STRAIGHTEN_DEG + peakIdx * HIST_BIN_STEP_DEG
        // Correction rotates the image in the opposite direction to level the detected line to 0°
        val correctionDeg = ((-detectedLineAngle * 10f).roundToInt() / 10f).coerceIn(-30f, 30f)

        // Estimate confidence from local peak concentration relative to neighborhood energy
        var localEnergy = 0f
        for (k in -4..4) {
            localEnergy += hist[(peakIdx + k).coerceIn(0, binCount - 1)]
        }
        val confidence = (localEnergy / totalWeight).coerceIn(0f, 1f)
        val clampedCorrection = if (abs(correctionDeg) < 0.3f || abs(correctionDeg) > 28f || confidence < 0.14f) {
            0f
        } else {
            correctionDeg
        }
        return AutoHorizonResult(
            straightenDegrees = clampedCorrection,
            confidence = confidence,
            appliedAutoCorrection = abs(clampedCorrection) >= 0.3f
        )
    }

    /**
     * Detects dominant horizon / building tilt angle on a real Android [Bitmap].
     */
    fun detectAutoHorizonTilt(source: Bitmap): AutoHorizonResult {
        if (source.isRecycled || source.width < 16 || source.height < 16) {
            return AutoHorizonResult(0f, 0f, false)
        }
        val maxSide = max(source.width, source.height)
        val scale = if (maxSide > ANALYSIS_MAX_DIM) ANALYSIS_MAX_DIM.toFloat() / maxSide else 1f
        val w = (source.width * scale).roundToInt().coerceAtLeast(16)
        val h = (source.height * scale).roundToInt().coerceAtLeast(16)
        val scaled = if (w != source.width || h != source.height) {
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source
        }
        try {
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val lumas = FloatArray(w * h)
            for (i in pixels.indices) {
                val px = pixels[i]
                lumas[i] = 0.299f * ((px shr 16) and 0xFF) +
                    0.587f * ((px shr 8) and 0xFF) +
                    0.114f * (px and 0xFF)
            }

            val gxList = ArrayList<Float>((w * h) / 2)
            val gyList = ArrayList<Float>((w * h) / 2)
            // Focus on central 84% so noisy vignettes or watermark text do not bias horizon
            val xStart = max(1, (w * 0.08f).roundToInt())
            val xEnd = min(w - 2, (w * 0.92f).roundToInt())
            val yStart = max(1, (h * 0.08f).roundToInt())
            val yEnd = min(h - 2, (h * 0.92f).roundToInt())

            for (y in yStart..yEnd) {
                val row = y * w
                val up = (y - 1) * w
                val dn = (y + 1) * w
                for (x in xStart..xEnd) {
                    val gx = -lumas[up + x - 1] + lumas[up + x + 1] -
                        2f * lumas[row + x - 1] + 2f * lumas[row + x + 1] -
                        lumas[dn + x - 1] + lumas[dn + x + 1]
                    val gy = -lumas[up + x - 1] - 2f * lumas[up + x] - lumas[up + x + 1] +
                        lumas[dn + x - 1] + 2f * lumas[dn + x] + lumas[dn + x + 1]
                    if (abs(gx) + abs(gy) >= MIN_EDGE_MAGNITUDE) {
                        gxList.add(gx)
                        gyList.add(gy)
                    }
                }
            }
            return estimateStraightenAngleFromGradients(gxList.toFloatArray(), gyList.toFloatArray())
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    /**
     * Detects trapezoidal left/right & top/bottom edge convergence for 1-Tap Auto Perspective Correction.
     */
    fun detectAutoPerspective(source: Bitmap): AutoPerspectiveResult {
        if (source.isRecycled || source.width < 24 || source.height < 24) {
            return AutoPerspectiveResult(0f, 0f, PerspectiveQuad(), 0f)
        }
        val maxSide = max(source.width, source.height)
        val scale = if (maxSide > ANALYSIS_MAX_DIM) ANALYSIS_MAX_DIM.toFloat() / maxSide else 1f
        val w = (source.width * scale).roundToInt().coerceAtLeast(24)
        val h = (source.height * scale).roundToInt().coerceAtLeast(24)
        val scaled = if (w != source.width || h != source.height) {
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source
        }
        try {
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val lumas = FloatArray(w * h)
            for (i in pixels.indices) {
                val px = pixels[i]
                lumas[i] = 0.299f * ((px shr 16) and 0xFF) +
                    0.587f * ((px shr 8) and 0xFF) +
                    0.114f * (px and 0xFF)
            }

            // Compare left-half vertical wall slant vs right-half vertical wall slant
            var leftTiltSum = 0.0
            var leftWt = 0.0
            var rightTiltSum = 0.0
            var rightWt = 0.0
            // Compare top-half horizontal edge slant vs bottom-half horizontal edge slant
            var topSkewSum = 0.0
            var topWt = 0.0
            var bottomSkewSum = 0.0
            var bottomWt = 0.0

            val midX = w / 2
            val midY = h / 2

            for (y in 2 until h - 2) {
                val row = y * w
                val up = (y - 1) * w
                val dn = (y + 1) * w
                for (x in 2 until w - 2) {
                    val gx = -lumas[up + x - 1] + lumas[up + x + 1] -
                        2f * lumas[row + x - 1] + 2f * lumas[row + x + 1] -
                        lumas[dn + x - 1] + lumas[dn + x + 1]
                    val gy = -lumas[up + x - 1] - 2f * lumas[up + x] - lumas[up + x + 1] +
                        lumas[dn + x - 1] + 2f * lumas[dn + x] + lumas[dn + x + 1]
                    val absGx = abs(gx)
                    val absGy = abs(gy)
                    if (absGx > 55f && absGx > absGy * 1.4f) {
                        // Nearly vertical edge: vertical tangent slope (dx / dy) = -gy / gx
                        val slantDeg = (atan2(-gy.toDouble(), gx.toDouble()) * (180.0 / PI)).coerceIn(-25.0, 25.0)
                        if (x < midX) {
                            leftTiltSum += slantDeg * absGx
                            leftWt += absGx
                        } else {
                            rightTiltSum += slantDeg * absGx
                            rightWt += absGx
                        }
                    } else if (absGy > 55f && absGy > absGx * 1.4f) {
                        val skewDeg = (atan2(gx.toDouble(), gy.toDouble()) * (180.0 / PI)).coerceIn(-25.0, 25.0)
                        if (y < midY) {
                            topSkewSum += skewDeg * absGy
                            topWt += absGy
                        } else {
                            bottomSkewSum += skewDeg * absGy
                            bottomWt += absGy
                        }
                    }
                }
            }

            var vTilt = 0f
            if (leftWt > 300.0 && rightWt > 300.0) {
                val leftMean = leftTiltSum / leftWt
                val rightMean = rightTiltSum / rightWt
                // Converging vertical sides: left tilts right (+) while right tilts left (-) -> keystone
                val convergence = (leftMean - rightMean) * 1.25
                if (abs(convergence) in 1.2..32.0) {
                    vTilt = ((convergence * 10.0).roundToInt() / 10f).coerceIn(-35f, 35f)
                }
            }
            var hSkew = 0f
            if (topWt > 300.0 && bottomWt > 300.0) {
                val topMean = topSkewSum / topWt
                val bottomMean = bottomSkewSum / bottomWt
                val convergence = (topMean - bottomMean) * 1.25
                if (abs(convergence) in 1.2..32.0) {
                    hSkew = ((convergence * 10.0).roundToInt() / 10f).coerceIn(-35f, 35f)
                }
            }
            val quad = quadFromTiltAndSkew(vTilt, hSkew)
            val conf = if (vTilt != 0f || hSkew != 0f) 0.78f else 0.20f
            return AutoPerspectiveResult(
                verticalTilt = vTilt,
                horizontalSkew = hSkew,
                quad = quad,
                confidence = conf
            )
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    /**
     * Converts bipolar `Vertical Tilt` (`-45..45`) and `Horizontal Skew` (`-45..45`) sliders
     * into a symmetric trapezoidal `PerspectiveQuad` for `Matrix.setPolyToPoly`.
     */
    fun quadFromTiltAndSkew(
        verticalTilt: Float,
        horizontalSkew: Float
    ): PerspectiveQuad {
        val vt = verticalTilt.coerceIn(-45f, 45f)
        val hs = horizontalSkew.coerceIn(-45f, 45f)
        val topInset = if (vt > 0f) (vt / 45f) * 0.24f else 0f
        val botInset = if (vt < 0f) (-vt / 45f) * 0.24f else 0f
        val leftInset = if (hs > 0f) (hs / 45f) * 0.24f else 0f
        val rightInset = if (hs < 0f) (-hs / 45f) * 0.24f else 0f

        return PerspectiveQuad(
            tl = NormalizedPoint(x = topInset.coerceIn(0f, 0.35f), y = leftInset.coerceIn(0f, 0.35f)),
            tr = NormalizedPoint(x = (1f - topInset).coerceIn(0.65f, 1f), y = rightInset.coerceIn(0f, 0.35f)),
            br = NormalizedPoint(x = (1f - botInset).coerceIn(0.65f, 1f), y = (1f - rightInset).coerceIn(0.65f, 1f)),
            bl = NormalizedPoint(x = botInset.coerceIn(0f, 0.35f), y = (1f - leftInset).coerceIn(0.65f, 1f))
        )
    }

    /**
     * Composes slider-driven keystone (`verticalTilt`, `horizontalSkew`) with manual 4-corner free pins
     * so adjusting either manual sliders or individual corner pins renders smoothly together.
     */
    fun resolveEffectivePerspectiveQuad(
        manualPinQuad: PerspectiveQuad,
        verticalTilt: Float,
        horizontalSkew: Float
    ): PerspectiveQuad {
        val sliderQuad = quadFromTiltAndSkew(verticalTilt, horizontalSkew)
        if (manualPinQuad.isIdentity) return sliderQuad
        if (sliderQuad.isIdentity) return manualPinQuad
        return PerspectiveQuad(
            tl = NormalizedPoint(
                x = (manualPinQuad.tl.x + sliderQuad.tl.x).coerceIn(0f, 0.45f),
                y = (manualPinQuad.tl.y + sliderQuad.tl.y).coerceIn(0f, 0.45f)
            ),
            tr = NormalizedPoint(
                x = (manualPinQuad.tr.x - (1f - sliderQuad.tr.x)).coerceIn(0.55f, 1f),
                y = (manualPinQuad.tr.y + sliderQuad.tr.y).coerceIn(0f, 0.45f)
            ),
            br = NormalizedPoint(
                x = (manualPinQuad.br.x - (1f - sliderQuad.br.x)).coerceIn(0.55f, 1f),
                y = (manualPinQuad.br.y - (1f - sliderQuad.br.y)).coerceIn(0.55f, 1f)
            ),
            bl = NormalizedPoint(
                x = (manualPinQuad.bl.x + sliderQuad.bl.x).coerceIn(0f, 0.45f),
                y = (manualPinQuad.bl.y - (1f - sliderQuad.bl.y)).coerceIn(0.55f, 1f)
            )
        )
    }
}
