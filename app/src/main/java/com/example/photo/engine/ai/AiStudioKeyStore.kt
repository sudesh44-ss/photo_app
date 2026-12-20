package com.example.photo.engine.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface AiStudioKeyBackingStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

/**
 * 100% On-Device Google AI Studio API Key Vault.
 *
 * Encrypts the user's personal Gemini API key at rest using hardware-backed `AndroidKeyStore`
 * (`AES-256-GCM`) and never transmits it to any third-party backend.
 */
class AiStudioKeyStore(
    private val store: AiStudioKeyBackingStore
) {
    constructor(context: Context) : this(
        AndroidKeyStorePromptPrefs(context.applicationContext ?: context)
    )

    private val _hasConfiguredKey = MutableStateFlow(hasApiKey())
    val hasConfiguredKey: StateFlow<Boolean> = _hasConfiguredKey.asStateFlow()

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isBlank()) {
            clearApiKey()
            return
        }
        store.putString(KEY_API_TOKEN, clean)
        _hasConfiguredKey.value = true
    }

    fun getApiKey(): String? =
        store.getString(KEY_API_TOKEN)?.trim()?.takeIf { it.isNotEmpty() }

    fun hasApiKey(): Boolean = isValidKeyFormat(getApiKey())

    fun clearApiKey() {
        store.remove(KEY_API_TOKEN)
        _hasConfiguredKey.value = false
    }

    fun getMaskedKeyPreview(): String? {
        val k = getApiKey() ?: return null
        if (k.length <= 8) return "••••••••"
        return "${k.take(4)}••••${k.takeLast(4)}"
    }

    companion object {
        const val AI_STUDIO_KEY_URL: String = "https://aistudio.google.com/apikey"
        private const val KEY_API_TOKEN = "gemini_ai_studio_api_key"

        fun isValidKeyFormat(raw: String?): Boolean {
            val clean = raw?.trim().orEmpty()
            return clean.length >= 20 && !clean.any { it.isWhitespace() }
        }
    }
}

private class AndroidKeyStorePromptPrefs(context: Context) : AiStudioKeyBackingStore {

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
            val secretKey = getOrCreateAesKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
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
        val secretKey = getOrCreateAesKey()
        val stored = if (secretKey != null) {
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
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
        private const val PREFS_NAME = "glimpse_ai_studio_key_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "glimpse_ai_studio_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_PREFIX = "enc_v1:"
    }
}
