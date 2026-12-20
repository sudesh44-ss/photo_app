package com.example.photo.engine.share

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Receiver-side HTTP client for temporary zero-cloud P2P Moment Sharing.
 */
object MomentShareClient {

    suspend fun fetchManifest(payload: MomentShareQrPayload): MomentShareManifest? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("${payload.baseUrl()}/manifest?token=${payload.token}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val json = JSONObject(body)
            val thumbsArr = json.optJSONArray("thumbnails")
            val thumbs = if (thumbsArr != null) {
                List(thumbsArr.length()) { i -> thumbsArr.optString(i) }.filter { it.isNotBlank() }
            } else emptyList()
            val namesArr = json.optJSONArray("filenames")
            val names = if (namesArr != null) {
                List(namesArr.length()) { i -> namesArr.optString(i) }
            } else emptyList()
            MomentShareManifest(
                title = json.optString("title", "Shared Moment"),
                totalCount = json.optInt("totalCount", 0),
                totalBytes = json.optLong("totalBytes", 0L),
                sampleThumbnailsBase64 = thumbs,
                filenames = names
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    suspend fun sendDecision(payload: MomentShareQrPayload, accepted: Boolean): Boolean = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("${payload.baseUrl()}/decision?token=${payload.token}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put("accepted", accepted).toString().toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(body); it.flush() }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    suspend fun receiveAllMedia(
        context: Context,
        payload: MomentShareQrPayload,
        manifest: MomentShareManifest,
        onProgress: (MomentShareProgress) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val total = manifest.totalCount
        if (total <= 0) return@withContext false
        val safeFolder = manifest.title.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifBlank { "Shared" }
        var completed = 0
        try {
            for (idx in 0 until total) {
                val filename = manifest.filenames.getOrNull(idx)?.takeIf { it.isNotBlank() }
                    ?: "moment_${idx + 1}.jpg"
                val url = URL("${payload.baseUrl()}/media/$idx?token=${payload.token}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 30_000
                }
                try {
                    if (conn.responseCode !in 200..299) continue
                    val contentType = conn.contentType ?: "image/jpeg"
                    val isVideo = contentType.startsWith("video/")
                    val collection = if (isVideo) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                        put(MediaStore.MediaColumns.MIME_TYPE, contentType)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Glimpse/Moments/$safeFolder")
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }
                    val inserted = context.contentResolver.insert(collection, values)
                    if (inserted != null) {
                        context.contentResolver.openOutputStream(inserted)?.use { out ->
                            conn.inputStream.use { inp -> inp.copyTo(out) }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val doneVals = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                            context.contentResolver.update(inserted, doneVals, null, null)
                        }
                    }
                } finally {
                    runCatching { conn.disconnect() }
                }
                completed++
                val progress = MomentShareProgress(
                    status = MomentShareStatus.TRANSFERRING,
                    momentTitle = manifest.title,
                    currentIndex = completed,
                    totalCount = total,
                    percent = MomentShareProtocol.computePercent(completed, total),
                    isSender = false
                )
                MomentShareProtocol.updateProgress(progress)
                onProgress(progress)
            }
            sendComplete(payload)
            val done = MomentShareProgress(
                status = MomentShareStatus.COMPLETED,
                momentTitle = manifest.title,
                currentIndex = total,
                totalCount = total,
                percent = 100,
                isSender = false
            )
            MomentShareProtocol.updateProgress(done)
            onProgress(done)
            true
        } catch (e: Exception) {
            val err = MomentShareProgress(
                status = MomentShareStatus.ERROR,
                momentTitle = manifest.title,
                currentIndex = completed,
                totalCount = total,
                percent = MomentShareProtocol.computePercent(completed, total),
                isSender = false,
                errorMessage = e.message ?: "Transfer interrupted"
            )
            MomentShareProtocol.updateProgress(err)
            onProgress(err)
            false
        }
    }

    private fun sendComplete(payload: MomentShareQrPayload) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("${payload.baseUrl()}/complete?token=${payload.token}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5_000
                readTimeout = 5_000
                doOutput = true
            }
            conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } catch (_: Exception) {
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
