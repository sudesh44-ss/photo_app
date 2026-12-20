package com.example.photo.engine.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class VideoQualityOption(
    val targetHeight: Int?,
    val pillLabel: String,
    val title: String,
    val subtitle: String,
    val maxBitrateBps: Int?
) {
    AUTO(null, "Auto", "Auto (Recommended)", "Best available quality for current playback", null),
    UHD_4K(2160, "4K", "4K (2160p)", "Ultra HD", 35_000_000),
    QHD_2K(1440, "1440p", "2K (1440p)", "Quad HD", 16_000_000),
    FHD_1080(1080, "1080p", "1080p", "Full HD", 8_000_000),
    HD_720(720, "720p", "720p", "HD", 4_500_000),
    SD_480(480, "480p", "480p", "Standard", 2_000_000),
    SD_360(360, "360p", "360p", "Data Saver", 1_000_000),
    LD_240(240, "240p", "240p", "Low", 550_000),
    LD_144(144, "144p", "144p", "Ultra Low", 300_000)
}

data class AppliedVideoQualityResult(
    val matchedExactTrack: Boolean,
    val downscaleFactor: Float,
    val blurRadiusPx: Float
)

/**
 * Pure & Media3 controller for adaptive track selection (HLS/DASH/Cloud/MKV)
 * and real-time single-track resolution scaling for local MP4/MKV videos.
 */
@OptIn(UnstableApi::class)
object VideoQualityController {

    private const val SOURCE_HEIGHT_TOLERANCE_PX = 16

    fun resolveCanonicalShortEdge(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 0
        return min(width, height)
    }

    fun resolveEffectiveSourceMaxShortEdge(
        nativeShortEdgePx: Int,
        availableTrackShortEdges: List<Int>
    ): Int {
        return max(nativeShortEdgePx.coerceAtLeast(0), availableTrackShortEdges.maxOrNull() ?: 0)
    }

    fun isOptionAvailable(
        option: VideoQualityOption,
        sourceMaxShortEdgePx: Int,
        availableTrackShortEdges: List<Int>
    ): Boolean {
        val target = option.targetHeight ?: return true
        if (availableTrackShortEdges.size > 1) {
            val hasNearbyTrack = availableTrackShortEdges.any { trackH ->
                trackH in (target * 0.88f).roundToInt()..(target * 1.06f).roundToInt()
            }
            if (hasNearbyTrack) return true
        }
        if (sourceMaxShortEdgePx <= 0) return true
        return target <= sourceMaxShortEdgePx + SOURCE_HEIGHT_TOLERANCE_PX
    }

    fun computeRenderDownscaleFactor(
        selected: VideoQualityOption,
        sourceNativeShortEdgePx: Int,
        isMultiTrackStream: Boolean,
        matchedExactTrack: Boolean
    ): Float {
        val target = selected.targetHeight ?: return 1.0f
        if (sourceNativeShortEdgePx <= 0) return 1.0f
        if (isMultiTrackStream && matchedExactTrack) return 1.0f
        if (target >= sourceNativeShortEdgePx) return 1.0f
        return (target.toFloat() / sourceNativeShortEdgePx.toFloat()).coerceIn(0.12f, 1.0f)
    }

    fun computeBlurRadiusForDownscale(downscaleFactor: Float): Float {
        if (downscaleFactor >= 0.92f) return 0f
        return ((1.0f - downscaleFactor) * 4.2f).coerceIn(0.4f, 3.8f)
    }

    fun extractVideoTrackShortEdges(tracks: Tracks): List<Int> {
        val edges = LinkedHashSet<Int>()
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val fmt = group.getTrackFormat(i)
                val shortEdge = resolveCanonicalShortEdge(fmt.width, fmt.height)
                if (shortEdge > 0) edges += shortEdge
            }
        }
        return edges.sortedDescending()
    }

    fun applyQualityToPlayer(
        player: ExoPlayer,
        trackSelector: DefaultTrackSelector?,
        option: VideoQualityOption,
        nativeWidth: Int,
        nativeHeight: Int,
        currentTracks: Tracks?
    ): AppliedVideoQualityResult {
        val targetShort = option.targetHeight
        val availableEdges = if (currentTracks != null) extractVideoTrackShortEdges(currentTracks) else emptyList()
        val isMultiTrack = availableEdges.size > 1
        val nativeShort = resolveEffectiveSourceMaxShortEdge(
            resolveCanonicalShortEdge(nativeWidth, nativeHeight),
            availableEdges
        )

        var matchedExactTrack = false
        val builder = (trackSelector?.parameters ?: player.trackSelectionParameters).buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)

        if (targetShort == null) {
            builder
                .clearVideoSizeConstraints()
                .setMaxVideoBitrate(Int.MAX_VALUE)
        } else {
            // Compute orientation-safe (maxW, maxH) ceiling so both Landscape and Portrait reels honor short-edge cap
            val aspect = if (nativeWidth > 0 && nativeHeight > 0) {
                nativeWidth.toFloat() / nativeHeight.toFloat()
            } else {
                16f / 9f
            }
            val (maxW, maxH) = if (aspect >= 1f) {
                (targetShort * aspect).roundToInt().coerceAtLeast(targetShort) to targetShort
            } else {
                targetShort to (targetShort / aspect).roundToInt().coerceAtLeast(targetShort)
            }

            builder.setMaxVideoSize(maxW, maxH)
            option.maxBitrateBps?.let { builder.setMaxVideoBitrate(it) }

            if (currentTracks != null && isMultiTrack) {
                var bestGroup: androidx.media3.common.TrackGroup? = null
                var bestIndex = -1
                var bestDelta = Int.MAX_VALUE
                for (group in currentTracks.groups) {
                    if (group.type != C.TRACK_TYPE_VIDEO) continue
                    for (i in 0 until group.length) {
                        if (!group.isTrackSupported(i)) continue
                        val fmt = group.getTrackFormat(i)
                        val trackShort = resolveCanonicalShortEdge(fmt.width, fmt.height)
                        if (trackShort <= 0) continue
                        val delta = abs(trackShort - targetShort)
                        if (trackShort <= targetShort + SOURCE_HEIGHT_TOLERANCE_PX && delta < bestDelta) {
                            bestDelta = delta
                            bestGroup = group.mediaTrackGroup
                            bestIndex = i
                        }
                    }
                }
                if (bestGroup != null && bestIndex >= 0 && bestDelta <= (targetShort * 0.2f).roundToInt()) {
                    builder.setOverrideForType(TrackSelectionOverride(bestGroup, bestIndex))
                    matchedExactTrack = true
                }
            }
        }

        val updated = builder.build()
        player.trackSelectionParameters = updated

        val downscale = computeRenderDownscaleFactor(
            selected = option,
            sourceNativeShortEdgePx = nativeShort,
            isMultiTrackStream = isMultiTrack,
            matchedExactTrack = matchedExactTrack
        )
        val blurPx = if (option == VideoQualityOption.AUTO || matchedExactTrack) {
            0f
        } else {
            computeBlurRadiusForDownscale(downscale)
        }
        return AppliedVideoQualityResult(
            matchedExactTrack = matchedExactTrack,
            downscaleFactor = downscale,
            blurRadiusPx = blurPx
        )
    }

    private val GOOGLE_PHOTOS_STREAM_TAG_REGEX = Regex("=(?:dv|m18|m22|m37)$")

    fun isGooglePhotosVideoCdnUrl(url: String): Boolean {
        if (url.isBlank()) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        if (url.contains("googleapis.com/drive/")) return false
        return url.contains("googleusercontent.com") || GOOGLE_PHOTOS_STREAM_TAG_REGEX.containsMatchIn(url.trimEnd('/'))
    }

    fun resolveGooglePhotosQualityUrl(
        baseStreamUrl: String,
        option: VideoQualityOption
    ): String {
        val trimmed = baseStreamUrl.trimEnd('/')
        if (!isGooglePhotosVideoCdnUrl(trimmed)) return baseStreamUrl
        val targetTag = when (option) {
            VideoQualityOption.LD_144,
            VideoQualityOption.LD_240,
            VideoQualityOption.SD_360 -> "=m18"
            VideoQualityOption.SD_480,
            VideoQualityOption.HD_720 -> "=m22"
            VideoQualityOption.FHD_1080,
            VideoQualityOption.QHD_2K,
            VideoQualityOption.UHD_4K,
            VideoQualityOption.AUTO -> "=dv"
        }
        val stripped = trimmed.replace(GOOGLE_PHOTOS_STREAM_TAG_REGEX, "")
        return "$stripped$targetTag"
    }

    fun preserveRequestedQualityTag(
        refreshedDvUrl: String,
        requestedUrl: String
    ): String {
        if (!isGooglePhotosVideoCdnUrl(refreshedDvUrl)) return refreshedDvUrl
        val match = GOOGLE_PHOTOS_STREAM_TAG_REGEX.find(requestedUrl.trimEnd('/'))?.value
        if (match == null || match == "=dv") return refreshedDvUrl
        val stripped = refreshedDvUrl.trimEnd('/').replace(GOOGLE_PHOTOS_STREAM_TAG_REGEX, "")
        return "$stripped$match"
    }
}
