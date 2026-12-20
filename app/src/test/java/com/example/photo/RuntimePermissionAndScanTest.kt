package com.example.photo

import android.Manifest
import com.example.photo.util.PermissionManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimePermissionAndScanTest {

    @Test
    fun android14PlusGrantsFullOrLimitedMediaAccessWhileRejectingNotificationsOnly() {
        // Bug regression: POST_NOTIFICATIONS granted without media must remain FALSE
        assertFalse(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 35,
                grantResults = mapOf(
                    Manifest.permission.POST_NOTIFICATIONS to true,
                    Manifest.permission.READ_MEDIA_IMAGES to false,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to false
                )
            )
        )

        // Full access granted on Android 14+
        assertTrue(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 35,
                grantResults = mapOf(
                    Manifest.permission.READ_MEDIA_IMAGES to true,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to false
                )
            )
        )

        // Android 14+ Partial / Limited photo access granted
        assertTrue(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 34,
                grantResults = mapOf(
                    Manifest.permission.READ_MEDIA_IMAGES to false,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED to true
                )
            )
        )
    }

    @Test
    fun android13AndLegacyStoragePermissionsEvaluateAccurately() {
        assertTrue(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 33,
                grantResults = mapOf(Manifest.permission.READ_MEDIA_IMAGES to true)
            )
        )
        assertFalse(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 33,
                grantResults = mapOf(Manifest.permission.POST_NOTIFICATIONS to true)
            )
        )

        assertTrue(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 32,
                grantResults = mapOf(Manifest.permission.READ_EXTERNAL_STORAGE to true)
            )
        )
        assertFalse(
            PermissionManager.isMediaAccessGranted(
                sdkInt = 32,
                grantResults = mapOf(Manifest.permission.READ_EXTERNAL_STORAGE to false)
            )
        )
    }

    @Test
    fun batchedLaunchPermissionsCombineMediaAndNotificationsBySdk() {
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            PermissionManager.requiredLaunchPermissionsForSdk(
                sdkInt = 35,
                hasMediaAccess = false,
                hasNotificationAccess = false
            )
        )

        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            PermissionManager.requiredLaunchPermissionsForSdk(
                sdkInt = 33,
                hasMediaAccess = false,
                hasNotificationAccess = false
            )
        )

        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            PermissionManager.requiredLaunchPermissionsForSdk(
                sdkInt = 32,
                hasMediaAccess = false,
                hasNotificationAccess = true
            )
        )

        // When media already granted on Android 15, missing video + POST_NOTIFICATIONS are requested together
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            PermissionManager.requiredLaunchPermissionsForSdk(
                sdkInt = 35,
                hasMediaAccess = true,
                hasNotificationAccess = false,
                hasVideoAccess = false
            )
        )

        // When both images & videos are granted on Android 15, only missing POST_NOTIFICATIONS is requested
        assertArrayEquals(
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            PermissionManager.requiredLaunchPermissionsForSdk(
                sdkInt = 35,
                hasMediaAccess = true,
                hasNotificationAccess = false,
                hasVideoAccess = true
            )
        )
    }
}
