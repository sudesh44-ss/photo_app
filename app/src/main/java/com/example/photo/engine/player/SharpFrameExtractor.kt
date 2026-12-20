package com.example.photo.engine.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.photo.engine.ai.FaceClusterMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SharpFrameCaptureResult(
    val savedUri: Uri,
    val displayName: String,
    val timestampMs: Long,
    val sharpnessScore: Float,
    val previewBitmap: Bitmap
)

data class ScoredFrameCandidate(
    val timestampMs: Long,
    val sharpnessScore: Float
)

/**
 * Extracts `±15` candidate frames (`±500ms`) around the current playhead via
 * `MediaMetadataRetriever`, evaluates Laplacian variance sharpness on `Dispatchers.Default`,
 * and exports the sharpest full-resolution frame to `Pictures/Glimpse_Frames/`.
 */
object SharpFrameExtractor {

    const val CANDIDATE_RADIUS_FRAMES: Int = 15
    const val FRAME_STEP_MS: Long = 33L
    const val OUTPUT_SUBFOLDER: String = "Glimpse_Frames"

    fun buildCandidateTimestamps(centerPositionMs: Long, durationMs: Long): List<Long> {
        val maxTs = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        return (-CANDIDATE_RADIUS_FRAMES..CANDIDATE_RADIUS_FRAMES)
            .map { offset -> (centerPositionMs + offset * FRAME_STEP_MS).coerceIn(0L, maxTs) }
            .distinct()
    }

    fun pickBestCandidate(candidates: List<ScoredFrameCandidate>): ScoredFrameCandidate? =
        candidates.maxByOrNull { it.sharpnessScore }

    fun scoreBitmapSharpness(bitmap: Bitmap): Float {
        val targetW = bitmap.width.coerceAtMost(240).coerceAtLeast(16)
        val scale = targetW.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(16)
        val scaled = if (bitmap.width > targetW) {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val score = FaceClusterMatcher.computeLaplacianVariance(pixels, scaled.width, scaled.height)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        return score
    }

    suspend fun grabSharpestFrameAndSave(
        context: Context,
        videoUri: Uri,
        filePath: String,
        centerPositionMs: Long,
        durationMs: Long
    ): SharpFrameCaptureResult? = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext ?: context
        val retriever = MediaMetadataRetriever()
        try {
            if (filePath.isNotBlank() && File(filePath).exists()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(appContext, videoUri)
            }

            val timestamps = buildCandidateTimestamps(centerPositionMs, durationMs)
            val scored = mutableListOf<ScoredFrameCandidate>()

            for (tsMs in timestamps) {
                val sampleBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        retriever.getScaledFrameAtTime(
                            tsMs * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            320,
                            320
                        )
                    }.getOrNull()
                } else {
                    runCatching {
                        retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    }.getOrNull()
                }
                if (sampleBmp != null) {
                    val sharpness = scoreBitmapSharpness(sampleBmp)
                    scored += ScoredFrameCandidate(tsMs, sharpness)
                    if (!sampleBmp.isRecycled) sampleBmp.recycle()
                }
            }

            val best = pickBestCandidate(scored) ?: ScoredFrameCandidate(centerPositionMs, 0f)
            val fullFrame = runCatching {
                retriever.getFrameAtTime(best.timestampMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(centerPositionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull() ?: return@withContext null

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val displayName = "Glimpse_Frame_$stamp.jpg"
            val savedUri = withContext(Dispatchers.IO) {
                saveFrameToPictures(appContext, displayName, fullFrame)
            } ?: return@withContext null

            val previewScale = (160f / maxOf(fullFrame.width, fullFrame.height).coerceAtLeast(1)).coerceAtMost(1f)
            val previewBmp = Bitmap.createScaledBitmap(
                fullFrame,
                (fullFrame.width * previewScale).toInt().coerceAtLeast(1),
                (fullFrame.height * previewScale).toInt().coerceAtLeast(1),
                true
            )
            if (!fullFrame.isRecycled) fullFrame.recycle()

            SharpFrameCaptureResult(
                savedUri = savedUri,
                displayName = displayName,
                timestampMs = best.timestampMs,
                sharpnessScore = best.sharpnessScore,
                previewBitmap = previewBmp
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveFrameToPictures(context: Context, displayName: String, bitmap: Bitmap): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$OUTPUT_SUBFOLDER")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    OUTPUT_SUBFOLDER
                ).apply { mkdirs() }
                val file = File(dir, displayName)
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 96, it) }
                Uri.fromFile(file)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
