package com.example.photo.engine.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

data class SharedMomentItem(
    val uri: Uri,
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long
)

/**
 * Lightweight, zero-cloud ephemeral local HTTP server for temporary P2P Moment Sharing.
 * Binds to port `0`, requires a one-time `sessionToken` on every endpoint, and auto-destroys
 * on `REJECTED` or `COMPLETED`.
 */
class MomentShareServer(
    private val context: Context,
    private val momentTitle: String,
    private val items: List<SharedMomentItem>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var sessionToken: String = ""
        private set

    @Volatile
    var qrPayload: MomentShareQrPayload? = null
        private set

    @Volatile
    private var sentCount = 0

    fun start(): MomentShareQrPayload? {
        stop()
        return try {
            val socket = ServerSocket(0)
            val port = socket.localPort
            val ip = detectLocalIpv4Address()
            if (ip == null) {
                runCatching { socket.close() }
                MomentShareProtocol.updateProgress(
                    MomentShareProgress(
                        status = MomentShareStatus.ERROR,
                        momentTitle = momentTitle,
                        totalCount = items.size,
                        isSender = true,
                        errorMessage = "Turn on Hotspot or connect both phones to the same Wi-Fi"
                    )
                )
                return null
            }
            val token = UUID.randomUUID().toString().replace("-", "").take(16)
            serverSocket = socket
            sessionToken = token
            sentCount = 0

            val payload = MomentShareQrPayload(host = ip, port = port, token = token)
            qrPayload = payload
            MomentShareProtocol.updateProgress(
                MomentShareProgress(
                    status = MomentShareStatus.WAITING_FOR_SCAN,
                    momentTitle = momentTitle,
                    currentIndex = 0,
                    totalCount = items.size,
                    percent = 0,
                    isSender = true
                )
            )
            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            }
            payload
        } catch (e: Exception) {
            MomentShareProtocol.updateProgress(
                MomentShareProgress(
                    status = MomentShareStatus.ERROR,
                    momentTitle = momentTitle,
                    isSender = true,
                    errorMessage = e.message ?: "Failed to start local share session"
                )
            )
            null
        }
    }

    fun stop() {
        sessionToken = ""
        qrPayload = null
        runCatching { acceptJob?.cancel() }
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val out = BufferedOutputStream(s.getOutputStream())
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val fullPath = parts[1]

                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }

                val path = fullPath.substringBefore('?')
                val query = fullPath.substringAfter('?', "")
                val token = parseQueryParam(query, "token")
                if (!MomentShareProtocol.isTokenValid(token, sessionToken)) {
                    writeJson(out, 403, "Forbidden", """{"error":"invalid_token"}""")
                    return
                }

                when {
                    method == "GET" && path == "/manifest" -> {
                        val json = buildManifestJson()
                        writeJson(out, 200, "OK", json)
                    }
                    method == "POST" && path == "/decision" -> {
                        val bodyBuf = CharArray(contentLength.coerceIn(0, 4096))
                        var readTotal = 0
                        while (readTotal < bodyBuf.size) {
                            val r = reader.read(bodyBuf, readTotal, bodyBuf.size - readTotal)
                            if (r <= 0) break
                            readTotal += r
                        }
                        val body = String(bodyBuf, 0, readTotal)
                        val accepted = runCatching { JSONObject(body).optBoolean("accepted", false) }.getOrDefault(false)
                        if (!accepted) {
                            MomentShareProtocol.updateProgress(
                                MomentShareProgress(
                                    status = MomentShareStatus.REJECTED,
                                    momentTitle = momentTitle,
                                    totalCount = items.size,
                                    isSender = true
                                )
                            )
                            writeJson(out, 200, "OK", """{"status":"rejected"}""")
                            stop()
                        } else {
                            MomentShareProtocol.updateProgress(
                                MomentShareProgress(
                                    status = MomentShareStatus.TRANSFERRING,
                                    momentTitle = momentTitle,
                                    currentIndex = 0,
                                    totalCount = items.size,
                                    percent = 0,
                                    isSender = true
                                )
                            )
                            writeJson(out, 200, "OK", """{"status":"accepted"}""")
                        }
                    }
                    method == "GET" && path.startsWith("/media/") -> {
                        val idx = path.removePrefix("/media/").toIntOrNull()
                        val item = idx?.let { items.getOrNull(it) }
                        if (item == null) {
                            writeJson(out, 404, "Not Found", """{"error":"not_found"}""")
                            return
                        }
                        streamMediaItem(out, item)
                        sentCount++
                        MomentShareProtocol.updateProgress(
                            MomentShareProgress(
                                status = MomentShareStatus.TRANSFERRING,
                                momentTitle = momentTitle,
                                currentIndex = sentCount.coerceAtMost(items.size),
                                totalCount = items.size,
                                percent = MomentShareProtocol.computePercent(sentCount, items.size),
                                isSender = true
                            )
                        )
                    }
                    method == "POST" && path == "/complete" -> {
                        MomentShareProtocol.updateProgress(
                            MomentShareProgress(
                                status = MomentShareStatus.COMPLETED,
                                momentTitle = momentTitle,
                                currentIndex = items.size,
                                totalCount = items.size,
                                percent = 100,
                                isSender = true
                            )
                        )
                        writeJson(out, 200, "OK", """{"status":"completed"}""")
                        stop()
                    }
                    else -> {
                        writeJson(out, 404, "Not Found", """{"error":"unknown_endpoint"}""")
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun buildManifestJson(): String {
        val thumbs = JSONArray()
        for (item in items.take(4)) {
            encodeTinyThumbnailBase64(item.uri)?.let { thumbs.put(it) }
        }
        val names = JSONArray()
        items.forEach { names.put(it.filename) }
        val totalBytes = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        return JSONObject()
            .put("title", momentTitle)
            .put("totalCount", items.size)
            .put("totalBytes", totalBytes)
            .put("thumbnails", thumbs)
            .put("filenames", names)
            .toString()
    }

    private fun encodeTinyThumbnailBase64(uri: Uri): String? {
        return runCatching {
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null
            val scaled = Bitmap.createScaledBitmap(bmp, 96, 96, true)
            try {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            } finally {
                if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
                if (!bmp.isRecycled) bmp.recycle()
            }
        }.getOrNull()
    }

    private fun streamMediaItem(out: BufferedOutputStream, item: SharedMomentItem) {
        val input = context.contentResolver.openInputStream(item.uri) ?: return
        val lengthHeader = if (item.sizeBytes > 0L) "Content-Length: ${item.sizeBytes}\r\n" else ""
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: ${item.mimeType}\r\n" +
            lengthHeader +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        input.use { stream ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
        }
        out.flush()
    }

    private fun writeJson(out: BufferedOutputStream, code: Int, reason: String, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun parseQueryParam(query: String, name: String): String? {
        for (part in query.split('&')) {
            val idx = part.indexOf('=')
            if (idx > 0 && part.substring(0, idx) == name) {
                return part.substring(idx + 1)
            }
        }
        return null
    }

    companion object {
        fun detectLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                var fallbackPrivate: String? = null
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    for (addr in intf.inetAddresses) {
                        if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                        val host = addr.hostAddress ?: continue
                        val name = intf.name.orEmpty().lowercase()
                        if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("rndis")) {
                            return host
                        }
                        if (fallbackPrivate == null && addr.isSiteLocalAddress) {
                            fallbackPrivate = host
                        }
                    }
                }
                fallbackPrivate
            }.getOrNull()
        }
    }
}
