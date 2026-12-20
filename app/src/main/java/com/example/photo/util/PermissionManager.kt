package com.example.photo.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Centralized runtime permission helper handling SDK-specific MediaStore read access
 * (including Android 14+ Partial/Selected Photo Access) and batched launch permissions.
 */
object PermissionManager {

    fun hasMediaReadAccess(context: Context): Boolean {
        val sdk = Build.VERSION.SDK_INT
        val statusMap = when {
            sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> mapOf(
                Manifest.permission.READ_MEDIA_IMAGES to isGranted(context, Manifest.permission.READ_MEDIA_IMAGES),
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to isGranted(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                )
            )
            sdk >= Build.VERSION_CODES.TIRAMISU -> mapOf(
                Manifest.permission.READ_MEDIA_IMAGES to isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
            )
            else -> mapOf(
                Manifest.permission.READ_EXTERNAL_STORAGE to isGranted(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                )
            )
        }
        return isMediaAccessGranted(sdkInt = sdk, grantResults = statusMap)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun hasMediaLocationAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isGranted(context, Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            true
        }
    }

    fun hasVideoReadAccess(context: Context): Boolean {
        val sdk = Build.VERSION.SDK_INT
        return when {
            sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                isGranted(context, Manifest.permission.READ_MEDIA_VIDEO) ||
                    (isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) &&
                        !isGranted(context, Manifest.permission.READ_MEDIA_IMAGES))
            }
            sdk >= Build.VERSION_CODES.TIRAMISU -> {
                isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            }
            else -> {
                isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    fun hasFullVideoReadAccess(context: Context): Boolean {
        val sdk = Build.VERSION.SDK_INT
        return when {
            sdk >= Build.VERSION_CODES.TIRAMISU -> isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun requiredVideoPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    fun requiredMediaPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> =
        requiredMediaPermissionsForSdk(sdkInt)

    fun requiredLaunchPermissions(context: Context): Array<String> =
        requiredLaunchPermissionsForSdk(
            sdkInt = Build.VERSION.SDK_INT,
            hasMediaAccess = hasMediaReadAccess(context),
            hasNotificationAccess = hasNotificationPermission(context),
            hasMediaLocationAccess = hasMediaLocationAccess(context),
            hasVideoAccess = hasVideoReadAccess(context)
        )

    fun isMediaAccessGranted(sdkInt: Int, grantResults: Map<String, Boolean>): Boolean {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                grantResults[Manifest.permission.READ_MEDIA_IMAGES] == true ||
                    grantResults[Manifest.permission.READ_MEDIA_VIDEO] == true ||
                    grantResults[Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED] == true
            }
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
                grantResults[Manifest.permission.READ_MEDIA_IMAGES] == true ||
                    grantResults[Manifest.permission.READ_MEDIA_VIDEO] == true
            }
            else -> {
                grantResults[Manifest.permission.READ_EXTERNAL_STORAGE] == true
            }
        }
    }

    fun requiredMediaPermissionsForSdk(sdkInt: Int): Array<String> {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    fun requiredLaunchPermissionsForSdk(
        sdkInt: Int,
        hasMediaAccess: Boolean,
        hasNotificationAccess: Boolean,
        hasMediaLocationAccess: Boolean = true,
        hasVideoAccess: Boolean = true
    ): Array<String> {
        val missing = linkedSetOf<String>()
        if (!hasMediaAccess) {
            missing.addAll(requiredMediaPermissionsForSdk(sdkInt))
        } else if (!hasVideoAccess) {
            missing.addAll(requiredVideoPermissions(sdkInt))
        }
        if (sdkInt >= Build.VERSION_CODES.Q && !hasMediaLocationAccess) {
            missing.add(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU && !hasNotificationAccess) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return missing.toTypedArray()
    }

    fun shouldShowMediaRationale(context: Context): Boolean {
        val activity = context.findActivity() ?: return false
        return requiredMediaPermissions().any { permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
    }

    fun openAppPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            if (context.findActivity() == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext?.findActivity()
        else -> null
    }
}
