package com.example.photo.engine.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Layer 1 Audio DSP for Smart Vocal Extraction:
 * 1. Center-Channel Vocal Isolation (`Mid = 0.5*(L+R)` minus attenuated wide-stereo ambience `|L-R|`).
 * 2. 2nd-Order Biquad Band-Pass Filter (`85 Hz – 3400 Hz` human vocal spectrum).
 * 3. RMS Vocal Normalization with soft peak limiting.
 */
object VocalIsolationDsp {

    const val VOCAL_LOW_HZ = 85f
    const val VOCAL_HIGH_HZ = 3400f
    const val DEFAULT_TARGET_RMS = 2400f

    /**
     * Extracts foreground center-panned speech while attenuating wide-panned stereo BGM / FX.
     */
    fun extractCenterVocalChannel(interleavedSamples: ShortArray, channelCount: Int): ShortArray {
        if (interleavedSamples.isEmpty() || channelCount <= 1) return interleavedSamples
        val ch = channelCount.coerceAtLeast(2)
        val frameCount = interleavedSamples.size / ch
        if (frameCount == 0) return ShortArray(0)

        val out = ShortArray(frameCount)
        for (f in 0 until frameCount) {
            val base = f * ch
            val left = interleavedSamples[base].toFloat()
            val right = interleavedSamples[base + 1].toFloat()
            val mid = 0.5f * (left + right)
            val side = abs(left - right)
            // When wide stereo side energy dominates over center mid signal, attenuate up to 70%
            val sideRatio = side / (abs(mid) + side + 1f)
            val centerGain = (1f - min(0.70f, sideRatio * 0.95f)).coerceIn(0.30f, 1.0f)
            out[f] = (mid * centerGain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    /**
     * Applies cascaded High-Pass (`85 Hz`) + Low-Pass (`3400 Hz`) biquad filters followed by
     * RMS vocal normalization.
     */
    fun applyVocalBandPassAndNormalize(
        pcmSamples: ShortArray,
        sampleRateHz: Int = 16_000,
        lowCutoffHz: Float = VOCAL_LOW_HZ,
        highCutoffHz: Float = VOCAL_HIGH_HZ,
        targetRms: Float = DEFAULT_TARGET_RMS
    ): ShortArray {
        if (pcmSamples.size < 8 || sampleRateHz <= 0) return pcmSamples

        val filtered = DoubleArray(pcmSamples.size) { i -> pcmSamples[i].toDouble() }
        applyBiquadHighPass(filtered, sampleRateHz.toDouble(), lowCutoffHz.toDouble())
        applyBiquadLowPass(filtered, sampleRateHz.toDouble(), highCutoffHz.toDouble())

        var sumSq = 0.0
        for (s in filtered) sumSq += s * s
        val rms = sqrt(sumSq / filtered.size).toFloat()
        val gain = if (rms > 25f) (targetRms / rms).coerceIn(0.25f, 8.0f) else 1.0f

        return ShortArray(filtered.size) { i ->
            val scaled = (filtered[i] * gain).roundToInt()
            scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun applyBiquadHighPass(samples: DoubleArray, fs: Double, fc: Double) {
        val omega = 2.0 * PI * fc.coerceIn(20.0, fs * 0.45) / fs
        val alpha = sin(omega) / (2.0 * 0.7071)
        val cosW = cos(omega)
        val b0 = (1.0 + cosW) / 2.0
        val b1 = -(1.0 + cosW)
        val b2 = (1.0 + cosW) / 2.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha
        runBiquad(samples, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun applyBiquadLowPass(samples: DoubleArray, fs: Double, fc: Double) {
        val omega = 2.0 * PI * fc.coerceIn(100.0, fs * 0.45) / fs
        val alpha = sin(omega) / (2.0 * 0.7071)
        val cosW = cos(omega)
        val b0 = (1.0 - cosW) / 2.0
        val b1 = 1.0 - cosW
        val b2 = (1.0 - cosW) / 2.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha
        runBiquad(samples, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun runBiquad(
        samples: DoubleArray,
        b0: Double,
        b1: Double,
        b2: Double,
        a1: Double,
        a2: Double
    ) {
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in samples.indices) {
            val x0 = samples[i]
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            samples[i] = y0
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
        }
    }
}
