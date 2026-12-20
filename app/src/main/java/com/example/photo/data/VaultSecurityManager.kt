package com.example.photo.data

import android.content.Context
import android.content.SharedPreferences
import com.example.photo.engine.security.DecoyVaultManager
import com.example.photo.engine.security.VaultAuthMode
import com.example.photo.engine.security.VaultCredentialValidation
import com.example.photo.engine.security.VaultLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    val lockManager: VaultLockManager = VaultLockManager.forTesting(prefs)

    val primaryAuthMode: StateFlow<VaultAuthMode> = lockManager.primaryAuthMode
    val pinLengthPreference: StateFlow<Int> = lockManager.pinLengthPreference
    val fingerprintUnlockEnabled: StateFlow<Boolean> = lockManager.fingerprintEnabled
    val faceScanUnlockEnabled: StateFlow<Boolean> = lockManager.faceScanEnabled

    private val _useSamePassword = MutableStateFlow(prefs.getBoolean(KEY_USE_SAME_PASSWORD, true))
    val useSamePassword: StateFlow<Boolean> = _useSamePassword.asStateFlow()

    private val _hasUnifiedPassword = MutableStateFlow(isHashPresent(KEY_UNIFIED_HASH))
    val hasUnifiedPassword: StateFlow<Boolean> = _hasUnifiedPassword.asStateFlow()

    private val _hasFoldersPassword = MutableStateFlow(isHashPresent(KEY_FOLDERS_HASH))
    val hasFoldersPassword: StateFlow<Boolean> = _hasFoldersPassword.asStateFlow()

    private val _hasPhotosPassword = MutableStateFlow(isHashPresent(KEY_PHOTOS_HASH))
    val hasPhotosPassword: StateFlow<Boolean> = _hasPhotosPassword.asStateFlow()

    private val _statusSummary = MutableStateFlow("Off")
    val statusSummary: StateFlow<String> = _statusSummary.asStateFlow()

    val decoyVaultManager: DecoyVaultManager = DecoyVaultManager(prefs)
    val hasDecoyPassword: StateFlow<Boolean> = decoyVaultManager.hasDecoyPassword
    val isDecoyModeActive: StateFlow<Boolean> = decoyVaultManager.isDecoyModeActive

    // In-memory session unlock state (cleared on lockAll / app background)
    @Volatile
    private var isFoldersUnlockedInSession: Boolean = false

    @Volatile
    private var isPhotosUnlockedInSession: Boolean = false

    init {
        migrateLegacyPrimaryAuthModeIfNeeded()
        _statusSummary.value = computeStatusSummary()
    }

    private fun migrateLegacyPrimaryAuthModeIfNeeded() {
        val hasAnyCustom = _hasUnifiedPassword.value || _hasFoldersPassword.value || _hasPhotosPassword.value
        if (lockManager.primaryAuthMode.value == VaultAuthMode.NONE && hasAnyCustom) {
            lockManager.setPrimaryAuthMode(VaultAuthMode.PASSWORD)
        }
    }

    private fun isHashPresent(key: String): Boolean {
        return !prefs.getString(key, null).isNullOrBlank()
    }

    private fun computeStatusSummary(): String {
        val mode = lockManager.primaryAuthMode.value
        val bioParts = buildList {
            if (lockManager.fingerprintEnabled.value && mode != VaultAuthMode.BIOMETRIC) add("Fingerprint")
            if (lockManager.faceScanEnabled.value && mode != VaultAuthMode.FACE_SCAN) add("Face Scan")
        }
        val baseLabel = when (mode) {
            VaultAuthMode.NONE -> {
                if (!_useSamePassword.value && (_hasFoldersPassword.value || _hasPhotosPassword.value)) {
                    "Separate locks active"
                } else if (_hasUnifiedPassword.value) {
                    "Passcode active"
                } else {
                    "Off"
                }
            }
            VaultAuthMode.PIN -> "${lockManager.pinLengthPreference.value}-Digit PIN"
            VaultAuthMode.PATTERN -> "Pattern Lock"
            VaultAuthMode.PASSWORD -> "Strong Password"
            VaultAuthMode.SCREEN_LOCK -> "System Screen Lock"
            VaultAuthMode.BIOMETRIC -> "Fingerprint"
            VaultAuthMode.FACE_SCAN -> "Face Scan"
        }
        return if (baseLabel == "Off") {
            if (bioParts.isEmpty()) "Off" else bioParts.joinToString(" + ")
        } else if (bioParts.isEmpty()) {
            baseLabel
        } else {
            "$baseLabel + ${bioParts.joinToString(" & ")}"
        }
    }

    private fun updateStatusFlows() {
        _hasUnifiedPassword.value = isHashPresent(KEY_UNIFIED_HASH)
        _hasFoldersPassword.value = isHashPresent(KEY_FOLDERS_HASH)
        _hasPhotosPassword.value = isHashPresent(KEY_PHOTOS_HASH)
        _statusSummary.value = computeStatusSummary()
    }

    private fun generateSalt(): String = VaultCredentialValidation.generateSaltHex()

    private fun hashWithSalt(password: String, salt: String): String =
        VaultCredentialValidation.createPbkdf2StoredSpec(password, salt)

    fun isTargetPasswordConfigured(target: VaultLockTarget): Boolean {
        val mode = lockManager.primaryAuthMode.value
        if (mode == VaultAuthMode.SCREEN_LOCK ||
            mode == VaultAuthMode.BIOMETRIC ||
            mode == VaultAuthMode.FACE_SCAN ||
            lockManager.fingerprintEnabled.value ||
            lockManager.faceScanEnabled.value
        ) {
            return true
        }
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

        return if (_useSamePassword.value ||
            lockManager.primaryAuthMode.value in setOf(
                VaultAuthMode.SCREEN_LOCK,
                VaultAuthMode.BIOMETRIC,
                VaultAuthMode.FACE_SCAN
            )
        ) {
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
        return VaultCredentialValidation.verifySaltedCredential(attempt, salt, storedHash)
    }

    fun unlockTargetWithVerifiedSystemAuth(target: VaultLockTarget) {
        decoyVaultManager.deactivateDecoySession()
        if (_useSamePassword.value ||
            lockManager.primaryAuthMode.value in setOf(
                VaultAuthMode.SCREEN_LOCK,
                VaultAuthMode.BIOMETRIC,
                VaultAuthMode.FACE_SCAN
            )
        ) {
            isFoldersUnlockedInSession = true
            isPhotosUnlockedInSession = true
        } else {
            when (target) {
                VaultLockTarget.FOLDERS -> isFoldersUnlockedInSession = true
                VaultLockTarget.PHOTOS -> isPhotosUnlockedInSession = true
            }
        }
    }

    fun unlockTarget(target: VaultLockTarget, attempt: String): Boolean {
        val validPrimary = verifyTargetPassword(target, attempt)
        if (validPrimary) {
            decoyVaultManager.deactivateDecoySession()
            if (_useSamePassword.value) {
                isFoldersUnlockedInSession = true
                isPhotosUnlockedInSession = true
            } else {
                when (target) {
                    VaultLockTarget.FOLDERS -> isFoldersUnlockedInSession = true
                    VaultLockTarget.PHOTOS -> isPhotosUnlockedInSession = true
                }
            }
            return true
        }
        if (decoyVaultManager.verifyDecoyPassword(attempt)) {
            decoyVaultManager.activateDecoySession()
            isFoldersUnlockedInSession = true
            isPhotosUnlockedInSession = true
            return true
        }
        return false
    }

    fun lockAll() {
        isFoldersUnlockedInSession = false
        isPhotosUnlockedInSession = false
        decoyVaultManager.deactivateDecoySession()
    }

    fun lockTarget(target: VaultLockTarget) {
        when (target) {
            VaultLockTarget.FOLDERS -> isFoldersUnlockedInSession = false
            VaultLockTarget.PHOTOS -> isPhotosUnlockedInSession = false
        }
        if (!isFoldersUnlockedInSession && !isPhotosUnlockedInSession) {
            decoyVaultManager.deactivateDecoySession()
        }
    }

    fun matchesAnyPrimaryPassword(candidate: String): Boolean {
        if (candidate.isBlank()) return false
        return verifyPasswordInternal(candidate, KEY_UNIFIED_SALT, KEY_UNIFIED_HASH) ||
            verifyPasswordInternal(candidate, KEY_FOLDERS_SALT, KEY_FOLDERS_HASH) ||
            verifyPasswordInternal(candidate, KEY_PHOTOS_SALT, KEY_PHOTOS_HASH)
    }

    fun setDecoyPassword(decoyPassword: String): Boolean =
        decoyVaultManager.setDecoyPassword(decoyPassword) { matchesAnyPrimaryPassword(it) }

    fun removeDecoyPassword(currentAttempt: String): Boolean =
        decoyVaultManager.removeDecoyPassword(currentAttempt)

    fun setUseSamePassword(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_SAME_PASSWORD, enabled).apply()
        _useSamePassword.value = enabled
        updateStatusFlows()
    }

    fun setUnifiedPassword(password: String, authMode: VaultAuthMode = VaultAuthMode.PASSWORD) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_UNIFIED_SALT, salt)
            .putString(KEY_UNIFIED_HASH, hash)
            .apply()
        if (authMode == VaultAuthMode.PIN) {
            lockManager.setPinLengthPreference(password.length)
        }
        lockManager.setPrimaryAuthMode(authMode)
        updateStatusFlows()
    }

    fun enableScreenLockMode() {
        lockManager.setPrimaryAuthMode(VaultAuthMode.SCREEN_LOCK)
        updateStatusFlows()
    }

    fun setFingerprintUnlockEnabled(enabled: Boolean) {
        lockManager.setFingerprintEnabled(enabled)
        updateStatusFlows()
    }

    fun setFaceScanUnlockEnabled(enabled: Boolean) {
        lockManager.setFaceScanEnabled(enabled)
        updateStatusFlows()
    }

    fun disablePrimaryLockWithoutCredentialIfSystemMode() {
        val mode = lockManager.primaryAuthMode.value
        if (!mode.requiresCustomCredential) {
            prefs.edit()
                .remove(KEY_UNIFIED_SALT)
                .remove(KEY_UNIFIED_HASH)
                .remove(KEY_FOLDERS_SALT)
                .remove(KEY_FOLDERS_HASH)
                .remove(KEY_PHOTOS_SALT)
                .remove(KEY_PHOTOS_HASH)
                .apply()
            lockManager.clearBiometricAddOns()
            lockManager.setPrimaryAuthMode(VaultAuthMode.NONE)
            isFoldersUnlockedInSession = false
            isPhotosUnlockedInSession = false
            updateStatusFlows()
        }
    }

    fun disableAllVaultLocks() {
        prefs.edit()
            .remove(KEY_UNIFIED_SALT)
            .remove(KEY_UNIFIED_HASH)
            .remove(KEY_FOLDERS_SALT)
            .remove(KEY_FOLDERS_HASH)
            .remove(KEY_PHOTOS_SALT)
            .remove(KEY_PHOTOS_HASH)
            .apply()
        lockManager.clearBiometricAddOns()
        lockManager.setPrimaryAuthMode(VaultAuthMode.NONE)
        isFoldersUnlockedInSession = false
        isPhotosUnlockedInSession = false
        updateStatusFlows()
    }

    fun setFoldersPassword(password: String, authMode: VaultAuthMode? = null) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_FOLDERS_SALT, salt)
            .putString(KEY_FOLDERS_HASH, hash)
            .apply()
        if (authMode != null) {
            if (authMode == VaultAuthMode.PIN) lockManager.setPinLengthPreference(password.length)
            lockManager.setPrimaryAuthMode(authMode)
        }
        updateStatusFlows()
    }

    fun setPhotosPassword(password: String, authMode: VaultAuthMode? = null) {
        val salt = generateSalt()
        val hash = hashWithSalt(password, salt)
        prefs.edit()
            .putString(KEY_PHOTOS_SALT, salt)
            .putString(KEY_PHOTOS_HASH, hash)
            .apply()
        if (authMode != null) {
            if (authMode == VaultAuthMode.PIN) lockManager.setPinLengthPreference(password.length)
            lockManager.setPrimaryAuthMode(authMode)
        }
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
        if (lockManager.primaryAuthMode.value.requiresCustomCredential) {
            lockManager.setPrimaryAuthMode(
                when {
                    lockManager.fingerprintEnabled.value -> VaultAuthMode.BIOMETRIC
                    lockManager.faceScanEnabled.value -> VaultAuthMode.FACE_SCAN
                    else -> VaultAuthMode.NONE
                }
            )
        }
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
