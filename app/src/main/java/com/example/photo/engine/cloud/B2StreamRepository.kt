package com.example.photo.engine.cloud

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.Keep
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudSourceType
import com.example.photo.engine.vault.XChaCha20Poly1305Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@Keep
data class B2DailyBandwidthState(
    val utcDateKey: String = "",
    val egressBytesToday: Long = 0L,
    val dailyLimitBytes: Long = B2BandwidthGuard.DAILY_FREE_EGRESS_CAP_BYTES,
    val saverThresholdBytes: Long = B2BandwidthGuard.BANDWIDTH_SAVER_THRESHOLD_BYTES,
    val spaceSavedViaWebpBytes: Long = 0L
) {
    val isBandwidthSaverActive: Boolean
        get() = egressBytesToday >= saverThresholdBytes

    val remainingEgressBytes: Long
        get() = (dailyLimitBytes - egressBytesToday).coerceAtLeast(0L)
}

@Keep
data class B2VaultHealthSummary(
    val bucketId: String,
    val label: String,
    val bucketName: String,
    val storageUsedBytes: Long,
    val quotaBytes: Long,
    val dailyEgressBytes: Long,
    val dailyEgressCapBytes: Long,
    val isBandwidthSaverActive: Boolean,
    val spaceSavedViaWebpBytes: Long,
    val totalItemCount: Int,
    val trashedItemCount: Int,
    val lastSyncedAt: Long,
    val isNearQuotaWarning: Boolean,
    val encryptionEnabled: Boolean
)

@Keep
data class B2CatalogSyncResult(
    val skippedZeroEgress: Boolean = false,
    val mergedCount: Int = 0,
    val storageUsedBytes: Long = 0L,
    val etag: String = "",
    val errorMessage: String? = null
)

/**
 * Tracks daily Backblaze B2 egress against Backblaze's 1 GB/day free egress cap and
 * activates Thumbnail / Cache-Only Bandwidth Saver Mode automatically at 800 MB.
 */
class B2BandwidthGuard(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<B2DailyBandwidthState> = _state.asStateFlow()

    @Synchronized
    fun recordEgressBytes(bytes: Long) {
        if (bytes <= 0L) return
        val today = currentUtcDateKey()
        val savedDate = prefs.getString(KEY_DATE, "") ?: ""
        val current = if (savedDate == today) prefs.getLong(KEY_EGRESS_BYTES, 0L) else 0L
        val updated = current + bytes
        prefs.edit()
            .putString(KEY_DATE, today)
            .putLong(KEY_EGRESS_BYTES, updated)
            .apply()
        _state.value = loadState()
    }

    @Synchronized
    fun recordSpaceSavedByWebp(bytesSaved: Long) {
        if (bytesSaved <= 0L) return
        val total = prefs.getLong(KEY_SPACE_SAVED_BYTES, 0L) + bytesSaved
        prefs.edit().putLong(KEY_SPACE_SAVED_BYTES, total).apply()
        _state.value = loadState()
    }

    @Synchronized
    fun isBandwidthSaverActive(): Boolean {
        val current = loadState()
        if (current != _state.value) _state.value = current
        return current.isBandwidthSaverActive
    }

    private fun loadState(): B2DailyBandwidthState {
        val today = currentUtcDateKey()
        val savedDate = prefs.getString(KEY_DATE, "") ?: ""
        val egress = if (savedDate == today) prefs.getLong(KEY_EGRESS_BYTES, 0L) else 0L
        if (savedDate != today && savedDate.isNotEmpty()) {
            prefs.edit().putString(KEY_DATE, today).putLong(KEY_EGRESS_BYTES, 0L).apply()
        }
        return B2DailyBandwidthState(
            utcDateKey = today,
            egressBytesToday = egress,
            dailyLimitBytes = DAILY_FREE_EGRESS_CAP_BYTES,
            saverThresholdBytes = BANDWIDTH_SAVER_THRESHOLD_BYTES,
            spaceSavedViaWebpBytes = prefs.getLong(KEY_SPACE_SAVED_BYTES, 0L)
        )
    }

    companion object {
        private const val PREFS_NAME = "glimpse_b2_bandwidth_guard"
        private const val KEY_DATE = "utc_date"
        private const val KEY_EGRESS_BYTES = "egress_bytes"
        private const val KEY_SPACE_SAVED_BYTES = "webp_space_saved_bytes"

        const val DAILY_FREE_EGRESS_CAP_BYTES: Long = 1024L * 1024L * 1024L // 1 GB / day
        const val BANDWIDTH_SAVER_THRESHOLD_BYTES: Long = 800L * 1024L * 1024L // 800 MB saver threshold

        fun currentUtcDateKey(epochMs: Long = System.currentTimeMillis()): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(epochMs))
        }
    }
}

/**
 * Pure-Kotlin GZIP JSON catalog encoder/decoder for `_glimpse_catalog.json.gz`.
 */
object B2CatalogCodec {

    const val CATALOG_OBJECT_KEY = "_glimpse_catalog.json.gz"

    fun encodeGzip(bucketId: String, items: List<CloudMediaEntity>): ByteArray {
        val root = JSONObject().apply {
            put("version", 1)
            put("bucketId", bucketId)
            put("generatedAtMs", System.currentTimeMillis())
            put("storageUsedBytes", items.filter { !it.isRecycled }.sumOf { it.sizeBytes.coerceAtLeast(0L) })
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("mediaItemId", item.mediaItemId)
                        put("filename", item.filename)
                        put("mimeType", item.mimeType)
                        put("createTimeMs", item.createTimeMs)
                        put("width", item.width)
                        put("height", item.height)
                        put("durationMs", item.durationMs)
                        put("albumName", item.albumName ?: "")
                        put("isScreenshot", item.isScreenshot)
                        put("isRecycled", item.isRecycled)
                        put("recycledAt", item.recycledAt)
                        put("isFavorite", item.isFavorite)
                        put("b2ObjectKey", item.b2ObjectKey)
                        put("thumbObjectKey", item.thumbObjectKey)
                        put("sha256Hash", item.sha256Hash)
                        put("isEncrypted", item.isEncrypted)
                        put("sizeBytes", item.sizeBytes)
                    }
                )
            }
            put("items", arr)
        }
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            gz.write(root.toString().toByteArray(Charsets.UTF_8))
        }
        return baos.toByteArray()
    }

    fun decodeGzip(bucketId: String, gzippedBytes: ByteArray): List<CloudMediaEntity> {
        val jsonText = GZIPInputStream(ByteArrayInputStream(gzippedBytes)).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("items") ?: JSONArray()
        val now = System.currentTimeMillis()
        val out = ArrayList<CloudMediaEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val mediaItemId = o.optString("mediaItemId").takeIf { it.isNotBlank() } ?: continue
            val objectKey = o.optString("b2ObjectKey")
            val thumbKey = o.optString("thumbObjectKey")
            val streamKey = thumbKey.ifBlank { objectKey }
            out += CloudMediaEntity(
                ownerSubId = bucketId,
                mediaItemId = mediaItemId,
                sessionId = "backblaze_b2",
                mimeType = o.optString("mimeType", "image/jpeg"),
                filename = o.optString("filename", "b2_media.jpg"),
                createTimeMs = o.optLong("createTimeMs", now),
                width = o.optInt("width", 0),
                height = o.optInt("height", 0),
                durationMs = o.optLong("durationMs", 0L),
                cachedBaseUrl = if (streamKey.isNotBlank()) "b2://$bucketId/$streamKey" else "",
                baseUrlFetchedAt = now,
                albumName = o.optString("albumName").takeIf { it.isNotBlank() },
                isScreenshot = o.optBoolean("isScreenshot", false),
                isRecycled = o.optBoolean("isRecycled", false),
                recycledAt = o.optLong("recycledAt", 0L),
                isFavorite = o.optBoolean("isFavorite", false),
                sourceType = CloudSourceType.BACKBLAZE_B2,
                localVaultPath = "",
                b2ObjectKey = objectKey,
                thumbObjectKey = thumbKey,
                sha256Hash = o.optString("sha256Hash", ""),
                isEncrypted = o.optBoolean("isEncrypted", false),
                sizeBytes = o.optLong("sizeBytes", 0L)
            )
        }
        return out
    }
}

/**
 * Client-side container helper using [XChaCha20Poly1305Cipher] for private B2 encrypted objects:
 * Header layout: `"GLB2"` (4B) + salt (16B) + nonce (24B) + ciphertextAndTag (NB).
 */
object B2PayloadEncryptor {
    private val MAGIC = byteArrayOf('G'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte(), '2'.code.toByte())
    private const val SALT_LEN = 16
    private const val NONCE_LEN = 24

    fun encrypt(plaintext: ByteArray, passphrase: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).apply { random.nextBytes(this) }
        val nonce = ByteArray(NONCE_LEN).apply { random.nextBytes(this) }
        val key32 = XChaCha20Poly1305Cipher.deriveKey256(passphrase.toCharArray(), salt)
        val cipher = XChaCha20Poly1305Cipher.encrypt(key32, nonce, plaintext, MAGIC)
        return ByteArrayOutputStream(MAGIC.size + SALT_LEN + NONCE_LEN + cipher.size).apply {
            write(MAGIC)
            write(salt)
            write(nonce)
            write(cipher)
        }.toByteArray()
    }

    fun isEncryptedContainer(bytes: ByteArray): Boolean {
        if (bytes.size <= MAGIC.size + SALT_LEN + NONCE_LEN) return false
        return bytes[0] == MAGIC[0] && bytes[1] == MAGIC[1] && bytes[2] == MAGIC[2] && bytes[3] == MAGIC[3]
    }

    fun decryptIfNeeded(bytes: ByteArray, passphrase: String?): ByteArray {
        if (!isEncryptedContainer(bytes)) return bytes
        val pass = passphrase?.takeIf { it.isNotBlank() }
            ?: throw SecurityException("Encryption passphrase required to view encrypted B2 media")
        val saltStart = MAGIC.size
        val nonceStart = saltStart + SALT_LEN
        val bodyStart = nonceStart + NONCE_LEN
        val salt = bytes.copyOfRange(saltStart, nonceStart)
        val nonce = bytes.copyOfRange(nonceStart, bodyStart)
        val cipherAndTag = bytes.copyOfRange(bodyStart, bytes.size)
        val key32 = XChaCha20Poly1305Cipher.deriveKey256(pass.toCharArray(), salt)
        return XChaCha20Poly1305Cipher.decrypt(key32, nonce, cipherAndTag, MAGIC)
    }
}

/**
 * Backblaze B2 Stream & ETag-Cached Catalog Repository:
 * - Zero-egress ETag `HEAD` check on `_glimpse_catalog.json.gz`.
 * - Enforces `1 GB/day` B2 free egress guard (`>= 800 MB` -> Thumbnail/Cache-Only Saver Mode).
 * - 30-day soft-delete Trash & delayed S3 purge.
 */
class B2StreamRepository(
    private val context: Context,
    private val b2VaultManager: B2VaultManager,
    private val cloudMediaDao: CloudMediaDao,
    private val tokenVault: GoogleAccountTokenVault,
    val bandwidthGuard: B2BandwidthGuard = B2BandwidthGuard(context),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()
) {

    init {
        registerRuntimeBridge()
    }

    fun registerRuntimeBridge() {
        CloudB2RuntimeBridge.b2BandwidthSaverActiveProvider = { bandwidthGuard.isBandwidthSaverActive() }
        CloudB2RuntimeBridge.b2StreamFetcher = { bucketId, objectKey, isGridThumb ->
            streamB2ObjectBytes(bucketId, objectKey, isGridThumb)
        }
    }

    suspend fun streamB2ObjectBytes(
        bucketId: String,
        objectKey: String,
        isGridThumb: Boolean = false
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!isGridThumb && bandwidthGuard.isBandwidthSaverActive()) {
            return@withContext null
        }
        val bucket = b2VaultManager.getBucket(bucketId) ?: return@withContext null
        val reqBuilder = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "GET",
            objectKey = objectKey
        ) ?: return@withContext null

        val rawBytes = try {
            httpClient.newCall(reqBuilder.get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bodyBytes = resp.body?.bytes() ?: return@use null
                bandwidthGuard.recordEgressBytes(bodyBytes.size.toLong())
                bodyBytes
            }
        } catch (_: Throwable) {
            null
        } ?: return@withContext null

        return@withContext if (B2PayloadEncryptor.isEncryptedContainer(rawBytes)) {
            runCatching {
                B2PayloadEncryptor.decryptIfNeeded(rawBytes, tokenVault.getB2Passphrase(bucketId))
            }.getOrNull()
        } else {
            rawBytes
        }
    }

    /**
     * Checks `_glimpse_catalog.json.gz` ETag via `HEAD` first (0 KB egress when unchanged).
     */
    suspend fun syncBucketCatalog(
        bucketId: String,
        forceDownload: Boolean = false
    ): B2CatalogSyncResult = withContext(Dispatchers.IO) {
        val bucket = b2VaultManager.getBucket(bucketId)
            ?: return@withContext B2CatalogSyncResult(errorMessage = "Backblaze B2 bucket not found.")

        val headReq = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "HEAD",
            objectKey = B2CatalogCodec.CATALOG_OBJECT_KEY
        )?.head()?.build()
            ?: return@withContext B2CatalogSyncResult(errorMessage = "Missing B2 credentials in Keystore.")

        var remoteEtag = ""
        try {
            httpClient.newCall(headReq).execute().use { headResp ->
                if (headResp.code == 404) {
                    // Empty bucket or first-time Glimpse vault — compute local storage & return
                    val active = cloudMediaDao.getMediaBySourceType(bucketId, CloudSourceType.BACKBLAZE_B2)
                    val used = active.sumOf { it.sizeBytes }
                    b2VaultManager.updateStorageUsedBytes(bucketId, used, "")
                    return@withContext B2CatalogSyncResult(
                        skippedZeroEgress = true,
                        mergedCount = active.size,
                        storageUsedBytes = used,
                        etag = ""
                    )
                }
                if (headResp.isSuccessful) {
                    remoteEtag = headResp.header("ETag").orEmpty().trim('"')
                    if (!forceDownload &&
                        remoteEtag.isNotBlank() &&
                        remoteEtag == bucket.catalogEtag &&
                        cloudMediaDao.getMediaBySourceType(bucketId, CloudSourceType.BACKBLAZE_B2).isNotEmpty()
                    ) {
                        val active = cloudMediaDao.getMediaBySourceType(bucketId, CloudSourceType.BACKBLAZE_B2)
                        val used = active.sumOf { it.sizeBytes }
                        return@withContext B2CatalogSyncResult(
                            skippedZeroEgress = true,
                            mergedCount = active.size,
                            storageUsedBytes = used,
                            etag = remoteEtag
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            return@withContext B2CatalogSyncResult(
                errorMessage = "Catalog ETag check failed: ${t.localizedMessage ?: "network error"}"
            )
        }

        val getReq = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "GET",
            objectKey = B2CatalogCodec.CATALOG_OBJECT_KEY
        )?.get()?.build()
            ?: return@withContext B2CatalogSyncResult(errorMessage = "Missing B2 credentials in Keystore.")

        try {
            httpClient.newCall(getReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext B2CatalogSyncResult(errorMessage = "Catalog download failed (HTTP ${resp.code}).")
                }
                val gzBytes = resp.body?.bytes() ?: ByteArray(0)
                bandwidthGuard.recordEgressBytes(gzBytes.size.toLong())
                val downloadedEtag = resp.header("ETag").orEmpty().trim('"').ifBlank { remoteEtag }
                val items = B2CatalogCodec.decodeGzip(bucketId, gzBytes)
                if (items.isNotEmpty()) {
                    cloudMediaDao.upsertMediaItems(items)
                }
                val usedBytes = items.filter { !it.isRecycled }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                b2VaultManager.updateStorageUsedBytes(bucketId, usedBytes, downloadedEtag)
                B2CatalogSyncResult(
                    skippedZeroEgress = false,
                    mergedCount = items.size,
                    storageUsedBytes = usedBytes,
                    etag = downloadedEtag
                )
            }
        } catch (t: Throwable) {
            B2CatalogSyncResult(errorMessage = "Failed to sync B2 catalog: ${t.localizedMessage}")
        }
    }

    suspend fun pushCatalogToB2(bucket: B2VaultAccount): String? = withContext(Dispatchers.IO) {
        val active = cloudMediaDao.getActiveMediaForAccount(bucket.bucketId)
            .filter { it.sourceType == CloudSourceType.BACKBLAZE_B2 }
        val recycled = cloudMediaDao.getRecycledMediaForAccount(bucket.bucketId)
            .filter { it.sourceType == CloudSourceType.BACKBLAZE_B2 }
        val combined = active + recycled
        val gzBytes = B2CatalogCodec.encodeGzip(bucket.bucketId, combined)
        val sha256 = B2S3Signer.sha256Hex(gzBytes)
        val reqBuilder = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "PUT",
            objectKey = B2CatalogCodec.CATALOG_OBJECT_KEY,
            payloadSha256 = sha256,
            extraHeaders = mapOf("Content-Encoding" to "gzip")
        ) ?: return@withContext null

        val req = reqBuilder
            .put(gzBytes.toRequestBody("application/gzip".toMediaType()))
            .build()

        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val newEtag = resp.header("ETag").orEmpty().trim('"')
                val usedBytes = active.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                b2VaultManager.updateStorageUsedBytes(bucket.bucketId, usedBytes, newEtag)
                newEtag
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun moveItemsToTrash(bucketId: String, rowIds: Set<Long>) = withContext(Dispatchers.IO) {
        cloudMediaDao.moveToCloudRecycleBin(bucketId, rowIds)
        b2VaultManager.getBucket(bucketId)?.let { pushCatalogToB2(it) }
    }

    suspend fun restoreItemsFromTrash(bucketId: String, rowIds: Set<Long>) = withContext(Dispatchers.IO) {
        cloudMediaDao.restoreFromCloudRecycleBin(bucketId, rowIds)
        b2VaultManager.getBucket(bucketId)?.let { pushCatalogToB2(it) }
    }

    suspend fun purgeExpiredTrash(bucketId: String, retentionDays: Int = 30): Int = withContext(Dispatchers.IO) {
        val bucket = b2VaultManager.getBucket(bucketId) ?: return@withContext 0
        val cutoffMs = System.currentTimeMillis() - (retentionDays.toLong() * 24L * 60L * 60L * 1000L)
        val expired = cloudMediaDao.getRecycledMediaForAccount(bucketId)
            .filter { it.sourceType == CloudSourceType.BACKBLAZE_B2 && it.recycledAt in 1L..cutoffMs }
        if (expired.isEmpty()) return@withContext 0

        val deletedIds = mutableSetOf<Long>()
        for (item in expired) {
            val keys = listOfNotNull(
                item.b2ObjectKey.takeIf { it.isNotBlank() },
                item.thumbObjectKey.takeIf { it.isNotBlank() }
            )
            keys.forEach { key ->
                val req = b2VaultManager.buildSignedS3Request(
                    bucket = bucket,
                    method = "DELETE",
                    objectKey = key
                )?.delete()?.build() ?: return@forEach
                runCatching { httpClient.newCall(req).execute().close() }
            }
            deletedIds += item.id
        }
        cloudMediaDao.permanentlyDeleteFromCloud(bucketId, deletedIds)
        pushCatalogToB2(bucket)
        deletedIds.size
    }

    fun getHealthSummary(bucketId: String): B2VaultHealthSummary? {
        val bucket = b2VaultManager.getBucket(bucketId) ?: return null
        val active = cloudMediaDao.getActiveMediaForAccount(bucketId)
            .filter { it.sourceType == CloudSourceType.BACKBLAZE_B2 }
        val recycled = cloudMediaDao.getRecycledMediaForAccount(bucketId)
            .filter { it.sourceType == CloudSourceType.BACKBLAZE_B2 }
        val bandwidth = bandwidthGuard.state.value
        val computedUsed = active.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            .coerceAtLeast(bucket.storageUsedBytes)
        return B2VaultHealthSummary(
            bucketId = bucket.bucketId,
            label = bucket.label,
            bucketName = bucket.bucketName,
            storageUsedBytes = computedUsed,
            quotaBytes = bucket.quotaBytes,
            dailyEgressBytes = bandwidth.egressBytesToday,
            dailyEgressCapBytes = bandwidth.dailyLimitBytes,
            isBandwidthSaverActive = bandwidth.isBandwidthSaverActive,
            spaceSavedViaWebpBytes = bandwidth.spaceSavedViaWebpBytes,
            totalItemCount = active.size,
            trashedItemCount = recycled.size,
            lastSyncedAt = bucket.lastSyncedAt,
            isNearQuotaWarning = computedUsed >= B2VaultAccount.QUOTA_WARNING_THRESHOLD_BYTES,
            encryptionEnabled = bucket.encryptionEnabled
        )
    }
}
