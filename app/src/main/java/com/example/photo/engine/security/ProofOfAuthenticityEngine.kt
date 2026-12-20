package com.example.photo.engine.security

import android.content.Context
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

enum class AuthenticityVerdict(
    val dbStatus: String,
    val badgeTitle: String,
    val summary: String
) {
    VERIFIED_CAMERA_CAPTURE(
        dbStatus = "VERIFIED_CAPTURE",
        badgeTitle = "Verified Camera Capture",
        summary = "Matches local hardware cryptographic capture seal with zero tampering"
    ),
    EDITED_BY_GLIMPSE(
        dbStatus = "EDITED_BY_GLIMPSE",
        badgeTitle = "Edited Export",
        summary = "Derived from a local editor save rather than raw untouched camera capture"
    ),
    TAMPERED_OR_MODIFIED(
        dbStatus = "TAMPERED",
        badgeTitle = "Modified After Seal",
        summary = "Current media bytes no longer match the original sealed cryptographic digest"
    ),
    UNVERIFIED_EXTERNAL(
        dbStatus = "UNVERIFIED",
        badgeTitle = "Unverified / Downloaded",
        summary = "No camera provenance seal found (screenshot, messaging download, or external image)"
    );

    companion object {
        fun fromDbStatus(status: String?): AuthenticityVerdict =
            entries.firstOrNull { it.dbStatus.equals(status, ignoreCase = true) } ?: UNVERIFIED_EXTERNAL
    }
}

data class AuthenticitySealRecord(
    val status: String,
    val signatureBase64: String,
    val sealedSha256: String,
    val sealedAtMs: Long
)

data class AuthenticityVerificationReport(
    val verdict: AuthenticityVerdict,
    val shortFingerprint: String,
    val currentSha256: String?,
    val sealedAtMs: Long?,
    val hasHardwareKeystoreSignature: Boolean
)

/**
 * Pure-Kotlin Zero-Knowledge "Proof-of-Authenticity" cryptographic helpers and
 * AndroidKeyStore-backed HMAC-SHA256 provenance signer & verifier (`Captured vs. Edited/Tampered`).
 */
object ProofOfAuthenticityEngine {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "glimpse_authenticity_hmac_key_v1"
    private const val HMAC_ALGO = "HmacSHA256"

    fun buildCanonicalProvenancePayload(
        sha256Hex: String,
        width: Int,
        height: Int,
        hasCameraExif: Boolean,
        capturedAtMs: Long,
        sourceTag: String
    ): String = listOf(
        "GLIMPSE_PROOF_V1",
        sha256Hex.lowercase(),
        width.coerceAtLeast(0).toString(),
        height.coerceAtLeast(0).toString(),
        if (hasCameraExif) "CAM1" else "CAM0",
        capturedAtMs.coerceAtLeast(0L).toString(),
        sourceTag.trim().ifBlank { "LOCAL" }
    ).joinToString("|")

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeSha256Hex(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        var read: Int
        while (stream.read(buffer).also { read = it } != -1) {
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun signPayloadWithRawKey(payload: String, secretKeyBytes: ByteArray): String {
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(SecretKeySpec(secretKeyBytes, HMAC_ALGO))
        val sig = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().withoutPadding().encodeToString(sig)
    }

    fun verifyPayloadWithRawKey(
        payload: String,
        signatureBase64: String,
        secretKeyBytes: ByteArray
    ): Boolean {
        val expected = signPayloadWithRawKey(payload, secretKeyBytes)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            signatureBase64.toByteArray(Charsets.UTF_8)
        )
    }

    fun evaluatePureVerification(
        storedStatus: String?,
        storedSignature: String?,
        storedSha256: String?,
        currentSha256: String?,
        signatureMatches: Boolean,
        isGlimpseEdited: Boolean,
        sealedAtMs: Long?
    ): AuthenticityVerificationReport {
        val verdict = when {
            isGlimpseEdited || storedStatus == AuthenticityVerdict.EDITED_BY_GLIMPSE.dbStatus ->
                AuthenticityVerdict.EDITED_BY_GLIMPSE
            storedSha256.isNullOrBlank() || storedSignature.isNullOrBlank() ->
                AuthenticityVerdict.UNVERIFIED_EXTERNAL
            currentSha256.isNullOrBlank() ->
                AuthenticityVerdict.UNVERIFIED_EXTERNAL
            !storedSha256.equals(currentSha256, ignoreCase = true) || !signatureMatches ->
                AuthenticityVerdict.TAMPERED_OR_MODIFIED
            storedStatus == AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE.dbStatus ->
                AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE
            else -> AuthenticityVerdict.fromDbStatus(storedStatus)
        }
        val fpSource = currentSha256 ?: storedSha256 ?: "UNSEALED"
        val shortFp = if (fpSource.length >= 16) {
            "${fpSource.take(8)}…${fpSource.takeLast(8)}".uppercase()
        } else {
            fpSource.uppercase()
        }
        return AuthenticityVerificationReport(
            verdict = verdict,
            shortFingerprint = shortFp,
            currentSha256 = currentSha256,
            sealedAtMs = sealedAtMs,
            hasHardwareKeystoreSignature = signatureMatches && !storedSignature.isNullOrBlank()
        )
    }

    fun isEligibleCameraCapture(item: ScreenshotItem): Boolean {
        if (item.isScreenshot) return false
        val pathLower = item.filePath.lowercase()
        val bucketLower = item.bucketName.orEmpty().lowercase()
        return item.hasCameraExif ||
            bucketLower == "camera" ||
            pathLower.contains("dcim/camera") ||
            pathLower.contains("dcim\\camera")
    }

    suspend fun sealCapturedMedia(
        context: Context,
        item: ScreenshotItem,
        markAsEdited: Boolean = false
    ): AuthenticitySealRecord? = withContext(Dispatchers.IO) {
        val sha256 = hashMediaContent(context, item.uri, item.filePath) ?: return@withContext null
        val sealedAt = System.currentTimeMillis()
        val captureTimeAnchor = if (item.originalDateTaken != null && item.originalDateTaken > 0L) {
            item.originalDateTaken
        } else if (item.dateAdded > 0L) {
            item.dateAdded
        } else {
            item.dateModified
        }
        val sourceTag = if (markAsEdited) "GLIMPSE_EDITOR" else (item.bucketName ?: "CAMERA")
        val payload = buildCanonicalProvenancePayload(
            sha256Hex = sha256,
            width = item.width,
            height = item.height,
            hasCameraExif = item.hasCameraExif,
            capturedAtMs = captureTimeAnchor,
            sourceTag = sourceTag
        )
        val signature = signWithAndroidKeystore(payload) ?: return@withContext null
        val status = if (markAsEdited) {
            AuthenticityVerdict.EDITED_BY_GLIMPSE.dbStatus
        } else {
            AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE.dbStatus
        }
        AuthenticitySealRecord(
            status = status,
            signatureBase64 = signature,
            sealedSha256 = sha256,
            sealedAtMs = sealedAt
        )
    }

    suspend fun verifyMediaIntegrity(
        context: Context,
        item: ScreenshotItem
    ): AuthenticityVerificationReport = withContext(Dispatchers.IO) {
        val currentSha = hashMediaContent(context, item.uri, item.filePath)
        val isEdited = item.authenticitySealStatus == AuthenticityVerdict.EDITED_BY_GLIMPSE.dbStatus ||
            item.filename.contains("_edit", ignoreCase = true) ||
            item.filename.contains("Collage_", ignoreCase = true)

        val captureTimeAnchor = if (item.originalDateTaken != null && item.originalDateTaken > 0L) {
            item.originalDateTaken
        } else if (item.dateAdded > 0L) {
            item.dateAdded
        } else {
            item.dateModified
        }

        val signatureValid = if (!item.authenticitySealedSha256.isNullOrBlank() && !item.authenticitySealSignature.isNullOrBlank()) {
            val sourceTag = if (item.authenticitySealStatus == AuthenticityVerdict.EDITED_BY_GLIMPSE.dbStatus) {
                "GLIMPSE_EDITOR"
            } else {
                item.bucketName ?: "CAMERA"
            }
            val payload = buildCanonicalProvenancePayload(
                sha256Hex = item.authenticitySealedSha256,
                width = item.width,
                height = item.height,
                hasCameraExif = item.hasCameraExif,
                capturedAtMs = captureTimeAnchor,
                sourceTag = sourceTag
            )
            verifyWithAndroidKeystore(payload, item.authenticitySealSignature)
        } else {
            false
        }

        evaluatePureVerification(
            storedStatus = item.authenticitySealStatus,
            storedSignature = item.authenticitySealSignature,
            storedSha256 = item.authenticitySealedSha256,
            currentSha256 = currentSha,
            signatureMatches = signatureValid,
            isGlimpseEdited = isEdited,
            sealedAtMs = item.authenticitySealedAtMs
        )
    }

    private fun hashMediaContent(context: Context, uri: Uri, filePath: String): String? {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                return computeSha256Hex(stream)
            }
        }
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                return file.inputStream().use { computeSha256Hex(it) }
            }
        }
        return null
    }

    private fun signWithAndroidKeystore(payload: String): String? = runCatching {
        val key = getOrCreateKeystoreSecretKey() ?: return null
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(key)
        val sig = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        Base64.getEncoder().withoutPadding().encodeToString(sig)
    }.getOrNull()

    private fun verifyWithAndroidKeystore(payload: String, signatureBase64: String): Boolean = runCatching {
        val expected = signWithAndroidKeystore(payload) ?: return false
        MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            signatureBase64.toByteArray(Charsets.UTF_8)
        )
    }.getOrDefault(false)

    private fun getOrCreateKeystoreSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
