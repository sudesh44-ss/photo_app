package com.example.photo.engine.player

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale
import kotlin.math.roundToInt

data class CodecCapabilitySummary(
    val mimeType: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFrameRate: Int,
    val supports10BitHdr: Boolean,
    val isHardwareAccelerated: Boolean
)

data class DeviceHardwareCapabilities(
    val codecsByMime: Map<String, CodecCapabilitySummary> = emptyMap(),
    val displaySupportsHdr: Boolean = false
) {
    fun supportsHardwareVideo(
        mimeType: String?,
        width: Int,
        height: Int,
        fps: Float = 30f
    ): Boolean {
        if (mimeType.isNullOrBlank()) return true
        val summary = codecsByMime[mimeType.lowercase(Locale.ROOT)] ?: return false
        if (!summary.isHardwareAccelerated) return false
        val longEdge = maxOf(width, height)
        val shortEdge = minOf(width, height)
        val maxLong = maxOf(summary.maxWidth, summary.maxHeight)
        val maxShort = minOf(summary.maxWidth, summary.maxHeight)
        val resOk = longEdge <= 0 || maxLong <= 0 || (longEdge <= maxLong && shortEdge <= maxShort)
        val fpsOk = fps <= 0f || summary.maxFrameRate <= 0 || fps <= summary.maxFrameRate * 1.05f
        return resOk && fpsOk
    }
}

data class StreamPlaybackTelemetry(
    val activeDecoderBadge: String = "Auto",
    val videoCodec: String = "",
    val audioCodec: String = "",
    val resolutionLabel: String = "",
    val fpsLabel: String = "",
    val bitrateLabel: String = "",
    val colorDepthLabel: String = "",
    val droppedFrames: Int = 0,
    val bufferedMs: Long = 0L,
    val recommendationNote: String = ""
) {
    fun formatCompactSummary(): String = buildList {
        add(activeDecoderBadge)
        if (videoCodec.isNotBlank()) add(videoCodec)
        if (resolutionLabel.isNotBlank()) add(resolutionLabel)
        if (fpsLabel.isNotBlank()) add(fpsLabel)
        if (bitrateLabel.isNotBlank()) add(bitrateLabel)
        if (colorDepthLabel.isNotBlank()) add(colorDepthLabel)
        if (audioCodec.isNotBlank()) add("Audio: $audioCodec")
        if (droppedFrames > 0) add("Drop: $droppedFrames")
        if (bufferedMs > 0L) add("Buf: ${(bufferedMs / 1000f).let { String.format(Locale.US, "%.1fs", it) }}")
    }.joinToString(" • ")
}

/**
 * Queries hardware [MediaCodecList] & display HDR capabilities once and inspects active
 * Media3 [Tracks] to power intelligent `HW -> SW (FFmpeg)` routing and live `Stats for Nerds`.
 */
@OptIn(UnstableApi::class)
object DeviceCodecCapabilityProbe {

    @Volatile
    private var cachedCapabilities: DeviceHardwareCapabilities? = null

    fun probeDeviceCapabilities(context: Context): DeviceHardwareCapabilities {
        cachedCapabilities?.let { return it }
        val map = LinkedHashMap<String, CodecCapabilitySummary>()
        runCatching {
            val codecInfos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in codecInfos) {
                if (info.isEncoder) continue
                val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    val name = info.name.lowercase(Locale.ROOT)
                    !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains("ffmpeg")
                }
                for (type in info.supportedTypes) {
                    val lowerType = type.lowercase(Locale.ROOT)
                    if (!lowerType.startsWith("video/") && !lowerType.startsWith("audio/")) continue
                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                    val vCaps = caps.videoCapabilities
                    val maxW = vCaps?.supportedWidths?.upper ?: 0
                    val maxH = vCaps?.supportedHeights?.upper ?: 0
                    val maxFps = vCaps?.supportedFrameRates?.upper ?: 0
                    val hasHdr = caps.profileLevels.any { pl ->
                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                            pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR)
                    }
                    val existing = map[lowerType]
                    val nextSummary = CodecCapabilitySummary(
                        mimeType = lowerType,
                        maxWidth = maxOf(existing?.maxWidth ?: 0, maxW),
                        maxHeight = maxOf(existing?.maxHeight ?: 0, maxH),
                        maxFrameRate = maxOf(existing?.maxFrameRate ?: 0, maxFps),
                        supports10BitHdr = (existing?.supports10BitHdr == true) || hasHdr,
                        isHardwareAccelerated = (existing?.isHardwareAccelerated == true) || isHw
                    )
                    if (existing == null || (!existing.isHardwareAccelerated && isHw) || nextSummary.maxWidth > existing.maxWidth) {
                        map[lowerType] = nextSummary
                    }
                }
            }
        }
        val hdrDisplay = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                val display: Display? = dm?.getDisplay(Display.DEFAULT_DISPLAY)
                val hdrTypes = display?.hdrCapabilities?.supportedHdrTypes
                hdrTypes != null && hdrTypes.isNotEmpty()
            } else false
        }.getOrDefault(false)

        return DeviceHardwareCapabilities(
            codecsByMime = map,
            displaySupportsHdr = hdrDisplay
        ).also { cachedCapabilities = it }
    }

    /**
     * Pure JVM-testable decoder routing recommender.
     */
    fun recommendDecoderMode(
        videoMimeType: String?,
        width: Int,
        height: Int,
        frameRate: Float,
        audioMimeType: String?,
        hwCapabilities: DeviceHardwareCapabilities
    ): VideoDecoderMode {
        val hwOk = hwCapabilities.supportsHardwareVideo(videoMimeType, width, height, frameRate)
        val audioNeedsSw = audioMimeType?.lowercase(Locale.ROOT)?.let { mime ->
            (mime.contains("ac3") || mime.contains("ec3") || mime.contains("dts") || mime.contains("truehd")) &&
                hwCapabilities.codecsByMime[mime]?.isHardwareAccelerated != true
        } ?: false
        return when {
            !hwOk -> VideoDecoderMode.SOFTWARE
            audioNeedsSw -> VideoDecoderMode.AUTO
            else -> VideoDecoderMode.AUTO
        }
    }

    fun buildTelemetrySnapshot(
        tracks: Tracks?,
        decoderMode: VideoDecoderMode,
        videoDecoderName: String?,
        audioDecoderName: String?,
        droppedFrames: Int,
        bufferedMs: Long,
        hwCapabilities: DeviceHardwareCapabilities? = null
    ): StreamPlaybackTelemetry {
        var videoFormat: Format? = null
        var audioFormat: Format? = null
        if (tracks != null) {
            for (group in tracks.groups) {
                for (i in 0 until group.length) {
                    if (!group.isTrackSelected(i)) continue
                    val fmt = group.getTrackFormat(i)
                    if (group.type == C.TRACK_TYPE_VIDEO && videoFormat == null) videoFormat = fmt
                    if (group.type == C.TRACK_TYPE_AUDIO && audioFormat == null) audioFormat = fmt
                }
            }
        }
        val isSwActive = decoderMode == VideoDecoderMode.SOFTWARE ||
            (videoDecoderName?.contains("ffmpeg", ignoreCase = true) == true) ||
            (videoDecoderName?.contains("c2.android", ignoreCase = true) == true) ||
            (audioDecoderName?.contains("ffmpeg", ignoreCase = true) == true)
        val decoderBadge = when {
            decoderMode == VideoDecoderMode.SOFTWARE || videoDecoderName?.contains("ffmpeg", ignoreCase = true) == true ->
                "SW (FFmpeg)"
            isSwActive -> "SW Hybrid"
            else -> "HW (${decoderMode.badge})"
        }
        val vCodec = videoFormat?.let { fmt ->
            val spec = UniversalPlayerFactory.extractTechnicalSpec(
                filename = "",
                width = fmt.width,
                height = fmt.height,
                sampleMimeType = fmt.sampleMimeType,
                codecs = fmt.codecs
            )
            spec.codecLabel
        }.orEmpty()
        val aCodec = audioFormat?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US).orEmpty()
        val resLabel = videoFormat?.let {
            if (it.width > 0 && it.height > 0) "${it.width}×${it.height}" else ""
        }.orEmpty()
        val fpsLabel = videoFormat?.frameRate?.takeIf { it > 1f }?.let { "${it.roundToInt()}fps" }.orEmpty()
        val totalBitrate = (videoFormat?.bitrate?.takeIf { it > 0 } ?: 0) + (audioFormat?.bitrate?.takeIf { it > 0 } ?: 0)
        val bitrateLabel = if (totalBitrate > 0) "${(totalBitrate / 1000f).roundToInt()} kbps" else ""
        val isHdr = videoFormat?.colorInfo?.let { ci ->
            ci.colorTransfer == C.COLOR_TRANSFER_ST2084 || ci.colorTransfer == C.COLOR_TRANSFER_HLG
        } == true
        val colorDepth = when {
            isHdr && hwCapabilities?.displaySupportsHdr == false -> "10-bit HDR -> SDR"
            isHdr -> "10-bit HDR"
            videoFormat != null -> "8-bit"
            else -> ""
        }
        return StreamPlaybackTelemetry(
            activeDecoderBadge = decoderBadge,
            videoCodec = vCodec,
            audioCodec = aCodec,
            resolutionLabel = resLabel,
            fpsLabel = fpsLabel,
            bitrateLabel = bitrateLabel,
            colorDepthLabel = colorDepth,
            droppedFrames = droppedFrames.coerceAtLeast(0),
            bufferedMs = bufferedMs.coerceAtLeast(0L)
        )
    }
}
