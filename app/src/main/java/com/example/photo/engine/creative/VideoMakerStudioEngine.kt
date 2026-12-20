package com.example.photo.engine.creative

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.photo.engine.editor.VideoAdjustParams
import com.example.photo.engine.editor.VideoAudioTrackSpec
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.editor.VideoEffectPreset
import com.example.photo.engine.editor.VideoExportEngine
import com.example.photo.engine.editor.VideoExportResult
import com.example.photo.engine.editor.VideoFilterPreset
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ExportResolutionPreset(
    val label: String,
    val targetHeight: Int,
    val nominalMbps: Double
) {
    UHD_4K("4K", 2160, 26.0),
    FHD_1080P("1080P", 1080, 9.6),
    HD_720P("720P", 720, 5.2),
    SD_480P("480P", 480, 2.8)
}

data class VideoExportConfig(
    val resolution: ExportResolutionPreset = ExportResolutionPreset.FHD_1080P,
    val fps: Int = 30,
    val useH265: Boolean = false,
    val exportOriginalQuality: Boolean = false
) {
    /**
     * Dynamically estimates output MP4 file size in megabytes from total duration,
     * resolution preset, H.265 efficiency (~32% smaller), or original-quality bitrate boost.
     */
    fun estimateSizeMb(totalDurationMs: Long): Double {
        val sec = (totalDurationMs.coerceAtLeast(1000L) / 1000.0)
        var mbps = resolution.nominalMbps
        if (exportOriginalQuality) mbps *= 1.55
        if (useH265) mbps *= 0.68
        // Add AAC audio (~0.16 Mbps)
        val totalMbps = mbps + 0.16
        return (totalMbps * sec) / 8.0
    }

    fun formattedEstimateSummary(totalDurationMs: Long): String {
        val resName = if (exportOriginalQuality) "Original" else resolution.label
        val mb = estimateSizeMb(totalDurationMs)
        return String.format(Locale.US, "%s/%d fps About %.1f MB", resName, fps, mb)
    }
}

enum class TimelinePrimaryTool(val label: String) {
    TRIM("Trim"),
    FRAME("Frame"),
    MUSIC("Music"),
    FILTERS("Filters"),
    TEXT("Text"),
    THEME("Theme")
}

enum class TimelineTrimSubTool(val label: String) {
    NONE("None"),
    CUT("Cut"),
    VOLUME("Volume"),
    SPEED("Speed"),
    SORT("Sort")
}

enum class TimelineAspectPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    R9_16("9:16", 9f / 16f),
    R16_9("16:9", 16f / 9f),
    R1_1("1:1", 1f),
    R4_3("4:3", 4f / 3f),
    R3_4("3:4", 3f / 4f)
}

enum class VideoThemePreset(
    val label: String,
    val filter: VideoFilterPreset,
    val speed: Float,
    val captionHint: String
) {
    NONE("None", VideoFilterPreset.NONE, 1.0f, ""),
    CINEMATIC("Cinematic", VideoFilterPreset.MODENA, 1.0f, "CINEMA REEL"),
    VLOG_POP("Vlog Pop", VideoFilterPreset.VIVID, 1.1f, "DAILY VLOG"),
    RETRO_FILM("Retro", VideoFilterPreset.AMBER, 1.0f, "RETRO 98"),
    WARM_TRAVEL("Travel", VideoFilterPreset.HONEY, 1.0f, "ADVENTURE"),
    NOIR_MONO("Noir", VideoFilterPreset.ONYX, 1.0f, "NOIR EDIT")
}

data class TimelineClip(
    val id: Long,
    val sourceItem: ScreenshotItem,
    val isPhoto: Boolean,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f
) {
    val trimmedSourceSpanMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(MIN_CLIP_MS)

    val effectiveDurationMs: Long
        get() = (trimmedSourceSpanMs.toDouble() / speed.coerceIn(MIN_SPEED, MAX_SPEED).toDouble())
            .roundToLong()
            .coerceAtLeast(250L)

    companion object {
        const val MIN_CLIP_MS = 400L
        const val DEFAULT_PHOTO_DURATION_MS = 3000L
        const val MIN_SPEED = 0.1f
        const val MAX_SPEED = 4.0f
    }
}

data class TimelineStudioState(
    val clips: List<TimelineClip> = emptyList(),
    val isOriginalAudioMuted: Boolean = false,
    val selectedMusicTrack: VideoAudioTrackSpec? = null,
    val musicVolume: Float = 0.85f,
    val aspectPreset: TimelineAspectPreset = TimelineAspectPreset.ORIGINAL,
    val selectedFilter: VideoFilterPreset = VideoFilterPreset.NONE,
    val selectedTheme: VideoThemePreset = VideoThemePreset.NONE,
    val titleOverlayText: String = "",
    val exportConfig: VideoExportConfig = VideoExportConfig()
) {
    val totalDurationMs: Long
        get() = VideoMakerStudioEngine.totalDurationMs(clips)
}

data class TimelineClipSliceInfo(
    val clipIndex: Int,
    val clip: TimelineClip,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val localEffectiveOffsetMs: Long
)

object VideoMakerStudioEngine {

    fun totalDurationMs(clips: List<TimelineClip>): Long =
        clips.sumOf { it.effectiveDurationMs }

    fun clipAtTimelineMs(clips: List<TimelineClip>, timelineMs: Long): TimelineClipSliceInfo? {
        if (clips.isEmpty()) return null
        val clamped = timelineMs.coerceAtLeast(0L)
        var cursor = 0L
        clips.forEachIndexed { idx, clip ->
            val dur = clip.effectiveDurationMs
            val end = cursor + dur
            if (clamped < end || idx == clips.lastIndex) {
                return TimelineClipSliceInfo(
                    clipIndex = idx,
                    clip = clip,
                    timelineStartMs = cursor,
                    timelineEndMs = end,
                    localEffectiveOffsetMs = (clamped - cursor).coerceIn(0L, dur)
                )
            }
            cursor = end
        }
        return null
    }

    /**
     * Splits the clip covering [timelinePosMs] cleanly into two adjacent clips at the exact
     * playhead timestamp (`min 400ms` per half). Returns unchanged list if split point is too close to edges.
     */
    fun splitClipAtTimelineMs(
        clips: List<TimelineClip>,
        timelinePosMs: Long,
        nextIdGenerator: () -> Long = { System.nanoTime() }
    ): List<TimelineClip> {
        val slice = clipAtTimelineMs(clips, timelinePosMs) ?: return clips
        val target = slice.clip
        val sourceSplitOffsetMs = (slice.localEffectiveOffsetMs * target.speed.coerceIn(0.1f, 4.0f)).roundToLong()
        val splitSourceMs = (target.trimStartMs + sourceSplitOffsetMs)
            .coerceIn(target.trimStartMs, target.trimEndMs)

        if (splitSourceMs - target.trimStartMs < TimelineClip.MIN_CLIP_MS ||
            target.trimEndMs - splitSourceMs < TimelineClip.MIN_CLIP_MS
        ) {
            return clips
        }

        val leftClip = target.copy(trimEndMs = splitSourceMs)
        val rightClip = target.copy(
            id = nextIdGenerator(),
            trimStartMs = splitSourceMs
        )
        return buildList(clips.size + 1) {
            clips.forEachIndexed { idx, c ->
                if (idx == slice.clipIndex) {
                    add(leftClip)
                    add(rightClip)
                } else {
                    add(c)
                }
            }
        }
    }

    fun duplicateClip(
        clips: List<TimelineClip>,
        clipId: Long,
        nextIdGenerator: () -> Long = { System.nanoTime() }
    ): List<TimelineClip> {
        val idx = clips.indexOfFirst { it.id == clipId }
        if (idx < 0) return clips
        val copy = clips[idx].copy(id = nextIdGenerator())
        return clips.toMutableList().apply { add(idx + 1, copy) }
    }

    fun deleteClip(clips: List<TimelineClip>, clipId: Long): List<TimelineClip> {
        if (clips.size <= 1) return clips
        return clips.filterNot { it.id == clipId }
    }

    fun moveClipOrder(clips: List<TimelineClip>, fromIndex: Int, toIndex: Int): List<TimelineClip> {
        if (fromIndex !in clips.indices || toIndex !in clips.indices || fromIndex == toIndex) return clips
        val mutable = clips.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun applySpeedToClips(
        clips: List<TimelineClip>,
        targetClipId: Long,
        speed: Float,
        applyToAll: Boolean
    ): List<TimelineClip> {
        val clamped = speed.coerceIn(TimelineClip.MIN_SPEED, TimelineClip.MAX_SPEED)
        return clips.map { c ->
            if (applyToAll || c.id == targetClipId) c.copy(speed = clamped) else c
        }
    }

    fun magicAutoEdit(state: TimelineStudioState): TimelineStudioState {
        val updatedClips = state.clips.map { clip ->
            val maxAutoTrim = if (clip.isPhoto) 2400L else 6000L
            val nextEnd = if (clip.trimmedSourceSpanMs > maxAutoTrim) {
                (clip.trimStartMs + maxAutoTrim).coerceAtMost(clip.sourceDurationMs)
            } else clip.trimEndMs
            clip.copy(
                trimEndMs = nextEnd.coerceAtLeast(clip.trimStartMs + TimelineClip.MIN_CLIP_MS),
                speed = if (clip.isPhoto) 1.0f else 1.15f
            )
        }
        return state.copy(
            clips = updatedClips,
            selectedTheme = VideoThemePreset.VLOG_POP,
            selectedFilter = VideoFilterPreset.VIVID
        )
    }

    suspend fun buildInitialTimelineClips(
        context: Context,
        items: List<ScreenshotItem>
    ): List<TimelineClip> = withContext(Dispatchers.IO) {
        items.mapIndexed { idx, item ->
            if (item.isVideo) {
                val meta = VideoExportEngine.probeVideoMetadata(
                    context = context,
                    uri = item.uri,
                    fallbackDurationMs = item.durationMs.coerceAtLeast(3000L)
                )
                val dur = meta.durationMs.coerceAtLeast(1000L)
                TimelineClip(
                    id = item.id * 1000L + idx + 1L,
                    sourceItem = item,
                    isPhoto = false,
                    sourceDurationMs = dur,
                    trimStartMs = 0L,
                    trimEndMs = dur,
                    speed = 1.0f,
                    volume = 1.0f
                )
            } else {
                val dur = TimelineClip.DEFAULT_PHOTO_DURATION_MS
                TimelineClip(
                    id = item.id * 1000L + idx + 1L,
                    sourceItem = item,
                    isPhoto = true,
                    sourceDurationMs = dur,
                    trimStartMs = 0L,
                    trimEndMs = dur,
                    speed = 1.0f,
                    volume = 1.0f
                )
            }
        }
    }

    /**
     * Compiles the full multi-clip timeline via Media3 `Transformer` (`EditedMediaItemSequence`,
     * per-clip `ClippingConfiguration`, `SpeedChangeEffect`, `Presentation`, `H.265`/`H.264` MIME,
     * and optional music track) and saves the final `.mp4` to `Movies/Glimpse_Edited/`.
     */
    @OptIn(UnstableApi::class)
    suspend fun compileAndExportTimeline(
        context: Context,
        state: TimelineStudioState,
        onProgress: (Float) -> Unit = {}
    ): VideoExportResult = withContext(Dispatchers.IO) {
        require(state.clips.isNotEmpty()) { "Timeline has no clips" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tempOutFile = File(context.cacheDir, "glimpse_timeline_$stamp.mp4")
        if (tempOutFile.exists()) tempOutFile.delete()

        val activeFilter = if (state.selectedFilter != VideoFilterPreset.NONE) {
            state.selectedFilter
        } else {
            state.selectedTheme.filter
        }

        val sharedOverlayBmp = state.titleOverlayText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            renderBannerOverlayBitmap(txt)
        }

        val clipItems = state.clips.map { clip ->
            val mediaBuilder = MediaItem.Builder().setUri(clip.sourceItem.uri)
            if (clip.isPhoto) {
                mediaBuilder.setImageDurationMs(clip.effectiveDurationMs)
            } else if (clip.trimStartMs > 0L || clip.trimEndMs < clip.sourceDurationMs) {
                mediaBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + TimelineClip.MIN_CLIP_MS))
                        .build()
                )
            }

            val videoEffects = mutableListOf<Effect>()

            val targetAspectRatio = state.aspectPreset.ratio
            if (targetAspectRatio != null) {
                // Frame crop/presentation into chosen aspect ratio height
                val outH = if (state.exportConfig.exportOriginalQuality) 1080 else state.exportConfig.resolution.targetHeight
                videoEffects.add(
                    Presentation.createForAspectRatio(targetAspectRatio, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )
                videoEffects.add(Presentation.createForHeight(outH))
            } else if (!state.exportConfig.exportOriginalQuality) {
                videoEffects.add(Presentation.createForHeight(state.exportConfig.resolution.targetHeight))
            }

            if (activeFilter != VideoFilterPreset.NONE) {
                val cm = VideoEditorState.buildComposeColorMatrix(
                    adjust = VideoAdjustParams(),
                    filter = activeFilter,
                    isEnhanced = false,
                    effect = VideoEffectPreset.NONE
                )
                val glMat = VideoEditorState.toGlColorMatrix4x4(cm)
                videoEffects.add(RgbMatrix { _, _ -> glMat })
            }

            if (!clip.isPhoto && abs(clip.speed - 1.0f) >= 0.02f) {
                videoEffects.add(SpeedChangeEffect(clip.speed.coerceIn(0.25f, 4.0f)))
            }

            if (sharedOverlayBmp != null) {
                val settings = OverlaySettings.Builder()
                    .setBackgroundFrameAnchor(0f, -0.68f)
                    .setOverlayFrameAnchor(0f, 0f)
                    .build()
                videoEffects.add(
                    OverlayEffect(
                        listOf(BitmapOverlay.createStaticBitmapOverlay(sharedOverlayBmp, settings))
                    )
                )
            }

            val audioProcessors = mutableListOf<AudioProcessor>()
            val effectiveVol = if (state.isOriginalAudioMuted || clip.isPhoto) 0f else clip.volume
            if (effectiveVol > 0.01f && abs(effectiveVol - 1f) >= 0.02f) {
                audioProcessors.add(buildVolumeProcessor(effectiveVol))
            }

            EditedMediaItem.Builder(mediaBuilder.build())
                .apply {
                    if (clip.isPhoto) {
                        setDurationUs(clip.effectiveDurationMs * 1000L)
                        setFrameRate(state.exportConfig.fps)
                    }
                    setRemoveAudio(effectiveVol <= 0.01f)
                    setEffects(Effects(audioProcessors, videoEffects))
                }
                .build()
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.Builder(clipItems).build())

        // Optional Background Music Track looping across total timeline duration
        val musicTrack = state.selectedMusicTrack
        if (musicTrack != null) {
            val musicUri = resolveAudioUri(context, musicTrack)
            if (musicUri != null) {
                val musicProcs = mutableListOf<AudioProcessor>()
                if (abs(state.musicVolume - 1f) >= 0.02f) {
                    musicProcs.add(buildVolumeProcessor(state.musicVolume.coerceIn(0f, 1.5f)))
                }
                val totalUs = state.totalDurationMs.coerceAtLeast(500L) * 1000L
                val musicItem = EditedMediaItem.Builder(MediaItem.Builder().setUri(musicUri).build())
                    .setRemoveVideo(true)
                    .setDurationUs(totalUs)
                    .setEffects(Effects(musicProcs, emptyList()))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(musicItem)
                        .setIsLooping(true)
                        .build()
                )
            }
        }

        val composition = Composition.Builder(sequences).build()
        val mime = if (state.exportConfig.useH265) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264

        try {
            runTransformerWithMime(
                context = context,
                composition = composition,
                outputPath = tempOutFile.absolutePath,
                videoMimeType = mime,
                onProgress = onProgress
            )
        } catch (err: Exception) {
            if (state.exportConfig.useH265) {
                // Automatic H.264 compatibility fallback if device hardware HEVC encoder refuses
                if (tempOutFile.exists()) tempOutFile.delete()
                runTransformerWithMime(
                    context = context,
                    composition = composition,
                    outputPath = tempOutFile.absolutePath,
                    videoMimeType = MimeTypes.VIDEO_H264,
                    onProgress = onProgress
                )
            } else {
                throw err
            }
        } finally {
            if (sharedOverlayBmp != null && !sharedOverlayBmp.isRecycled) sharedOverlayBmp.recycle()
        }

        val displayName = "Glimpse_Movie_$stamp.mp4"
        val savedUri = publishVideoToMediaStore(context, tempOutFile, displayName)
            ?: throw IllegalStateException("Failed to publish compiled video to MediaStore")
        val finalSize = tempOutFile.length()
        runCatching { tempOutFile.delete() }

        VideoExportResult(
            savedUri = savedUri,
            displayName = displayName,
            durationMs = state.totalDurationMs,
            sizeBytes = finalSize
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildVolumeProcessor(gain: Float): AudioProcessor {
        return ChannelMixingAudioProcessor().apply {
            putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(gain))
            putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(gain))
        }
    }

    private fun resolveAudioUri(context: Context, track: VideoAudioTrackSpec): Uri? {
        if (!track.uriString.isNullOrBlank()) return Uri.parse(track.uriString)
        return runCatching {
            val wavFile = File(context.cacheDir, "mood_${track.id}.wav")
            if (!wavFile.exists()) {
                wavFile.writeBytes(VideoEditorState.synthesizeMoodWavBytes(track.id))
            }
            Uri.fromFile(wavFile)
        }.getOrNull()
    }

    private fun renderBannerOverlayBitmap(text: String): Bitmap {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 52f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tw = textPaint.measureText(text).coerceAtLeast(120f)
        val w = (tw + 80f).toInt().coerceIn(220, 960)
        val h = 110
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(180, 14, 16, 22) }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 28f, 28f, bg)
        val fm = textPaint.fontMetrics
        val cy = h * 0.5f - (fm.ascent + fm.descent) * 0.5f
        c.drawText(text, w * 0.5f, cy, textPaint)
        return bmp
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerWithMime(
        context: Context,
        composition: Composition,
        outputPath: String,
        videoMimeType: String,
        onProgress: (Float) -> Unit
    ) = suspendCancellableCoroutine<Unit> { continuation ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val progressHolder = ProgressHolder()
            var isDone = false

            val transformer = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
                .setVideoMimeType(videoMimeType)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!isDone) {
                            isDone = true
                            onProgress(1f)
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (!isDone) {
                            isDone = true
                            if (continuation.isActive) continuation.resumeWith(Result.failure(exportException))
                        }
                    }
                })
                .build()

            val poller = object : Runnable {
                override fun run() {
                    if (isDone) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    mainHandler.postDelayed(this, 100L)
                }
            }

            transformer.start(composition, outputPath)
            mainHandler.postDelayed(poller, 100L)

            continuation.invokeOnCancellation {
                mainHandler.post {
                    isDone = true
                    runCatching { transformer.cancel() }
                }
            }
        }
    }

    private fun publishVideoToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glimpse_Edited")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(destUri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.update(destUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        }
        return destUri
    }
}
