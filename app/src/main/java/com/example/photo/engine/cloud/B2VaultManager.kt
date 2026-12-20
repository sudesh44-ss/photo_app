package com.example.photo.engine.cloud

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.Keep
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.engine.db.dao.ConnectedGoogleAccountEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Keep
data class B2VaultAccount(
    val bucketId: String,
    val label: String,
    val keyId: String,
    val bucketName: String,
    val s3Endpoint: String,
    val region: String,
    val storageUsedBytes: Long = 0L,
    val quotaBytes: Long = DEFAULT_B2_FREE_QUOTA_BYTES,
    val isActive: Boolean = false,
    val encryptionEnabled: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val catalogEtag: String = "",
    val connectedAt: Long = System.currentTimeMillis()
) {
    val usedFraction: Float
        get() = if (quotaBytes <= 0L) 0f else (storageUsedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f)

    val isNearQuotaWarning: Boolean
        get() = storageUsedBytes >= QUOTA_WARNING_THRESHOLD_BYTES

    companion object {
        const val DEFAULT_B2_FREE_QUOTA_BYTES: Long = 10L * 1024L * 1024L * 1024L
        const val QUOTA_WARNING_THRESHOLD_BYTES: Long = 9L * 1024L * 1024L * 1024L
    }
}

@Keep
data class CloudAccountOption(
    val provider: CloudProvider,
    val id: String,
    val primaryTitle: String,
    val secondarySubtitle: String,
    val avatarUrl: String? = null,
    val badgeLabel: String = "",
    val storageUsedBytes: Long = 0L,
    val quotaBytes: Long = 0L,
    val isActive: Boolean = false
)

@Keep
sealed class B2ConnectionTestResult {
    data class Success(val account: B2VaultAccount) : B2ConnectionTestResult()
    data class Error(val message: String, val httpCode: Int = 0) : B2ConnectionTestResult()
}

/**
 * Pure-Kotlin AWS Signature Version 4 signer compatible with Backblaze B2's S3-Compatible API
 * (`s3.<region>.backblazeb2.com`). Zero external AWS SDK bloat.
 */
object B2S3Signer {

    const val EMPTY_PAYLOAD_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    data class SignedHeadersResult(
        val amzDate: String,
        val payloadSha256: String,
        val authorization: String,
        val host: String
    )

    fun extractRegionFromEndpoint(s3Endpoint: String): String {
        val host = cleanEndpointHost(s3Endpoint)
        // Standard B2 S3 format: s3.us-west-004.backblazeb2.com or <bucket>.s3.us-west-004.backblazeb2.com
        val parts = host.split('.')
        val s3Index = parts.indexOfFirst { it.equals("s3", ignoreCase = true) }
        if (s3Index != -1 && s3Index + 1 < parts.size) {
            val candidate = parts[s3Index + 1]
            if (candidate.isNotBlank() && !candidate.equals("backblazeb2", ignoreCase = true)) {
                return candidate.lowercase(Locale.US)
            }
        }
        return "us-west-004"
    }

    fun cleanEndpointHost(rawEndpoint: String): String {
        val trimmed = rawEndpoint.trim()
            .replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .substringBefore('/')
            .substringBefore('?')
            .trim()
        return trimmed.lowercase(Locale.US)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encodeS3Path(rawPath: String): String {
        if (rawPath.isBlank() || rawPath == "/") return "/"
        return rawPath.split('/').joinToString("/") { segment ->
            if (segment.isEmpty()) "" else percentEncode(segment)
        }.let { if (it.startsWith("/")) it else "/$it" }
    }

    fun buildPathStyleUrl(endpointHost: String, bucketName: String, objectKey: String, query: String = ""): String {
        val cleanHost = cleanEndpointHost(endpointHost)
        val cleanKey = objectKey.trimStart('/')
        val basePath = if (cleanKey.isEmpty()) "/$bucketName" else "/$bucketName/$cleanKey"
        return if (query.isBlank()) "https://$cleanHost$basePath" else "https://$cleanHost$basePath?$query"
    }

    fun signRequest(
        method: String,
        host: String,
        canonicalUri: String,
        canonicalQueryString: String = "",
        region: String,
        accessKeyId: String,
        secretAccessKey: String,
        payloadSha256: String = EMPTY_PAYLOAD_SHA256,
        extraHeaders: Map<String, String> = emptyMap(),
        epochMs: Long = System.currentTimeMillis()
    ): SignedHeadersResult {
        val cleanHost = cleanEndpointHost(host)
        val cleanRegion = region.trim().lowercase(Locale.US).ifBlank { extractRegionFromEndpoint(cleanHost) }
        val cleanKeyId = accessKeyId.trim()
        val cleanSecret = secretAccessKey.trim()

        val amzFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dateStampFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val nowDate = Date(epochMs)
        val amzDate = amzFormat.format(nowDate)
        val dateStamp = dateStampFormat.format(nowDate)

        val normalizedHeaders = sortedMapOf<String, String>()
        normalizedHeaders["host"] = cleanHost
        normalizedHeaders["x-amz-content-sha256"] = payloadSha256
        normalizedHeaders["x-amz-date"] = amzDate
        extraHeaders.forEach { (k, v) ->
            normalizedHeaders[k.trim().lowercase(Locale.US)] = v.trim()
        }

        val canonicalHeaders = buildString {
            normalizedHeaders.forEach { (k, v) ->
                append(k).append(':').append(v).append('\n')
            }
        }
        val signedHeadersList = normalizedHeaders.keys.joinToString(";")
        val encodedUri = encodeS3Path(canonicalUri)

        val canonicalRequest = buildString {
            append(method.uppercase(Locale.US)).append('\n')
            append(encodedUri).append('\n')
            append(canonicalQueryString).append('\n')
            append(canonicalHeaders).append('\n')
            append(signedHeadersList).append('\n')
            append(payloadSha256)
        }

        val credentialScope = "$dateStamp/$cleanRegion/s3/aws4_request"
        val canonicalHash = sha256Hex(canonicalRequest.toByteArray(StandardCharsets.UTF_8))
        val stringToSign = buildString {
            append("AWS4-HMAC-SHA256\n")
            append(amzDate).append('\n')
            append(credentialScope).append('\n')
            append(canonicalHash)
        }

        val signingKey = deriveSigningKey(cleanSecret, dateStamp, cleanRegion, "s3")
        val signature = hmacSha256(signingKey, stringToSign.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val authHeader = "AWS4-HMAC-SHA256 Credential=$cleanKeyId/$credentialScope, " +
            "SignedHeaders=$signedHeadersList, Signature=$signature"

        return SignedHeadersResult(
            amzDate = amzDate,
            payloadSha256 = payloadSha256,
            authorization = authHeader,
            host = normalizedHeaders["host"].orEmpty()
        )
    }

    private fun deriveSigningKey(secret: String, dateStamp: String, region: String, service: String): ByteArray {
        val kSecret = ("AWS4$secret").toByteArray(StandardCharsets.UTF_8)
        val kDate = hmacSha256(kSecret, dateStamp.toByteArray(StandardCharsets.UTF_8))
        val kRegion = hmacSha256(kDate, region.toByteArray(StandardCharsets.UTF_8))
        val kService = hmacSha256(kRegion, service.toByteArray(StandardCharsets.UTF_8))
        return hmacSha256(kService, "aws4_request".toByteArray(StandardCharsets.UTF_8))
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun percentEncode(input: String): String =
        URLEncoder.encode(input, "UTF-8")
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")
}

/**
 * Multi-Bucket Backblaze B2 Private Vault manager:
 * - Persists non-secret bucket metadata in `b2_vault_accounts` (SQLite v52).
 * - Persists `applicationKey` secrets encrypted in Android Keystore via [GoogleAccountTokenVault].
 * - Builds unified [CloudAccountOption] list combining Google Photos accounts & B2 buckets for the
 *   Instagram-style Long-Press Switcher and Double-Tap Quick Cycle.
 */
class B2VaultManager(
    private val db: SQLiteDatabase,
    private val tokenVault: GoogleAccountTokenVault,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {

    private val hasLiveDb: Boolean
        get() = try { db.isOpen } catch (_: Throwable) { false }

    fun getAllBuckets(): List<B2VaultAccount> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<B2VaultAccount>()
        val cursor = db.rawQuery(
            """
            SELECT bucket_id, label, key_id, bucket_name, s3_endpoint, region,
                   storage_used_bytes, quota_bytes, is_active, encryption_enabled,
                   last_synced_at, catalog_etag, connected_at
            FROM b2_vault_accounts
            ORDER BY connected_at ASC;
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("bucket_id")
            val lblCol = c.getColumnIndexOrThrow("label")
            val kidCol = c.getColumnIndexOrThrow("key_id")
            val bnCol = c.getColumnIndexOrThrow("bucket_name")
            val epCol = c.getColumnIndexOrThrow("s3_endpoint")
            val regCol = c.getColumnIndexOrThrow("region")
            val usedCol = c.getColumnIndexOrThrow("storage_used_bytes")
            val quotaCol = c.getColumnIndexOrThrow("quota_bytes")
            val actCol = c.getColumnIndexOrThrow("is_active")
            val encCol = c.getColumnIndexOrThrow("encryption_enabled")
            val syncCol = c.getColumnIndexOrThrow("last_synced_at")
            val etagCol = c.getColumnIndexOrThrow("catalog_etag")
            val connCol = c.getColumnIndexOrThrow("connected_at")
            while (c.moveToNext()) {
                list += B2VaultAccount(
                    bucketId = c.getString(idCol),
                    label = c.getString(lblCol),
                    keyId = c.getString(kidCol),
                    bucketName = c.getString(bnCol),
                    s3Endpoint = c.getString(epCol),
                    region = c.getString(regCol),
                    storageUsedBytes = c.getLong(usedCol),
                    quotaBytes = c.getLong(quotaCol),
                    isActive = c.getInt(actCol) == 1,
                    encryptionEnabled = c.getInt(encCol) == 1,
                    lastSyncedAt = c.getLong(syncCol),
                    catalogEtag = c.getString(etagCol),
                    connectedAt = c.getLong(connCol)
                )
            }
        }
        return list
    }

    fun getBucket(bucketId: String): B2VaultAccount? =
        getAllBuckets().firstOrNull { it.bucketId == bucketId }

    fun getActiveBucket(): B2VaultAccount? {
        val all = getAllBuckets()
        val storedId = tokenVault.getActiveB2BucketId()
        if (!storedId.isNullOrBlank()) {
            all.firstOrNull { it.bucketId == storedId }?.let { return it }
        }
        return all.firstOrNull { it.isActive } ?: all.firstOrNull()
    }

    fun upsertBucket(account: B2VaultAccount, applicationKey: String? = null) {
        if (!hasLiveDb) return
        if (!applicationKey.isNullOrBlank()) {
            tokenVault.saveB2ApplicationKey(account.bucketId, applicationKey)
        }
        val cv = ContentValues().apply {
            put("bucket_id", account.bucketId)
            put("label", account.label.trim())
            put("key_id", account.keyId.trim())
            put("bucket_name", account.bucketName.trim())
            put("s3_endpoint", B2S3Signer.cleanEndpointHost(account.s3Endpoint))
            put("region", account.region.ifBlank { B2S3Signer.extractRegionFromEndpoint(account.s3Endpoint) })
            put("storage_used_bytes", account.storageUsedBytes)
            put("quota_bytes", account.quotaBytes)
            put("is_active", if (account.isActive) 1 else 0)
            put("encryption_enabled", if (account.encryptionEnabled) 1 else 0)
            put("last_synced_at", account.lastSyncedAt)
            put("catalog_etag", account.catalogEtag)
            put("connected_at", account.connectedAt)
        }
        db.insertWithOnConflict("b2_vault_accounts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun setActiveBucket(bucketId: String) {
        if (!hasLiveDb) return
        db.beginTransaction()
        try {
            val clear = ContentValues().apply { put("is_active", 0) }
            db.update("b2_vault_accounts", clear, null, null)
            val activate = ContentValues().apply { put("is_active", 1) }
            db.update("b2_vault_accounts", activate, "bucket_id = ?", arrayOf(bucketId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        tokenVault.setActiveB2BucketId(bucketId)
        tokenVault.setActiveCloudProvider(CloudProvider.BACKBLAZE_B2.name)
    }

    fun removeBucket(bucketId: String) {
        if (!hasLiveDb) return
        db.delete("b2_vault_accounts", "bucket_id = ?", arrayOf(bucketId))
        tokenVault.clearB2ApplicationKey(bucketId)
        if (tokenVault.getActiveB2BucketId() == bucketId) {
            val fallback = getAllBuckets().firstOrNull()
            tokenVault.setActiveB2BucketId(fallback?.bucketId)
            if (fallback == null) {
                tokenVault.setActiveCloudProvider(CloudProvider.GOOGLE_PHOTOS.name)
            }
        }
    }

    fun updateStorageUsedBytes(bucketId: String, usedBytes: Long, etag: String? = null, syncedAtMs: Long = System.currentTimeMillis()) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("storage_used_bytes", usedBytes.coerceAtLeast(0L))
            put("last_synced_at", syncedAtMs)
            if (etag != null) put("catalog_etag", etag)
        }
        db.update("b2_vault_accounts", cv, "bucket_id = ?", arrayOf(bucketId))
    }

    fun setEncryptionEnabled(bucketId: String, enabled: Boolean, passphrase: String? = null) {
        if (!hasLiveDb) return
        if (enabled && !passphrase.isNullOrBlank()) {
            tokenVault.saveB2Passphrase(bucketId, passphrase)
        }
        val cv = ContentValues().apply { put("encryption_enabled", if (enabled) 1 else 0) }
        db.update("b2_vault_accounts", cv, "bucket_id = ?", arrayOf(bucketId))
    }

    fun getApplicationKey(bucketId: String): String? =
        tokenVault.getB2ApplicationKey(bucketId)

    /**
     * Builds a signed S3-compatible Backblaze B2 [Request.Builder].
     */
    fun buildSignedS3Request(
        bucket: B2VaultAccount,
        method: String,
        objectKey: String = "",
        query: String = "",
        payloadSha256: String = B2S3Signer.EMPTY_PAYLOAD_SHA256,
        extraHeaders: Map<String, String> = emptyMap()
    ): Request.Builder? {
        val secretKey = tokenVault.getB2ApplicationKey(bucket.bucketId) ?: return null
        val host = B2S3Signer.cleanEndpointHost(bucket.s3Endpoint)
        val cleanKey = objectKey.trimStart('/')
        val canonicalUri = if (cleanKey.isEmpty()) "/${bucket.bucketName}" else "/${bucket.bucketName}/$cleanKey"
        val signed = B2S3Signer.signRequest(
            method = method,
            host = host,
            canonicalUri = canonicalUri,
            canonicalQueryString = query,
            region = bucket.region.ifBlank { B2S3Signer.extractRegionFromEndpoint(host) },
            accessKeyId = bucket.keyId,
            secretAccessKey = secretKey,
            payloadSha256 = payloadSha256,
            extraHeaders = extraHeaders
        )
        val url = B2S3Signer.buildPathStyleUrl(host, bucket.bucketName, cleanKey, query)
        val builder = Request.Builder()
            .url(url)
            .header("Host", signed.host)
            .header("x-amz-date", signed.amzDate)
            .header("x-amz-content-sha256", signed.payloadSha256)
            .header("Authorization", signed.authorization)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        return builder
    }

    /**
     * Validates B2 KeyID, ApplicationKey, Bucket Name, and S3 Endpoint via signed `HEAD /<bucket>`
     * before persisting into `b2_vault_accounts` + Android Keystore.
     */
    suspend fun testAndConnectBucket(
        label: String,
        keyId: String,
        applicationKey: String,
        bucketName: String,
        s3Endpoint: String,
        encryptionEnabled: Boolean = false,
        passphrase: String? = null
    ): B2ConnectionTestResult = withContext(Dispatchers.IO) {
        val cleanLabel = label.trim().ifBlank { bucketName.trim() }
        val cleanKeyId = keyId.trim()
        val cleanSecret = applicationKey.trim()
        val cleanBucket = bucketName.trim()
        val cleanEndpoint = B2S3Signer.cleanEndpointHost(s3Endpoint)

        if (cleanKeyId.length < 8 || cleanSecret.length < 16 || cleanBucket.isBlank() || !cleanEndpoint.contains(".")) {
            return@withContext B2ConnectionTestResult.Error(
                "Please enter a valid Key ID, Application Key, Bucket Name, and S3 Endpoint (e.g. s3.us-west-004.backblazeb2.com)."
            )
        }

        val region = B2S3Signer.extractRegionFromEndpoint(cleanEndpoint)
        val tempId = "b2_${cleanBucket.lowercase(Locale.US)}_${UUID.nameUUIDFromBytes("$cleanKeyId:$cleanBucket:$cleanEndpoint".toByteArray()).toString().take(8)}"

        val signed = B2S3Signer.signRequest(
            method = "GET",
            host = cleanEndpoint,
            canonicalUri = "/$cleanBucket",
            canonicalQueryString = "list-type=2&max-keys=1",
            region = region,
            accessKeyId = cleanKeyId,
            secretAccessKey = cleanSecret
        )
        val url = B2S3Signer.buildPathStyleUrl(cleanEndpoint, cleanBucket, "", "list-type=2&max-keys=1")
        val req = Request.Builder()
            .url(url)
            .header("Host", signed.host)
            .header("x-amz-date", signed.amzDate)
            .header("x-amz-content-sha256", signed.payloadSha256)
            .header("Authorization", signed.authorization)
            .get()
            .build()

        try {
            var verifiedOk = false
            var failCode = 0
            var failBody: String? = null
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    verifiedOk = true
                } else {
                    failCode = resp.code
                    failBody = runCatching { resp.body?.string() }.getOrNull()
                }
            }
            if (!verifiedOk && failCode == 403) {
                // Bucket-scoped HeadBucket fallback in case key allows object/bucket reads without ListObjectsV2
                val headSigned = B2S3Signer.signRequest(
                    method = "HEAD",
                    host = cleanEndpoint,
                    canonicalUri = "/$cleanBucket",
                    canonicalQueryString = "",
                    region = region,
                    accessKeyId = cleanKeyId,
                    secretAccessKey = cleanSecret
                )
                val headUrl = B2S3Signer.buildPathStyleUrl(cleanEndpoint, cleanBucket, "")
                val headReq = Request.Builder()
                    .url(headUrl)
                    .header("Host", headSigned.host)
                    .header("x-amz-date", headSigned.amzDate)
                    .header("x-amz-content-sha256", headSigned.payloadSha256)
                    .header("Authorization", headSigned.authorization)
                    .head()
                    .build()
                runCatching {
                    httpClient.newCall(headReq).execute().use { headResp ->
                        if (headResp.isSuccessful) {
                            verifiedOk = true
                        }
                    }
                }
            }
            if (!verifiedOk) {
                return@withContext B2ConnectionTestResult.Error(
                    message = formatB2HttpError(
                        httpCode = failCode,
                        bucketName = cleanBucket,
                        endpoint = cleanEndpoint,
                        errorBody = failBody
                    ),
                    httpCode = failCode
                )
            }
        } catch (t: Throwable) {
            return@withContext B2ConnectionTestResult.Error(
                "Network verification failed: ${t.localizedMessage ?: "unable to reach $cleanEndpoint"}"
            )
        }

        val account = B2VaultAccount(
            bucketId = tempId,
            label = cleanLabel,
            keyId = cleanKeyId,
            bucketName = cleanBucket,
            s3Endpoint = cleanEndpoint,
            region = region,
            storageUsedBytes = 0L,
            quotaBytes = B2VaultAccount.DEFAULT_B2_FREE_QUOTA_BYTES,
            isActive = true,
            encryptionEnabled = encryptionEnabled,
            lastSyncedAt = System.currentTimeMillis()
        )
        upsertBucket(account, cleanSecret)
        if (encryptionEnabled && !passphrase.isNullOrBlank()) {
            tokenVault.saveB2Passphrase(tempId, passphrase)
        }
        setActiveBucket(tempId)
        B2ConnectionTestResult.Success(account)
    }

    companion object {
        fun parseS3ErrorXml(xmlBody: String?): Pair<String?, String?> {
            if (xmlBody.isNullOrBlank()) return null to null
            val code = Regex("<Code>\\s*([^<]+?)\\s*</Code>", RegexOption.IGNORE_CASE)
                .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
            val message = Regex("<Message>\\s*([^<]+?)\\s*</Message>", RegexOption.IGNORE_CASE)
                .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
            return code to message
        }

        fun formatB2HttpError(
            httpCode: Int,
            bucketName: String,
            endpoint: String,
            errorBody: String?
        ): String {
            val (s3Code, s3Message) = parseS3ErrorXml(errorBody)
            val detailSuffix = listOfNotNull(
                s3Code?.takeIf { it.isNotBlank() },
                s3Message?.takeIf { it.isNotBlank() }
            ).joinToString(": ").let { if (it.isNotBlank()) " [$it]" else "" }

            return when (s3Code) {
                "SignatureDoesNotMatch" ->
                    "Authentication failed (403 SignatureDoesNotMatch): Verify your Application Key secret and device automatic date/time sync$detailSuffix"
                "InvalidAccessKeyId" ->
                    "Authentication failed (403 InvalidAccessKeyId): Key ID was not recognized at '$endpoint'$detailSuffix"
                "RequestTimeTooSkewed" ->
                    "Authentication failed (403 RequestTimeTooSkewed): Enable Automatic Date & Time in Android Settings$detailSuffix"
                "AccessDenied" ->
                    "Access denied (403) for bucket '$bucketName': Verify exact bucket name case (case-sensitive) and Read & Write key permissions$detailSuffix"
                "NoSuchBucket" ->
                    "Bucket '$bucketName' was not found at '$endpoint' (bucket names are case-sensitive)$detailSuffix"
                else -> when (httpCode) {
                    403 -> "Authentication failed (403)$detailSuffix. Check exact case of bucket '$bucketName', Read & Write key permissions, and Secret Key."
                    404 -> "Bucket '$bucketName' was not found at '$endpoint'$detailSuffix."
                    else -> "Backblaze B2 returned HTTP $httpCode$detailSuffix."
                }
            }
        }

        fun buildUnifiedCloudAccounts(
            googleAccounts: List<ConnectedGoogleAccountEntity>,
            b2Buckets: List<B2VaultAccount>,
            activeProvider: CloudProvider,
            activeGoogleSubId: String?,
            activeB2BucketId: String?
        ): List<CloudAccountOption> {
            val googleOptions = googleAccounts.map { g ->
                CloudAccountOption(
                    provider = CloudProvider.GOOGLE_PHOTOS,
                    id = g.subId,
                    primaryTitle = g.displayName.ifBlank { g.email },
                    secondarySubtitle = g.email,
                    avatarUrl = g.avatarUrl,
                    badgeLabel = "Google Photos",
                    isActive = activeProvider == CloudProvider.GOOGLE_PHOTOS && g.subId == activeGoogleSubId
                )
            }
            val b2Options = b2Buckets.map { b ->
                CloudAccountOption(
                    provider = CloudProvider.BACKBLAZE_B2,
                    id = b.bucketId,
                    primaryTitle = b.label.ifBlank { b.bucketName },
                    secondarySubtitle = "${b.bucketName} • ${formatCompactBytes(b.storageUsedBytes)} / ${formatCompactBytes(b.quotaBytes)}",
                    avatarUrl = null,
                    badgeLabel = if (b.encryptionEnabled) "B2 Encrypted" else "B2 Vault",
                    storageUsedBytes = b.storageUsedBytes,
                    quotaBytes = b.quotaBytes,
                    isActive = activeProvider == CloudProvider.BACKBLAZE_B2 && b.bucketId == activeB2BucketId
                )
            }
            return googleOptions + b2Options
        }

        fun computeNextCycleAccount(
            options: List<CloudAccountOption>,
            activeProvider: CloudProvider,
            activeId: String?
        ): CloudAccountOption? {
            if (options.size < 2) return options.firstOrNull()
            val idx = options.indexOfFirst { it.provider == activeProvider && it.id == activeId }
            val nextIdx = if (idx == -1) 0 else (idx + 1) % options.size
            return options[nextIdx]
        }

        fun formatCompactBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }
    }
}
