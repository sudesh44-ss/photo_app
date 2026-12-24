package com.example.photo.engine.extensions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build

/**
 * Metadata for an installed companion Image Plugin app discovered via
 * `Intent("com.glimpse.action.IMAGE_PLUGIN")` for image MIME types.
 */
data class ImagePluginInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable?
)

/**
 * Dynamic host for discovering and launching companion Image Plugin APKs
 * (e.g., Nexa, LiveMotion) without hardcoding any dependency on them.
 */
object ImagePluginHost {

    const val ACTION_IMAGE_PLUGIN = "com.glimpse.action.IMAGE_PLUGIN"
    private const val MIME_IMAGE_ANY = "image/*"

    fun getInstalledImagePlugins(context: Context): List<ImagePluginInfo> {
        val pm = context.packageManager
        val intent = Intent(ACTION_IMAGE_PLUGIN).apply {
            type = MIME_IMAGE_ANY
        }
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrDefault(emptyList())

        return resolved
            .filter { it.activityInfo != null && it.activityInfo.packageName != context.packageName }
            .map { info ->
                val activityInfo = info.activityInfo
                val label = runCatching { info.loadLabel(pm)?.toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: activityInfo.packageName
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                ImagePluginInfo(
                    packageName = activityInfo.packageName,
                    activityName = activityInfo.name,
                    label = label,
                    icon = icon
                )
            }
            .distinctBy { "${it.packageName}/${it.activityName}" }
    }

    fun launchImagePlugin(
        context: Context,
        plugin: ImagePluginInfo,
        imageUri: Uri
    ): Boolean {
        val intent = Intent(ACTION_IMAGE_PLUGIN).apply {
            setDataAndType(imageUri, MIME_IMAGE_ANY)
            setClassName(plugin.packageName, plugin.activityName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
