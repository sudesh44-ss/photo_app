package com.example.photo.util

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Zero-dependency, 100% offline ISO/IEC 18004 QR Code Matrix Generator (Byte mode, ECC Level L,
 * Versions 1..6 supporting payloads up to 134 bytes) with Reed-Solomon GF(256) error correction.
 */
object QrCodeEncoder {

    private val VERSION_DATA_CODEWORDS_L = intArrayOf(0, 19, 34, 55, 80, 108, 136)
    private val VERSION_EC_CODEWORDS_L = intArrayOf(0, 7, 10, 15, 20, 26, 36)
    private val VERSION_BLOCKS_L = intArrayOf(0, 1, 1, 1, 1, 1, 2)
    private val ALIGNMENT_CENTERS = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34)
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[(GF_LOG[a] + GF_LOG[b]) % 255]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGeneratorPoly(ecLen)
        val buffer = IntArray(data.size + ecLen)
        System.arraycopy(data, 0, buffer, 0, data.size)
        for (i in data.indices) {
            val factor = buffer[i]
            if (factor != 0) {
                for (j in 1 until gen.size) {
                    buffer[i + j] = buffer[i + j] xor gfMul(gen[j], factor)
                }
            }
        }
        return buffer.copyOfRange(data.size, data.size + ecLen)
    }

    fun encode(text: String): Array<BooleanArray> {
        val rawBytes = text.toByteArray(Charsets.UTF_8)
        var version = 1
        while (version <= 6) {
            val capacity = VERSION_DATA_CODEWORDS_L[version] - 2
            if (rawBytes.size <= capacity) break
            version++
        }
        if (version > 6) {
            version = 6
        }
        val payload = rawBytes.take((VERSION_DATA_CODEWORDS_L[version] - 2).coerceAtLeast(1))
        val dataCwCount = VERSION_DATA_CODEWORDS_L[version]
        val totalEc = VERSION_EC_CODEWORDS_L[version]
        val blocks = VERSION_BLOCKS_L[version]

        val bits = ArrayList<Int>(dataCwCount * 8)
        fun appendBits(value: Int, count: Int) {
            for (b in count - 1 downTo 0) {
                bits += (value shr b) and 1
            }
        }
        // Byte mode indicator (0100), count (8 bits for V1..V9)
        appendBits(0b0100, 4)
        appendBits(payload.size, 8)
        for (b in payload) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        val maxBits = dataCwCount * 8
        val termBits = (maxBits - bits.size).coerceIn(0, 4)
        appendBits(0, termBits)
        while (bits.size % 8 != 0) bits += 0
        var padByteIdx = 0
        while (bits.size < maxBits) {
            appendBits(if (padByteIdx % 2 == 0) 0xEC else 0x11, 8)
            padByteIdx++
        }

        val dataCodewords = IntArray(dataCwCount) { cw ->
            var v = 0
            for (bit in 0 until 8) {
                v = (v shl 1) or bits[cw * 8 + bit]
            }
            v
        }

        val ecPerBlock = totalEc / blocks
        val blockSize = dataCwCount / blocks
        val dataBlocks = Array(blocks) { blk ->
            val start = blk * blockSize
            val end = if (blk == blocks - 1) dataCwCount else start + blockSize
            dataCodewords.copyOfRange(start, end)
        }
        val ecBlocks = Array(blocks) { blk ->
            rsRemainder(dataBlocks[blk], ecPerBlock)
        }

        val finalBits = ArrayList<Int>((dataCwCount + totalEc) * 8)
        val maxDataBlockLen = dataBlocks.maxOf { it.size }
        for (i in 0 until maxDataBlockLen) {
            for (blk in 0 until blocks) {
                if (i < dataBlocks[blk].size) {
                    val byteVal = dataBlocks[blk][i]
                    for (b in 7 downTo 0) finalBits += (byteVal shr b) and 1
                }
            }
        }
        for (i in 0 until ecPerBlock) {
            for (blk in 0 until blocks) {
                val byteVal = ecBlocks[blk][i]
                for (b in 7 downTo 0) finalBits += (byteVal shr b) and 1
            }
        }

        val size = 17 + 4 * version
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunction(r: Int, c: Int, black: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = black
                isFunction[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = top + dr
                    val c = left + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val inside = dr in 0..6 && dc in 0..6
                    val black = inside && (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4))
                    setFunction(r, c, black)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        for (i in 8 until size - 8) {
            setFunction(6, i, i % 2 == 0)
            setFunction(i, 6, i % 2 == 0)
        }

        val centers = ALIGNMENT_CENTERS[version]
        for (cr in centers) {
            for (cc in centers) {
                val overlapsFinder = (cr <= 8 && cc <= 8) || (cr <= 8 && cc >= size - 9) || (cr >= size - 9 && cc <= 8)
                if (overlapsFinder) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val black = kotlin.math.max(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
                        setFunction(cr + dr, cc + dc, black)
                    }
                }
            }
        }

        // Format info reservation + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFunction(8, i, false)
                setFunction(i, 8, false)
            }
        }
        for (i in 0 until 8) {
            setFunction(8, size - 1 - i, false)
            if (i < 7) setFunction(size - 1 - i, 8, false)
        }
        setFunction(size - 8, 8, true)

        // Place data bits zig-zag bottom-to-top, right-to-left
        var bitIdx = 0
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            val rows = if (upward) (size - 1 downTo 0) else (0 until size)
            for (row in rows) {
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunction[row][c]) {
                        val bit = if (bitIdx < finalBits.size) finalBits[bitIdx] == 1 else false
                        // Mask pattern 0: (row + col) % 2 == 0
                        val masked = if ((row + c) % 2 == 0) !bit else bit
                        modules[row][c] = masked
                        bitIdx++
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Apply BCH Format Bits for ECC Level L (01) + Mask 0 (000) -> 01000 XOR 101010000010010
        val formatBits = computeFormatBits(eccLevelBits = 0b01, maskPattern = 0)
        for (i in 0..5) setFunction(8, i, ((formatBits shr (14 - i)) and 1) == 1)
        setFunction(8, 7, ((formatBits shr 8) and 1) == 1)
        setFunction(8, 8, ((formatBits shr 7) and 1) == 1)
        setFunction(7, 8, ((formatBits shr 6) and 1) == 1)
        for (i in 9..14) setFunction(14 - i, 8, ((formatBits shr (14 - i)) and 1) == 1)

        for (i in 0..6) setFunction(size - 1 - i, 8, ((formatBits shr (14 - i)) and 1) == 1)
        for (i in 7..14) setFunction(8, size - 15 + i, ((formatBits shr (14 - i)) and 1) == 1)

        return modules
    }

    private fun computeFormatBits(eccLevelBits: Int, maskPattern: Int): Int {
        val data = (eccLevelBits shl 3) or maskPattern
        var rem = data shl 10
        val poly = 0x537
        for (bit in 14 downTo 10) {
            if ((rem and (1 shl bit)) != 0) {
                rem = rem xor (poly shl (bit - 10))
            }
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    fun encodeToBitmap(text: String, pixelSize: Int = 512, quietZoneModules: Int = 4): Bitmap {
        val matrix = encode(text)
        val n = matrix.size
        val totalModules = n + quietZoneModules * 2
        val cellPx = (pixelSize / totalModules).coerceAtLeast(4)
        val outSize = cellPx * totalModules
        val bmp = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val pixels = IntArray(outSize * outSize) { Color.WHITE }
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (matrix[r][c]) {
                    val startY = (r + quietZoneModules) * cellPx
                    val startX = (c + quietZoneModules) * cellPx
                    for (dy in 0 until cellPx) {
                        val rowOffset = (startY + dy) * outSize
                        for (dx in 0 until cellPx) {
                            pixels[rowOffset + startX + dx] = Color.BLACK
                        }
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, outSize, 0, 0, outSize, outSize)
        return bmp
    }
}
