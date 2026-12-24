package com.example.photo.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.media.ExifInterface
import coil.ImageLoader
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.decode.ImageSource
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.pxOrElse
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Coil [Decoder.Factory] providing real on-device decoding for:
 * - **ICO** (`.ico`): Windows icon container (largest embedded PNG or 24/32-bit BMP/DIB entry).
 * - **TIFF / TIF** (`.tif`, `.tiff`): Single & multi-strip decoding supporting Uncompressed (1),
 *   LZW (5), Deflate/Adobe-Deflate (8/32946), PackBits (32773), and JPEG-compressed previews (6/7),
 *   plus orientation tag (274).
 * - **Camera RAW** (`.dng`, `.cr2`, `.cr3`, `.nef`, `.arw`, `.orf`, `.rw2`, `.raf`, `.pef`):
 *   Platform decode first (native DNG / OEM support), then largest valid embedded JPEG preview
 *   with EXIF orientation correction. (Note: embedded JPEG extraction is preview-based, not full
 *   sensor demosaicing.)
 */
class ExtendedImageDecoderFactory : Decoder.Factory {

    override fun create(
        result: SourceResult,
        options: Options,
        imageLoader: ImageLoader
    ): Decoder? {
        val mime = result.mimeType?.lowercase().orEmpty()
        val source = result.source
        val peek = source.source().peek()
        val header = ByteArray(16)
        val readCount = peek.read(header, 0, header.size)
        if (readCount < 4) return null

        val isIco = mime == "image/x-icon" || mime == "image/vnd.microsoft.icon" ||
            (header[0] == 0.toByte() && header[1] == 0.toByte() && header[2] == 1.toByte() && header[3] == 0.toByte())

        val isTiff = mime == "image/tiff" || mime == "image/tif" ||
            (header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 42.toByte() && header[3] == 0.toByte()) ||
            (header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte() && header[2] == 0.toByte() && header[3] == 42.toByte())

        val isCr3 = readCount >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() &&
            header[8] == 'c'.code.toByte() && header[9] == 'r'.code.toByte() &&
            header[10] == 'x'.code.toByte()

        val isRaf = readCount >= 8 &&
            header[0] == 'F'.code.toByte() && header[1] == 'U'.code.toByte() &&
            header[2] == 'J'.code.toByte() && header[3] == 'I'.code.toByte() &&
            header[4] == 'F'.code.toByte() && header[5] == 'I'.code.toByte() &&
            header[6] == 'L'.code.toByte() && header[7] == 'M'.code.toByte()

        val isRawMime = mime.contains("dng") || mime.contains("x-canon-cr") ||
            mime.contains("x-nikon-nef") || mime.contains("x-sony-arw") ||
            mime.contains("x-olympus-orf") || mime.contains("x-panasonic-rw2") ||
            mime.contains("x-fuji-raf") || mime.contains("x-pentax-pef") ||
            mime.contains("x-adobe-dng")

        return when {
            isIco -> IcoDecoder(source, options)
            isRawMime || isCr3 || isRaf -> RawPreviewDecoder(source, options)
            isTiff -> TiffAndRawDecoder(source, options)
            else -> null
        }
    }
}

private class IcoDecoder(
    private val source: ImageSource,
    private val options: Options
) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val bytes = runCatching { source.source().readByteArray() }.getOrNull() ?: return null
        val entry = ExtendedImageBinaryHelpers.selectLargestIcoEntry(bytes) ?: return null

        val isPng = entry.size >= 8 &&
            bytes[entry.offset] == 0x89.toByte() &&
            bytes[entry.offset + 1] == 'P'.code.toByte() &&
            bytes[entry.offset + 2] == 'N'.code.toByte() &&
            bytes[entry.offset + 3] == 'G'.code.toByte()

        val bitmap: Bitmap = if (isPng) {
            BitmapFactory.decodeByteArray(bytes, entry.offset, entry.size) ?: return null
        } else {
            val decoded = ExtendedImageBinaryHelpers.decodeIcoDibPixels(bytes, entry.offset, entry.size, entry.width, entry.height)
                ?: return null
            Bitmap.createBitmap(decoded.pixels, decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        }

        return DecodeResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = false
        )
    }
}

private class TiffAndRawDecoder(
    private val source: ImageSource,
    private val options: Options
) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val file = source.fileOrNull()?.toFile()
        val reqW = options.size.width.pxOrElse { 1920 }
        val reqH = options.size.height.pxOrElse { 1920 }

        // 1. Platform decoder first (handles DNG and many OEM TIFF/RAW files natively)
        if (file != null && file.exists()) {
            decodeSampledFile(file.absolutePath, reqW, reqH)?.let { bmp ->
                val oriented = applyExifOrientationIfNeeded(bmp, file.absolutePath)
                return DecodeResult(
                    drawable = BitmapDrawable(options.context.resources, oriented),
                    isSampled = oriented.width < reqW || oriented.height < reqH
                )
            }
        }

        val bytes = runCatching { source.source().readByteArray() }.getOrNull() ?: return null

        // 2. Multi-strip TIFF decoder (Uncompressed, LZW, Deflate, PackBits)
        ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(bytes)?.let { decoded ->
            val rawBmp = Bitmap.createBitmap(decoded.pixels, decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
            val oriented = applyOrientationCode(rawBmp, decoded.orientation)
            return DecodeResult(
                drawable = BitmapDrawable(options.context.resources, oriented),
                isSampled = false
            )
        }

        // 3. Fallback: embedded JPEG preview (covers JPEG-compressed TIFFs and vendor RAW files)
        decodeEmbeddedJpegPreview(bytes, reqW, reqH)?.let { bmp ->
            val oriented = if (file != null && file.exists()) applyExifOrientationIfNeeded(bmp, file.absolutePath) else bmp
            return DecodeResult(
                drawable = BitmapDrawable(options.context.resources, oriented),
                isSampled = true
            )
        }

        return null
    }
}

private class RawPreviewDecoder(
    private val source: ImageSource,
    private val options: Options
) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val file = source.fileOrNull()?.toFile()
        val reqW = options.size.width.pxOrElse { 1920 }
        val reqH = options.size.height.pxOrElse { 1920 }

        if (file != null && file.exists()) {
            decodeSampledFile(file.absolutePath, reqW, reqH)?.let { bmp ->
                val oriented = applyExifOrientationIfNeeded(bmp, file.absolutePath)
                return DecodeResult(
                    drawable = BitmapDrawable(options.context.resources, oriented),
                    isSampled = true
                )
            }
        }

        val bytes = runCatching { source.source().readByteArray() }.getOrNull() ?: return null
        val preview = decodeEmbeddedJpegPreview(bytes, reqW, reqH) ?: return null
        val oriented = if (file != null && file.exists()) applyExifOrientationIfNeeded(preview, file.absolutePath) else preview
        return DecodeResult(
            drawable = BitmapDrawable(options.context.resources, oriented),
            isSampled = true
        )
    }
}

/**
 * Pure-JVM binary parsing & decompression helpers for ICO, multi-strip TIFF
 * (Uncompressed / LZW / Deflate / PackBits), and RAW embedded JPEG scanning.
 * Exposed as `internal` for unit testing with synthetic fixtures.
 */
internal object ExtendedImageBinaryHelpers {

    data class IcoEntry(val width: Int, val height: Int, val offset: Int, val size: Int)
    data class DecodedArgb(val width: Int, val height: Int, val pixels: IntArray, val orientation: Int = 1)
    data class ByteRange(val start: Int, val length: Int)

    fun selectLargestIcoEntry(bytes: ByteArray): IcoEntry? {
        if (bytes.size < 6) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val reserved = buf.short.toInt() and 0xFFFF
        val type = buf.short.toInt() and 0xFFFF
        val count = buf.short.toInt() and 0xFFFF
        if (reserved != 0 || type != 1 || count <= 0 || bytes.size < 6 + count * 16) return null

        var best: IcoEntry? = null
        var bestArea = -1L
        for (i in 0 until count) {
            val base = 6 + i * 16
            val rawW = bytes[base].toInt() and 0xFF
            val rawH = bytes[base + 1].toInt() and 0xFF
            val w = if (rawW == 0) 256 else rawW
            val h = if (rawH == 0) 256 else rawH
            val entrySize = buf.getInt(base + 8)
            val entryOffset = buf.getInt(base + 12)
            val area = w.toLong() * h.toLong()
            if (entrySize > 0 && entryOffset >= 0 && entryOffset + entrySize <= bytes.size && area > bestArea) {
                bestArea = area
                best = IcoEntry(w, h, entryOffset, entrySize)
            }
        }
        return best
    }

    fun decodeIcoDibPixels(bytes: ByteArray, offset: Int, size: Int, fallbackW: Int, fallbackH: Int): DecodedArgb? {
        if (size < 40 || offset < 0 || offset + size > bytes.size) return null
        val dib = ByteBuffer.wrap(bytes, offset, size).order(ByteOrder.LITTLE_ENDIAN)
        val headerSize = dib.int
        if (headerSize < 40 || headerSize > size) return null
        val w = dib.int.takeIf { it > 0 } ?: fallbackW
        val totalH = dib.int
        val h = (abs(totalH) / 2).takeIf { it > 0 } ?: fallbackH
        dib.short // planes
        val bpp = dib.short.toInt() and 0xFFFF
        val compression = dib.int
        if (compression != 0 || (bpp != 32 && bpp != 24)) return null

        val pixelOffset = offset + headerSize
        val rowStride = ((bpp * w + 31) / 32) * 4
        if (pixelOffset + rowStride * h > offset + size) return null

        val pixels = IntArray(w * h)
        val bottomUp = totalH > 0
        for (y in 0 until h) {
            val srcY = if (bottomUp) h - 1 - y else y
            val rowStart = pixelOffset + srcY * rowStride
            for (x in 0 until w) {
                val p = rowStart + x * (bpp / 8)
                val b = bytes[p].toInt() and 0xFF
                val g = bytes[p + 1].toInt() and 0xFF
                val r = bytes[p + 2].toInt() and 0xFF
                val a = if (bpp == 32) bytes[p + 3].toInt() and 0xFF else 0xFF
                pixels[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return DecodedArgb(w, h, pixels)
    }

    fun findLargestEmbeddedJpeg(bytes: ByteArray, minSizeBytes: Int = 16_384): ByteRange? {
        if (bytes.size < minSizeBytes) return null
        var bestStart = -1
        var bestLen = 0
        var i = 0
        val limit = bytes.size - 3
        while (i < limit) {
            if (bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD8.toByte() && bytes[i + 2] == 0xFF.toByte()) {
                val start = i
                var j = i + 2
                var end = -1
                while (j < bytes.size - 1) {
                    if (bytes[j] == 0xFF.toByte() && bytes[j + 1] == 0xD9.toByte()) {
                        end = j + 2
                        break
                    }
                    j++
                }
                if (end > start) {
                    val len = end - start
                    if (len >= minSizeBytes && len > bestLen) {
                        bestStart = start
                        bestLen = len
                    }
                    i = end
                    continue
                }
            }
            i++
        }
        return if (bestStart >= 0 && bestLen > 0) ByteRange(bestStart, bestLen) else null
    }

    fun decodeTiffToArgbPixels(bytes: ByteArray): DecodedArgb? {
        if (bytes.size < 16) return null
        val isLE = bytes[0] == 'I'.code.toByte() && bytes[1] == 'I'.code.toByte()
        val isBE = bytes[0] == 'M'.code.toByte() && bytes[1] == 'M'.code.toByte()
        if (!isLE && !isBE) return null
        val buf = ByteBuffer.wrap(bytes).order(if (isLE) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        if ((buf.getShort(2).toInt() and 0xFFFF) != 42) return null
        val ifdOffset = buf.getInt(4)
        if (ifdOffset <= 0 || ifdOffset + 2 > bytes.size) return null

        val entryCount = buf.getShort(ifdOffset).toInt() and 0xFFFF
        var width = 0
        var height = 0
        var compression = 1
        var samplesPerPixel = 3
        var rowsPerStrip = 0
        var orientation = 1
        var stripOffsets = IntArray(0)
        var stripByteCounts = IntArray(0)
        var tileWidth = 0
        var tileLength = 0
        var tileOffsets = IntArray(0)
        var tileByteCounts = IntArray(0)

        for (i in 0 until entryCount) {
            val pos = ifdOffset + 2 + i * 12
            if (pos + 12 > bytes.size) break
            val tag = buf.getShort(pos).toInt() and 0xFFFF
            val type = buf.getShort(pos + 2).toInt() and 0xFFFF
            val count = buf.getInt(pos + 4)
            when (tag) {
                256 -> width = readScalarTag(buf, pos, type)
                257 -> height = readScalarTag(buf, pos, type)
                259 -> compression = readScalarTag(buf, pos, type)
                273 -> stripOffsets = readIntArrayTag(buf, bytes.size, pos, type, count)
                274 -> orientation = readScalarTag(buf, pos, type)
                277 -> samplesPerPixel = readScalarTag(buf, pos, type)
                278 -> rowsPerStrip = readScalarTag(buf, pos, type)
                279 -> stripByteCounts = readIntArrayTag(buf, bytes.size, pos, type, count)
                322 -> tileWidth = readScalarTag(buf, pos, type)
                323 -> tileLength = readScalarTag(buf, pos, type)
                324 -> tileOffsets = readIntArrayTag(buf, bytes.size, pos, type, count)
                325 -> tileByteCounts = readIntArrayTag(buf, bytes.size, pos, type, count)
            }
        }

        if (width <= 0 || height <= 0 || width > 8192 || height > 8192) return null
        if (width.toLong() * height.toLong() > 36_000_000L) return null
        if (samplesPerPixel != 1 && samplesPerPixel != 3 && samplesPerPixel != 4) return null
        if (compression !in setOf(1, 5, 8, 32946, 32773)) return null

        // Tiled TIFF path (tags 322-325)
        if (tileWidth > 0 && tileLength > 0 && tileOffsets.isNotEmpty()) {
            if (tileWidth > 4096 || tileLength > 4096) return null
            val tilesAcross = (width + tileWidth - 1) / tileWidth
            val tilesDown = (height + tileLength - 1) / tileLength
            val expectedTileCount = tilesAcross * tilesDown
            if (tileOffsets.size < expectedTileCount) return null
            val expectedTileBytes = tileWidth.toLong() * tileLength.toLong() * samplesPerPixel.toLong()
            if (expectedTileBytes <= 0L || expectedTileBytes > 64_000_000L) return null
            val pixels = IntArray(width * height)
            for (t in 0 until expectedTileCount) {
                val off = tileOffsets[t]
                val count = if (t < tileByteCounts.size && tileByteCounts[t] > 0) {
                    tileByteCounts[t]
                } else {
                    expectedTileBytes.toInt()
                }
                if (off < 0 || count <= 0 || off.toLong() + count.toLong() > bytes.size.toLong()) return null
                val decodedTile = decompressTiffChunk(bytes, off, count, compression, expectedTileBytes.toInt()) ?: return null
                if (decodedTile.size < expectedTileBytes.toInt()) return null
                val tx = (t % tilesAcross) * tileWidth
                val ty = (t / tilesAcross) * tileLength
                for (row in 0 until tileLength) {
                    val dstY = ty + row
                    if (dstY >= height) break
                    for (col in 0 until tileWidth) {
                        val dstX = tx + col
                        if (dstX >= width) break
                        val srcBase = (row * tileWidth + col) * samplesPerPixel
                        pixels[dstY * width + dstX] = sampleToArgb(decodedTile, srcBase, samplesPerPixel)
                    }
                }
            }
            return DecodedArgb(width, height, pixels, orientation)
        }

        if (stripOffsets.isEmpty()) return null

        val effectiveRowsPerStrip = if (rowsPerStrip > 0) rowsPerStrip else height
        val totalRawBytesLong = width.toLong() * height.toLong() * samplesPerPixel.toLong()
        if (totalRawBytesLong <= 0L || totalRawBytesLong > 144_000_000L) return null
        val rawStream = ByteArrayOutputStream(min(totalRawBytesLong, 4_000_000L).toInt())

        for (s in stripOffsets.indices) {
            val off = stripOffsets[s]
            val rowsInStrip = min(effectiveRowsPerStrip, height - s * effectiveRowsPerStrip).coerceAtLeast(0)
            val expectedStripBytesLong = rowsInStrip.toLong() * width.toLong() * samplesPerPixel.toLong()
            if (expectedStripBytesLong < 0L || expectedStripBytesLong > 64_000_000L) return null
            val expectedStripBytes = expectedStripBytesLong.toInt()
            val count = if (s < stripByteCounts.size && stripByteCounts[s] > 0) {
                stripByteCounts[s]
            } else {
                expectedStripBytes
            }
            if (off < 0 || count < 0 || off.toLong() + count.toLong() > bytes.size.toLong()) return null

            val decodedStrip = decompressTiffChunk(bytes, off, count, compression, expectedStripBytes) ?: return null
            rawStream.write(decodedStrip, 0, min(decodedStrip.size, expectedStripBytes))
        }

        val raw = rawStream.toByteArray()
        val requiredBytes = width * height * samplesPerPixel
        if (raw.size < requiredBytes) return null

        val pixels = IntArray(width * height)
        for (idx in 0 until width * height) {
            pixels[idx] = sampleToArgb(raw, idx * samplesPerPixel, samplesPerPixel)
        }
        return DecodedArgb(width, height, pixels, orientation)
    }

    private fun decompressTiffChunk(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        compression: Int,
        expectedBytes: Int
    ): ByteArray? = when (compression) {
        1 -> bytes.copyOfRange(offset, offset + length)
        8, 32946 -> inflateDeflate(bytes, offset, length)
        32773 -> decodePackBits(bytes, offset, length, expectedBytes)
        5 -> decodeTiffLzw(bytes, offset, length, expectedBytes)
        else -> null
    }

    private fun sampleToArgb(src: ByteArray, base: Int, samplesPerPixel: Int): Int = when (samplesPerPixel) {
        1 -> {
            val v = src[base].toInt() and 0xFF
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        3 -> {
            val r = src[base].toInt() and 0xFF
            val g = src[base + 1].toInt() and 0xFF
            val b = src[base + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        else -> {
            val r = src[base].toInt() and 0xFF
            val g = src[base + 1].toInt() and 0xFF
            val b = src[base + 2].toInt() and 0xFF
            val a = src[base + 3].toInt() and 0xFF
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun readScalarTag(buf: ByteBuffer, pos: Int, type: Int): Int =
        if (type == 3) buf.getShort(pos + 8).toInt() and 0xFFFF else buf.getInt(pos + 8)

    private fun readIntArrayTag(buf: ByteBuffer, fileSize: Int, pos: Int, type: Int, count: Int): IntArray {
        if (count <= 0 || count > 65_536) return IntArray(0)
        val elemSize = if (type == 3) 2 else 4
        if (count * elemSize <= 4) {
            return IntArray(count) { i ->
                if (type == 3) buf.getShort(pos + 8 + i * 2).toInt() and 0xFFFF else buf.getInt(pos + 8 + i * 4)
            }
        }
        val arrayOffset = buf.getInt(pos + 8)
        if (arrayOffset < 0 || arrayOffset + count * elemSize > fileSize) return IntArray(0)
        return IntArray(count) { i ->
            if (type == 3) buf.getShort(arrayOffset + i * 2).toInt() and 0xFFFF else buf.getInt(arrayOffset + i * 4)
        }
    }

    private fun inflateDeflate(bytes: ByteArray, offset: Int, length: Int): ByteArray? = runCatching {
        val inflater = Inflater()
        try {
            inflater.setInput(bytes, offset, length)
            val out = ByteArrayOutputStream(length * 2)
            val tmp = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(tmp)
                if (n <= 0) break
                out.write(tmp, 0, n)
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }.getOrNull()

    fun decodePackBits(bytes: ByteArray, offset: Int, length: Int, expectedSize: Int): ByteArray {
        val out = ByteArrayOutputStream(expectedSize.coerceAtLeast(16))
        var i = offset
        val end = min(bytes.size, offset + length)
        while (i < end && out.size() < expectedSize) {
            val n = bytes[i++].toInt()
            when {
                n in 0..127 -> {
                    val run = min(n + 1, end - i)
                    out.write(bytes, i, run)
                    i += run
                }
                n in -127..-1 -> {
                    if (i >= end) break
                    val value = bytes[i++]
                    repeat(-n + 1) { out.write(value.toInt()) }
                }
                else -> Unit // -128 is no-op
            }
        }
        return out.toByteArray()
    }

    fun decodeTiffLzw(bytes: ByteArray, offset: Int, length: Int, expectedSize: Int): ByteArray? {
        val end = min(bytes.size, offset + length)
        if (offset >= end) return null
        var bitPos = 0
        val totalBits = (end - offset) * 8

        fun readCode(codeSize: Int): Int {
            if (bitPos + codeSize > totalBits) return 257
            var result = 0
            for (b in 0 until codeSize) {
                val absBit = bitPos + b
                val byteIdx = offset + (absBit shr 3)
                val shift = 7 - (absBit and 7)
                result = (result shl 1) or ((bytes[byteIdx].toInt() shr shift) and 1)
            }
            bitPos += codeSize
            return result
        }

        val out = ByteArrayOutputStream(expectedSize.coerceAtLeast(16))
        val table = ArrayList<ByteArray>(4096)

        fun resetTable() {
            table.clear()
            for (i in 0..255) table.add(byteArrayOf(i.toByte()))
            table.add(ByteArray(0)) // 256 ClearCode
            table.add(ByteArray(0)) // 257 EndOfInformation
        }

        resetTable()
        var codeSize = 9
        var prev: ByteArray? = null

        while (out.size() < expectedSize) {
            val code = readCode(codeSize)
            if (code == 257) break
            if (code == 256) {
                resetTable()
                codeSize = 9
                prev = null
                continue
            }
            val entry: ByteArray = when {
                code < table.size -> table[code]
                code == table.size && prev != null -> prev + prev[0]
                else -> return null
            }
            out.write(entry)
            if (prev != null && table.size < 4096) {
                table.add(prev + entry[0])
                codeSize = when (table.size) {
                    511 -> 10
                    1023 -> 11
                    2047 -> 12
                    else -> codeSize
                }
            }
            prev = entry
        }
        return out.toByteArray()
    }
}

private fun decodeSampledFile(path: String, reqW: Int, reqH: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, opts)
    }.getOrNull()
}

private fun decodeEmbeddedJpegPreview(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
    val range = ExtendedImageBinaryHelpers.findLargestEmbeddedJpeg(bytes) ?: return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, range.start, range.length, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, range.start, range.length, opts)
    }.getOrNull()
}

private fun computeInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
    var inSampleSize = 1
    if (srcH > reqH || srcW > reqW) {
        val halfH = srcH / 2
        val halfW = srcW / 2
        while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
            inSampleSize *= 2
        }
    }
    return max(1, inSampleSize)
}

private fun applyExifOrientationIfNeeded(bitmap: Bitmap, path: String): Bitmap {
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    return applyOrientationCode(bitmap, orientation)
}

private fun applyOrientationCode(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return bitmap
    }
    return runCatching {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        rotated
    }.getOrDefault(bitmap)
}
