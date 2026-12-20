package com.example.photo.engine.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build

data class SmartAudioEnhancerState(
    val nightModeEnabled: Boolean = false,
    val voiceBoostEnabled: Boolean = false
) {
    val isAnyActive: Boolean get() = nightModeEnabled || voiceBoostEnabled
}

object SmartAudioEnhancerConfig {
    // 5-Band EQ center frequencies (Hz) focusing vocal presence across 1kHz–4kHz
    val EQ_CENTER_FREQUENCIES_HZ = floatArrayOf(120f, 500f, 1_200f, 2_400f, 4_000f)

    // Night Mode (DRC MBC): tames loud peaks (> -24dB) and lifts quiet dialogue (+5.5dB post gain)
    const val NIGHT_THRESHOLD_DB: Float = -24f
    const val NIGHT_COMPRESSION_RATIO: Float = 4.5f
    const val NIGHT_ATTACK_MS: Float = 8f
    const val NIGHT_RELEASE_MS: Float = 140f
    const val NIGHT_POST_GAIN_DB: Float = 5.5f

    fun computeBandGainsDb(state: SmartAudioEnhancerState): FloatArray {
        val gains = FloatArray(EQ_CENTER_FREQUENCIES_HZ.size)
        if (state.nightModeEnabled) {
            // Gently trim sub-bass rumble while lifting midrange speech
            gains[0] -= 3.5f
            gains[2] += 1.5f
            gains[3] += 1.5f
        }
        if (state.voiceBoostEnabled) {
            // Boost 1kHz–4kHz vocal clarity
            gains[0] -= 1.5f
            gains[2] += 4.5f
            gains[3] += 6.0f
            gains[4] += 4.0f
        }
        return gains
    }
}

/**
 * Attaches Android `DynamicsProcessing` (API 28+) directly to `ExoPlayer.audioSessionId`
 * (with clean fallback to `Equalizer` / `LoudnessEnhancer` on older devices) powering:
 * - **Night Mode:** Multi-band Dynamic Range Compression to tame explosions & lift quiet dialogue.
 * - **Voice Boost:** `1kHz–4kHz` vocal presence boost for crystal-clear lectures & movies.
 */
class SmartAudioEnhancer {

    private var boundSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var fallbackLoudness: LoudnessEnhancer? = null

    fun applyState(audioSessionId: Int, state: SmartAudioEnhancerState) {
        if (audioSessionId <= 0) return
        if (boundSessionId != audioSessionId) {
            release()
            boundSessionId = audioSessionId
        }
        if (!state.isAnyActive) {
            disableActiveEffects()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val applied = runCatching {
                applyDynamicsProcessingP(audioSessionId, state)
                true
            }.getOrDefault(false)
            if (applied) return
        }

        // Graceful fallback on older APIs or OEM DSP restrictions
        applyLegacyFallback(audioSessionId, state)
    }

    private fun applyDynamicsProcessingP(sessionId: Int, state: SmartAudioEnhancerState) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val freqs = SmartAudioEnhancerConfig.EQ_CENTER_FREQUENCIES_HZ
        val gains = SmartAudioEnhancerConfig.computeBandGainsDb(state)

        val dp = dynamicsProcessing ?: run {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                1,
                true,
                freqs.size,
                true,
                1,
                false,
                0,
                true
            ).build()
            DynamicsProcessing(0, sessionId, cfg).also { dynamicsProcessing = it }
        }

        val eq = dp.getPostEqByChannelIndex(0)
        eq.isEnabled = true
        for (i in freqs.indices) {
            val band = eq.getBand(i)
            band.isEnabled = true
            band.cutoffFrequency = freqs[i]
            band.gain = gains[i]
            eq.setBand(i, band)
        }
        dp.setPostEqAllChannelsTo(eq)

        val mbc = dp.getMbcByChannelIndex(0)
        mbc.isEnabled = state.nightModeEnabled
        val mbcBand = mbc.getBand(0)
        mbcBand.isEnabled = state.nightModeEnabled
        mbcBand.cutoffFrequency = 18_000f
        if (state.nightModeEnabled) {
            mbcBand.threshold = SmartAudioEnhancerConfig.NIGHT_THRESHOLD_DB
            mbcBand.ratio = SmartAudioEnhancerConfig.NIGHT_COMPRESSION_RATIO
            mbcBand.attackTime = SmartAudioEnhancerConfig.NIGHT_ATTACK_MS
            mbcBand.releaseTime = SmartAudioEnhancerConfig.NIGHT_RELEASE_MS
            mbcBand.postGain = SmartAudioEnhancerConfig.NIGHT_POST_GAIN_DB
        } else {
            mbcBand.postGain = 0f
            mbcBand.ratio = 1f
        }
        mbc.setBand(0, mbcBand)
        dp.setMbcAllChannelsTo(mbc)

        dp.setInputGainAllChannelsTo(if (state.nightModeEnabled) 2.5f else 0f)
        dp.enabled = true
    }

    private fun applyLegacyFallback(sessionId: Int, state: SmartAudioEnhancerState) {
        runCatching {
            val eq = legacyEqualizer ?: Equalizer(0, sessionId).also { legacyEqualizer = it }
            val numBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            for (b in 0 until numBands) {
                val centerKhz = eq.getCenterFreq(b.toShort()) / 1_000_000f
                var boostMb = 0
                if (state.voiceBoostEnabled && centerKhz in 0.9f..4.2f) boostMb += 500
                if (state.nightModeEnabled && centerKhz < 0.25f) boostMb -= 300
                if (state.nightModeEnabled && centerKhz in 0.8f..3.6f) boostMb += 250
                eq.setBandLevel(b.toShort(), boostMb.coerceIn(minMb, maxMb).toShort())
            }
            eq.enabled = true
        }
        runCatching {
            val le = fallbackLoudness ?: LoudnessEnhancer(sessionId).also { fallbackLoudness = it }
            le.setTargetGain(if (state.nightModeEnabled) 450 else 0)
            le.enabled = state.nightModeEnabled
        }
    }

    private fun disableActiveEffects() {
        runCatching { dynamicsProcessing?.enabled = false }
        runCatching { legacyEqualizer?.enabled = false }
        runCatching { fallbackLoudness?.enabled = false }
    }

    fun release() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { legacyEqualizer?.release() }
        runCatching { fallbackLoudness?.release() }
        dynamicsProcessing = null
        legacyEqualizer = null
        fallbackLoudness = null
        boundSessionId = 0
    }
}
