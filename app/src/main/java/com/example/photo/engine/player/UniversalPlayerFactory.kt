package com.example.photo.engine.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.Rational
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.photo.R
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class DoubleTapZone {
    LEFT_REWIND,
    CENTER_TOGGLE_PLAY_PAUSE,
    RIGHT_FORWARD
}

enum class VerticalSwipeZone {
    LEFT_BRIGHTNESS,
    RIGHT_VOLUME
}

enum class PlayerVerticalGestureZone {
    LEFT_BRIGHTNESS,
    CENTER_OR_BOTTOM_DRAWER,
    RIGHT_VOLUME
}

enum class VideoAspectOption(
    val label: String,
    val resizeMode: Int,
    val forcedRatio: Float?
) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT, null),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_ZOOM, null),
    STRETCH("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL, null),
    RATIO_16_9("16:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 16f / 9f),
    RATIO_9_16("9:16", AspectRatioFrameLayout.RESIZE_MODE_FILL, 9f / 16f),
    RATIO_4_3("4:3", AspectRatioFrameLayout.RESIZE_MODE_FILL, 4f / 3f),
    RATIO_1_1("1:1", AspectRatioFrameLayout.RESIZE_MODE_FILL, 1f),
    RATIO_21_9("21:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 21f / 9f);

    fun next(): VideoAspectOption = when (this) {
        FIT -> FILL
        FILL -> RATIO_16_9
        RATIO_16_9 -> RATIO_9_16
        RATIO_9_16 -> RATIO_4_3
        RATIO_4_3 -> RATIO_1_1
        RATIO_1_1 -> RATIO_21_9
        RATIO_21_9 -> STRETCH
        STRETCH -> FIT
    }
}

enum class VideoLoopMode(
    val label: String,
    val shortLabel: String,
    val exoRepeatMode: Int
) {
    OFF("Loop: Off", "Loop", Player.REPEAT_MODE_OFF),
    ONE("Loop: Current Video", "Loop 1", Player.REPEAT_MODE_ONE),
    ALL("Loop: All Videos", "Loop All", Player.REPEAT_MODE_ALL);

    fun next(): VideoLoopMode = when (this) {
        OFF -> ONE
        ONE -> ALL
        ALL -> OFF
    }
}

enum class SleepTimerMode {
    OFF,
    MINUTES,
    END_OF_VIDEO
}

enum class SubtitleTextSize(
    val label: String,
    val spValue: Float
) {
    SMALL("Small", 14f),
    NORMAL("Normal", 18f),
    LARGE("Large", 24f)
}

enum class VideoDecoderMode(
    val label: String,
    val badge: String
) {
    AUTO("Auto (HW + SW Fallback)", "Auto"),
    HARDWARE("Hardware (HW)", "HW"),
    SOFTWARE("Software (SW / FFmpeg)", "SW")
}

data class VideoTechnicalSpec(
    val container: String,
    val resolutionLabel: String,
    val codecLabel: String,
    val aspectLabel: String
) {
    val badgeSummary: String
        get() = listOf(container, resolutionLabel, codecLabel)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
}

data class MediaTrackChoice(
    val group: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean
)

/**
 * Factory and pure metadata helpers for Glimpse's Universal Media3 + FFmpeg Video Player.
 * Supports MP4, MKV, AVI, MOV, WMV, FLV, WebM, MPEG/MPG, 3GP, TS, M4V, VOB, H.264, HEVC,
 * AV1, VP9, MPEG-2, ProRes, AC3, EAC3, DTS, and multi-aspect / high-res streams.
 */
@OptIn(UnstableApi::class)
object UniversalPlayerFactory {

    const val SKIP_INTERVAL_MS = 15_000L
    const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
    const val MIN_VIDEO_ZOOM = 1.0f
    const val MAX_VIDEO_ZOOM = 8.0f
    const val ZOOM_RESET_SNAP_THRESHOLD = 1.04f
    const val FILL_SNAP_TOLERANCE = 0.06f
    const val BRIGHTNESS_MIN = 0.01f
    const val BRIGHTNESS_MAX = 1.0f
    const val MAX_BOOSTED_VOLUME_FRACTION = 2.0f
    const val MAX_LOUDNESS_GAIN_MB = 1500
    const val SLEEP_MIN_MINUTES = 1
    const val SLEEP_MAX_MINUTES = 180
    const val VERTICAL_SWIPE_DRAG_FRACTION = 0.65f
    const val VERTICAL_DOMINANCE_RATIO = 1.3f
    const val ADAPTIVE_MIN_BUFFER_MS = 8_000
    const val ADAPTIVE_MAX_BUFFER_MS = 20_000
    const val ADAPTIVE_PLAYBACK_BUFFER_MS = 1_000
    const val ADAPTIVE_REBUFFER_MS = 2_000
    const val ADAPTIVE_TARGET_BUFFER_BYTES = 32 * 1024 * 1024
    const val LOCAL_MIN_BUFFER_MS = 4_000
    const val LOCAL_MAX_BUFFER_MS = 15_000
    const val LOCAL_PLAYBACK_BUFFER_MS = 500
    const val LOCAL_REBUFFER_MS = 1_000
    const val MIN_AUDIO_SYNC_OFFSET_MS = -2_000L
    const val MAX_AUDIO_SYNC_OFFSET_MS = 2_000L
    const val AUDIO_SYNC_STEP_MS = 50L
    const val ACTION_PIP_CONTROL = "com.example.photo.action.PIP_VIDEO_CONTROL"
    const val EXTRA_PIP_COMMAND = "pip_command"
    const val PIP_CMD_PREVIOUS = 1
    const val PIP_CMD_PLAY_PAUSE = 2
    const val PIP_CMD_NEXT = 3

    val SUPPORTED_VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm",
        "mpeg", "mpg", "3gp", "ts", "mts", "m2ts", "m4v",
        "vob", "asf", "ogg", "ogv", "ogm", "divx", "mxf",
        "rm", "rmvb", "nut", "dvr-ms"
    )

    val PLAYBACK_SPEEDS = listOf(
        0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f
    )

    fun isSupportedVideoFilename(filename: String?, mimeType: String? = null): Boolean {
        if (!mimeType.isNullOrBlank() && mimeType.startsWith("video/", ignoreCase = true)) {
            return true
        }
        val cleanName = filename?.substringBefore('?')?.substringBefore('#').orEmpty()
        val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in SUPPORTED_VIDEO_EXTENSIONS || ext == "m3u8" || ext == "mpd"
    }

    fun isValidNetworkStreamUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.length < 10 || trimmed.contains(' ')) return false
        val lower = trimmed.lowercase(Locale.US)
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("mms://")
    }

    const val FULLSCREEN_HUD_AUTO_HIDE_MS = 12_000L
    const val DOUBLE_TAP_SEEK_MS = 15_000L

    /**
     * Inflates a TextureView-backed Media3 [PlayerView] (`R.layout.view_glimpse_player` with
     * `app:surface_type="texture_view"`) so rounded-corner card clipping, smooth Compose transforms,
     * and orientation changes render without SurfaceView corner-punching or clipping glitches.
     */
    @OptIn(UnstableApi::class)
    fun inflateTexturePlayerView(
        context: Context,
        resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
        shutterColor: Int = android.graphics.Color.BLACK,
        keepContentOnReset: Boolean = false
    ): PlayerView {
        val inflated = runCatching {
            LayoutInflater.from(context).inflate(R.layout.view_glimpse_player, null, false) as PlayerView
        }.getOrNull()
        return (inflated ?: PlayerView(context)).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            setShutterBackgroundColor(shutterColor)
            setKeepContentOnPlayerReset(keepContentOnReset)
            this.resizeMode = resizeMode
        }
    }

    fun resolveDoubleTapSeekDeltaMs(
        tapX: Float,
        containerWidth: Float,
        seekStepMs: Long = DOUBLE_TAP_SEEK_MS
    ): Long {
        if (containerWidth <= 0f) return seekStepMs
        return if (tapX < containerWidth * 0.5f) -seekStepMs else seekStepMs
    }

    fun resolveExoRepeatMode(loopMode: VideoLoopMode): Int = when (loopMode) {
        VideoLoopMode.ONE -> Player.REPEAT_MODE_ONE
        VideoLoopMode.OFF, VideoLoopMode.ALL -> Player.REPEAT_MODE_OFF
    }

    fun resolveExtensionRendererMode(mode: VideoDecoderMode): Int = when (mode) {
        VideoDecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        VideoDecoderMode.HARDWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        VideoDecoderMode.SOFTWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
    }

    fun shouldTriggerAutoSoftwareDecoderFallback(
        currentMode: VideoDecoderMode,
        alreadyAttemptedForItem: Boolean
    ): Boolean = !alreadyAttemptedForItem && currentMode != VideoDecoderMode.SOFTWARE

    fun resolveMediaCodecSelector(mode: VideoDecoderMode): MediaCodecSelector {
        if (mode == VideoDecoderMode.AUTO) return MediaCodecSelector.DEFAULT
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val allCodecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            val filtered = when (mode) {
                VideoDecoderMode.HARDWARE -> allCodecs.filter { it.hardwareAccelerated || !it.softwareOnly }
                VideoDecoderMode.SOFTWARE -> allCodecs.filter {
                    it.softwareOnly ||
                        !it.hardwareAccelerated ||
                        it.name.startsWith("c2.android.", ignoreCase = true) ||
                        it.name.startsWith("OMX.google.", ignoreCase = true)
                }
                VideoDecoderMode.AUTO -> allCodecs
            }
            // Fall back to allCodecs when a codec family is absent on-device so playback never black-screens.
            filtered.ifEmpty { allCodecs }
        }
    }

    fun extractTechnicalSpec(
        filename: String,
        width: Int,
        height: Int,
        sampleMimeType: String? = null,
        codecs: String? = null
    ): VideoTechnicalSpec {
        val ext = filename.substringAfterLast('.', "").uppercase(Locale.US)
        val container = when {
            ext in SUPPORTED_VIDEO_EXTENSIONS.map { it.uppercase(Locale.US) } -> when (ext) {
                "MPG" -> "MPEG"
                else -> ext
            }
            sampleMimeType?.contains("matroska", ignoreCase = true) == true -> "MKV"
            sampleMimeType?.contains("webm", ignoreCase = true) == true -> "WEBM"
            sampleMimeType?.contains("quicktime", ignoreCase = true) == true -> "MOV"
            else -> "VIDEO"
        }

        val longEdge = max(width, height)
        val shortEdge = min(width, height)
        val resLabel = when {
            longEdge >= 7680 || shortEdge >= 4320 -> "8K"
            longEdge >= 3840 || shortEdge >= 2160 -> "4K"
            longEdge >= 2560 || shortEdge >= 1440 -> "1440p"
            longEdge >= 1920 || shortEdge >= 1080 -> "1080p"
            longEdge >= 1280 || shortEdge >= 720 -> "720p"
            longEdge >= 854 || shortEdge >= 480 -> "480p"
            shortEdge > 0 -> "${shortEdge}p"
            else -> ""
        }

        val rawCodec = "${codecs.orEmpty()} ${sampleMimeType.orEmpty()}".lowercase(Locale.US)
        val codecLabel = when {
            rawCodec.contains("av01") || rawCodec.contains("av1") -> "AV1"
            rawCodec.contains("hevc") || rawCodec.contains("hvc") || rawCodec.contains("hev") || rawCodec.contains("h265") -> "HEVC"
            rawCodec.contains("avc") || rawCodec.contains("h264") -> "H.264"
            rawCodec.contains("vp9") || rawCodec.contains("vp09") -> "VP9"
            rawCodec.contains("vp8") -> "VP8"
            rawCodec.contains("mp2v") || rawCodec.contains("mpeg2") -> "MPEG-2"
            rawCodec.contains("divx") -> "DivX"
            rawCodec.contains("xvid") -> "Xvid"
            rawCodec.contains("wmv") || rawCodec.contains("vc1") -> "WMV / VC-1"
            rawCodec.contains("theora") -> "Theora"
            rawCodec.contains("prores") || rawCodec.contains("apch") || rawCodec.contains("apcn") -> "ProRes"
            rawCodec.contains("cfhd") -> "CineForm"
            rawCodec.contains("mp4v") -> "MPEG-4"
            !sampleMimeType.isNullOrBlank() -> sampleMimeType.substringAfter('/').uppercase(Locale.US)
            else -> ""
        }

        val aspectLabel = if (width > 0 && height > 0) {
            val ratio = width.toFloat() / height.toFloat()
            when {
                kotlin.math.abs(ratio - 16f / 9f) < 0.08f -> "16:9"
                kotlin.math.abs(ratio - 9f / 16f) < 0.08f -> "9:16"
                kotlin.math.abs(ratio - 1f) < 0.06f -> "1:1"
                kotlin.math.abs(ratio - 4f / 3f) < 0.06f -> "4:3"
                kotlin.math.abs(ratio - 4f / 5f) < 0.06f -> "4:5"
                kotlin.math.abs(ratio - 21f / 9f) < 0.12f -> "21:9"
                else -> String.format(Locale.US, "%.2f:1", ratio)
            }
        } else {
            ""
        }

        return VideoTechnicalSpec(container, resLabel, codecLabel, aspectLabel)
    }

    data class UniversalPlayerBundle(
        val player: ExoPlayer,
        val delayProcessor: AudioDelayAudioProcessor,
        val cloudDataSourceFactory: CloudVideoDataSourceFactory? = null,
        val trackSelector: DefaultTrackSelector? = null
    )

    fun createUniversalPlayer(
        context: Context,
        cloudOwnerSubId: String? = null,
        cloudMediaId: Long = 0L,
        decoderMode: VideoDecoderMode = VideoDecoderMode.AUTO
    ): ExoPlayer =
        createUniversalPlayerBundle(context, cloudOwnerSubId, cloudMediaId, decoderMode).player

    fun createUniversalPlayerWithDelay(
        context: Context,
        cloudOwnerSubId: String? = null,
        cloudMediaId: Long = 0L
    ): Pair<ExoPlayer, AudioDelayAudioProcessor> {
        val bundle = createUniversalPlayerBundle(context, cloudOwnerSubId, cloudMediaId)
        return bundle.player to bundle.delayProcessor
    }

    internal fun buildLoadControl(isNetworkStream: Boolean): DefaultLoadControl {
        return if (isNetworkStream) {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    ADAPTIVE_MIN_BUFFER_MS,
                    ADAPTIVE_MAX_BUFFER_MS,
                    ADAPTIVE_PLAYBACK_BUFFER_MS,
                    ADAPTIVE_REBUFFER_MS
                )
                .setTargetBufferBytes(ADAPTIVE_TARGET_BUFFER_BYTES)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
        } else {
            // Local flash storage reads are fast; prioritize time thresholds so high-bitrate 4K
            // files are never artificially choked into STATE_BUFFERING by a 32 MB byte cap.
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    LOCAL_MIN_BUFFER_MS,
                    LOCAL_MAX_BUFFER_MS,
                    LOCAL_PLAYBACK_BUFFER_MS,
                    LOCAL_REBUFFER_MS
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        }
    }

    fun createUniversalPlayerBundle(
        context: Context,
        cloudOwnerSubId: String? = null,
        cloudMediaId: Long = 0L,
        decoderMode: VideoDecoderMode = VideoDecoderMode.AUTO
    ): UniversalPlayerBundle {
        val delayProcessor = AudioDelayAudioProcessor()
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(delayProcessor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.apply {
            setExtensionRendererMode(resolveExtensionRendererMode(decoderMode))
            setMediaCodecSelector(resolveMediaCodecSelector(decoderMode))
            setEnableDecoderFallback(true)
        }
        val isNetworkStream = !cloudOwnerSubId.isNullOrBlank()
        val loadControl = buildLoadControl(isNetworkStream = isNetworkStream)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(false)
            .setConstantBitrateSeekingAlwaysEnabled(false)

        val trackSelector = DefaultTrackSelector(context)
        val builder = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)

        val cloudFactory = cloudOwnerSubId?.takeIf { it.isNotBlank() }?.let { subId ->
            CloudVideoDataSourceFactory(
                ownerSubId = subId,
                cloudMediaId = cloudMediaId
            )
        }
        if (cloudFactory != null) {
            val dataSourceFactory = DefaultDataSource.Factory(context, cloudFactory.buildResolvingFactory())
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        } else {
            val dataSourceFactory = DefaultDataSource.Factory(context)
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        }

        return UniversalPlayerBundle(
            player = builder.build(),
            delayProcessor = delayProcessor,
            cloudDataSourceFactory = cloudFactory,
            trackSelector = trackSelector
        )
    }

    private val subtitleFallbackAttemptedUris = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Logs a PlaybackException and, if it originates from embedded text/subtitle tracks,
     * disables C.TRACK_TYPE_TEXT once for that URI and retries playback from the current position.
     */
    fun tryDisableSubtitlesAndRetry(
        source: String,
        player: ExoPlayer,
        error: PlaybackException,
        uri: String?
    ): Boolean {
        logPlaybackError(source, error, uri)
        val key = uri?.takeIf { it.isNotBlank() } ?: return false
        if (!isSubtitlePlaybackError(error)) return false
        if (!subtitleFallbackAttemptedUris.add(key)) return false
        if (subtitleFallbackAttemptedUris.size > 64) {
            subtitleFallbackAttemptedUris.clear()
            subtitleFallbackAttemptedUris.add(key)
        }
        val resumeAt = player.currentPosition.coerceAtLeast(0L)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        player.prepare()
        if (resumeAt > 0L) player.seekTo(resumeAt)
        player.play()
        return true
    }

    /**
     * Logs exact Media3 PlaybackException details so codec, container, audio, or
     * embedded subtitle failures can be diagnosed immediately from logcat.
     */
    fun logPlaybackError(
        source: String,
        error: PlaybackException,
        uri: String? = null
    ) {
        Log.e(
            "GlimpsePlayer",
            "[$source] errorCodeName=${error.errorCodeName} code=${error.errorCode} " +
                "uri=${uri ?: "unknown"} msg=${error.message} cause=${error.cause?.javaClass?.simpleName}: ${error.cause?.message}",
            error
        )
    }

    /**
     * Returns true when a PlaybackException originates from embedded text/subtitle
     * parsing or rendering (e.g., styled ASS/SSA or malformed SubRip tracks inside MKV).
     */
    fun isSubtitlePlaybackError(error: PlaybackException): Boolean {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 6) {
            val text = "${current.javaClass.simpleName} ${current.message.orEmpty()}".lowercase()
            if (text.contains("textrenderer") ||
                text.contains("subtitle") ||
                text.contains("text/x-ssa") ||
                text.contains("text/x-ass") ||
                text.contains("subrip") ||
                text.contains("webvtt") ||
                text.contains("ttml")
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }

    /**
     * Pure helper: computes frame-aligned byte count corresponding to a positive PCM audio delay.
     */
    fun computeAudioDelayBytes(
        delayMs: Long,
        sampleRateHz: Int,
        bytesPerFrame: Int
    ): Int {
        if (delayMs <= 0L || sampleRateHz <= 0 || bytesPerFrame <= 0) return 0
        val clampedMs = delayMs.coerceIn(0L, 10_000L)
        val totalFrames = (sampleRateHz.toLong() * clampedMs) / 1000L
        return (totalFrames * bytesPerFrame.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun prepareUri(player: ExoPlayer, uri: Uri, title: String = "", artist: String = "Glimpse Media") {
        val item = MediaSessionMetadataHelper.buildRichMediaItem(
            uri = uri,
            title = title,
            artist = artist
        )
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
    }

    fun preparePlaylist(
        player: ExoPlayer,
        entries: List<Pair<Uri, String>>,
        startIndex: Int,
        artist: String = "Glimpse Media"
    ) {
        if (entries.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, entries.lastIndex)
        val mediaItems = entries.map { (uri, title) ->
            MediaSessionMetadataHelper.buildRichMediaItem(
                uri = uri,
                title = title,
                artist = artist
            )
        }
        player.setMediaItems(mediaItems, safeStart, 0L)
        player.prepare()
        player.playWhenReady = true
    }

    fun computeSkipTargetMs(currentPositionMs: Long, deltaMs: Long, durationMs: Long): Long {
        val raw = (currentPositionMs + deltaMs).coerceAtLeast(0L)
        return if (durationMs > 0L) raw.coerceAtMost(durationMs) else raw
    }

    fun resolveDoubleTapZone(offsetX: Float, viewportWidth: Float): DoubleTapZone {
        if (viewportWidth <= 0f) return DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE
        val fraction = (offsetX / viewportWidth).coerceIn(0f, 1f)
        return when {
            fraction < 0.35f -> DoubleTapZone.LEFT_REWIND
            fraction > 0.65f -> DoubleTapZone.RIGHT_FORWARD
            else -> DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE
        }
    }

    fun shouldRestartOnPrevious(currentPositionMs: Long, hasPrevious: Boolean): Boolean {
        return !hasPrevious || currentPositionMs > PREVIOUS_RESTART_THRESHOLD_MS
    }

    /**
     * Clamps any source video resolution into compact, Android-compliant PiP aspect bounds:
     * - Unknown / zero dimensions -> `16:9`
     * - Landscape / square (`width >= height`) -> clamped between `4:3` and `16:9`
     * - Portrait / vertical (`height > width`) -> clamped between `9:16` and `3:4`
     */
    fun resolveClampedPipAspectRatio(
        videoWidth: Int,
        videoHeight: Int
    ): Pair<Int, Int> {
        if (videoWidth <= 0 || videoHeight <= 0) return 16 to 9
        val aspect = videoWidth.toFloat() / videoHeight.toFloat()
        return if (videoWidth >= videoHeight) {
            when {
                aspect > (16f / 9f) + 0.001f -> 16 to 9
                aspect < (4f / 3f) - 0.001f -> 4 to 3
                else -> videoWidth to videoHeight
            }
        } else {
            when {
                aspect < (9f / 16f) - 0.001f -> 9 to 16
                aspect > (3f / 4f) + 0.001f -> 3 to 4
                else -> videoWidth to videoHeight
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        context: Context,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean,
        sourceRectHint: Rect? = null,
        autoEnterEnabled: Boolean = false
    ): PictureInPictureParams {
        val (ratioW, ratioH) = resolveClampedPipAspectRatio(videoWidth, videoHeight)
        val ratio = Rational(ratioW, ratioH)

        fun pipAction(requestCode: Int, cmd: Int, iconRes: Int, title: String): RemoteAction {
            val intent = Intent(ACTION_PIP_CONTROL)
                .setPackage(context.packageName)
                .putExtra(EXTRA_PIP_COMMAND, cmd)
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return RemoteAction(
                Icon.createWithResource(context, iconRes),
                title,
                title,
                pi
            )
        }

        val actions = listOf(
            pipAction(101, PIP_CMD_PREVIOUS, R.drawable.ic_pip_prev, "Previous"),
            pipAction(
                102,
                PIP_CMD_PLAY_PAUSE,
                if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                if (isPlaying) "Pause" else "Play"
            ),
            pipAction(103, PIP_CMD_NEXT, R.drawable.ic_pip_next, "Next")
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)
        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    fun extractTracksByType(tracks: Tracks, trackType: Int): List<MediaTrackChoice> {
        val list = mutableListOf<MediaTrackChoice>()
        var counter = 1
        for (groupInfo in tracks.groups) {
            if (groupInfo.type != trackType) continue
            for (i in 0 until groupInfo.length) {
                if (!groupInfo.isTrackSupported(i)) continue
                val fmt = groupInfo.getTrackFormat(i)
                val lang = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
                    ?.let { Locale(it).displayLanguage }
                val rawLabel = fmt.label?.takeIf { it.isNotBlank() }
                val mimeTag = fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                val display = buildString {
                    append(rawLabel ?: lang ?: "Track $counter")
                    if (!mimeTag.isNullOrBlank()) append(" ($mimeTag)")
                }
                list.add(
                    MediaTrackChoice(
                        group = groupInfo.mediaTrackGroup,
                        trackIndex = i,
                        label = display,
                        isSelected = groupInfo.isTrackSelected(i)
                    )
                )
                counter++
            }
        }
        return list
    }

    fun selectTrack(player: ExoPlayer, trackType: Int, choice: MediaTrackChoice) {
        val builder = player.trackSelectionParameters.buildUpon()
        builder.setTrackTypeDisabled(trackType, false)
        builder.setOverrideForType(TrackSelectionOverride(choice.group, choice.trackIndex))
        player.trackSelectionParameters = builder.build()
    }

    fun disableTrackType(player: ExoPlayer, trackType: Int, disabled: Boolean) {
        val builder = player.trackSelectionParameters.buildUpon()
        builder.setTrackTypeDisabled(trackType, disabled)
        if (!disabled) builder.clearOverridesOfType(trackType)
        player.trackSelectionParameters = builder.build()
    }

    data class PlayPauseToggleDecision(
        val shouldPlay: Boolean,
        val shouldSeekToStart: Boolean,
        val shouldPrepare: Boolean
    )

    fun computePlayPauseDecision(
        isPlaying: Boolean,
        playWhenReady: Boolean,
        playbackState: Int
    ): PlayPauseToggleDecision {
        val currentlyPlaying = isPlaying ||
            (playWhenReady && playbackState != Player.STATE_IDLE && playbackState != Player.STATE_ENDED)
        return if (currentlyPlaying) {
            PlayPauseToggleDecision(shouldPlay = false, shouldSeekToStart = false, shouldPrepare = false)
        } else {
            PlayPauseToggleDecision(
                shouldPlay = true,
                shouldSeekToStart = playbackState == Player.STATE_ENDED,
                shouldPrepare = playbackState == Player.STATE_IDLE
            )
        }
    }

    fun isPlayerActivelyPlaying(player: Player): Boolean {
        return player.isPlaying ||
            (player.playWhenReady && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED)
    }

    fun togglePlayPauseDirect(player: Player): Boolean {
        val decision = computePlayPauseDecision(
            isPlaying = player.isPlaying,
            playWhenReady = player.playWhenReady,
            playbackState = player.playbackState
        )
        return if (decision.shouldPlay) {
            if (decision.shouldSeekToStart) player.seekTo(0L)
            if (decision.shouldPrepare) player.prepare()
            player.playWhenReady = true
            player.play()
            true
        } else {
            player.pause()
            false
        }
    }

    /**
     * Exact zoom multiplier eliminating letterbox bars between the decoded video and viewport aspect ratios.
     * Returns 1.0f if aspects already match cleanly (< 5% difference) or dimensions are unavailable.
     */
    fun computeFillScale(
        videoWidth: Int,
        videoHeight: Int,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): Float {
        if (videoWidth <= 0 || videoHeight <= 0 || viewportWidthPx <= 1f || viewportHeightPx <= 1f) {
            return MIN_VIDEO_ZOOM
        }
        val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
        val viewAspect = viewportWidthPx / viewportHeightPx
        val fill = max(videoAspect / viewAspect, viewAspect / videoAspect)
        return if (fill < 1.05f) MIN_VIDEO_ZOOM else fill.coerceIn(MIN_VIDEO_ZOOM, MAX_VIDEO_ZOOM)
    }

    /**
     * Clamps pan translation strictly inside +-((viewportSpanPx * (scale - 1)) / 2)
     * so zoomed video never reveals empty black space off-edge.
     */
    fun clampVideoPan(
        offsetPx: Float,
        viewportSpanPx: Float,
        scale: Float
    ): Float {
        if (scale <= MIN_VIDEO_ZOOM + 0.01f || viewportSpanPx <= 0f) return 0f
        val maxPan = (viewportSpanPx * (scale - 1f)) * 0.5f
        return offsetPx.coerceIn(-maxPan, maxPan)
    }

    data class PinchZoomStepResult(
        val virtualScale: Float,
        val snappedDisplayScale: Float,
        val enteredFillSnapZone: Boolean
    )

    /**
     * Applies one multi-touch pinch increment within [1.0x..8.0x] with a magnetic "Zoomed to fill" snap
     * around [fillScale] +- [FILL_SNAP_TOLERANCE].
     */
    fun applyPinchZoomStep(
        previousVirtualScale: Float,
        previousDisplayScale: Float,
        zoomChange: Float,
        fillScale: Float
    ): PinchZoomStepResult {
        val nextVirtual = (previousVirtualScale * zoomChange).coerceIn(MIN_VIDEO_ZOOM, MAX_VIDEO_ZOOM)
        val hasMeaningfulFill = fillScale > 1.08f
        val insideFillBand = hasMeaningfulFill && abs(nextVirtual - fillScale) <= FILL_SNAP_TOLERANCE
        return if (insideFillBand) {
            val wasAlreadySnapped = abs(previousDisplayScale - fillScale) <= 0.005f
            PinchZoomStepResult(
                virtualScale = nextVirtual,
                snappedDisplayScale = fillScale,
                enteredFillSnapZone = !wasAlreadySnapped
            )
        } else {
            PinchZoomStepResult(
                virtualScale = nextVirtual,
                snappedDisplayScale = nextVirtual,
                enteredFillSnapZone = false
            )
        }
    }

    /**
     * Left half (< 50% width) controls Brightness; Right half (>= 50% width) controls Media Volume.
     */
    fun resolveVerticalSwipeZone(
        startX: Float,
        viewportWidthPx: Float
    ): VerticalSwipeZone {
        return if (startX < viewportWidthPx * 0.5f) {
            VerticalSwipeZone.LEFT_BRIGHTNESS
        } else {
            VerticalSwipeZone.RIGHT_VOLUME
        }
    }

    /**
     * Non-conflicting 3-zone vertical gesture router:
     * - Bottom-edge handle (`startY >= height - bottomEdgeHandlePx`) when playlist has > 1 video -> Drawer
     * - Left edge (`startX < 25%` width) -> Brightness only
     * - Right edge (`startX >= 75%` width) -> Media Volume only
     * - Center band (`25%..75%` width) -> Swipe-down exit / minimize & upward `More Videos` drawer
     */
    fun resolveThreeZoneVerticalGesture(
        startX: Float,
        startY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        bottomEdgeHandlePx: Float,
        hasMoreVideos: Boolean
    ): PlayerVerticalGestureZone {
        if (hasMoreVideos && viewportHeightPx > 0f && startY >= viewportHeightPx - bottomEdgeHandlePx) {
            return PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER
        }
        val leftBoundary = viewportWidthPx * 0.25f
        val rightBoundary = viewportWidthPx * 0.75f
        return when {
            startX < leftBoundary -> PlayerVerticalGestureZone.LEFT_BRIGHTNESS
            startX >= rightBoundary -> PlayerVerticalGestureZone.RIGHT_VOLUME
            else -> PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER
        }
    }

    /**
     * Reads current per-window brightness override or falls back to system `SCREEN_BRIGHTNESS` in `[BRIGHTNESS_MIN..BRIGHTNESS_MAX]`.
     */
    fun readEffectiveBrightnessFraction(
        context: Context,
        activity: Activity?
    ): Float {
        val winBright = activity?.window?.attributes?.screenBrightness ?: -1f
        if (winBright >= 0f) {
            return winBright.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
        }
        val sys = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                128
            )
        }.getOrDefault(128)
        return (sys / 255f).coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
    }

    /**
     * Applies window-level brightness `[BRIGHTNESS_MIN..BRIGHTNESS_MAX]` and returns the clamped value.
     */
    fun applyWindowBrightnessFraction(
        activity: Activity?,
        fraction: Float
    ): Float {
        val clamped = fraction.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
        return clamped
    }

    /**
     * Restores default system brightness behavior when exiting or minimizing playback.
     */
    fun clearWindowBrightnessOverride(activity: Activity?) {
        activity?.window?.let { win ->
            val lp = win.attributes
            if (lp.screenBrightness >= 0f) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
    }

    /**
     * Predominantly vertical drag check past touch slop (`abs(dy) > abs(dx) * 1.3f`).
     */
    fun isPredominantlyVerticalDrag(
        dx: Float,
        dy: Float,
        touchSlopPx: Float
    ): Boolean = abs(dy) >= touchSlopPx && abs(dy) > abs(dx) * VERTICAL_DOMINANCE_RATIO

    /**
     * Maps vertical drag delta (-dy / (viewportHeight * 0.65f)) cleanly into [minVal..maxVal].
     */
    fun mapVerticalDragToUnitFraction(
        currentFraction: Float,
        dyPx: Float,
        viewportHeightPx: Float,
        minVal: Float = 0f,
        maxVal: Float = 1.0f
    ): Float {
        val span = (viewportHeightPx * VERTICAL_SWIPE_DRAG_FRACTION).coerceAtLeast(1f)
        return (currentFraction + (-dyPx / span)).coerceIn(minVal, maxVal)
    }

    fun normalizedVolumeToStreamStep(
        normalized: Float,
        maxSteps: Int
    ): Int {
        val safeMax = maxSteps.coerceAtLeast(1)
        return (normalized.coerceIn(0f, 1f) * safeMax).roundToInt().coerceIn(0, safeMax)
    }

    /**
     * Maps 0%..200% boosted volume fraction (`0f..2.0f`) to Android `LoudnessEnhancer` target gain (`0..1500 mB`).
     */
    fun computeLoudnessGainMb(volumeBoostFraction: Float): Int {
        if (volumeBoostFraction <= 1.0f) return 0
        val extra = (volumeBoostFraction - 1.0f).coerceIn(0f, 1.0f)
        return (extra * MAX_LOUDNESS_GAIN_MB).roundToInt().coerceIn(0, MAX_LOUDNESS_GAIN_MB)
    }

    fun clampSleepMinutes(minutes: Int): Int =
        minutes.coerceIn(SLEEP_MIN_MINUTES, SLEEP_MAX_MINUTES)

    fun formatSleepCountdown(secondsRemaining: Int): String {
        val clamped = secondsRemaining.coerceAtLeast(0)
        val hours = clamped / 3600
        val mins = (clamped % 3600) / 60
        val secs = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun buildMediaItemWithSubtitle(
        uri: Uri,
        title: String,
        subtitleUri: Uri? = null,
        subtitleName: String? = null
    ): MediaItem {
        val builder = MediaSessionMetadataHelper.buildRichMediaItem(
            uri = uri,
            title = title,
            artist = "Glimpse Video"
        ).buildUpon()
        if (subtitleUri != null) {
            val mimeType = resolveSubtitleMimeType(subtitleName ?: subtitleUri.toString())
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subtitleUri)
                .setMimeType(mimeType)
                .setLanguage("en")
                .setLabel(subtitleName?.ifBlank { "External Subtitle" } ?: "External Subtitle")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    fun quantizeAudioSyncOffsetMs(rawMs: Long): Long {
        val clamped = rawMs.coerceIn(MIN_AUDIO_SYNC_OFFSET_MS, MAX_AUDIO_SYNC_OFFSET_MS)
        return ((clamped.toDouble() / AUDIO_SYNC_STEP_MS).roundToInt() * AUDIO_SYNC_STEP_MS)
            .coerceIn(MIN_AUDIO_SYNC_OFFSET_MS, MAX_AUDIO_SYNC_OFFSET_MS)
    }

    fun formatAudioSyncOffset(offsetMs: Long): String {
        val q = quantizeAudioSyncOffsetMs(offsetMs)
        if (q == 0L) return "0.00s"
        val sec = q / 1000.0
        return String.format(Locale.US, "%+.2fs", sec)
    }

    fun resolveSubtitleMimeType(filenameOrUri: String?): String {
        val lower = filenameOrUri?.lowercase(Locale.US).orEmpty()
        return when {
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".ttml") || lower.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}

/**
 * Real-time PCM ring-buffer [BaseAudioProcessor] applying adjustable positive audio sync delay (`0..10s`)
 * cleanly aligned to PCM frame boundaries without restarting ExoPlayer playback.
 */
@OptIn(UnstableApi::class)
class AudioDelayAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var delayMs: Long = 0L

    @Volatile
    private var signedOffsetMs: Long = 0L

    @Volatile
    private var pendingAdvanceMs: Long = 0L

    private var pendingAdvanceBytesRemaining: Int = 0
    private var ringBuffer = ByteArray(0)
    private var readPos = 0
    private var writePos = 0
    private var bufferedCount = 0

    fun setAudioSyncOffsetMs(offsetMs: Long) {
        val next = UniversalPlayerFactory.quantizeAudioSyncOffsetMs(offsetMs)
        val prev = signedOffsetMs
        signedOffsetMs = next
        if (next >= 0L) {
            delayMs = next
            pendingAdvanceMs = 0L
            pendingAdvanceBytesRemaining = 0
        } else {
            delayMs = 0L
            if (next < prev) {
                pendingAdvanceMs += (prev - next)
            }
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val advMs = pendingAdvanceMs
        if (advMs > 0L) {
            pendingAdvanceMs = 0L
            pendingAdvanceBytesRemaining += UniversalPlayerFactory.computeAudioDelayBytes(
                delayMs = advMs,
                sampleRateHz = inputAudioFormat.sampleRate,
                bytesPerFrame = inputAudioFormat.bytesPerFrame
            )
        }
        if (pendingAdvanceBytesRemaining > 0) {
            val dropNow = minOf(remaining, pendingAdvanceBytesRemaining)
            val alignedDrop = if (inputAudioFormat.bytesPerFrame > 0) {
                (dropNow / inputAudioFormat.bytesPerFrame) * inputAudioFormat.bytesPerFrame
            } else dropNow
            if (alignedDrop > 0) {
                inputBuffer.position(inputBuffer.position() + alignedDrop)
                pendingAdvanceBytesRemaining = (pendingAdvanceBytesRemaining - alignedDrop).coerceAtLeast(0)
            }
            if (!inputBuffer.hasRemaining()) return
        }

        val left = inputBuffer.remaining()
        val currentDelay = delayMs.coerceAtLeast(0L)
        if (currentDelay == 0L && bufferedCount == 0) {
            val out = replaceOutputBuffer(left)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val targetDelayBytes = UniversalPlayerFactory.computeAudioDelayBytes(
            delayMs = currentDelay,
            sampleRateHz = inputAudioFormat.sampleRate,
            bytesPerFrame = inputAudioFormat.bytesPerFrame
        )

        ensureCapacity(targetDelayBytes + left + inputAudioFormat.bytesPerFrame)

        if (bufferedCount < targetDelayBytes) {
            val pad = targetDelayBytes - bufferedCount
            writeZeros(pad)
        } else if (bufferedCount > targetDelayBytes) {
            val trim = bufferedCount - targetDelayBytes
            discardHead(trim)
        }

        val bytes = ByteArray(left)
        inputBuffer.get(bytes)
        writeBytes(bytes, left)

        val out = replaceOutputBuffer(left)
        readInto(out, left)
        out.flip()
    }

    override fun onFlush() {
        readPos = 0
        writePos = 0
        bufferedCount = 0
    }

    override fun onReset() {
        onFlush()
        ringBuffer = ByteArray(0)
    }

    private fun ensureCapacity(required: Int) {
        if (ringBuffer.size >= required) return
        val newCap = maxOf(required, ringBuffer.size * 2, 4096)
        val next = ByteArray(newCap)
        if (bufferedCount > 0) {
            val firstPart = minOf(bufferedCount, ringBuffer.size - readPos)
            System.arraycopy(ringBuffer, readPos, next, 0, firstPart)
            if (bufferedCount > firstPart) {
                System.arraycopy(ringBuffer, 0, next, firstPart, bufferedCount - firstPart)
            }
        }
        ringBuffer = next
        readPos = 0
        writePos = bufferedCount
    }

    private fun writeZeros(count: Int) {
        for (i in 0 until count) {
            ringBuffer[writePos] = 0
            writePos = (writePos + 1) % ringBuffer.size
        }
        bufferedCount += count
    }

    private fun discardHead(count: Int) {
        val drop = count.coerceAtMost(bufferedCount)
        readPos = (readPos + drop) % ringBuffer.size
        bufferedCount -= drop
    }

    private fun writeBytes(src: ByteArray, length: Int) {
        val firstPart = minOf(length, ringBuffer.size - writePos)
        System.arraycopy(src, 0, ringBuffer, writePos, firstPart)
        if (length > firstPart) {
            System.arraycopy(src, firstPart, ringBuffer, 0, length - firstPart)
        }
        writePos = (writePos + length) % ringBuffer.size
        bufferedCount += length
    }

    private fun readInto(dst: ByteBuffer, length: Int) {
        val toRead = length.coerceAtMost(bufferedCount)
        val firstPart = minOf(toRead, ringBuffer.size - readPos)
        dst.put(ringBuffer, readPos, firstPart)
        if (toRead > firstPart) {
            dst.put(ringBuffer, 0, toRead - firstPart)
        }
        readPos = (readPos + toRead) % ringBuffer.size
        bufferedCount -= toRead
    }
}
