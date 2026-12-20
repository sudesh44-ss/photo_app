package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.data.VaultLockTarget
import com.example.photo.data.VaultSecurityManager
import com.example.photo.engine.performance.DeviceResourceState
import com.example.photo.engine.performance.PerformanceManager
import com.example.photo.engine.security.VaultAuthMode
import com.example.photo.engine.security.VaultCredentialValidation
import com.example.photo.engine.vault.CoCustodyVaultManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class MultiModeVaultAndDefaultsTest {

    @Test
    fun `pattern, 4-or-6 digit PIN, and strong alphanumeric-special password validations enforce rules`() {
        // Pattern: minimum 4 dots in 0..8
        assertNotNull(VaultCredentialValidation.validatePattern(listOf(0, 1, 2)))
        assertNull(VaultCredentialValidation.validatePattern(listOf(0, 1, 2, 5, 8)))
        assertEquals("0-1-2-5-8", VaultCredentialValidation.encodePattern(listOf(0, 1, 2, 5, 8)))

        // Number PIN: 4 or 6 digits only
        assertNull(VaultCredentialValidation.validatePin("2580"))
        assertNull(VaultCredentialValidation.validatePin("135790"))
        assertNotNull(VaultCredentialValidation.validatePin("12345"))
        assertNotNull(VaultCredentialValidation.validatePin("12ab"))

        // Password: letters + numbers + special characters allowed
        assertNull(VaultCredentialValidation.validateStrongPassword("Glimpse@2026!"))
        assertEquals("Very Strong", VaultCredentialValidation.passwordStrength("Glimpse@2026!").first)
    }

    @Test
    fun `VaultSecurityManager verifies PBKDF2 Pattern, PIN, Password, legacy SHA-256, Screen Lock, Fingerprint & Face`() {
        val prefs = FakeSharedPreferences()
        val mgr = VaultSecurityManager(prefs)
        assertEquals(VaultAuthMode.NONE, mgr.primaryAuthMode.value)
        assertFalse(mgr.isTargetLocked(VaultLockTarget.FOLDERS))

        // Pattern
        mgr.setUnifiedPassword("0-4-8-7", VaultAuthMode.PATTERN)
        assertEquals(VaultAuthMode.PATTERN, mgr.primaryAuthMode.value)
        assertTrue(mgr.isTargetLocked(VaultLockTarget.FOLDERS))
        assertFalse(mgr.unlockTarget(VaultLockTarget.FOLDERS, "0-1-2-3"))
        assertTrue(mgr.unlockTarget(VaultLockTarget.FOLDERS, "0-4-8-7"))
        assertFalse(mgr.isTargetLocked(VaultLockTarget.FOLDERS))

        // 6-Digit Number PIN + Fingerprint add-on
        mgr.lockAll()
        mgr.setUnifiedPassword("246810", VaultAuthMode.PIN)
        mgr.setFingerprintUnlockEnabled(true)
        assertEquals(VaultAuthMode.PIN, mgr.primaryAuthMode.value)
        assertEquals(6, mgr.pinLengthPreference.value)
        assertTrue(mgr.fingerprintUnlockEnabled.value)
        assertTrue(mgr.statusSummary.value.contains("6-Digit PIN"))
        assertTrue(mgr.statusSummary.value.contains("Fingerprint"))
        assertTrue(mgr.unlockTarget(VaultLockTarget.PHOTOS, "246810"))

        // Strong Password + Face Scan + verified system unlock
        mgr.lockAll()
        mgr.setUnifiedPassword("S@fe#99", VaultAuthMode.PASSWORD)
        mgr.setFaceScanUnlockEnabled(true)
        assertTrue(mgr.unlockTarget(VaultLockTarget.PHOTOS, "S@fe#99"))
        mgr.lockAll()
        mgr.unlockTargetWithVerifiedSystemAuth(VaultLockTarget.PHOTOS)
        assertFalse(mgr.isTargetLocked(VaultLockTarget.PHOTOS))

        // System Screen Lock mode + disable cleanup
        mgr.enableScreenLockMode()
        assertEquals(VaultAuthMode.SCREEN_LOCK, mgr.primaryAuthMode.value)
        mgr.disableAllVaultLocks()
        assertEquals(VaultAuthMode.NONE, mgr.primaryAuthMode.value)
        assertFalse(mgr.fingerprintUnlockEnabled.value)
        assertFalse(mgr.faceScanUnlockEnabled.value)

        // Legacy SHA-256 hash verification backward compatibility
        val salt = "0011223344556677"
        val legacyPw = "LegacyPass@1"
        val digestHex = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$legacyPw".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(VaultCredentialValidation.verifySaltedCredential(legacyPw, salt, digestHex))
    }

    @Test
    fun `CoCustodyVaultManager clears any leftover Split-Key Co-Custody prefs automatically`() {
        val prefs = FakeSharedPreferences()
        prefs.edit()
            .putBoolean("co_custody_enabled", true)
            .putString("co_custody_share_a", "GLIMPSE-SS2-A:dummy")
            .putString("co_custody_verifier_hash", "abc123")
            .apply()

        val ctor = CoCustodyVaultManager::class.java.getDeclaredConstructor(android.content.SharedPreferences::class.java)
        ctor.isAccessible = true
        val coCustody = ctor.newInstance(prefs)

        assertFalse(coCustody.isCoCustodyEnabled.value)
        assertTrue(coCustody.isCoCustodyUnlocked.value)
        assertFalse(prefs.contains("co_custody_enabled"))
        assertFalse(prefs.contains("co_custody_share_a"))
        assertFalse(prefs.contains("co_custody_verifier_hash"))
    }

    @Test
    fun `fresh install defaults enable includeNonScreenshots and Deep Full concepts analysis with override persistence`() {
        val prefs = FakeSharedPreferences()
        val appPrefs = AppPreferences(prefs)

        assertTrue(appPrefs.includeNonScreenshots.value)
        assertEquals("Deep (Full concepts)", appPrefs.analysisDepth.value)

        val healthyState = DeviceResourceState(
            isCharging = false,
            batteryPercentage = 80,
            isPowerSaveMode = false,
            isLowMemory = false,
            availableMemoryMb = 2048L,
            isThermalThrottling = false
        )
        val deepPolicy = PerformanceManager.resolvePolicy(
            resourceState = healthyState,
            configuredAnalysisMode = appPrefs.analysisDepth.value
        )
        assertTrue(deepPolicy.allowDeepVisualAi)

        // Manual overrides persist normally
        appPrefs.setIncludeNonScreenshots(false)
        appPrefs.setAnalysisDepth("Quick (Title & OCR)")
        val reloaded = AppPreferences(prefs)
        assertFalse(reloaded.includeNonScreenshots.value)
        assertEquals("Quick (Title & OCR)", reloaded.analysisDepth.value)

        val quickPolicy = PerformanceManager.resolvePolicy(
            resourceState = healthyState,
            configuredAnalysisMode = reloaded.analysisDepth.value
        )
        assertFalse(quickPolicy.allowDeepVisualAi)
    }
}
