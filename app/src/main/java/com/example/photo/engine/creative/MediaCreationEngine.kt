package com.example.photo.engine.creative

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.photo.engine.editor.FilterPreset
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CollageTemplate(val label: String, val maxSlots: Int) {
    TWO_SPLIT("2-Split", 2),
    THREE_GRID("3-Grid", 3),
    FOUR_BENTO("4-Bento", 4),
    SIX_GRID("6-Grid", 6),
    NINE_GRID("9-Grid", 9)
}

enum class CollageBackground(val label: String, val colorInt: Int) {
    AMOLED("AMOLED", Color.BLACK),
    WHITE("Pure White", Color.WHITE),
    PASTEL("Frosted Pastel", Color.rgb(26, 25, 36))
}

data class CollageSlot(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

enum class ReelAspectRatio(val label: String, val width: Int, val height: Int) {
    PORTRAIT_9_16("9:16 Reel", 720, 1280),
    SQUARE_1_1("1:1 Square", 720, 720),
    LANDSCAPE_16_9("16:9 Wide", 1280, 720)
}

enum class MoodPreset(
    val title: String,
    val subtitle: String,
    val filterPreset: FilterPreset,
    val previewColorHex: Long
) {
    AMOLED_NOIR("AMOLED Noir", "Crisp high-contrast monochrome", FilterPreset.ONYX, 0xFF141418),
    GOLDEN_HOUR("Golden Hour", "Warm sunset & rich contrast", FilterPreset.HONEY, 0xFFE6A454),
    SOFT_FILM("Soft Film", "Gentle pastel bloom & tone", FilterPreset.BLUSH, 0xFFD99BA8),
    COOL_STUDIO("Cool Studio", "Clean cool highlights & teal tint", FilterPreset.ISLA, 0xFF6BA6C4)
}

data class CreatedMediaResult(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val shareUri: Uri = uri
)

data class ImportMediaSummary(
    val importedImages: Int,
    val importedVideos: Int,
    val failedCount: Int,
    val savedImageUris: List<Uri> = emptyList(),
    val savedDisplayNames: List<String> = emptyList()
)

/**
 * 100% on-device offline creative & SAF import engine shared across Collections Hub tools:
 * Collage PNG, Highlight Reel MP4, Animated GIF, Multi-page PDF, Moods LUT sets, and SAF import.
 */
object MediaCreationEngine {

    fun buildCollageLayoutSlots(template: CollageTemplate, itemCount: Int): List<CollageSlot> {
        val count = itemCount.coerceIn(1, template.maxSlots)
        return when (template) {
            CollageTemplate.TWO_SPLIT -> if (count <= 1) {
                listOf(CollageSlot(0f, 0f, 1f, 1f))
            } else {
                listOf(
                    CollageSlot(0f, 0f, 0.5f, 1f),
                    CollageSlot(0.5f, 0f, 1f, 1f)
                )
            }
            CollageTemplate.THREE_GRID -> when (count) {
                1 -> listOf(CollageSlot(0f, 0f, 1f, 1f))
                2 -> buildCollageLayoutSlots(CollageTemplate.TWO_SPLIT, 2)
                else -> listOf(
                    CollageSlot(0f, 0f, 0.55f, 1f),
                    CollageSlot(0.55f, 0f, 1f, 0.5f),
                    CollageSlot(0.55f, 0.5f, 1f, 1f)
                )
            }
            CollageTemplate.FOUR_BENTO -> buildGridSlots(cols = 2, rows = 2, count = count)
            CollageTemplate.SIX_GRID -> buildGridSlots(cols = 2, rows = 3, count = count)
            CollageTemplate.NINE_GRID -> buildGridSlots(cols = 3, rows = 3, count = count)
        }
    }

    private fun buildGridSlots(cols: Int, rows: Int, count: Int): List<CollageSlot> {
        val slots = ArrayList<CollageSlot>(count)
        for (i in 0 until count) {
            val r = i / cols
            val c = i % cols
            slots.add(
                CollageSlot(
                    left = c.toFloat() / cols,
                    top = r.toFloat() / rows,
                    right = (c + 1).toFloat() / cols,
                    bottom = (r + 1).toFloat() / rows
                )
            )
        }
        return slots
    }

    fun recommendedTemplateForCount(count: Int): CollageTemplate = when {
        count <= 2 -> CollageTemplate.TWO_SPLIT
        count == 3 -> CollageTemplate.THREE_GRID
        count == 4 -> CollageTemplate.FOUR_BENTO
        count <= 6 -> CollageTemplate.SIX_GRID
        else -> CollageTemplate.NINE_GRID
    }

    suspend fun renderCollageBitmap(
        context: Context,
        items: List<ScreenshotItem>,
        template: CollageTemplate,
        spacingPxRatio: Float,
        cornerRadiusRatio: Float,
        background: CollageBackground,
        canvasSizePx: Int = 1800
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(canvasSizePx, canvasSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(background.colorInt)

        val slots = buildCollageLayoutSlots(template, items.size)
        val gap = (spacingPxRatio.coerceIn(0f, 0.04f) * canvasSizePx)
        val corner = (cornerRadiusRatio.coerceIn(0f, 0.08f) * canvasSizePx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val decodeCap = max(480, (canvasSizePx * 0.72f).roundToInt())
        for (idx in slots.indices) {
            val slot = slots[idx]
            val item = items.getOrNull(idx) ?: continue
            val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, decodeCap)
                ?: continue
            try {
                val rect = RectF(
                    slot.left * canvasSizePx + gap,
                    slot.top * canvasSizePx + gap,
                    slot.right * canvasSizePx - gap,
                    slot.bottom * canvasSizePx - gap
                )
                if (rect.width() > 4f && rect.height() > 4f) {
                    val saveCount = canvas.save()
                    if (corner > 0.5f) {
                        val clip = Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) }
                        canvas.clipPath(clip)
                    } else {
                        canvas.clipRect(rect)
                    }
                    drawCenterCroppedBitmap(canvas, bmp, rect, paint)
                    canvas.restoreToCount(saveCount)
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        out
    }

    suspend fun saveCollagePng(
        context: Context,
        items: List<ScreenshotItem>,
        template: CollageTemplate,
        spacingPxRatio: Float,
        cornerRadiusRatio: Float,
        background: CollageBackground
    ): CreatedMediaResult? = withContext(Dispatchers.Default) {
        val bitmap = renderCollageBitmap(
            context = context,
            items = items,
            template = template,
            spacingPxRatio = spacingPxRatio,
            cornerRadiusRatio = cornerRadiusRatio,
            background = background,
            canvasSizePx = 2048
        )
        val name = "Glimpse_Collage_${System.currentTimeMillis()}.png"
        try {
            val savedUri = saveBitmapToMediaStore(
                context = context,
                bitmap = bitmap,
                displayName = name,
                mimeType = "image/png",
                relativeSubDir = "${Environment.DIRECTORY_PICTURES}/Glimpse/Collages",
                format = Bitmap.CompressFormat.PNG,
                quality = 100
            ) ?: return@withContext null
            CreatedMediaResult(savedUri, name, "image/png", savedUri)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun exportHighlightReelMp4(
        context: Context,
        items: List<ScreenshotItem>,
        aspectRatio: ReelAspectRatio,
        slideDurationMs: Long,
        onProgress: (Float) -> Unit = {}
    ): CreatedMediaResult? = withContext(Dispatchers.Default) {
        if (items.isEmpty()) return@withContext null
        val width = aspectRatio.width
        val height = aspectRatio.height
        val fps = 24
        val slideFrames = ((slideDurationMs.coerceIn(1000L, 5000L) / 1000.0) * fps).roundToInt().coerceAtLeast(18)
        val transitionFrames = if (items.size > 1) 8 else 0
        val frameDurationUs = 1_000_000L / fps

        val bitmaps = ArrayList<Bitmap>(items.size)
        try {
            val maxDim = max(width, height)
            for (item in items) {
                ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, maxDim)?.let {
                    bitmaps.add(it)
                }
            }
            if (bitmaps.isEmpty()) return@withContext null

            val tempFile = File(context.cacheDir, "glimpse_reel_${System.currentTimeMillis()}.mp4")
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            val muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val destRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
            val totalFrames = bitmaps.size * slideFrames
            var ptsFrame = 0L

            try {
                encoder.start()

                fun drainEncoder(endOfStream: Boolean) {
                    if (endOfStream) encoder.signalEndOfInputStream()
                    while (true) {
                        val idx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                        when {
                            idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream) break
                            }
                            idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    trackIndex = muxer.addTrack(encoder.outputFormat)
                                    muxer.start()
                                    muxerStarted = true
                                }
                            }
                            idx >= 0 -> {
                                val encodedData = encoder.getOutputBuffer(idx)
                                if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                        encodedData.position(bufferInfo.offset)
                                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                        bufferInfo.presentationTimeUs = ptsFrame * frameDurationUs
                                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                        ptsFrame++
                                    }
                                }
                                encoder.releaseOutputBuffer(idx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                            }
                        }
                    }
                }

                var renderedFrames = 0
                for (i in bitmaps.indices) {
                    val currentBmp = bitmaps[i]
                    val nextBmp = bitmaps.getOrNull(i + 1)
                    for (f in 0 until slideFrames) {
                        val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            inputSurface.lockHardwareCanvas()
                        } else {
                            inputSurface.lockCanvas(null)
                        }
                        try {
                            canvas.drawColor(Color.BLACK)
                            paint.alpha = 255
                            drawCenterCroppedBitmap(canvas, currentBmp, destRect, paint)
                            if (nextBmp != null && transitionFrames > 0 && f >= slideFrames - transitionFrames) {
                                val frac = (f - (slideFrames - transitionFrames) + 1).toFloat() / transitionFrames.toFloat()
                                paint.alpha = (frac.coerceIn(0f, 1f) * 255f).roundToInt()
                                drawCenterCroppedBitmap(canvas, nextBmp, destRect, paint)
                            }
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        renderedFrames++
                        drainEncoder(false)
                        if (renderedFrames % 6 == 0) {
                            onProgress((renderedFrames.toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.96f))
                        }
                    }
                }
                drainEncoder(true)
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }

            if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
            val displayName = "Glimpse_Reel_${System.currentTimeMillis()}.mp4"
            val savedUri = saveFileToMediaStoreVideo(
                context = context,
                sourceFile = tempFile,
                displayName = displayName,
                relativeSubDir = "${Environment.DIRECTORY_MOVIES}/Glimpse"
            )
            tempFile.delete()
            onProgress(1f)
            savedUri?.let { CreatedMediaResult(it, displayName, "video/mp4", it) }
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    suspend fun exportAnimatedGif(
        context: Context,
        items: List<ScreenshotItem>,
        frameDelayMs: Int,
        maxDimensionPx: Int = 480,
        onProgress: (Float) -> Unit = {}
    ): CreatedMediaResult? = withContext(Dispatchers.Default) {
        if (items.size < 2) return@withContext null
        val bitmaps = ArrayList<Bitmap>(items.size)
        try {
            var targetW = 0
            var targetH = 0
            for (item in items) {
                val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, maxDimensionPx)
                    ?: continue
                if (targetW == 0) {
                    targetW = bmp.width.coerceAtLeast(16)
                    targetH = bmp.height.coerceAtLeast(16)
                    bitmaps.add(bmp)
                } else {
                    val normalized = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    val c = Canvas(normalized)
                    c.drawColor(Color.BLACK)
                    drawCenterCroppedBitmap(
                        c,
                        bmp,
                        RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    bmp.recycle()
                    bitmaps.add(normalized)
                }
            }
            if (bitmaps.size < 2) return@withContext null

            val encodedBytes = encodeGifBytes(
                frames = bitmaps,
                width = targetW,
                height = targetH,
                delayCentiseconds = (frameDelayMs.coerceIn(100, 1000) / 10).coerceAtLeast(10),
                onProgress = onProgress
            )
            val displayName = "Glimpse_Anim_${System.currentTimeMillis()}.gif"
            val savedUri = saveBytesToMediaStoreImage(
                context = context,
                bytes = encodedBytes,
                displayName = displayName,
                mimeType = "image/gif",
                relativeSubDir = "${Environment.DIRECTORY_PICTURES}/Glimpse/GIFs"
            ) ?: return@withContext null
            onProgress(1f)
            CreatedMediaResult(savedUri, displayName, "image/gif", savedUri)
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Pure Kotlin deterministic GIF89a encoder with shared 6x6x6 + 40 greyscale palette + Netscape loop.
     */
    internal fun encodeGifBytes(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        delayCentiseconds: Int,
        onProgress: (Float) -> Unit = {}
    ): ByteArray {
        val out = ByteArrayOutputStream(64 * 1024)
        // Header GIF89a
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        // Logical Screen Descriptor: width, height, GCT=1 (0x80), color res=7 (0x70), size=7 (256 colors -> 0x07) => 0xF7
        writeShortLE(out, width)
        writeShortLE(out, height)
        out.write(0xF7)
        out.write(0)
        out.write(0)

        // Global Color Table: 216 (6x6x6) + 40 greyscale steps = 256 RGB triplets
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    out.write((r * 51))
                    out.write((g * 51))
                    out.write((b * 51))
                }
            }
        }
        for (i in 0 until 40) {
            val v = (i * 255) / 39
            out.write(v)
            out.write(v)
            out.write(v)
        }

        // Netscape 2.0 Application Extension (infinite loop = 0)
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShortLE(out, 0)
        out.write(0)

        val pixels = IntArray(width * height)
        val indexed = ByteArray(width * height)
        val bayer2x2 = intArrayOf(0, 2, 3, 1)

        frames.forEachIndexed { frameIdx, bmp ->
            bmp.getPixels(pixels, 0, width, 0, 0, width, height)
            for (y in 0 until height) {
                val rowOff = y * width
                for (x in 0 until width) {
                    val argb = pixels[rowOff + x]
                    val dither = (bayer2x2[(y and 1) * 2 + (x and 1)] - 1) * 12
                    val r = (((argb ushr 16) and 0xFF) + dither).coerceIn(0, 255)
                    val g = (((argb ushr 8) and 0xFF) + dither).coerceIn(0, 255)
                    val b = ((argb and 0xFF) + dither).coerceIn(0, 255)
                    val idx = if (max(max(r, g), b) - min(min(r, g), b) <= 10) {
                        val lum = (r * 30 + g * 59 + b * 11) / 100
                        216 + ((lum * 39) / 255).coerceIn(0, 39)
                    } else {
                        ((r + 25) / 51).coerceIn(0, 5) * 36 +
                            ((g + 25) / 51).coerceIn(0, 5) * 6 +
                            ((b + 25) / 51).coerceIn(0, 5)
                    }
                    indexed[rowOff + x] = idx.toByte()
                }
            }

            // Graphic Control Extension
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write(0x04) // disposal=1 (do not dispose)
            writeShortLE(out, delayCentiseconds)
            out.write(0)
            out.write(0)

            // Image Descriptor
            out.write(0x2C)
            writeShortLE(out, 0)
            writeShortLE(out, 0)
            writeShortLE(out, width)
            writeShortLE(out, height)
            out.write(0) // no local color table

            writeGifLzwImageData(out, indexed, 8)
            onProgress(((frameIdx + 1).toFloat() / frames.size.toFloat()) * 0.9f)
        }

        out.write(0x3B) // GIF Trailer
        return out.toByteArray()
    }

    internal fun writeGifLzwImageData(out: OutputStream, pixels: ByteArray, minCodeSize: Int) {
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var nextCode = eoiCode + 1
        var codeSize = minCodeSize + 1
        var maxCodeLimit = 1 shl codeSize

        val hashKeys = IntArray(5003) { -1 }
        val hashValues = IntArray(5003)

        var bitBuf = 0
        var bitCount = 0
        val subBlock = ByteArray(255)
        var subLen = 0

        fun flushSubBlock() {
            if (subLen > 0) {
                out.write(subLen)
                out.write(subBlock, 0, subLen)
                subLen = 0
            }
        }

        fun emitCode(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock[subLen++] = (bitBuf and 0xFF).toByte()
                if (subLen == 255) flushSubBlock()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        fun resetTable() {
            hashKeys.fill(-1)
            nextCode = eoiCode + 1
            codeSize = minCodeSize + 1
            maxCodeLimit = 1 shl codeSize
        }

        emitCode(clearCode)
        var prefix = pixels[0].toInt() and 0xFF

        for (i in 1 until pixels.size) {
            val k = pixels[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            var slot = ((prefix shl 4) xor k) % 5003
            if (slot < 0) slot += 5003
            var found = -1
            while (hashKeys[slot] != -1) {
                if (hashKeys[slot] == key) {
                    found = hashValues[slot]
                    break
                }
                slot = (slot + 1) % 5003
            }
            if (found != -1) {
                prefix = found
            } else {
                emitCode(prefix)
                if (nextCode < 4096) {
                    hashKeys[slot] = key
                    hashValues[slot] = nextCode++
                    if (nextCode >= maxCodeLimit && codeSize < 12) {
                        codeSize++
                        maxCodeLimit = 1 shl codeSize
                    }
                } else {
                    emitCode(clearCode)
                    resetTable()
                }
                prefix = k
            }
        }

        emitCode(prefix)
        emitCode(eoiCode)
        if (bitCount > 0) {
            subBlock[subLen++] = (bitBuf and 0xFF).toByte()
        }
        flushSubBlock()
        out.write(0) // Block terminator
    }

    suspend fun exportPdfDocument(
        context: Context,
        items: List<ScreenshotItem>,
        documentTitle: String,
        onProgress: (Float) -> Unit = {}
    ): CreatedMediaResult? = withContext(Dispatchers.Default) {
        if (items.isEmpty()) return@withContext null
        val pdf = PdfDocument()
        val pageW = 1240 // High-clarity A4 (~150 DPI)
        val pageH = 1754
        val margin = 48f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            items.forEachIndexed { idx, item ->
                val bmp = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 1800)
                if (bmp != null) {
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                        val page = pdf.startPage(pageInfo)
                        val c = page.canvas
                        c.drawColor(Color.WHITE)

                        val availW = pageW - margin * 2f
                        val availH = pageH - margin * 2f
                        val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val left = (pageW - drawW) / 2f
                        val top = (pageH - drawH) / 2f
                        c.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), paint)
                        pdf.finishPage(page)
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                onProgress(((idx + 1).toFloat() / items.size.toFloat()) * 0.9f)
            }

            if (pdf.pages.isEmpty()) return@withContext null
            val safeTitle = documentTitle.trim()
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                .ifBlank { "Glimpse_Doc" }
            val displayName = "${safeTitle}_${System.currentTimeMillis()}.pdf"

            val resultUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/Glimpse")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val outUri = resolver.insert(MediaStore.Files.getContentUri("external"), cv)
                    ?: return@withContext null
                resolver.openOutputStream(outUri)?.use { pdf.writeTo(it) }
                cv.clear()
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(outUri, cv, null, null)
                outUri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Glimpse")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, displayName)
                FileOutputStream(outFile).use { pdf.writeTo(it) }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("application/pdf"), null)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }

            onProgress(1f)
            CreatedMediaResult(resultUri, displayName, "application/pdf", resultUri)
        } finally {
            runCatching { pdf.close() }
        }
    }

    suspend fun exportMoodCopies(
        context: Context,
        items: List<ScreenshotItem>,
        mood: MoodPreset,
        onProgress: (Float) -> Unit = {}
    ): List<String> = withContext(Dispatchers.Default) {
        val savedNames = ArrayList<String>(items.size)
        val matrix = ColorMatrix(mood.filterPreset.blendedMatrix20(0.9f))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }

        items.forEachIndexed { idx, item ->
            val src = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 2400)
            if (src != null) {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                try {
                    Canvas(out).drawBitmap(src, 0f, 0f, paint)
                    val safeTag = mood.title.replace(" ", "_")
                    val displayName = "Glimpse_${safeTag}_${System.currentTimeMillis()}_$idx.jpg"
                    val uri = saveBitmapToMediaStore(
                        context = context,
                        bitmap = out,
                        displayName = displayName,
                        mimeType = "image/jpeg",
                        relativeSubDir = "${Environment.DIRECTORY_PICTURES}/Glimpse/Moods",
                        format = Bitmap.CompressFormat.JPEG,
                        quality = 94
                    )
                    if (uri != null) savedNames.add(displayName)
                } finally {
                    if (!src.isRecycled) src.recycle()
                    if (!out.isRecycled) out.recycle()
                }
            }
            onProgress(((idx + 1).toFloat() / max(1, items.size).toFloat()))
        }
        savedNames
    }

    suspend fun importDocumentsFromUris(
        context: Context,
        uris: List<Uri>,
        targetSubFolder: String = "Imported"
    ): ImportMediaSummary = withContext(Dispatchers.IO) {
        var importedImages = 0
        var importedVideos = 0
        var failedCount = 0
        val savedImageUris = ArrayList<Uri>()
        val savedDisplayNames = ArrayList<String>()
        val resolver = context.contentResolver
        val cleanSubFolder = targetSubFolder.trim().ifBlank { "Imported" }

        for (srcUri in uris) {
            try {
                val mime = resolver.getType(srcUri) ?: "image/jpeg"
                val rawName = queryDisplayName(context, srcUri)
                    ?: "Imported_${System.currentTimeMillis()}.${if (mime.startsWith("video")) "mp4" else "jpg"}"
                val originalDateTaken = queryDateTakenMs(context, srcUri)
                val isVideo = mime.startsWith("video/")

                val outUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val collection = if (isVideo) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val relPath = if (isVideo) {
                        "${Environment.DIRECTORY_MOVIES}/Glimpse/$cleanSubFolder"
                    } else {
                        "${Environment.DIRECTORY_PICTURES}/Glimpse/$cleanSubFolder"
                    }
                    val cv = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, rawName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mime)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        if (originalDateTaken != null && originalDateTaken > 0L) {
                            put(MediaStore.MediaColumns.DATE_TAKEN, originalDateTaken)
                        }
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val inserted = resolver.insert(collection, cv)
                    if (inserted != null) {
                        resolver.openInputStream(srcUri)?.use { input ->
                            resolver.openOutputStream(inserted)?.use { output ->
                                input.copyTo(output, bufferSize = 32 * 1024)
                            }
                        }
                        cv.clear()
                        cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(inserted, cv, null, null)
                    }
                    inserted
                } else {
                    @Suppress("DEPRECATION")
                    val root = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(root), "Glimpse/$cleanSubFolder")
                    if (!dir.exists()) dir.mkdirs()
                    val dest = File(dir, "${System.currentTimeMillis()}_$rawName")
                    resolver.openInputStream(srcUri)?.use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
                    Uri.fromFile(dest)
                }

                if (outUri != null) {
                    savedDisplayNames.add(rawName)
                    if (isVideo) {
                        importedVideos++
                    } else {
                        importedImages++
                        savedImageUris.add(outUri)
                    }
                } else {
                    failedCount++
                }
            } catch (_: Exception) {
                failedCount++
            }
        }

        ImportMediaSummary(importedImages, importedVideos, failedCount, savedImageUris, savedDisplayNames)
    }

    fun openResultIntent(context: Context, result: CreatedMediaResult): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.shareUri, result.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open ${result.displayName}"))
        true
    } catch (_: Exception) {
        false
    }

    fun shareResultIntent(context: Context, result: CreatedMediaResult): Boolean = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, result.shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${result.displayName}"))
        true
    } catch (_: Exception) {
        false
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && c.moveToFirst()) c.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryDateTakenMs(context: Context, uri: Uri): Long? {
        return try {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_TAKEN), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                if (idx != -1 && c.moveToFirst()) c.getLong(idx).takeIf { it > 0L } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun drawCenterCroppedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, paint: Paint) {
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val scale = max(dst.width() / bw, dst.height() / bh)
        val dx = dst.centerX() - (bw * scale) / 2f
        val dy = dst.centerY() - (bh * scale) / 2f
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bmp, matrix, paint)
    }

    private fun saveBitmapToMediaStore(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        mimeType: String,
        relativeSubDir: String,
        format: Bitmap.CompressFormat,
        quality: Int
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativeSubDir)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            resolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(format, quality, stream)
            }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStorageDirectory(), relativeSubDir)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, displayName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(format, quality, fos)
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }.getOrElse { Uri.fromFile(outFile) }
        }
    }

    private fun saveBytesToMediaStoreImage(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
        relativeSubDir: String
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativeSubDir)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStorageDirectory(), relativeSubDir)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, displayName)
            FileOutputStream(outFile).use { it.write(bytes) }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            Uri.fromFile(outFile)
        }
    }

    private fun saveFileToMediaStoreVideo(
        context: Context,
        sourceFile: File,
        displayName: String,
        relativeSubDir: String
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, relativeSubDir)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            resolver.openOutputStream(uri)?.use { output ->
                sourceFile.inputStream().use { input -> input.copyTo(output, bufferSize = 32 * 1024) }
            }
            cv.clear()
            cv.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStorageDirectory(), relativeSubDir)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, displayName)
            sourceFile.copyTo(outFile, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("video/mp4"), null)
            Uri.fromFile(outFile)
        }
    }

    /**
     * Generates a 3.5-second 3D parallax depth-zoom Cinematic Photo MP4 (`24fps`) saved to
     * `Pictures/Glimpse_Creations/` by separating a foreground subject ellipse from a gentle
     * drifting background plane with feathered depth transition.
     */
    suspend fun createCinematicParallaxVideo(
        context: Context,
        item: ScreenshotItem,
        onProgress: (Float) -> Unit = {}
    ): CreatedMediaResult? = withContext(Dispatchers.Default) {
        val srcBitmap = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 1280)
            ?: return@withContext null

        val isLandscape = srcBitmap.width >= srcBitmap.height
        val outW = if (isLandscape) 1280 else 720
        val outH = if (isLandscape) 720 else 1280
        val fps = 24
        val durationSec = 3.5f
        val totalFrames = (durationSec * fps).roundToInt().coerceAtLeast(60)
        val frameDurationUs = 1_000_000L / fps

        val tempFile = File(context.cacheDir, "glimpse_cinematic_${System.currentTimeMillis()}.mp4")
        // Precompute slightly softened background layer + feathered foreground subject layer
        val bgBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val fgBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        try {
            val fitScale = max(outW.toFloat() / srcBitmap.width.toFloat(), outH.toFloat() / srcBitmap.height.toFloat())
            val drawW = srcBitmap.width * fitScale
            val drawH = srcBitmap.height * fitScale
            val baseLeft = (outW - drawW) / 2f
            val baseTop = (outH - drawH) / 2f
            val baseRect = RectF(baseLeft, baseTop, baseLeft + drawW, baseTop + drawH)

            // Draw slightly desaturated/dimmed background plane
            Canvas(bgBitmap).apply {
                val bgMatrix = ColorMatrix().apply { setSaturation(0.84f) }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(bgMatrix)
                }
                drawBitmap(srcBitmap, null, baseRect, bgPaint)
                drawColor(Color.argb(38, 0, 0, 0))
            }

            // Draw feathered central foreground depth plane
            Canvas(fgBitmap).apply {
                val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                drawBitmap(srcBitmap, null, baseRect, fgPaint)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                    shader = android.graphics.RadialGradient(
                        outW * 0.5f,
                        outH * 0.48f,
                        min(outW, outH) * 0.62f,
                        intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.55f, 1f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), maskPaint)
            }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            val muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var ptsFrame = 0L

            try {
                encoder.start()

                fun drain(endOfStream: Boolean) {
                    if (endOfStream) encoder.signalEndOfInputStream()
                    while (true) {
                        val idx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                        when {
                            idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                            idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    trackIndex = muxer.addTrack(encoder.outputFormat)
                                    muxer.start()
                                    muxerStarted = true
                                }
                            }
                            idx >= 0 -> {
                                val data = encoder.getOutputBuffer(idx)
                                if (data != null && bufferInfo.size > 0 && muxerStarted) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                        data.position(bufferInfo.offset)
                                        data.limit(bufferInfo.offset + bufferInfo.size)
                                        bufferInfo.presentationTimeUs = ptsFrame * frameDurationUs
                                        muxer.writeSampleData(trackIndex, data, bufferInfo)
                                        ptsFrame++
                                    }
                                }
                                encoder.releaseOutputBuffer(idx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                            }
                        }
                    }
                }

                for (f in 0 until totalFrames) {
                    val t = f.toFloat() / max(1, totalFrames - 1).toFloat()
                    // Smooth ease-in-out curve
                    val ease = t * t * (3f - 2f * t)
                    val bgScale = 1.01f + ease * 0.045f
                    val bgShiftX = (ease - 0.5f) * outW * 0.025f
                    val fgScale = 1.03f + ease * 0.12f
                    val fgShiftX = -(ease - 0.5f) * outW * 0.032f
                    val fgShiftY = -(ease - 0.5f) * outH * 0.015f

                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.BLACK)
                        canvas.save()
                        canvas.translate(outW / 2f + bgShiftX, outH / 2f)
                        canvas.scale(bgScale, bgScale)
                        canvas.translate(-outW / 2f, -outH / 2f)
                        canvas.drawBitmap(bgBitmap, 0f, 0f, drawPaint)
                        canvas.restore()

                        canvas.save()
                        canvas.translate(outW / 2f + fgShiftX, outH / 2f + fgShiftY)
                        canvas.scale(fgScale, fgScale)
                        canvas.translate(-outW / 2f, -outH / 2f)
                        canvas.drawBitmap(fgBitmap, 0f, 0f, drawPaint)
                        canvas.restore()
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drain(endOfStream = false)
                    onProgress(((f + 1).toFloat() / totalFrames.toFloat()) * 0.92f)
                }
                drain(endOfStream = true)
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }

            if (!tempFile.exists() || tempFile.length() <= 0L) return@withContext null
            val displayName = "Glimpse_Cinematic_${System.currentTimeMillis()}.mp4"
            val savedUri = saveFileToMediaStoreVideo(
                context = context,
                sourceFile = tempFile,
                displayName = displayName,
                relativeSubDir = "${Environment.DIRECTORY_MOVIES}/Glimpse_Creations"
            ) ?: return@withContext null
            onProgress(1f)
            CreatedMediaResult(savedUri, displayName, "video/mp4", savedUri)
        } finally {
            runCatching { tempFile.delete() }
            if (!srcBitmap.isRecycled) srcBitmap.recycle()
            if (!bgBitmap.isRecycled) bgBitmap.recycle()
            if (!fgBitmap.isRecycled) fgBitmap.recycle()
        }
    }

    private fun writeShortLE(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
