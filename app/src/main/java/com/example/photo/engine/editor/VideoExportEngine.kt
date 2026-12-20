package com.example.photo.engine.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

data class VideoExportResult(
    val savedUri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long
)

data class VideoProbeMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

/**
 * Hardware-accelerated Media3 Transformer video export, MediaMetadataRetriever
 * filmstrip keyframe extraction, and edited frame PNG snapshot utility.
 */
object VideoExportEngine {

    suspend fun probeVideoMetadata(
        context: Context,
        uri: Uri,
        fallbackDurationMs: Long = 0L
    ): VideoProbeMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L } ?: fallbackDurationMs
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (w, h) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH
            VideoProbeMetadata(durationMs = dur, width = w.coerceAtLeast(1), height = h.coerceAtLeast(1))
        } catch (_: Exception) {
            VideoProbeMetadata(durationMs = fallbackDurationMs, width = 1080, height = 1920)
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractFilmstripThumbnails(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 12
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            for (i in 0 until count) {
                val fraction = (i + 0.5f) / count.toFloat()
                val timeUs = (durationMs * fraction).toLong().coerceIn(0L, durationMs) * 1000L
                val rawFrame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        160,
                        160
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                        val scaled = Bitmap.createScaledBitmap(bmp, 96, 96, true)
                        if (scaled != bmp) bmp.recycle()
                        scaled
                    }
                }
                if (rawFrame != null) {
                    frames.add(rawFrame)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    suspend fun captureFrameSnapshot(
        context: Context,
        uri: Uri,
        positionMs: Long,
        editorState: VideoEditorState
    ): Uri? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        var styled: Bitmap? = null
        try {
            retriever.setDataSource(context, uri)
            frame = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: retriever.getFrameAtTime(positionMs.coerceAtLeast(0L) * 1000L)
                ?: return@withContext null

            val crop = editorState.cropRect.clamped()
            val cropX = (crop.left * frame.width).toInt().coerceIn(0, frame.width - 1)
            val cropY = (crop.top * frame.height).toInt().coerceIn(0, frame.height - 1)
            val cropW = (crop.width * frame.width).toInt().coerceIn(1, frame.width - cropX)
            val cropH = (crop.height * frame.height).toInt().coerceIn(1, frame.height - cropY)

            val cropped = Bitmap.createBitmap(frame, cropX, cropY, cropW, cropH)
            if (cropped != frame) {
                frame.recycle()
                frame = cropped
            }

            val mat = Matrix().apply {
                if (editorState.isMirroredHorizontally) {
                    postScale(-1f, 1f, cropW / 2f, cropH / 2f)
                }
                if (abs(editorState.totalRotationDegrees) >= 0.1f) {
                    postRotate(editorState.totalRotationDegrees, cropW / 2f, cropH / 2f)
                }
            }
            val rotated = Bitmap.createBitmap(frame, 0, 0, cropW, cropH, mat, true)
            if (rotated != frame) {
                frame.recycle()
                frame = rotated
            }

            val cmFloat = VideoEditorState.buildComposeColorMatrix(
                adjust = editorState.adjustParams,
                filter = editorState.selectedFilter,
                isEnhanced = editorState.isEnhanced,
                effect = editorState.selectedEffect
            )
            styled = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(styled)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(cmFloat))
            }
            canvas.drawBitmap(frame, 0f, 0f, paint)
            val effectOverlay = renderEffectOverlayBitmap(
                effect = editorState.selectedEffect,
                width = frame.width,
                height = frame.height
            )
            if (effectOverlay != null) {
                canvas.drawBitmap(effectOverlay, 0f, 0f, null)
                runCatching { effectOverlay.recycle() }
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val filename = "Glimpse_Frame_$stamp.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse_Frames")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            resolver.openOutputStream(outUri)?.use { stream ->
                styled.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(outUri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            outUri
        } catch (_: Exception) {
            null
        } finally {
            runCatching { frame?.recycle() }
            runCatching { styled?.recycle() }
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun exportEditedVideo(
        context: Context,
        state: VideoEditorState,
        onProgress: (Float) -> Unit
    ): Result<VideoExportResult> = runCatching {
        val tempOutFile = File(
            context.cacheDir,
            "glimpse_video_export_${System.currentTimeMillis()}.mp4"
        )
        if (tempOutFile.exists()) tempOutFile.delete()

        val sourceUri = Uri.parse(state.sourceUriString)
        val trimEndSafe = state.trimEndMs.coerceAtLeast(state.trimStartMs + VideoEditorState.MIN_TRIM_DURATION_MS)
        val mediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
        if (state.durationMs > 0L && (state.hasTrimChange || state.isAutoTrimApplied)) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(state.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(trimEndSafe)
                    .build()
            )
        }
        val clippedVideoItem = mediaItemBuilder.build()

        // Build Media3 GlEffect chain (scale/rotate first so post-rotation crop NDC matches preview)
        val videoEffects = mutableListOf<Effect>()

        val totalRotation = -state.totalRotationDegrees // Media3 rotates counter-clockwise for positive degrees
        val scaleX = (if (state.isMirroredHorizontally) -1f else 1f) * (if (state.isStabilized) 1.08f else 1f)
        val scaleY = if (state.isStabilized) 1.08f else 1f
        if (abs(totalRotation) >= 0.1f || state.isMirroredHorizontally || state.isStabilized) {
            videoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(scaleX, scaleY)
                    .setRotationDegrees(totalRotation)
                    .build()
            )
        }

        if (!state.cropRect.isFullFrame) {
            val ndc = VideoEditorState.toMedia3NdcBounds(state.cropRect)
            videoEffects.add(Crop(ndc[0], ndc[1], ndc[2], ndc[3]))
        }

        val clippedDurUs = (trimEndSafe - state.trimStartMs).coerceAtLeast(500L) * 1000L

        if (state.selectedMotion != VideoMotionPreset.NONE) {
            val motionPreset = state.selectedMotion
            videoEffects.add(
                MatrixTransformation { ptsUs ->
                    val prog = (ptsUs.toFloat() / clippedDurUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    val s = VideoEditorState.evaluateMotionTransform(motionPreset, prog)
                    Matrix().apply {
                        postScale(s.scaleX, s.scaleY)
                        postTranslate(s.translateXFraction * 2f, -s.translateYFraction * 2f)
                    }
                }
            )
        }

        if (!state.adjustParams.isDefault ||
            state.selectedFilter != VideoFilterPreset.NONE ||
            state.selectedEffect != VideoEffectPreset.NONE ||
            state.isEnhanced
        ) {
            val baseRow4x5 = VideoEditorState.buildComposeColorMatrix(
                adjust = state.adjustParams,
                filter = state.selectedFilter,
                isEnhanced = state.isEnhanced,
                effect = state.selectedEffect
            )
            val baseGl4x4 = VideoEditorState.toGlColorMatrix4x4(baseRow4x5)
            val effectPreset = state.selectedEffect
            videoEffects.add(
                RgbMatrix { ptsUs, _ ->
                    if (effectPreset == VideoEffectPreset.NONE) {
                        baseGl4x4
                    } else {
                        val prog = (ptsUs.toFloat() / clippedDurUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val out = baseGl4x4.copyOf()
                        when (effectPreset) {
                            VideoEffectPreset.DUST_MIX -> {
                                val flicker = 0.025f * kotlin.math.sin(prog * 28f)
                                out[12] = (out[12] + 0.03f + flicker).coerceIn(-1f, 1f)
                                out[13] = (out[13] + 0.02f).coerceIn(-1f, 1f)
                            }
                            VideoEffectPreset.PAPER_TEAR -> {
                                out[12] = (out[12] + 0.02f).coerceIn(-1f, 1f)
                                out[13] = (out[13] + 0.015f).coerceIn(-1f, 1f)
                            }
                            VideoEffectPreset.BW_FILM -> {
                                val flicker = 0.03f * kotlin.math.sin(prog * 22f)
                                out[12] = (out[12] + flicker).coerceIn(-1f, 1f)
                                out[13] = (out[13] + flicker).coerceIn(-1f, 1f)
                                out[14] = (out[14] + flicker).coerceIn(-1f, 1f)
                            }
                            VideoEffectPreset.LOMO -> {
                                for (i in 0..10) out[i] *= 1.04f
                            }
                            VideoEffectPreset.LIGHT_LEAK -> {
                                val flare = 0.08f * (0.5f + 0.5f * kotlin.math.sin(prog * 8f))
                                out[12] = (out[12] + flare).coerceIn(-1f, 1f)
                                out[13] = (out[13] + flare * 0.45f).coerceIn(-1f, 1f)
                            }
                            VideoEffectPreset.CHROMATIC -> {
                                val shift = 0.055f * kotlin.math.sin(prog * 18f)
                                out[12] = (out[12] + shift).coerceIn(-1f, 1f)
                                out[14] = (out[14] - shift).coerceIn(-1f, 1f)
                            }
                            VideoEffectPreset.FRAMED,
                            VideoEffectPreset.LAYOUTS -> Unit
                            VideoEffectPreset.POSTER -> {
                                for (i in 0..10) out[i] *= 1.08f
                            }
                            VideoEffectPreset.NONE -> Unit
                        }
                        out
                    }
                }
            )
        }

        if (abs(state.speedMultiplier - 1.0f) >= 0.01f) {
            videoEffects.add(SpeedChangeEffect(state.speedMultiplier.coerceIn(0.25f, 4f)))
        }

        val effectOverlayBmp = renderEffectOverlayBitmap(
            effect = state.selectedEffect,
            width = 1080,
            height = 1920
        )
        if (state.textOverlays.isNotEmpty() || effectOverlayBmp != null) {
            val overlays = mutableListOf<androidx.media3.effect.TextureOverlay>()
            if (effectOverlayBmp != null) {
                val fullSettings = OverlaySettings.Builder()
                    .setBackgroundFrameAnchor(0f, 0f)
                    .setOverlayFrameAnchor(0f, 0f)
                    .build()
                overlays.add(BitmapOverlay.createStaticBitmapOverlay(effectOverlayBmp, fullSettings))
            }
            state.textOverlays.forEach { spec ->
                val bmp = renderTextOverlayBitmap(spec)
                // Convert UI top-left [0..1] fraction to GL NDC anchor [-1..1]
                val xNdc = (spec.xFraction.coerceIn(0.05f, 0.95f) * 2f - 1f)
                val yNdc = (1f - spec.yFraction.coerceIn(0.05f, 0.95f) * 2f)
                val settings = OverlaySettings.Builder()
                    .setBackgroundFrameAnchor(xNdc, yNdc)
                    .setOverlayFrameAnchor(0f, 0f)
                    .setRotationDegrees(-spec.rotationDegrees)
                    .setScale(spec.scale.coerceIn(0.4f, 3.0f), spec.scale.coerceIn(0.4f, 3.0f))
                    .build()
                overlays.add(BitmapOverlay.createStaticBitmapOverlay(bmp, settings))
            }
            videoEffects.add(OverlayEffect(overlays))
        }

        // Audio speed (pitch-corrected via SonicAudioProcessor) & volume gain processor for original track
        val origAudioProcessors = mutableListOf<AudioProcessor>()
        val origGain = state.effectiveOriginalVolume
        if (!state.isMuted && origGain > 0.01f) {
            if (abs(state.speedMultiplier - 1.0f) >= 0.01f) {
                origAudioProcessors.add(
                    SonicAudioProcessor().apply {
                        setSpeed(state.speedMultiplier.coerceIn(0.25f, 4f))
                    }
                )
            }
            if (abs(origGain - 1f) >= 0.02f) {
                origAudioProcessors.add(buildVolumeAudioProcessor(origGain))
            }
        }

        val mainEditedItem = EditedMediaItem.Builder(clippedVideoItem)
            .setRemoveAudio(state.isMuted || origGain <= 0.01f)
            .setEffects(Effects(origAudioProcessors, videoEffects))
            .build()

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.Builder(mainEditedItem).build())

        // Optional background music track (either picked On-Device audio or synthesized mood WAV)
        val musicTrack = state.selectedMusicTrack
        if (musicTrack != null) {
            val musicUri = resolveExportAudioUri(context, musicTrack)
            if (musicUri != null) {
                val musicAudioProcessors = mutableListOf<AudioProcessor>()
                if (abs(state.musicVolume - 1f) >= 0.02f) {
                    musicAudioProcessors.add(buildVolumeAudioProcessor(state.musicVolume.coerceIn(0f, 1.5f)))
                }
                val clippedDurMs = ((trimEndSafe - state.trimStartMs).toFloat() / state.speedMultiplier.coerceAtLeast(0.25f))
                    .toLong().coerceAtLeast(500L)
                val musicMediaItem = MediaItem.Builder()
                    .setUri(musicUri)
                    .build()
                val editedMusic = EditedMediaItem.Builder(musicMediaItem)
                    .setRemoveVideo(true)
                    .setDurationUs(clippedDurMs * 1000L)
                    .setEffects(Effects(musicAudioProcessors, emptyList()))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(editedMusic)
                        .setIsLooping(true)
                        .build()
                )
            }
        }

        val composition = Composition.Builder(sequences).build()

        runTransformerOnMain(
            context = context,
            composition = composition,
            outputPath = tempOutFile.absolutePath,
            onProgress = onProgress
        )

        val finalDur = ((trimEndSafe - state.trimStartMs).toFloat() / state.speedMultiplier.coerceAtLeast(0.25f)).toLong().coerceAtLeast(0L)
        val savedCopy = MediaEditSaver.saveEditedVideoAsNewCopy(
            context = context,
            exportedTempFile = tempOutFile,
            sourceUri = sourceUri,
            sourcePath = sourceUri.path.orEmpty(),
            originalFilename = state.sourceTitle,
            durationMs = finalDur
        ) ?: throw IllegalStateException("Failed to save exported video copy")

        val finalSize = tempOutFile.length()
        runCatching { tempOutFile.delete() }

        VideoExportResult(
            savedUri = savedCopy.newUri,
            displayName = savedCopy.displayName,
            durationMs = finalDur,
            sizeBytes = finalSize
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildVolumeAudioProcessor(gain: Float): AudioProcessor {
        return ChannelMixingAudioProcessor().apply {
            putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(gain))
            putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(gain))
        }
    }

    private fun resolveExportAudioUri(context: Context, track: VideoAudioTrackSpec): Uri? {
        if (!track.uriString.isNullOrBlank()) {
            return Uri.parse(track.uriString)
        }
        return runCatching {
            val wavFile = File(context.cacheDir, "mood_${track.id}.wav")
            if (!wavFile.exists()) {
                wavFile.writeBytes(VideoEditorState.synthesizeMoodWavBytes(track.id))
            }
            Uri.fromFile(wavFile)
        }.getOrNull()
    }

    private fun renderEffectOverlayBitmap(
        effect: VideoEffectPreset,
        width: Int,
        height: Int
    ): Bitmap? {
        if (effect !in setOf(
                VideoEffectPreset.DUST_MIX,
                VideoEffectPreset.PAPER_TEAR,
                VideoEffectPreset.LOMO,
                VideoEffectPreset.LIGHT_LEAK,
                VideoEffectPreset.CHROMATIC,
                VideoEffectPreset.FRAMED,
                VideoEffectPreset.LAYOUTS
            )
        ) return null

        val w = width.coerceIn(320, 1440)
        val h = height.coerceIn(320, 1920)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (effect) {
            VideoEffectPreset.DUST_MIX -> {
                paint.color = android.graphics.Color.argb(110, 255, 250, 235)
                val rng = kotlin.random.Random(100503)
                repeat(120) {
                    val x = rng.nextFloat() * w
                    val y = rng.nextFloat() * h
                    val r = 1.2f + rng.nextFloat() * 2.8f
                    canvas.drawCircle(x, y, r, paint)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                paint.color = android.graphics.Color.argb(65, 255, 255, 255)
                repeat(12) {
                    val x = rng.nextFloat() * w
                    val y = rng.nextFloat() * h
                    canvas.drawLine(x, y, x + rng.nextFloat() * 42f - 21f, y + rng.nextFloat() * 70f, paint)
                }
            }
            VideoEffectPreset.PAPER_TEAR -> {
                paint.color = android.graphics.Color.argb(235, 245, 240, 230)
                val edge = minOf(w, h) * 0.045f
                val path = android.graphics.Path().apply {
                    moveTo(0f, 0f); lineTo(w.toFloat(), 0f); lineTo(w.toFloat(), edge)
                    var x = w.toFloat()
                    while (x > 0f) {
                        x -= 28f
                        lineTo(x.coerceAtLeast(0f), edge * (0.65f + ((x.toInt() % 37) / 60f)))
                    }
                    close()
                }
                canvas.drawPath(path, paint)
                val bottomPath = android.graphics.Path().apply {
                    moveTo(0f, h.toFloat()); lineTo(w.toFloat(), h.toFloat()); lineTo(w.toFloat(), h - edge)
                    var x = w.toFloat()
                    while (x > 0f) {
                        x -= 28f
                        lineTo(x.coerceAtLeast(0f), h - edge * (0.65f + (((x.toInt() + 19) % 37) / 60f)))
                    }
                    close()
                }
                canvas.drawPath(bottomPath, paint)
            }
            VideoEffectPreset.LOMO -> {
                val vignetteShader = android.graphics.RadialGradient(
                    w / 2f, h / 2f, maxOf(w, h) * 0.72f,
                    intArrayOf(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.argb(60, 0, 0, 0),
                        android.graphics.Color.argb(185, 0, 0, 0)
                    ),
                    floatArrayOf(0.45f, 0.78f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                paint.shader = vignetteShader
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.shader = null
            }
            VideoEffectPreset.LIGHT_LEAK -> {
                val shader = android.graphics.RadialGradient(
                    w * 0.88f, h * 0.16f, minOf(w, h) * 0.72f,
                    intArrayOf(
                        android.graphics.Color.argb(145, 255, 138, 43),
                        android.graphics.Color.argb(65, 255, 82, 118),
                        android.graphics.Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                paint.shader = shader
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            VideoEffectPreset.CHROMATIC -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = minOf(w, h) * 0.014f
                paint.color = android.graphics.Color.argb(115, 255, 59, 92)
                canvas.drawRect(6f, 6f, w - 10f, h - 10f, paint)
                paint.color = android.graphics.Color.argb(115, 56, 189, 248)
                canvas.drawRect(10f, 10f, w - 6f, h - 6f, paint)
            }
            VideoEffectPreset.FRAMED -> {
                val border = minOf(w, h) * 0.04f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = border
                paint.color = android.graphics.Color.rgb(245, 245, 245)
                canvas.drawRect(border / 2f, border / 2f, w - border / 2f, h - border / 2f, paint)
            }
            VideoEffectPreset.LAYOUTS -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = minOf(w, h) * 0.012f
                paint.color = android.graphics.Color.argb(230, 255, 255, 255)
                canvas.drawLine(w / 2f, 0f, w / 2f, h.toFloat(), paint)
                canvas.drawLine(0f, h / 2f, w.toFloat(), h / 2f, paint)
                canvas.drawRect(4f, 4f, w - 4f, h - 4f, paint)
            }
            else -> Unit
        }
        return bmp
    }

    private fun renderTextOverlayBitmap(spec: VideoTextOverlaySpec): Bitmap {
        val rawText = spec.text.ifBlank { "Text" }
        val text = if (spec.fontStyle.allCaps) rawText.uppercase(Locale.ROOT) else rawText
        val lines = text.split('\n').ifEmpty { listOf(text) }

        val tfStyle = when {
            spec.fontStyle.weightValue >= 700 && spec.fontStyle.isItalic -> Typeface.BOLD_ITALIC
            spec.fontStyle.weightValue >= 700 -> Typeface.BOLD
            spec.fontStyle.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseTypeface = Typeface.create(spec.fontStyle.androidFontFamilyName, tfStyle)
        val finalTypeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(baseTypeface, spec.fontStyle.weightValue.coerceIn(100, 900), spec.fontStyle.isItalic)
        } else {
            baseTypeface
        }

        val textAlign = when (spec.alignment) {
            VideoTextAlign.LEFT -> Paint.Align.LEFT
            VideoTextAlign.CENTER -> Paint.Align.CENTER
            VideoTextAlign.RIGHT -> Paint.Align.RIGHT
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.colorArgb.toInt()
            textSize = 54f
            typeface = finalTypeface
            this.textAlign = textAlign
            letterSpacing = spec.fontStyle.letterSpacingSp / 16f
            if (spec.backdropMode == VideoTextBackdropMode.NONE) {
                setShadowLayer(6f, 0f, 3f, android.graphics.Color.argb(180, 0, 0, 0))
            }
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if ((spec.colorArgb and 0x00FFFFFFL) == 0x000000L) {
                android.graphics.Color.WHITE
            } else {
                android.graphics.Color.BLACK
            }
            textSize = paint.textSize
            typeface = finalTypeface
            this.textAlign = textAlign
            letterSpacing = paint.letterSpacing
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeJoin = Paint.Join.ROUND
        }

        val maxLineW = lines.maxOf { paint.measureText(it) }.coerceAtLeast(64f)
        val fm = paint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent).coerceAtLeast(50f) * 1.15f
        val padH = 38f
        val padV = 22f
        val bmpW = (maxLineW + padH * 2f).toInt().coerceIn(96, 1600)
        val bmpH = (lineHeight * lines.size + padV * 2f).toInt().coerceIn(72, 900)

        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        when (spec.backdropMode) {
            VideoTextBackdropMode.FROSTED_PILL -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(175, 16, 18, 24)
                }
                canvas.drawRoundRect(RectF(0f, 0f, bmpW.toFloat(), bmpH.toFloat()), 28f, 28f, bgPaint)
            }
            VideoTextBackdropMode.SOLID_PILL -> {
                val isDarkText = android.graphics.Color.luminance(spec.colorArgb.toInt()) < 0.45f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDarkText) android.graphics.Color.WHITE else android.graphics.Color.rgb(16, 18, 24)
                }
                canvas.drawRoundRect(RectF(0f, 0f, bmpW.toFloat(), bmpH.toFloat()), 28f, 28f, bgPaint)
            }
            VideoTextBackdropMode.OUTLINE, VideoTextBackdropMode.NONE -> Unit
        }

        val drawX = when (spec.alignment) {
            VideoTextAlign.LEFT -> padH
            VideoTextAlign.CENTER -> bmpW / 2f
            VideoTextAlign.RIGHT -> bmpW - padH
        }
        lines.forEachIndexed { idx, line ->
            val lineBaseline = padV + lineHeight * idx - fm.ascent
            if (spec.backdropMode == VideoTextBackdropMode.OUTLINE) {
                canvas.drawText(line, drawX, lineBaseline, strokePaint)
            }
            canvas.drawText(line, drawX, lineBaseline, paint)
        }
        return bmp
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerOnMain(
        context: Context,
        composition: Composition,
        outputPath: String,
        onProgress: (Float) -> Unit
    ) = suspendCancellableCoroutine<Unit> { continuation ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val progressHolder = ProgressHolder()
            var isDone = false

            val transformer = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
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
                            if (continuation.isActive) {
                                continuation.resumeWith(Result.failure(exportException))
                            }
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

    private fun publishMp4ToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glimpse")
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
