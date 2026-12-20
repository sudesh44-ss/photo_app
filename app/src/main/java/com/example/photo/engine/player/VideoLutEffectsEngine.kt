package com.example.photo.engine.player

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.photo.engine.editor.VideoEditorState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume

enum class VideoLutPreset(
    val label: String,
    val badgeColorHex: Long
) {
    ORIGINAL("Original", 0xFFFFFFFFL),
    CINEMATIC_TEAL_ORANGE("Cinematic Teal & Orange", 0xFF38BDF8L),
    HDR_VIVID_BOOST("HDR Vivid Boost", 0xFFF59E0BL),
    WARM_VINTAGE_FILM("Warm Vintage Film", 0xFFFB923CL),
    CRISP_MONOCHROME("Crisp Monochrome", 0xFFD4D4D8L)
}

/**
 * Feature 4 (Part A): Real-Time OpenGL LUT Color Filters (`Media3 RgbMatrix` shaders)
 * for smooth live Video Player / Video Editor playback plus optional Media3 `Transformer` export.
 */
@UnstableApi
object VideoLutEffectsEngine {

    private fun saturationMatrix(sat: Float): FloatArray {
        val invSat = 1f - sat
        val r = 0.213f * invSat
        val g = 0.715f * invSat
        val b = 0.072f * invSat
        return floatArrayOf(
            r + sat, g, b, 0f, 0f,
            r, g + sat, b, 0f, 0f,
            r, g, b + sat, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun contrastMatrix(contrast: Float): FloatArray {
        val t = (-0.5f * contrast + 0.5f) * 255f
        return floatArrayOf(
            contrast, 0f, 0f, 0f, t,
            0f, contrast, 0f, 0f, t,
            0f, 0f, contrast, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun concatMatrices(first: FloatArray, second: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val rowOff = row * 5
            for (col in 0 until 4) {
                out[rowOff + col] =
                    second[rowOff] * first[col] +
                        second[rowOff + 1] * first[5 + col] +
                        second[rowOff + 2] * first[10 + col] +
                        second[rowOff + 3] * first[15 + col]
            }
            out[rowOff + 4] =
                second[rowOff] * first[4] +
                    second[rowOff + 1] * first[9] +
                    second[rowOff + 2] * first[14] +
                    second[rowOff + 3] * first[19] +
                    second[rowOff + 4]
        }
        return out
    }

    fun buildRowMajor4x5Matrix(preset: VideoLutPreset): FloatArray = when (preset) {
        VideoLutPreset.ORIGINAL -> floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoLutPreset.CINEMATIC_TEAL_ORANGE -> concatMatrices(
            saturationMatrix(1.18f),
            floatArrayOf(
                1.14f, 0.04f, -0.06f, 0f, 8f,
                0.02f, 1.02f, 0.05f, 0f, 0f,
                -0.08f, 0.06f, 1.12f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        VideoLutPreset.HDR_VIVID_BOOST -> concatMatrices(
            saturationMatrix(1.36f),
            contrastMatrix(1.16f)
        )
        VideoLutPreset.WARM_VINTAGE_FILM -> concatMatrices(
            saturationMatrix(0.86f),
            floatArrayOf(
                1.14f, 0.06f, 0f, 0f, 10f,
                0.02f, 1.04f, 0f, 0f, 4f,
                -0.04f, 0f, 0.84f, 0f, 2f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        VideoLutPreset.CRISP_MONOCHROME -> concatMatrices(
            saturationMatrix(0f),
            contrastMatrix(1.24f)
        )
    }

    fun buildGlColorMatrix4x4(preset: VideoLutPreset): FloatArray =
        VideoEditorState.toGlColorMatrix4x4(buildRowMajor4x5Matrix(preset))

    fun buildLiveVideoEffects(preset: VideoLutPreset): List<Effect> {
        if (preset == VideoLutPreset.ORIGINAL) return emptyList()
        val glMat = buildGlColorMatrix4x4(preset)
        return listOf(RgbMatrix { _, _ -> glMat })
    }

    suspend fun exportVideoWithLut(
        context: Context,
        sourceUri: Uri,
        preset: VideoLutPreset,
        baseTitle: String
    ): Uri? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val safeName = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse_Video" }
        val fileName = "${safeName}_${preset.name.lowercase()}_${System.currentTimeMillis()}.mp4"
        val tempOut = File(appContext.cacheDir, fileName)

        val videoEffects = buildLiveVideoEffects(preset)
        val mediaItem = MediaItem.fromUri(sourceUri)
        val edited = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val success = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(appContext)
                    .setLooper(Looper.getMainLooper())
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()
                Handler(Looper.getMainLooper()).post {
                    runCatching { transformer.start(edited, tempOut.absolutePath) }
                        .onFailure { if (cont.isActive) cont.resume(false) }
                }
                cont.invokeOnCancellation { runCatching { transformer.cancel() } }
            }
        }

        if (!success || !tempOut.exists() || tempOut.length() <= 0L) {
            tempOut.delete()
            return@withContext null
        }

        val published = publishMp4ToMovies(appContext, tempOut, fileName)
        tempOut.delete()
        published
    }

    private fun publishMp4ToMovies(context: Context, tempFile: File, displayName: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glimpse_LUT")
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
                    "Glimpse_LUT"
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
