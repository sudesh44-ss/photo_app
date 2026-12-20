package com.example.photo.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.engine.storage.MediaStorageManager
import com.example.photo.ui.components.GlassSettingsCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.PermissionManager

data class AppPermissionsSnapshot(
    val photosGranted: Boolean,
    val manageMediaGranted: Boolean,
    val notificationsGranted: Boolean,
    val cameraGranted: Boolean,
    val batteryUnrestricted: Boolean
) {
    val totalCount: Int = 5
    val grantedCount: Int
        get() = listOf(
            photosGranted,
            manageMediaGranted,
            notificationsGranted,
            cameraGranted,
            batteryUnrestricted
        ).count { it }

    fun summaryText(): String = "$grantedCount / $totalCount granted"

    companion object {
        fun capture(context: Context): AppPermissionsSnapshot {
            val photos = PermissionManager.hasMediaReadAccess(context)
            val manageMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaStorageManager.hasManageMediaAccess(context)
            } else {
                true
            }
            val notifications = PermissionManager.hasNotificationPermission(context)
            val camera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val batteryUnrestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
            } else {
                true
            }
            return AppPermissionsSnapshot(
                photosGranted = photos,
                manageMediaGranted = manageMedia,
                notificationsGranted = notifications,
                cameraGranted = camera,
                batteryUnrestricted = batteryUnrestricted
            )
        }
    }
}

/**
 * Standalone `Settings -> Permissions` screen displaying live OS-synced ON/OFF toggles
 * for every permission Glimpse uses. Automatically refreshes on `ON_RESUME`.
 */
@Composable
fun PermissionsSettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf(AppPermissionsSnapshot.capture(context)) }

    val refreshSnapshot = {
        snapshot = AppPermissionsSnapshot.capture(context)
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshSnapshot()
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openBatterySettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        runCatching { context.startActivity(intent) }
            .onFailure { PermissionManager.openAppPermissionSettings(context) }
    }

    val togglePhotos: () -> Unit = {
        if (snapshot.photosGranted) {
            PermissionManager.openAppPermissionSettings(context)
        } else {
            runtimePermissionLauncher.launch(PermissionManager.requiredMediaPermissions())
        }
    }

    val toggleManageMedia: () -> Unit = {
        val intent = MediaStorageManager.createManageMediaSettingsIntent(context)
        runCatching { context.startActivity(intent) }
            .onFailure { PermissionManager.openAppPermissionSettings(context) }
    }

    val toggleNotifications: () -> Unit = {
        if (snapshot.notificationsGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            PermissionManager.openAppPermissionSettings(context)
        } else {
            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    val toggleCamera: () -> Unit = {
        if (snapshot.cameraGranted) {
            PermissionManager.openAppPermissionSettings(context)
        } else {
            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }
    }

    val toggleBattery: () -> Unit = {
        if (snapshot.batteryUnrestricted) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                )
            }.onFailure { PermissionManager.openAppPermissionSettings(context) }
        } else {
            openBatterySettings()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        GlassTopBar(
            title = "Permissions",
            onBackClick = onBackClick
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.bottomScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            item(key = "perm_photos") {
                GlassSettingsCard(
                    title = "Photos & Videos",
                    subtitle = "Required to view, scan, and organize your gallery.",
                    icon = Icons.Outlined.PhotoLibrary,
                    onClick = togglePhotos,
                    trailingContent = {
                        GlassToggle(
                            checked = snapshot.photosGranted,
                            onCheckedChange = { togglePhotos() }
                        )
                    }
                )
            }

            item(key = "perm_manage_media") {
                GlassSettingsCard(
                    title = "Manage Media (Instant Delete)",
                    subtitle = "Delete or move photos instantly without repeated popups.",
                    icon = Icons.Outlined.DeleteSweep,
                    onClick = toggleManageMedia,
                    trailingContent = {
                        GlassToggle(
                            checked = snapshot.manageMediaGranted,
                            onCheckedChange = { toggleManageMedia() }
                        )
                    }
                )
            }

            item(key = "perm_notifications") {
                GlassSettingsCard(
                    title = "Notifications",
                    subtitle = "Show scan progress, backups, and Moment share updates.",
                    icon = Icons.Outlined.Notifications,
                    onClick = toggleNotifications,
                    trailingContent = {
                        GlassToggle(
                            checked = snapshot.notificationsGranted,
                            onCheckedChange = { toggleNotifications() }
                        )
                    }
                )
            }

            item(key = "perm_camera") {
                GlassSettingsCard(
                    title = "Camera",
                    subtitle = "Scan QR codes to join or receive shared Moments.",
                    icon = Icons.Outlined.CameraAlt,
                    onClick = toggleCamera,
                    trailingContent = {
                        GlassToggle(
                            checked = snapshot.cameraGranted,
                            onCheckedChange = { toggleCamera() }
                        )
                    }
                )
            }

            item(key = "perm_battery") {
                GlassSettingsCard(
                    title = "Unrestricted Background Battery",
                    subtitle = "Keep background scanning, auto-backup, and transfers uninterrupted.",
                    icon = Icons.Outlined.BatteryChargingFull,
                    onClick = toggleBattery,
                    trailingContent = {
                        GlassToggle(
                            checked = snapshot.batteryUnrestricted,
                            onCheckedChange = { toggleBattery() }
                        )
                    }
                )
            }
        }
        }
    }
}
