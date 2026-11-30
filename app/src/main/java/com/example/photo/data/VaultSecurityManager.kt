package com.example.photo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

enum class VaultLockTarget {
    FOLDERS,
    PHOTOS
}

/**
 * Secure password manager for the Hidden Vault (Hidden Folders & Hidden Photos).
 * Supports both unified password mode and separate passwords mode.
 * Passwords are never stored in plaintext — SHA-256 + 128-bit cryptographically secure salt.
 */
class VaultSecurityManager(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    companion object {
        private const val PREFS_NAME = "vault_security_preferences"

        private const val KEY_USE_SAME_PASSWORD = "vault_use_same_password"
        private const val KEY_UNIFIED_SALT = "vault_unified_salt"
        private const val KEY_UNIFIED_HASH = "vault_unified_hash"
        private const val KEY_FOLDERS_SALT = "vault_folders_salt"
        private const val KEY_FOLDERS_HASH = "vault_folders_hash"
        private const val KEY_PHOTOS_SALT = "vault_photos_salt"
        private const val KEY_PHOTOS_HASH = "vault_photos_hash"

        @Volatile
        private var instance: VaultSecurityManager? = null

        fun getInstance(context: Context): VaultSecurityManager =
            instance ?: synchronized(this) {
                instance ?: VaultSecurityManager(context.applicationContext).also { instance = it }
            }
    }

    private val _useSamePassword = MutableStateFlow(prefs.getBoolean(KEY_USE_SAME_PASSWORD, true))
    val useSamePassword: StateFlow<Boolean> = _useSamePassword.asStateFlow()

    private val _hasUnifiedPassword = MutableStateFlow(isHashPresent(KEY_UNIFIED_HASH))
    val hasUnifiedPassword: StateFlow<Boolean> = _hasUnifiedPassword.asStateFlow()

    private val _hasFoldersPassword = MutableStateFlow(isHashPresent(KEY_FOLDERS_HASH))
    val hasFoldersPassword: StateFlow<Boolean> = _hasFoldersPassword.asStateFlow()

    private val _hasPhotosPassword = MutableStateFlow(isHashPresent(KEY_PHOTOS_HASH))
    val hasPhotosPassword: StateFlow<Boolean> = _hasPhotosPassword.asStateFlow()

    private val _statusSummary = MutableStateFlow(computeStatusSummary())
    val statusSummary: StateFlow<String> = _statusSummary.asStateFlow()

    // In-memory session unlock state (cleared on lockAll / app background)
    @Volatile
    private var isFoldersUnlockedInSession: Boolean = false

    @Volatile
    private var isPhotosUnlockedInSession: Boolean = false

    private fun isHashPresent(key: String): Boolean {
        return !prefs.getString(key, null).isNullOrBlank()
    }

    private fun computeStatusSummary(): String {
        val same = _useSamePassword.value
        val unifiedSet = _hasUnifiedPassword.value
        val foldersSet = _hasFoldersPassword.value
        val photosSet = _hasPhotosPassword.value

        return if (same) {
            if (unifiedSet) "Unified password active" else "Off"
        } else {
            when {
                foldersSet && photosSet -> "Separate passwords active"
                foldersSet -> "Folders password active"
                photosSet -> "Photos password active"
                else -> "Off"
            }
        }
    }

    private fun updateStatusFlows() {
        _hasUnifiedPassword.value = isHashPresent(KEY_UNIFIED_HASH)
        _hasFoldersPassword.value = isHashPresent(KEY_FOLDERS_HASH)
        _hasPhotosPassword.value = isHashPresent(KEY_PHOTOS_HASH)
        _statusSummary.value = computeStatusSummary()
    }

    private fun generateSalt(): String {
        val random = SecureRandom()
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashWithSalt(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$password".toByteArray(Charsets.UTF_8)
        val hashBytes = digest.digest(input)
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun isTargetPasswordConfigured(target: VaultLockTarget): Boolean {
        return if (_useSamePassword.value) {
            _hasUnifiedPassword.value
        } else {
            when (target) {
                VaultLockTarget.FOLDERS -> _hasFoldersPassword.value
                VaultLockTarget.PHOTOS -> _hasPhotosPassword.value
            }
        }
    }

    fun isTargetLocked(target: VaultLockTarget): Boolean {
        if (!isTargetPasswordConfigured(target)) return false

        return if (_useSamePassword.value) {
            !(isFoldersUnlockedInSession || isPhotosUnlockedInSession)
        } else {
            when (target) {
                VaultLockTarget.FOLDERS -> !isFoldersUnlockedInSession
                VaultLockTarget.PHOTOS -> !isPhotosUnlockedInSession
            }
        }
    }

    fun verifyTargetPassword(target: VaultLockTarget, attempt: String): Boolean {
        if (attempt.isBlank()) return false
        return if (_useSamePassword.value) {
            verifyPasswordInternal(attempt, KEY_UNIFIED_SALT, KEY_UNIFIED_HASH)
        } else {
            when (target) {
                VaultLockTarget.FOLDERS -> verifyPasswordInternal(attempt, KEY_FOLDERS_SALT, KEY_FOLDERS_HASH)
                VaultLockTarget.PHOTOS -> verifyPasswordInternal(attempt, KEY_PHOTOS_SALT, KEY_PHOTOS_HASH)
            }
        }
    }

    private fun verifyPasswordInternal(attempt: String, saltKey: String, hashKey: String): Boolean {
        val salt = prefs.getString(saltKey, null) ?: return false
        val storedHash = prefs.getString(hashKey, null) ?: return false
        val attemptHash = hashWithSalt(attempt, salt)
        return attemptHash.equals(storedHash, ignoreCase = false)
    }

    fun unlockTarget(target: VaultLockTarget, attempt: String): Boolean {
        val valid = verifyTargetPassword(target, attempt)
        if (valid) {
            if (_useSamePassword.value) {
                isFoldersUnlockedInSession = true
                isPhotosUnlockedInSession = true
            } else {
                when (target) {
                    VaultLockTarget.FOLDERS -> isFoldersUnlockedInSession = true
                    VaultLockTarget.PHOTOS -> isPhotosUnlockedInSession = true
                }
            }
        }
        return valid
    }

    fun lockAll() {
        isFoldersUnlockedInSession = false
        isPhotosUnlockedInSession = false
    }

    fun lockTarget(target: VaultLockTarget) {
        when (target) {
            VaultLockTarget.FOLDERS -> isFoldersUnlockedInSession = false
            VaultLockTarget.PHOTOS -> isPhotosUnlockedInSession = false
        }
    }

    fun setUseSamePassword(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_SAME_PASSWORD, enabled).apply()
        _useSamePassword.value = enabled
        updateStatusFlows()
    }

    fun setUnifiedPassword(password: String) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_UNIFIED_SALT, salt)
            .putString(KEY_UNIFIED_HASH, hash)
            .apply()
        updateStatusFlows()
    }

    fun setFoldersPassword(password: String) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_FOLDERS_SALT, salt)
            .putString(KEY_FOLDERS_HASH, hash)
            .apply()
        updateStatusFlows()
    }

    fun setPhotosPassword(password: String) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_PHOTOS_SALT, salt)
            .putString(KEY_PHOTOS_HASH, hash)
            .apply()
        updateStatusFlows()
    }

    fun removeUnifiedPassword(currentPasswordAttempt: String): Boolean {
        if (!verifyPasswordInternal(currentPasswordAttempt, KEY_UNIFIED_SALT, KEY_UNIFIED_HASH)) {
            return false
        }
        prefs.edit()
            .remove(KEY_UNIFIED_SALT)
            .remove(KEY_UNIFIED_HASH)
            .apply()
        isFoldersUnlockedInSession = false
        isPhotosUnlockedInSession = false
        updateStatusFlows()
        return true
    }

    fun removeFoldersPassword(currentPasswordAttempt: String): Boolean {
        if (!verifyPasswordInternal(currentPasswordAttempt, KEY_FOLDERS_SALT, KEY_FOLDERS_HASH)) {
            return false
        }
        prefs.edit()
            .remove(KEY_FOLDERS_SALT)
            .remove(KEY_FOLDERS_HASH)
            .apply()
        isFoldersUnlockedInSession = false
        updateStatusFlows()
        return true
    }

    fun removePhotosPassword(currentPasswordAttempt: String): Boolean {
        if (!verifyPasswordInternal(currentPasswordAttempt, KEY_PHOTOS_SALT, KEY_PHOTOS_HASH)) {
            return false
        }
        prefs.edit()
            .remove(KEY_PHOTOS_SALT)
            .remove(KEY_PHOTOS_HASH)
            .apply()
        isPhotosUnlockedInSession = false
        updateStatusFlows()
        return true
    }
}
