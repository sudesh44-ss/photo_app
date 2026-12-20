package com.example.photo.engine.player

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume
import kotlin.math.min

enum class TargetVideoSizePreset(val targetMb: Int, val label: String) {
    MB_15(15, "15 MB"),
    MB_25(25, "25 MB"),
    MB_50(50, "50 MB")
}

data class TargetCompressionPlan(
    val targetBytes: Long,
    val targetVideoBitrateBps: Int,
    val audioBitrateBps: Int,
    val targetShortEdgePx: Int
)

data class CompressedVideoResult(
    val uri: Uri,
    val fileName: String,
    val outputBytes: Long,
    val targetVideoBitrateBps: Int,
    val targetShortEdgePx: Int
)

/**
 * Feature 4 (Part A - Batch 3): Smart Video Compressor with Exact Target Size Picker (`15/25/50/Custom MB`).
 *
 * Computes exact target video bitrate (`(targetBytes * 8 / durationSec) - audioBitrate`) with
 * intelligent resolution scaling (`1080p` / `720p` / `480p` / `360p`) and transcodes using
 * Media3 `Transformer` (`H.265` / `H.264` fallback) while emitting live `[0..1]` progress.
 */
@UnstableApi
object TargetSizeVideoCompressor {

    const val DEFAULT_AUDIO_BITRATE_BPS = 96_000
    const val LOW_AUDIO_BITRATE_BPS = 64_000
    const val MIN_VIDEO_BITRATE_BPS = 220_000

    fun computeCompressionPlan(
        targetMb: Int,
        durationMs: Long,
        sourceWidth: Int,
        sourceHeight: Int
    ): TargetCompressionPlan {
        val safeMb = targetMb.coerceIn(2, 2000)
        // Leave 4% container muxer headroom so final MP4 stays <= targetMb
        val targetBytes = (safeMb.toLong() * 1024L * 1024L * 96L) / 100L
        val durationSec = (durationMs.coerceAtLeast(1_000L) / 1000.0)
        val totalBps = ((targetBytes * 8.0) / durationSec).toLong()
        val audioBps = if (totalBps < 650_000L) LOW_AUDIO_BITRATE_BPS else DEFAULT_AUDIO_BITRATE_BPS
        val videoBps = (totalBps - audioBps).toInt().coerceIn(MIN_VIDEO_BITRATE_BPS, 14_000_000)

        val nativeShort = min(sourceWidth, sourceHeight).let { if (it > 0) it else 1080 }
        val targetShort = when {
            videoBps < 550_000 -> min(nativeShort, 480)
            videoBps < 1_350_000 -> min(nativeShort, 720)
            else -> min(nativeShort, 1080)
        }.coerceAtLeast(360)

        return TargetCompressionPlan(
            targetBytes = targetBytes,
            targetVideoBitrateBps = videoBps,
            audioBitrateBps = audioBps,
            targetShortEdgePx = targetShort
        )
    }

    suspend fun compressVideoToTargetMb(
        context: Context,
        sourceUri: Uri,
        baseTitle: String,
        targetMb: Int,
        durationMs: Long,
        sourceWidth: Int,
        sourceHeight: Int,
        preferHevc: Boolean = true,
        saveToMovies: Boolean = true,
        onProgress: (Float) -> Unit = {}
    ): CompressedVideoResult? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val plan = computeCompressionPlan(targetMb, durationMs, sourceWidth, sourceHeight)
        val safeName = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse_Video" }
        val fileName = "${safeName}_${targetMb}MB_${System.currentTimeMillis()}.mp4"
        val tempFile = File(File(appContext.cacheDir, "shared_exports").apply { mkdirs() }, fileName)

        val primaryMime = if (preferHevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264
        var ok = runTransformerCompress(appContext, sourceUri, tempFile, plan, primaryMime, onProgress)
        if (!ok && preferHevc) {
            tempFile.delete()
            ok = runTransformerCompress(appContext, sourceUri, tempFile, plan, MimeTypes.VIDEO_H264, onProgress)
        }
        if (!ok || !tempFile.exists() || tempFile.length() <= 0L) {
            tempFile.delete()
            return@withContext null
        }

        val finalSize = tempFile.length()
        val finalUri = if (saveToMovies) {
            val saved = publishToMoviesCompressed(appContext, tempFile, fileName)
            if (saved != null) {
                tempFile.delete()
                saved
            } else {
                FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", tempFile)
            }
        } else {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", tempFile)
        }

        CompressedVideoResult(
            uri = finalUri,
            fileName = fileName,
            outputBytes = finalSize,
            targetVideoBitrateBps = plan.targetVideoBitrateBps,
            targetShortEdgePx = plan.targetShortEdgePx
        )
    }

    private suspend fun runTransformerCompress(
        context: Context,
        sourceUri: Uri,
        outFile: File,
        plan: TargetCompressionPlan,
        videoMime: String,
        onProgress: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val videoEffects = listOf(Presentation.createForHeight(plan.targetShortEdgePx))
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            var completed = false
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(videoMime)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setLooper(Looper.getMainLooper())
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        completed = true
                        onProgress(1f)
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        completed = true
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            val mainHandler = Handler(Looper.getMainLooper())
            val holder = ProgressHolder()
            val progressRunnable = object : Runnable {
                override fun run() {
                    if (!completed && cont.isActive) {
                        val state = runCatching { transformer.getProgress(holder) }.getOrNull()
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        mainHandler.postDelayed(this, 180L)
                    }
                }
            }

            mainHandler.post {
                runCatching {
                    transformer.start(edited, outFile.absolutePath)
                    mainHandler.postDelayed(progressRunnable, 180L)
                }.onFailure {
                    completed = true
                    if (cont.isActive) cont.resume(false)
                }
            }
            cont.invokeOnCancellation {
                completed = true
                mainHandler.removeCallbacks(progressRunnable)
                runCatching { transformer.cancel() }
            }
        }
    }

    private fun publishToMoviesCompressed(context: Context, tempFile: File, displayName: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glimpse_Compressed")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(tempFile).use { it.copyTo(out) }
                }
                cv.clear()
                cv.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "Glimpse_Compressed"
                ).apply { mkdirs() }
                val dest = File(dir, displayName)
                tempFile.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
