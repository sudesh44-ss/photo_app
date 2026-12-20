package com.example.photo.engine.cloud

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build

data class ShareActivityTarget(
    val packageName: String,
    val activityName: String,
    val activityLabel: String,
    val appLabel: String,
    val icon: Drawable? = null
)

data class ShareAppGroup(
    val packageName: String,
    val appLabel: String,
    val primaryIcon: Drawable?,
    val targets: List<ShareActivityTarget>,
    val usageCount: Int = 0
) {
    val hasMultipleSubTargets: Boolean get() = targets.size > 1
    val primaryTarget: ShareActivityTarget get() = targets.first()
}

/**
 * Lightweight usage-frequency store ranking user's favorite share destinations (WhatsApp,
 * Quick Share, Telegram, Instagram, Drive, NEXA) at the front of the 5-column share grid.
 */
class ShareFrequencyStore(private val prefs: SharedPreferences) {
    fun getCount(packageName: String): Int =
        prefs.getInt("$KEY_PREFIX$packageName", 0).coerceAtLeast(0)

    fun recordShare(packageName: String): Int {
        val next = getCount(packageName) + 1
        prefs.edit().putInt("$KEY_PREFIX$packageName", next).apply()
        return next
    }

    fun snapshotAll(packages: Collection<String>): Map<String, Int> =
        packages.associateWith { getCount(it) }

    companion object {
        private const val PREFS_NAME = "glimpse_share_frequency"
        private const val KEY_PREFIX = "share_freq_"

        fun fromContext(context: Context): ShareFrequencyStore =
            ShareFrequencyStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }
}

/**
 * Discovers all share-capable installed apps & sub-activities via `PackageManager` (`ACTION_SEND` /
 * `ACTION_SEND_MULTIPLE`), groups multi-activity apps under one `▾` icon, and sorts them by
 * frequency + messaging priority + alphabetical order.
 */
object ShareAppDiscovery {

    private val PRIORITY_PACKAGES: Map<String, Int> = mapOf(
        "com.google.android.gms" to 100, // Nearby / Quick Share
        "com.whatsapp" to 95,
        "com.whatsapp.w4b" to 90,
        "org.telegram.messenger" to 88,
        "com.instagram.android" to 85,
        "com.google.ar.lens" to 80,
        "com.google.android.apps.docs" to 78,
        "com.google.android.gm" to 75,
        "com.google.android.apps.messaging" to 72
    )

    fun queryInstalledShareApps(
        context: Context,
        mimeType: String,
        isMultiple: Boolean,
        frequencyStore: ShareFrequencyStore = ShareFrequencyStore.fromContext(context)
    ): List<ShareAppGroup> {
        val pm = context.packageManager
        val probe = Intent(if (isMultiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        }

        val selfPkg = context.packageName
        val targets = resolved.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            if (!act.exported || act.packageName == selfPkg) return@mapNotNull null
            val actLabel = runCatching { info.loadLabel(pm).toString() }.getOrDefault(act.name.substringAfterLast('.'))
            val appLabel = runCatching { pm.getApplicationLabel(act.applicationInfo).toString() }
                .getOrDefault(actLabel)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            ShareActivityTarget(
                packageName = act.packageName,
                activityName = act.name,
                activityLabel = actLabel,
                appLabel = appLabel,
                icon = icon
            )
        }
        val usageCounts = frequencyStore.snapshotAll(targets.map { it.packageName }.distinct())
        return groupAndRankTargets(targets, usageCounts)
    }

    fun groupAndRankTargets(
        rawTargets: List<ShareActivityTarget>,
        usageCounts: Map<String, Int> = emptyMap()
    ): List<ShareAppGroup> {
        if (rawTargets.isEmpty()) return emptyList()
        val deduped = rawTargets.distinctBy { it.packageName to it.activityName }
        return deduped.groupBy { it.packageName }
            .map { (pkg, pkgTargets) ->
                val first = pkgTargets.first()
                ShareAppGroup(
                    packageName = pkg,
                    appLabel = first.appLabel,
                    primaryIcon = pkgTargets.firstNotNullOfOrNull { it.icon },
                    targets = pkgTargets,
                    usageCount = usageCounts[pkg] ?: 0
                )
            }
            .sortedWith(
                compareByDescending<ShareAppGroup> { it.usageCount }
                    .thenByDescending { groupPriorityBoost(it) }
                    .thenBy { it.appLabel.lowercase() }
            )
    }

    private fun groupPriorityBoost(group: ShareAppGroup): Int {
        PRIORITY_PACKAGES[group.packageName]?.let { return it }
        val lower = group.packageName.lowercase()
        val label = group.appLabel.lowercase()
        return when {
            "nexa" in lower || "nexa" in label -> 92
            "quick share" in label || "nearby" in label -> 98
            else -> 0
        }
    }
}
