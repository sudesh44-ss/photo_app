package com.example.photo.engine.security

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import com.example.photo.navigation.Screen

/**
 * Orchestrates true Android Recents / Overview hiding & preview redaction via:
 * 1. Dedicated `.StealthMainActivity` task component (`excludeFromRecents="true"` + `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`)
 *    so minimizing Glimpse removes its task card from Android Overview across OEM skins (FuntouchOS / Android 14-16).
 * 2. `WindowManager.LayoutParams.FLAG_SECURE` so Recents snapshots and screenshots never leak private frames.
 */
object RecentsStealthController {

    const val NORMAL_ACTIVITY_CLASS = "com.example.photo.MainActivity"
    const val STEALTH_ACTIVITY_CLASS = "com.example.photo.StealthMainActivity"

    const val EXTRA_STEALTH_ROUTE = "extra_stealth_restore_route"
    const val ROUTE_PRIVACY_SETTINGS = "privacy_settings"
    const val ROUTE_HIDDEN_FOLDERS = "hidden_folders"
    const val ROUTE_HIDDEN_PHOTOS = "hidden_photos"
    const val ROUTE_HIDDEN_VIDEOS = "hidden_videos"

    private const val RELAUNCH_GUARD_WINDOW_MS = 4000L

    @Volatile
    private var pendingBackStack: List<Screen>? = null

    @Volatile
    private var lastRelaunchRequestedAtMs: Long = 0L

    fun isVaultRoute(screen: Screen?): Boolean = when (screen) {
        is Screen.HiddenFolders,
        is Screen.HiddenPhotos,
        is Screen.HiddenVideos -> true
        is Screen.VideoPlayer -> screen.isPrivateVaultPlayback
        else -> false
    }

    fun isVaultSessionActive(backStack: List<Screen>, currentScreen: Screen?): Boolean {
        if (isVaultRoute(currentScreen)) return true
        return backStack.any { isVaultRoute(it) }
    }

    fun shouldStealthExcludeFromRecents(
        hideFromRecentsEnabled: Boolean,
        autoHideVaultInRecents: Boolean,
        isInVaultSession: Boolean
    ): Boolean = hideFromRecentsEnabled || (autoHideVaultInRecents && isInVaultSession)

    fun shouldApplyFlagSecure(
        shouldExcludeFromRecents: Boolean,
        isInVaultSession: Boolean
    ): Boolean = shouldExcludeFromRecents || isInVaultSession

    fun targetActivityClassName(shouldExcludeFromRecents: Boolean): String =
        if (shouldExcludeFromRecents) STEALTH_ACTIVITY_CLASS else NORMAL_ACTIVITY_CLASS

    fun needsTaskComponentSwitch(
        currentComponentClassName: String?,
        shouldExcludeFromRecents: Boolean
    ): Boolean {
        val current = currentComponentClassName?.trim().orEmpty()
        if (current.isEmpty()) return false
        val target = targetActivityClassName(shouldExcludeFromRecents)
        return !current.equals(target, ignoreCase = false)
    }

    fun mapScreenToStealthRoute(screen: Screen?): String? = when {
        screen is Screen.SettingsSectionDetail && screen.sectionKey == "privacy" -> ROUTE_PRIVACY_SETTINGS
        screen is Screen.HiddenFolders -> ROUTE_HIDDEN_FOLDERS
        screen is Screen.HiddenPhotos -> ROUTE_HIDDEN_PHOTOS
        screen is Screen.HiddenVideos -> ROUTE_HIDDEN_VIDEOS
        else -> null
    }

    fun buildRelaunchFlags(shouldExcludeFromRecents: Boolean): Int {
        var flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        if (shouldExcludeFromRecents) {
            flags = flags or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        }
        return flags
    }

    fun applyWindowSecureFlag(activity: Activity, enableSecure: Boolean) {
        try {
            val window = activity.window ?: return
            if (enableSecure) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        } catch (_: Exception) {
        }
    }

    fun applyAppTaskRecentsBestEffort(activity: Activity, exclude: Boolean) {
        try {
            val am = activity.getSystemService(ActivityManager::class.java) ?: return
            am.appTasks.forEach { task ->
                runCatching { task.setExcludeFromRecents(exclude) }
            }
        } catch (_: Exception) {
        }
    }

    fun isIntentionalRelaunchInProgress(): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - lastRelaunchRequestedAtMs
        return lastRelaunchRequestedAtMs > 0L && elapsed in 0L..RELAUNCH_GUARD_WINDOW_MS
    }

    fun consumePendingBackStack(): List<Screen>? {
        val snapshot = pendingBackStack
        pendingBackStack = null
        return snapshot
    }

    /**
     * Synchronizes both `FLAG_SECURE` and the active Activity component (`.StealthMainActivity` vs `.MainActivity`).
     * Returns `true` if an Activity relaunch was initiated to switch task recents exclusion.
     */
    fun syncActivityStealthState(
        activity: Activity,
        hideFromRecentsEnabled: Boolean,
        autoHideVaultInRecents: Boolean,
        backStack: List<Screen>,
        currentScreen: Screen?
    ): Boolean {
        val inVault = isVaultSessionActive(backStack, currentScreen)
        val shouldExclude = shouldStealthExcludeFromRecents(
            hideFromRecentsEnabled = hideFromRecentsEnabled,
            autoHideVaultInRecents = autoHideVaultInRecents,
            isInVaultSession = inVault
        )
        val enableSecure = shouldApplyFlagSecure(
            shouldExcludeFromRecents = shouldExclude,
            isInVaultSession = inVault
        )

        applyWindowSecureFlag(activity, enableSecure)
        applyAppTaskRecentsBestEffort(activity, shouldExclude)

        val currentClass = activity.componentName?.className
        if (!needsTaskComponentSwitch(currentClass, shouldExclude)) {
            return false
        }

        // Prevent rapid loop if the alias target cannot be resolved cleanly on a custom build
        if (isIntentionalRelaunchInProgress()) {
            return false
        }

        val targetClass = targetActivityClassName(shouldExclude)
        val targetComponent = ComponentName(activity.packageName, targetClass)
        val routeHint = mapScreenToStealthRoute(currentScreen)
        val relaunchIntent = Intent().apply {
            component = targetComponent
            flags = buildRelaunchFlags(shouldExclude)
            if (routeHint != null) {
                putExtra(EXTRA_STEALTH_ROUTE, routeHint)
            }
        }

        return try {
            val resolved = activity.packageManager.resolveActivity(
                relaunchIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            if (resolved == null) {
                // Fallback: resolve without DEFAULT filter (direct component launch does not require CATEGORY_DEFAULT)
                val directResolved = activity.packageManager.queryIntentActivities(relaunchIntent, 0)
                if (directResolved.isEmpty()) return false
            }

            if (backStack.isNotEmpty()) {
                pendingBackStack = backStack.toList()
            }
            lastRelaunchRequestedAtMs = SystemClock.elapsedRealtime()
            activity.startActivity(relaunchIntent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
                activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(0, 0)
            }
            activity.finishAndRemoveTask()
            true
        } catch (_: Exception) {
            pendingBackStack = null
            lastRelaunchRequestedAtMs = 0L
            false
        }
    }
}
