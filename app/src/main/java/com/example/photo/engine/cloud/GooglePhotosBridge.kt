package com.example.photo.engine.cloud

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings

data class GooglePhotosStatus(
    val isInstalled: Boolean,
    val isCloudProviderSupported: Boolean,
    val isCloudProviderActive: Boolean,
    val statusLabel: String
)

/**
 * Zero-API-key bridge connecting Glimpse to Google Photos via Android's native
 * Cloud Media Photo Picker (`PickMultipleVisualMedia`) and `MediaStore` Cloud Media Provider checks.
 */
object GooglePhotosBridge {

    const val GOOGLE_PHOTOS_PACKAGE = "com.google.android.apps.photos"
    const val GOOGLE_PHOTOS_CLOUD_AUTHORITY = "com.google.android.apps.photos.cloudpicker"
    const val MAX_PICKER_ITEMS = 50
    const val IMPORT_ALBUM_NAME = "Google Photos Imports"

    fun resolveStatusLabel(
        isInstalled: Boolean,
        isCloudProviderActive: Boolean,
        isCloudProviderSupported: Boolean
    ): String = when {
        !isInstalled -> "Not Installed"
        isCloudProviderActive -> "Connected via Cloud Picker"
        isCloudProviderSupported -> "Installed • Enable Cloud Media in Picker"
        else -> "Connected via Photo Picker"
    }

    fun inspectStatus(context: Context): GooglePhotosStatus {
        val isInstalled = isGooglePhotosInstalled(context)
        var supported = false
        var active = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val resolver = context.contentResolver
            supported = runCatching {
                MediaStore.isSupportedCloudMediaProviderAuthority(resolver, GOOGLE_PHOTOS_CLOUD_AUTHORITY)
            }.getOrDefault(false)
            active = runCatching {
                MediaStore.isCurrentCloudMediaProviderAuthority(resolver, GOOGLE_PHOTOS_CLOUD_AUTHORITY)
            }.getOrDefault(false)
        }

        return GooglePhotosStatus(
            isInstalled = isInstalled,
            isCloudProviderSupported = supported,
            isCloudProviderActive = active,
            statusLabel = resolveStatusLabel(isInstalled, active, supported)
        )
    }

    fun isGooglePhotosInstalled(context: Context): Boolean {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(GOOGLE_PHOTOS_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun maxPickerSelectionLimit(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                MediaStore.getPickImagesMaxLimit().coerceIn(1, MAX_PICKER_ITEMS)
            }.getOrDefault(MAX_PICKER_ITEMS)
        } else {
            MAX_PICKER_ITEMS
        }
    }

    /**
     * Opens system Cloud Media / Photo Picker settings so the user can link or switch
     * their active Google Photos account, falling back gracefully on older OS builds.
     */
    fun openCloudMediaSettings(context: Context): Boolean {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Intent(MediaStore.ACTION_PICK_IMAGES_SETTINGS))
            } else {
                add(Intent("android.provider.action.PICK_IMAGES_SETTINGS"))
            }
            add(
                Intent("android.content.action.CLOUD_MEDIA_PROVIDER").apply {
                    component = ComponentName(
                        GOOGLE_PHOTOS_PACKAGE,
                        "$GOOGLE_PHOTOS_PACKAGE.settings.CloudPickerSettingsTrampolineActivity"
                    )
                }
            )
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", GOOGLE_PHOTOS_PACKAGE, null)
                }
            )
        }
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = runCatching {
                intent.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)
            if (resolved) {
                return runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
            }
        }
        return false
    }

    fun openGooglePhotosApp(context: Context): Boolean {
        return try {
            val launch = context.packageManager.getLaunchIntentForPackage(GOOGLE_PHOTOS_PACKAGE) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        } catch (_: Exception) {
            false
        }
    }
}
