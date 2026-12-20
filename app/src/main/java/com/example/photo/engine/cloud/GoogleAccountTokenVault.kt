package com.example.photo.engine.cloud

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultBackingStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

/**
 * Hardware-backed AndroidKeyStore (`AES-256-GCM`) encrypted vault storing per-account
 * OAuth access tokens (`subId`-keyed) and user-supplied BYOK Google Cloud OAuth Client ID / API Key.
 */
class GoogleAccountTokenVault(
    private val store: VaultBackingStore
) {
    constructor(context: Context) : this(
        AndroidKeyStoreVaultStore(context.applicationContext)
    )

    fun saveAccessToken(
        subId: String,
        accessToken: String,
        expiresInSec: Long = 3300L
    ) {
        val now = System.currentTimeMillis()
        val expiryMs = now + expiresInSec.coerceAtLeast(300L) * 1000L
        store.putString(keyToken(subId), accessToken)
        store.putString(keyExpiry(subId), expiryMs.toString())
    }

    fun getAccessToken(subId: String): String? =
        store.getString(keyToken(subId))?.takeIf { it.isNotBlank() }

    fun getFreshAccessToken(subId: String, nowMs: Long = System.currentTimeMillis()): String? {
        val token = getAccessToken(subId) ?: return null
        val expiry = store.getString(keyExpiry(subId))?.toLongOrNull() ?: 0L
        return if (expiry > nowMs + TOKEN_REFRESH_MARGIN_MS) token else null
    }

    fun invalidateAccessToken(subId: String) {
        store.putString(keyExpiry(subId), "0")
    }

    fun clearAccountTokens(subId: String) {
        store.remove(keyToken(subId))
        store.remove(keyExpiry(subId))
        if (getActiveAccountSubId() == subId) {
            setActiveAccountSubId(null)
        }
    }

    fun setActiveAccountSubId(subId: String?) {
        if (subId.isNullOrBlank()) store.remove(KEY_ACTIVE_SUB_ID)
        else store.putString(KEY_ACTIVE_SUB_ID, subId)
    }

    fun getActiveAccountSubId(): String? =
        store.getString(KEY_ACTIVE_SUB_ID)?.takeIf { it.isNotBlank() }

    fun saveCustomOAuthClientId(oauthClientId: String) {
        val cleanClient = oauthClientId.trim()
        if (cleanClient.isNotEmpty()) {
            store.putString(KEY_CUSTOM_CLIENT_ID, cleanClient)
        } else {
            store.remove(KEY_CUSTOM_CLIENT_ID)
        }
        store.remove(LEGACY_KEY_CUSTOM_API_KEY)
    }

    fun clearCustomCredentials() {
        store.remove(KEY_CUSTOM_CLIENT_ID)
        store.remove(LEGACY_KEY_CUSTOM_API_KEY)
    }

    fun getCustomOAuthClientId(): String? =
        store.getString(KEY_CUSTOM_CLIENT_ID)?.takeIf { it.isNotBlank() }

    fun hasValidCustomClientId(): Boolean = isValidOAuthClientId(getCustomOAuthClientId())

    fun isDriveSyncEnabled(): Boolean =
        store.getString(KEY_DRIVE_SYNC_ENABLED)?.toBooleanStrictOrNull() ?: true

    fun setDriveSyncEnabled(enabled: Boolean) {
        store.putString(KEY_DRIVE_SYNC_ENABLED, enabled.toString())
    }

    fun isDriveAutoBackupEnabled(): Boolean =
        store.getString(KEY_DRIVE_AUTO_BACKUP_ENABLED)?.toBooleanStrictOrNull() ?: false

    fun setDriveAutoBackupEnabled(enabled: Boolean) {
        store.putString(KEY_DRIVE_AUTO_BACKUP_ENABLED, enabled.toString())
    }

    fun getActiveCloudProvider(): String =
        store.getString(KEY_ACTIVE_CLOUD_PROVIDER) ?: "GOOGLE_PHOTOS"

    fun setActiveCloudProvider(providerName: String) {
        store.putString(KEY_ACTIVE_CLOUD_PROVIDER, providerName)
    }

    fun getActiveB2BucketId(): String? =
        store.getString(KEY_ACTIVE_B2_BUCKET_ID)?.takeIf { it.isNotBlank() }

    fun setActiveB2BucketId(bucketId: String?) {
        store.putString(KEY_ACTIVE_B2_BUCKET_ID, bucketId)
    }

    fun saveB2ApplicationKey(bucketId: String, applicationKey: String) {
        store.putString(keyB2Secret(bucketId), applicationKey.trim())
    }

    fun getB2ApplicationKey(bucketId: String): String? =
        store.getString(keyB2Secret(bucketId))?.takeIf { it.isNotBlank() }

    fun clearB2ApplicationKey(bucketId: String) {
        store.putString(keyB2Secret(bucketId), null)
    }

    fun saveB2Passphrase(bucketId: String, passphrase: String) {
        store.putString(keyB2Passphrase(bucketId), passphrase)
    }

    fun getB2Passphrase(bucketId: String): String? =
        store.getString(keyB2Passphrase(bucketId))?.takeIf { it.isNotBlank() }

    companion object {
        private const val TOKEN_REFRESH_MARGIN_MS = 120_000L
        private const val KEY_ACTIVE_SUB_ID = "active_google_sub_id"
        private const val KEY_CUSTOM_CLIENT_ID = "byok_oauth_client_id"
        private const val LEGACY_KEY_CUSTOM_API_KEY = "byok_cloud_api_key"
        private const val KEY_DRIVE_SYNC_ENABLED = "cloud_drive_readonly_enabled"
        private const val KEY_DRIVE_AUTO_BACKUP_ENABLED = "cloud_drive_auto_backup_enabled"
        private const val KEY_ACTIVE_CLOUD_PROVIDER = "active_cloud_provider"
        private const val KEY_ACTIVE_B2_BUCKET_ID = "active_b2_bucket_id"

        private fun keyToken(subId: String) = "oauth_access_token_$subId"
        private fun keyExpiry(subId: String) = "oauth_token_expiry_$subId"
        private fun keyB2Secret(bucketId: String) = "b2_app_key_$bucketId"
        private fun keyB2Passphrase(bucketId: String) = "b2_vault_pass_$bucketId"

        fun isValidOAuthClientId(raw: String?): Boolean {
            val clean = raw?.trim().orEmpty()
            val suffix = ".apps.googleusercontent.com"
            if (!clean.endsWith(suffix, ignoreCase = true) || clean.any { it.isWhitespace() }) {
                return false
            }
            val prefix = clean.dropLast(suffix.length)
            return prefix.length >= 6
        }

        fun readAppSha1Fingerprint(context: Context): String {
            return try {
                val pm = context.packageManager
                val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    val signingInfo = info.signingInfo
                    if (signingInfo == null) emptyArray()
                    else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                    else signingInfo.signingCertificateHistory
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
                }
                val certBytes = signatures.firstOrNull()?.toByteArray() ?: return "Unavailable"
                val digest = MessageDigest.getInstance("SHA1").digest(certBytes)
                digest.joinToString(":") { b -> "%02X".format(b) }
            } catch (_: Throwable) {
                "Unavailable"
            }
        }
    }
}

private class AndroidKeyStoreVaultStore(context: Context) : VaultBackingStore {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateAesKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            keyGen.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            keyGen.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    override fun getString(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        if (!raw.startsWith(ENC_PREFIX)) return raw
        return try {
            val payload = raw.removePrefix(ENC_PREFIX)
            val sep = payload.indexOf(':')
            if (sep <= 0) return null
            val iv = Base64.decode(payload.substring(0, sep), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.substring(sep + 1), Base64.NO_WRAP)
            val keyObj = getOrCreateAesKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyObj, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    override fun putString(key: String, value: String?) {
        if (value == null) {
            remove(key)
            return
        }
        val keyObj = getOrCreateAesKey()
        val stored = if (keyObj != null) {
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, keyObj)
                val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
                val encB64 = Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
                "$ENC_PREFIX$ivB64:$encB64"
            } catch (_: Throwable) {
                value
            }
        } else {
            value
        }
        prefs.edit().putString(key, stored).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    companion object {
        private const val PREFS_NAME = "glimpse_encrypted_cloud_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "glimpse_google_oauth_vault_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_PREFIX = "enc_v1:"
    }
}
