package com.example.photo.engine.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * All 6 supported Vault & App Lock authentication methods.
 */
enum class VaultAuthMode(val displayName: String, val subtitle: String) {
    NONE("None (Off)", "Hidden content accessible without lock"),
    SCREEN_LOCK("System Screen Lock", "Phone PIN, Pattern, or Password (Device Credential)"),
    PATTERN("Pattern Lock", "Draw custom 3×3 dot pattern (4+ dots)"),
    PIN("Number PIN", "Fast 4 or 6 digit numeric keypad"),
    PASSWORD("Password", "Alphabets, numbers & special characters (@#\$! etc.)"),
    BIOMETRIC("Biometric (Fingerprint)", "One-touch Fingerprint unlock via BiometricPrompt"),
    FACE_SCAN("Face Scan", "Face Unlock via BiometricPrompt with credential fallback");

    val requiresCustomCredential: Boolean
        get() = this == PATTERN || this == PIN || this == PASSWORD
}

/**
 * Pure validation & strength utilities for Pattern, Number PIN, and Strong Password.
 */
object VaultCredentialValidation {
    const val MIN_PATTERN_DOTS = 4
    const val PATTERN_PREFIX = "PATTERN:"

    fun encodePattern(nodes: List<Int>): String =
        nodes.distinct().filter { it in 0..8 }.joinToString("-")

    fun validatePattern(nodes: List<Int>): String? {
        val clean = nodes.distinct().filter { it in 0..8 }
        return if (clean.size < MIN_PATTERN_DOTS) {
            "Connect at least $MIN_PATTERN_DOTS dots"
        } else null
    }

    fun validatePin(pin: String, expectedLength: Int? = null): String? {
        if (pin.isEmpty() || !pin.all { it in '0'..'9' }) {
            return "PIN must contain only digits (0–9)"
        }
        if (expectedLength != null) {
            if (pin.length != expectedLength) {
                return "Enter a $expectedLength-digit PIN"
            }
        } else if (pin.length != 4 && pin.length != 6) {
            return "PIN must be 4 or 6 digits"
        }
        return null
    }

    fun validateStrongPassword(password: String): String? {
        if (password.length < 4) {
            return "Password must be at least 4 characters"
        }
        if (password.any { it.isISOControl() }) {
            return "Control characters are not allowed"
        }
        return null
    }

    fun passwordStrength(password: String): Pair<String, Float> {
        if (password.isEmpty()) return "Empty" to 0f
        var score = 0
        if (password.length >= 4) score += 1
        if (password.length >= 8) score += 1
        if (password.any { it.isLowerCase() } && password.any { it.isUpperCase() }) score += 1
        if (password.any { it.isDigit() }) score += 1
        if (password.any { !it.isLetterOrDigit() && !it.isWhitespace() }) score += 1
        return when {
            score <= 1 -> "Weak" to 0.25f
            score == 2 -> "Fair" to 0.50f
            score in 3..4 -> "Strong" to 0.78f
            else -> "Very Strong" to 1.0f
        }
    }

    fun derivePbkdf2HashHex(
        secret: String,
        saltHex: String,
        iterations: Int = PBKDF2_ITERATIONS
    ): String {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(secret.toCharArray(), saltHex.toByteArray(Charsets.UTF_8), iterations, 256)
        return try {
            factory.generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
        } finally {
            spec.clearPassword()
        }
    }

    fun verifySaltedCredential(
        attempt: String,
        saltHex: String,
        storedHashSpec: String
    ): Boolean {
        if (attempt.isEmpty() || saltHex.isBlank() || storedHashSpec.isBlank()) return false
        return if (storedHashSpec.startsWith(PBKDF2_PREFIX)) {
            val expectedHex = storedHashSpec.removePrefix(PBKDF2_PREFIX)
            val actualHex = derivePbkdf2HashHex(attempt, saltHex)
            MessageDigest.isEqual(
                actualHex.toByteArray(Charsets.UTF_8),
                expectedHex.toByteArray(Charsets.UTF_8)
            )
        } else {
            // Backward compatibility with legacy SHA-256 salted hashes from pre-v8.58.0 upgrades
            val digest = MessageDigest.getInstance("SHA-256")
            val input = "$saltHex:$attempt".toByteArray(Charsets.UTF_8)
            val actualHex = digest.digest(input).joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                actualHex.toByteArray(Charsets.UTF_8),
                storedHashSpec.toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun createPbkdf2StoredSpec(secret: String, saltHex: String): String =
        "$PBKDF2_PREFIX${derivePbkdf2HashHex(secret, saltHex)}"

    fun generateSaltHex(): String {
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private const val PBKDF2_ITERATIONS = 12_000
    private const val PBKDF2_PREFIX = "pbkdf2_sha256$"
}

/**
 * Coordinates the Multi-Mode Vault & App Lock settings (`Screen Lock`, `3x3 Pattern`,
 * `4/6-digit PIN`, `Alphanumeric+Special Password`, `Biometric Fingerprint`, and `Face Scan`),
 * backed by PBKDF2-HMAC-SHA256 + AndroidKeyStore integrity sealing.
 */
class VaultLockManager private constructor(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _primaryAuthMode = MutableStateFlow(loadPrimaryAuthMode())
    val primaryAuthMode: StateFlow<VaultAuthMode> = _primaryAuthMode.asStateFlow()

    private val _pinLengthPreference = MutableStateFlow(
        prefs.getInt(KEY_PIN_LENGTH, 4).let { if (it == 6) 6 else 4 }
    )
    val pinLengthPreference: StateFlow<Int> = _pinLengthPreference.asStateFlow()

    private val _fingerprintEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_FINGERPRINT_ENABLED, false)
    )
    val fingerprintEnabled: StateFlow<Boolean> = _fingerprintEnabled.asStateFlow()

    private val _faceScanEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_FACE_SCAN_ENABLED, false)
    )
    val faceScanEnabled: StateFlow<Boolean> = _faceScanEnabled.asStateFlow()

    private fun loadPrimaryAuthMode(): VaultAuthMode {
        val raw = prefs.getString(KEY_PRIMARY_AUTH_MODE, null) ?: return VaultAuthMode.NONE
        return runCatching { VaultAuthMode.valueOf(raw) }.getOrDefault(VaultAuthMode.NONE)
    }

    fun setPrimaryAuthMode(mode: VaultAuthMode) {
        prefs.edit().putString(KEY_PRIMARY_AUTH_MODE, mode.name).apply()
        _primaryAuthMode.value = mode
        sealStateMarker(mode.name)
    }

    fun setPinLengthPreference(length: Int) {
        val safeLen = if (length == 6) 6 else 4
        prefs.edit().putInt(KEY_PIN_LENGTH, safeLen).apply()
        _pinLengthPreference.value = safeLen
    }

    fun setFingerprintEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FINGERPRINT_ENABLED, enabled).apply()
        _fingerprintEnabled.value = enabled
        if (enabled && _primaryAuthMode.value == VaultAuthMode.NONE) {
            setPrimaryAuthMode(VaultAuthMode.BIOMETRIC)
        } else if (!enabled && _primaryAuthMode.value == VaultAuthMode.BIOMETRIC) {
            setPrimaryAuthMode(if (_faceScanEnabled.value) VaultAuthMode.FACE_SCAN else VaultAuthMode.NONE)
        }
    }

    fun setFaceScanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FACE_SCAN_ENABLED, enabled).apply()
        _faceScanEnabled.value = enabled
        if (enabled && _primaryAuthMode.value == VaultAuthMode.NONE) {
            setPrimaryAuthMode(VaultAuthMode.FACE_SCAN)
        } else if (!enabled && _primaryAuthMode.value == VaultAuthMode.FACE_SCAN) {
            setPrimaryAuthMode(if (_fingerprintEnabled.value) VaultAuthMode.BIOMETRIC else VaultAuthMode.NONE)
        }
    }

    fun clearBiometricAddOns() {
        prefs.edit()
            .putBoolean(KEY_FINGERPRINT_ENABLED, false)
            .putBoolean(KEY_FACE_SCAN_ENABLED, false)
            .apply()
        _fingerprintEnabled.value = false
        _faceScanEnabled.value = false
    }

    /**
     * Seals the active lock-mode marker with AndroidKeyStore AES-GCM (best-effort in JVM unit tests).
     */
    private fun sealStateMarker(modeName: String) {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val secretKey = (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: run {
                val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                gen.init(
                    KeyGenParameterSpec.Builder(
                        KEYSTORE_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                gen.generateKey()
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val enc = cipher.doFinal(modeName.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + enc.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(enc, 0, combined, 1 + iv.size, enc.size)
            prefs.edit()
                .putString(KEY_KEYSTORE_MARKER, Base64.encodeToString(combined, Base64.NO_WRAP))
                .apply()
        }
    }

    fun readSealedStateMarker(): String? = runCatching {
        val b64 = prefs.getString(KEY_KEYSTORE_MARKER, null) ?: return null
        val raw = Base64.decode(b64, Base64.NO_WRAP)
        val ivLen = raw[0].toInt() and 0xFF
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val ciphertext = raw.copyOfRange(1 + ivLen, raw.size)
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val secretKey = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "vault_security_preferences"
        private const val KEY_PRIMARY_AUTH_MODE = "vault_primary_auth_mode"
        private const val KEY_PIN_LENGTH = "vault_pin_length"
        private const val KEY_FINGERPRINT_ENABLED = "vault_fingerprint_enabled"
        private const val KEY_FACE_SCAN_ENABLED = "vault_face_scan_enabled"
        private const val KEY_KEYSTORE_MARKER = "vault_keystore_sealed_mode"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "glimpse_vault_lock_aes_key"

        @Volatile
        private var instance: VaultLockManager? = null

        fun getInstance(context: Context): VaultLockManager =
            instance ?: synchronized(this) {
                instance ?: VaultLockManager(context.applicationContext).also { instance = it }
            }

        fun forTesting(prefs: SharedPreferences): VaultLockManager = VaultLockManager(prefs)
    }
}
