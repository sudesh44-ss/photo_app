package com.example.photo.engine.security

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Feature 8 (Part B - Batch 3): Decoy / Fake Vault Passcode Manager.
 *
 * Manages an isolated alternate vault passcode whose unlock enters a clean empty
 * Decoy Vault (`isDecoyModeActive == true` -> 0 hidden items / folders / videos),
 * enforcing at creation/update time that `decoyPasscode != primaryPasscode`.
 */
class DecoyVaultManager(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_DECOY_SALT = "vault_decoy_salt"
        private const val KEY_DECOY_HASH = "vault_decoy_hash"
    }

    private val _hasDecoyPassword = MutableStateFlow(isDecoyConfigured())
    val hasDecoyPassword: StateFlow<Boolean> = _hasDecoyPassword.asStateFlow()

    private val _isDecoyModeActive = MutableStateFlow(false)
    val isDecoyModeActive: StateFlow<Boolean> = _isDecoyModeActive.asStateFlow()

    fun isDecoyConfigured(): Boolean = !prefs.getString(KEY_DECOY_HASH, null).isNullOrBlank()

    /**
     * Configures the Decoy Vault PIN only if [decoyPasscode] does NOT match any configured
     * primary vault password (`primaryMatcher(decoyPasscode) == false`).
     */
    fun setDecoyPassword(
        decoyPasscode: String,
        matchesAnyPrimaryPassword: (String) -> Boolean
    ): Boolean {
        if (decoyPasscode.length < 4) return false
        if (matchesAnyPrimaryPassword(decoyPasscode)) return false
        val salt = generateSalt()
        val hash = hashWithSalt(decoyPasscode, salt)
        prefs.edit()
            .putString(KEY_DECOY_SALT, salt)
            .putString(KEY_DECOY_HASH, hash)
            .apply()
        _hasDecoyPassword.value = true
        return true
    }

    fun verifyDecoyPassword(attempt: String): Boolean {
        if (attempt.isBlank()) return false
        val salt = prefs.getString(KEY_DECOY_SALT, null) ?: return false
        val expected = prefs.getString(KEY_DECOY_HASH, null) ?: return false
        return hashWithSalt(attempt, salt) == expected
    }

    fun activateDecoySession() {
        _isDecoyModeActive.value = true
    }

    fun deactivateDecoySession() {
        _isDecoyModeActive.value = false
    }

    fun removeDecoyPassword(currentAttempt: String): Boolean {
        if (!verifyDecoyPassword(currentAttempt)) return false
        prefs.edit()
            .remove(KEY_DECOY_SALT)
            .remove(KEY_DECOY_HASH)
            .apply()
        _hasDecoyPassword.value = false
        _isDecoyModeActive.value = false
        return true
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashWithSalt(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest("$salt:$password".toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
