package com.example.photo.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

data class QrCodeMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    operator fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

/**
 * Pure Kotlin ISO-18004 Byte-Mode QR Code encoder (Versions 1..5, Error Correction Level L,
 * GF(256) Reed-Solomon parity + optimal 8-mask selection) supporting payloads up to 106 UTF-8 bytes
 * with zero third-party dependencies.
 */
object QrMatrixEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignmentCenter: Int?
    )

    private val VERSION_SPECS = listOf(
        VersionSpec(1, 21, 19, 7, null),
        VersionSpec(2, 25, 34, 10, 18),
        VersionSpec(3, 29, 55, 15, 22),
        VersionSpec(4, 33, 80, 20, 26),
        VersionSpec(5, 37, 108, 26, 30)
    )

    private val EXP_TABLE = IntArray(512)
    private val LOG_TABLE = IntArray(256)

    init {
        var v = 1
        for (i in 0 until 255) {
            EXP_TABLE[i] = v
            LOG_TABLE[v] = i
            v = v shl 1
            if (v >= 256) v = v xor 0x11D
        }
        for (i in 255 until 512) {
            EXP_TABLE[i] = EXP_TABLE[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return EXP_TABLE[LOG_TABLE[a] + LOG_TABLE[b]]
    }

    private fun buildGeneratorPolynomial(ecCount: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until ecCount) {
            val next = IntArray(poly.size + 1)
            val root = EXP_TABLE[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun computeEcc(data: IntArray, ecCount: Int): IntArray {
        val gen = buildGeneratorPolynomial(ecCount)
        val buffer = IntArray(data.size + ecCount)
        data.copyInto(buffer)
        for (i in data.indices) {
            val factor = buffer[i]
            if (factor != 0) {
                for (j in gen.indices) {
                    buffer[i + j] = buffer[i + j] xor gfMul(gen[j], factor)
                }
            }
        }
        return buffer.copyOfRange(data.size, buffer.size)
    }

    fun encode(text: String): QrCodeMatrix {
        val rawBytes = text.toByteArray(Charsets.UTF_8)
        val spec = VERSION_SPECS.firstOrNull { rawBytes.size + 2 <= it.dataCodewords }
            ?: VERSION_SPECS.last()
        val usableBytes = rawBytes.copyOfRange(0, minOf(rawBytes.size, spec.dataCodewords - 2))

        // Bitstream: Mode 0100 (4 bits) + CharCount (8 bits for V1..V9) + Data + Terminator + Pad
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (bit in (count - 1) downTo 0) {
                bits.add((value ushr bit) and 1)
            }
        }
        appendBits(0b0100, 4)
        appendBits(usableBytes.size, 8)
        for (b in usableBytes) appendBits(b.toInt() and 0xFF, 8)
        val maxDataBits = spec.dataCodewords * 8
        val terminator = minOf(4, maxDataBits - bits.size)
        repeat(terminator) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)
        var padIndex = 0
        while (bits.size < maxDataBits) {
            appendBits(if (padIndex % 2 == 0) 0xEC else 0x11, 8)
            padIndex++
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var b = 0
            for (bit in 0 until 8) {
                b = (b shl 1) or bits[idx * 8 + bit]
            }
            b
        }
        val eccCodewords = computeEcc(dataCodewords, spec.ecCodewords)
        val allCodewords = IntArray(dataCodewords.size + eccCodewords.size)
        dataCodewords.copyInto(allCodewords)
        eccCodewords.copyInto(allCodewords, dataCodewords.size)

        val size = spec.size
        val isFunction = BooleanArray(size * size)
        val baseModules = BooleanArray(size * size)

        fun setFunc(x: Int, y: Int, black: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                baseModules[y * size + x] = black
                isFunction[y * size + x] = true
            }
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until size && y in 0 until size) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        val dark = dist == 3 || dist <= 1
                        setFunc(x, y, dark)
                    }
                }
            }
        }

        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        for (i in 8 until size - 8) {
            setFunc(i, 6, i % 2 == 0)
            setFunc(6, i, i % 2 == 0)
        }
        setFunc(8, size - 8, true) // Dark module

        spec.alignmentCenter?.let { center ->
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(center + dx, center + dy, dist != 1)
                }
            }
        }

        // Reserve format info strips
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8 * size + i] = true
                isFunction[i * size + 8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8 * size + (size - 1 - i)] = true
            isFunction[(size - 1 - i) * size + 8] = true
        }

        // Place codewords zig-zag bottom-to-top
        var bitIdx = 0
        val totalBits = allCodewords.size * 8
        var up = true
        var col = size - 1
        while (col >= 1) {
            if (col == 6) col--
            for (step in 0 until size) {
                val y = if (up) size - 1 - step else step
                for (dx in 0..1) {
                    val x = col - dx
                    if (!isFunction[y * size + x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((allCodewords[bitIdx / 8] ushr (7 - (bitIdx % 8))) and 1) == 1
                        } else {
                            false
                        }
                        bitIdx++
                        baseModules[y * size + x] = dark
                    }
                }
            }
            up = !up
            col -= 2
        }

        // Try masks 0..7 and pick lowest penalty
        var bestMatrix = baseModules.copyOf()
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val candidate = baseModules.copyOf()
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if (!isFunction[y * size + x]) {
                        val flip = when (mask) {
                            0 -> (x + y) % 2 == 0
                            1 -> y % 2 == 0
                            2 -> x % 3 == 0
                            3 -> (x + y) % 3 == 0
                            4 -> (y / 2 + x / 3) % 2 == 0
                            5 -> (x * y) % 2 + (x * y) % 3 == 0
                            6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                            else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                        }
                        if (flip) candidate[y * size + x] = !candidate[y * size + x]
                    }
                }
            }
            applyFormatBits(candidate, size, mask)
            val penalty = scoreMaskPenalty(candidate, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMatrix = candidate
            }
        }
        return QrCodeMatrix(size, bestMatrix)
    }

    private fun applyFormatBits(modules: BooleanArray, size: Int, mask: Int) {
        // Level L = 01, Format = (0b01 shl 3) or mask
        val data = (0b01 shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (bit in 14 downTo 10) {
            if (((rem ushr bit) and 1) != 0) {
                rem = rem xor (poly shl (bit - 10))
            }
        }
        // ISO-18004 places MSB (bit 14) at (0, 8) -> (8, 0) and bottom-left -> top-right
        val bits = ((data shl 10) or rem) xor 0b101010000010010
        fun bitAt(i: Int) = ((bits ushr i) and 1) == 1

        // Around top-left finder: bits 14..9 across (x=0..5, y=8), 8 at (7,8), 7 at (8,8), 6 at (8,7), 5..0 down (x=8, y=5..0)
        for (i in 0..5) modules[8 * size + i] = bitAt(14 - i)
        modules[8 * size + 7] = bitAt(8)
        modules[8 * size + 8] = bitAt(7)
        modules[7 * size + 8] = bitAt(6)
        for (i in 0..5) modules[i * size + 8] = bitAt(i)

        // Around bottom-left vertical (bits 14..8 at y = size-7 .. size-1? No: bit 14 at bottommost y=size-1!)
        for (i in 0..6) modules[(size - 1 - i) * size + 8] = bitAt(14 - i)
        // Around top-right horizontal (bits 7..0 at x = size-8 .. size-1)
        for (i in 0..7) modules[8 * size + (size - 8 + i)] = bitAt(7 - i)
    }

    private fun scoreMaskPenalty(m: BooleanArray, size: Int): Int {
        var score = 0
        for (y in 0 until size) {
            var run = 1
            var prev = m[y * size]
            for (x in 1 until size) {
                val cur = m[y * size + x]
                if (cur == prev) {
                    run++
                } else {
                    if (run >= 5) score += 3 + (run - 5)
                    prev = cur
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (x in 0 until size) {
            var run = 1
            var prev = m[x]
            for (y in 1 until size) {
                val cur = m[y * size + x]
                if (cur == prev) {
                    run++
                } else {
                    if (run >= 5) score += 3 + (run - 5)
                    prev = cur
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        return score
    }
}

data class QrLocalShareSession(
    val shareUrl: String,
    val qrMatrix: QrCodeMatrix,
    val filename: String,
    val isLanReachable: Boolean,
    private val closeHandle: () -> Unit
) {
    fun stop() = closeHandle()
}

/**
 * Ephemeral LAN HTTP server (`ServerSocket`) paired with ISO-18004 QR code generation so
 * nearby devices on the same Wi-Fi or Hotspot can download full-resolution shared files offline.
 */
object QrShareServerEngine {

    fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
            var fallbackPrivate: String? = null
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (ni.name.startsWith("wlan") || ni.name.startsWith("ap")) {
                            return@runCatching host
                        }
                        if (fallbackPrivate == null && addr.isSiteLocalAddress) {
                            fallbackPrivate = host
                        }
                    }
                }
            }
            fallbackPrivate
        }.getOrNull()
    }

    suspend fun startSession(
        context: Context,
        payload: PreparedSharePayload
    ): QrLocalShareSession? = withContext(Dispatchers.IO) {
        val targetUri = payload.uris.firstOrNull() ?: return@withContext null
        val targetFile = payload.preparedFiles.firstOrNull()?.takeIf { it.exists() }
        val safeFilename = payload.primaryFilename.ifBlank { "glimpse_share" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")

        val lanIp = findLocalIpv4Address()
        if (lanIp == null) {
            return@withContext QrLocalShareSession(
                shareUrl = "",
                qrMatrix = QrMatrixEncoder.encode("glimpse://offline"),
                filename = safeFilename,
                isLanReachable = false,
                closeHandle = {}
            )
        }

        val server = runCatching { ServerSocket(0) }.getOrNull() ?: return@withContext null
        val running = AtomicBoolean(true)
        val shareUrl = "http://$lanIp:${server.localPort}/$safeFilename"
        val qrMatrix = QrMatrixEncoder.encode(shareUrl)

        thread(start = true, isDaemon = true, name = "GlimpseQrShareHttp") {
            while (running.get() && !server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(start = true, isDaemon = true) {
                    serveSingleSocket(context, socket, targetUri, targetFile, payload.mimeType, safeFilename)
                }
            }
        }

        QrLocalShareSession(
            shareUrl = shareUrl,
            qrMatrix = qrMatrix,
            filename = safeFilename,
            isLanReachable = true,
            closeHandle = {
                running.set(false)
                runCatching { server.close() }
            }
        )
    }

    private fun serveSingleSocket(
        context: Context,
        socket: Socket,
        uri: Uri,
        file: File?,
        mimeType: String,
        filename: String
    ) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 10_000
                // Consume request headers
                val reader = client.getInputStream().bufferedReader()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }

                val stream: InputStream?
                val length: Long
                if (file != null && file.exists()) {
                    stream = BufferedInputStream(FileInputStream(file))
                    length = file.length()
                } else {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val baos = ByteArrayOutputStream()
                        input.copyTo(baos)
                        baos.toByteArray()
                    } ?: ByteArray(0)
                    stream = bytes.inputStream()
                    length = bytes.size.toLong()
                }

                val out = client.getOutputStream()
                val header = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mimeType\r\n")
                    append("Content-Length: $length\r\n")
                    append("Content-Disposition: attachment; filename=\"$filename\"\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)
                out.write(header)
                stream.use { it.copyTo(out, 16_384) }
                out.flush()
            }
        }
    }
}
