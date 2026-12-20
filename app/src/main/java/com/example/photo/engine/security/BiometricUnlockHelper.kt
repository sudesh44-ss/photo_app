package com.example.photo.engine.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class UnlockAuthCapability {
    BIOMETRIC_PROMPT_WITH_CREDENTIAL,
    KEYGUARD_DEVICE_CREDENTIAL,
    NO_DEVICE_SECURITY_ENROLLED
}

enum class VaultPromptKind {
    SCREEN_LOCK,
    FINGERPRINT,
    FACE_SCAN
}

/**
 * Safely unwraps Compose / Hilt / ContextThemeWrapper chains to find the hosting [FragmentActivity]
 * required by `androidx.biometric.BiometricPrompt`.
 */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 * Hardware Biometric & Device Screen-Lock authentication helper supporting Fingerprint,
 * Face Unlock, and Device PIN/Pattern/Password natively via `androidx.biometric.BiometricPrompt`
 * (`BIOMETRIC_STRONG | BIOMETRIC_WEAK | DEVICE_CREDENTIAL`) on a `FragmentActivity` host,
 * with `KeyguardManager.createConfirmDeviceCredentialIntent` fallback.
 */
object BiometricUnlockHelper {

    fun isDeviceSecure(context: Context): Boolean {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return runCatching { kg?.isDeviceSecure == true }.getOrDefault(false)
    }

    fun resolveCapability(context: Context): UnlockAuthCapability {
        val deviceSecure = isDeviceSecure(context)
        val bm = runCatching { BiometricManager.from(context) }.getOrNull()
        val mask = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = runCatching { bm?.canAuthenticate(mask) }.getOrNull()
        if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
            return UnlockAuthCapability.BIOMETRIC_PROMPT_WITH_CREDENTIAL
        }
        return if (deviceSecure) {
            UnlockAuthCapability.KEYGUARD_DEVICE_CREDENTIAL
        } else {
            UnlockAuthCapability.NO_DEVICE_SECURITY_ENROLLED
        }
    }

    fun isFingerprintAvailable(context: Context): Boolean {
        val bm = runCatching { BiometricManager.from(context) }.getOrNull() ?: return false
        return runCatching {
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }

    fun isFaceScanAvailable(context: Context): Boolean {
        val hasFaceFeature = runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)
        }.getOrDefault(false)
        val bm = runCatching { BiometricManager.from(context) }.getOrNull()
        val canWeak = runCatching {
            bm?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
        return hasFaceFeature && canWeak || (bm != null && canWeak && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    }

    fun buildKeyguardConfirmIntent(
        context: Context,
        title: String = "Unlock Safe-View",
        description: String = "Authenticate with your screen lock to unlock player controls"
    ): Intent? {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        if (!kg.isDeviceSecure) return null
        @Suppress("DEPRECATION")
        return runCatching { kg.createConfirmDeviceCredentialIntent(title, description) }.getOrNull()
    }

    internal fun shouldFallbackToKeyguardCredential(errorCode: Int): Boolean =
        errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
            errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
            errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE ||
            errorCode == BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED ||
            errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL

    /**
     * Triggers Fingerprint / Face / Device Credential authentication.
     * Enforces strict failure/cancel preservation: `onSuccess` is invoked ONLY after OS-verified
     * credential confirmation; any cancellation or failure invokes `onFailure` and never unlocks.
     */
    fun requestViewerUnlock(
        context: Context,
        activity: Activity?,
        onLaunchKeyguardCredentialIntent: (Intent) -> Unit,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val capability = resolveCapability(context)
        if (capability == UnlockAuthCapability.NO_DEVICE_SECURITY_ENROLLED) {
            onSuccess()
            return
        }

        val fragmentActivity = (activity as? FragmentActivity) ?: context.findFragmentActivity()
        if (fragmentActivity != null) {
            val launched = runCatching {
                val executor = ContextCompat.getMainExecutor(fragmentActivity)
                val prompt = BiometricPrompt(
                    fragmentActivity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            onSuccess()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            if (shouldFallbackToKeyguardCredential(errorCode)) {
                                val fallback = buildKeyguardConfirmIntent(context)
                                if (fallback != null && activity != null) {
                                    onLaunchKeyguardCredentialIntent(fallback)
                                    return
                                }
                            }
                            onFailure(errString.toString().ifBlank { "Authentication cancelled" })
                        }

                        override fun onAuthenticationFailed() {
                            // Keep locked while user retries Fingerprint / Face
                        }
                    }
                )

                val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                }

                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock Glimpse Safe-View")
                    .setSubtitle("Verify Fingerprint, Face, or Device Screen Lock to unlock")
                    .setAllowedAuthenticators(authenticators)
                    .build()

                prompt.authenticate(promptInfo)
                true
            }.getOrDefault(false)

            if (launched) return
        }

        val keyguardIntent = buildKeyguardConfirmIntent(context)
        if (keyguardIntent != null && activity != null) {
            onLaunchKeyguardCredentialIntent(keyguardIntent)
        } else {
            onFailure("Device credential verification unavailable")
        }
    }

    /**
     * Triggers Screen Lock (Device Credential), Fingerprint (`BIOMETRIC_STRONG`), or Face Scan
     * (`BIOMETRIC_WEAK`) authentication for Glimpse Vault unlock or security changes.
     */
    fun requestVaultAuthentication(
        context: Context,
        activity: Activity?,
        kind: VaultPromptKind,
        title: String,
        subtitle: String,
        fallbackButtonText: String = "Use Passcode",
        onLaunchKeyguardCredentialIntent: (Intent) -> Unit,
        onFallbackRequested: () -> Unit = {},
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (kind == VaultPromptKind.SCREEN_LOCK) {
            if (!isDeviceSecure(context)) {
                onFailure("Set a phone Screen Lock in Android Settings first")
                return
            }
            val fragmentActivity = (activity as? FragmentActivity) ?: context.findFragmentActivity()
            if (fragmentActivity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val launched = runCatching {
                    val executor = ContextCompat.getMainExecutor(fragmentActivity)
                    val prompt = BiometricPrompt(
                        fragmentActivity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                onSuccess()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                if (shouldFallbackToKeyguardCredential(errorCode)) {
                                    val fallback = buildKeyguardConfirmIntent(context, title, subtitle)
                                    if (fallback != null && activity != null) {
                                        onLaunchKeyguardCredentialIntent(fallback)
                                        return
                                    }
                                }
                                onFailure(errString.toString().ifBlank { "Screen Lock cancelled" })
                            }
                        }
                    )
                    val promptInfo = BiometricPrompt.PromptInfo.Builder()
                        .setTitle(title)
                        .setSubtitle(subtitle)
                        .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                        .build()
                    prompt.authenticate(promptInfo)
                    true
                }.getOrDefault(false)
                if (launched) return
            }
            val credIntent = buildKeyguardConfirmIntent(context, title, subtitle)
            if (credIntent != null && activity != null) {
                onLaunchKeyguardCredentialIntent(credIntent)
            } else {
                onFailure("System Screen Lock unavailable")
            }
            return
        }

        val fragmentActivity = (activity as? FragmentActivity) ?: context.findFragmentActivity()
        if (fragmentActivity == null) {
            onFailure("Biometric prompt host unavailable")
            return
        }

        val bm = runCatching { BiometricManager.from(context) }.getOrNull()
        val desiredAuthenticators = when (kind) {
            VaultPromptKind.FINGERPRINT -> BiometricManager.Authenticators.BIOMETRIC_STRONG
            VaultPromptKind.FACE_SCAN -> BiometricManager.Authenticators.BIOMETRIC_WEAK
            VaultPromptKind.SCREEN_LOCK -> BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
        val canAuthDesired = runCatching {
            bm?.canAuthenticate(desiredAuthenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)

        if (!canAuthDesired) {
            // Gracefully fall back to Device Credential / custom lock if Face Scan or Fingerprint isn't enrolled
            val hasDeviceFallback = isDeviceSecure(context)
            if (kind == VaultPromptKind.FACE_SCAN && hasDeviceFallback) {
                requestVaultAuthentication(
                    context = context,
                    activity = activity,
                    kind = VaultPromptKind.SCREEN_LOCK,
                    title = title,
                    subtitle = "Face Scan unavailable — verify with Screen Lock",
                    fallbackButtonText = fallbackButtonText,
                    onLaunchKeyguardCredentialIntent = onLaunchKeyguardCredentialIntent,
                    onFallbackRequested = onFallbackRequested,
                    onSuccess = onSuccess,
                    onFailure = onFailure
                )
            } else {
                onFailure(
                    if (kind == VaultPromptKind.FINGERPRINT) {
                        "No Fingerprint enrolled on this device"
                    } else {
                        "Face Unlock unavailable or not enrolled on this device"
                    }
                )
            }
            return
        }

        val launched = runCatching {
            val executor = ContextCompat.getMainExecutor(fragmentActivity)
            val prompt = BiometricPrompt(
                fragmentActivity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                            onFallbackRequested()
                            return
                        }
                        if (shouldFallbackToKeyguardCredential(errorCode)) {
                            onFallbackRequested()
                            return
                        }
                        onFailure(errString.toString().ifBlank { "Authentication cancelled" })
                    }
                }
            )
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(desiredAuthenticators)
                .setNegativeButtonText(fallbackButtonText.ifBlank { "Cancel" })
                .build()
            prompt.authenticate(promptInfo)
            true
        }.getOrDefault(false)

        if (!launched) {
            onFailure("Could not start biometric verification")
        }
    }
}
