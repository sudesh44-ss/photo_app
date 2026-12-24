package com.example.photo.engine.player

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Monitors continuous video frame drops over a sliding 3-second window.
 * When dropped frames exceed 20% of expected source frames on a high-resolution
 * local video (>= 1080p) and no proxy is active yet, surfaces a non-intrusive
 * recovery suggestion to switch to a smooth 720p hardware-friendly copy.
 */
data class LagSuggestion(
    val mediaKey: String,
    val targetHeight: Int,
    val message: String,
    val droppedFramesInWindow: Int,
    val thresholdFrames: Int
)

class PlaybackHealthMonitor(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val dropRatioThreshold: Float = DEFAULT_DROP_RATIO_THRESHOLD
) {
    private data class DropSample(val timestampMs: Long, val count: Int)

    private val samples = ArrayDeque<DropSample>()
    private val dismissedMediaKeys = mutableSetOf<String>()

    private var activeMediaKey: String? = null
    private var currentEffectiveHeightPx: Int = 0
    private var sourceFps: Float = 30f
    private var isProxyActive: Boolean = false
    private var isLocalPlayback: Boolean = true
    private var activeSuggestion: LagSuggestion? = null

    fun startSession(
        mediaKey: String,
        effectiveHeightPx: Int,
        sourceFps: Float,
        isProxyActive: Boolean,
        isLocalPlayback: Boolean = true
    ): LagSuggestion? {
        if (activeMediaKey != mediaKey) {
            samples.clear()
        }
        activeMediaKey = mediaKey
        currentEffectiveHeightPx = effectiveHeightPx
        this.sourceFps = if (sourceFps in 10f..240f) sourceFps else 30f
        this.isProxyActive = isProxyActive
        this.isLocalPlayback = isLocalPlayback
        if (isProxyActive || effectiveHeightPx < MIN_SUGGESTION_SOURCE_HEIGHT) {
            activeSuggestion = null
        }
        return activeSuggestion
    }

    fun updateSessionSpecs(
        effectiveHeightPx: Int,
        sourceFps: Float,
        isProxyActive: Boolean
    ): LagSuggestion? {
        currentEffectiveHeightPx = effectiveHeightPx
        if (sourceFps in 10f..240f) {
            this.sourceFps = sourceFps
        }
        this.isProxyActive = isProxyActive
        if (isProxyActive || effectiveHeightPx < MIN_SUGGESTION_SOURCE_HEIGHT) {
            samples.clear()
            activeSuggestion = null
        }
        return activeSuggestion
    }

    /**
     * Records newly dropped frames from Media3 AnalyticsListener.onDroppedVideoFrames.
     * Returns the current active [LagSuggestion] if threshold was exceeded, else null.
     */
    fun recordDroppedFrames(count: Int, nowMs: Long): LagSuggestion? {
        val mediaKey = activeMediaKey ?: return null
        if (count <= 0) return activeSuggestion
        if (isProxyActive || currentEffectiveHeightPx < MIN_SUGGESTION_SOURCE_HEIGHT) {
            return null
        }
        if (dismissedMediaKeys.contains(mediaKey)) {
            return null
        }

        samples.addLast(DropSample(nowMs, count))
        pruneOldSamples(nowMs)

        val totalDropped = samples.sumOf { it.count }
        val expectedFramesInWindow = sourceFps * (windowMs / 1000f)
        val thresholdFrames = max(MIN_DROPPED_FRAMES_FLOOR, (expectedFramesInWindow * dropRatioThreshold).roundToInt())

        if (totalDropped >= thresholdFrames) {
            val lagLabel = if (isLocalPlayback) {
                "Decoder/rendering lag detected • Switch to Smooth ${RECOMMENDED_PROXY_HEIGHT}p"
            } else {
                "Playback lag detected • Lower quality to ${RECOMMENDED_PROXY_HEIGHT}p"
            }
            val suggestion = LagSuggestion(
                mediaKey = mediaKey,
                targetHeight = RECOMMENDED_PROXY_HEIGHT,
                message = lagLabel,
                droppedFramesInWindow = totalDropped,
                thresholdFrames = thresholdFrames
            )
            activeSuggestion = suggestion
        }
        return activeSuggestion
    }

    fun dismissSuggestion(mediaKey: String? = activeMediaKey) {
        if (!mediaKey.isNullOrBlank()) {
            dismissedMediaKeys.add(mediaKey)
        }
        activeSuggestion = null
        samples.clear()
    }

    fun clearCurrentSamples() {
        samples.clear()
        activeSuggestion = null
    }

    fun currentSuggestion(): LagSuggestion? = activeSuggestion

    private fun pruneOldSamples(nowMs: Long) {
        val cutoff = nowMs - windowMs
        while (samples.isNotEmpty() && samples.first().timestampMs < cutoff) {
            samples.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3_000L
        const val DEFAULT_DROP_RATIO_THRESHOLD = 0.20f
        const val MIN_DROPPED_FRAMES_FLOOR = 15
        const val VLC_PACKAGE_NAME = "org.videolan.vlc"

        /**
         * True when Android fell back to a software AV1 decoder (e.g. `c2.android.av1-dav1d.decoder`)
         * on high-resolution video where mid-range CPUs frequently stall or drop frames.
         */
        fun isSoftwareAv1HighRes(decoderName: String?, heightPx: Int): Boolean {
            if (decoderName.isNullOrBlank() || heightPx < 1080) return false
            val lower = decoderName.lowercase()
            return lower.contains("av1") &&
                (lower.startsWith("c2.android.") || lower.contains("dav1d") || lower.contains("sw"))
        }

        fun softwareAv1WarningMessage(heightPx: Int): String {
            val res = if (heightPx >= 2160) "4K" else "${heightPx}p"
            return "Using software AV1 decoding for $res (no hardware AV1 on this device)."
        }
        const val MIN_SUGGESTION_SOURCE_HEIGHT = 1080
        const val RECOMMENDED_PROXY_HEIGHT = 720
    }
}
