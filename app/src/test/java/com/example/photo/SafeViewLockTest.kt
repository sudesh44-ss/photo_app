package com.example.photo

import androidx.biometric.BiometricPrompt
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.security.BiometricUnlockHelper
import com.example.photo.ui.screens.viewer.SafeViewLockPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeViewLockTest {

    @Test
    fun `safe view lock policy blocks gallery swipe dismiss back and chrome while keeping zoom`() {
        val locked = SafeViewLockPolicy.resolveLockConstraints(isViewerLocked = true)
        assertFalse(locked.allowGallerySwipe)
        assertFalse(locked.allowDismissGesture)
        assertFalse(locked.allowDetailsScroll)
        assertFalse(locked.allowBackExit)
        assertFalse(locked.showStandardChrome)
        assertTrue(locked.allowPinchZoomAndPan)

        val unlocked = SafeViewLockPolicy.resolveLockConstraints(isViewerLocked = false)
        assertTrue(unlocked.allowGallerySwipe)
        assertTrue(unlocked.allowDismissGesture)
        assertTrue(unlocked.allowDetailsScroll)
        assertTrue(unlocked.allowBackExit)
        assertTrue(unlocked.showStandardChrome)
        assertTrue(unlocked.allowPinchZoomAndPan)

        // Lock button stays out of viewer top header (`103424.jpg`) and lives inside More popup menu
        assertFalse(SafeViewLockPolicy.shouldShowHeaderLockIcon(safeViewLockEnabled = false, isViewerLocked = false))
        assertFalse(SafeViewLockPolicy.shouldShowHeaderLockIcon(safeViewLockEnabled = true, isViewerLocked = false))
        assertFalse(SafeViewLockPolicy.shouldShowHeaderLockIcon(safeViewLockEnabled = true, isViewerLocked = true))
        assertTrue(SafeViewLockPolicy.shouldShowMoreMenuLockOption(isRecycled = false, isViewerLocked = false))
        assertFalse(SafeViewLockPolicy.shouldShowMoreMenuLockOption(isRecycled = false, isViewerLocked = true))
        assertFalse(SafeViewLockPolicy.shouldShowMoreMenuLockOption(isRecycled = true, isViewerLocked = false))
    }

    @Test
    fun `safe view pill timing and alpha constants match spec`() {
        assertEquals(3_000L, SafeViewLockPolicy.PILL_AUTO_DIM_DELAY_MS)
        assertEquals(0.35f, SafeViewLockPolicy.PILL_IDLE_ALPHA, 0.001f)
        assertEquals(1.0f, SafeViewLockPolicy.PILL_ACTIVE_ALPHA, 0.001f)
        assertTrue(SafeViewLockPolicy.PILL_IDLE_ALPHA < SafeViewLockPolicy.PILL_ACTIVE_ALPHA)
    }

    @Test
    fun `biometric helper falls back cleanly to keyguard for unavailable or unenrolled hardware`() {
        assertTrue(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_NO_BIOMETRICS))
        assertTrue(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_HW_NOT_PRESENT))
        assertTrue(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_HW_UNAVAILABLE))
        assertTrue(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED))
        assertTrue(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL))
        assertFalse(BiometricUnlockHelper.shouldFallbackToKeyguardCredential(BiometricPrompt.ERROR_USER_CANCELED))
    }

    @Test
    fun `development registry lists safe view viewer lock and video player fixes`() {
        val v610 = DevelopmentRegistry.recentAdditions.find {
            it.title.contains("Safe-View Viewer Lock", ignoreCase = true)
        }
        assertTrue("Safe-View Viewer Lock must be registered in DevelopmentRegistry", v610 != null)
        assertEquals("v6.1.0", v610?.version)
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.4.0" && it.title.contains("Silent Zero-Overlay Double-Tap", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.5.0" && it.title.contains("Safe-View Tap-to-Unlock", ignoreCase = true)
            }
        )
    }
}
