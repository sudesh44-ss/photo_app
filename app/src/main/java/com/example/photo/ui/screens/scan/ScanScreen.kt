package com.example.photo.ui.screens.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassSecondaryButton
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Scan Screen.
 */
@Composable
fun ScanScreen(
    scanProgress: ScanProgressInfo,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onCancelScan: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val requiredPermissions = remember {
        val permissions = mutableListOf<String>()
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
                permissions.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            }
            else -> {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissions.toTypedArray()
    }

    var hasPermission by remember {
        mutableStateOf(checkPermissionsGranted(context, requiredPermissions))
    }

    var permissionDeniedCount by remember { mutableStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.any { it }
        hasPermission = granted
        if (!granted) {
            permissionDeniedCount++
        } else {
            onStartScan()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        GlassTopBar(
            title = "Scan & Library Access",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AppSpacing.lg)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.md))

            if (!hasPermission) {
                PermissionRationaleCard(
                    permissionDeniedCount = permissionDeniedCount,
                    onRequestPermission = {
                        permissionLauncher.launch(requiredPermissions)
                    },
                    onOpenSettings = {
                        openAppSettings(context)
                    }
                )
            } else {
                ScanDashboardCard(
                    scanProgress = scanProgress,
                    onStartScan = onStartScan,
                    onPauseScan = onPauseScan,
                    onResumeScan = onResumeScan,
                    onCancelScan = onCancelScan
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.subScreenBottomPadding))
        }
    }
}

@Composable
private fun PermissionRationaleCard(
    permissionDeniedCount: Int,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlassIconRing(
                icon = AppIcons.PrivacySecurity,
                size = 64.dp,
                iconSize = 30.dp
            )

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            Text(
                text = "Media Access Required",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Text(
                text = "To organize, categorize, and extract text from your screenshots locally on this device, this app requires read access to your image library.",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    color = colors.textSecondary
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadii.card))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(AppRadii.card))
                    .padding(AppSpacing.md)
            ) {
                Text(
                    text = "• Local-only processing\n• No images uploaded to the cloud\n• Supports partial photo access on Android 14+",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            if (permissionDeniedCount >= 2) {
                Text(
                    text = "Permission was permanently denied. Please grant photo access in Android System Settings to proceed.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFF87171),
                        fontSize = 12.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                GlassPrimaryButton(
                    text = "Open App Settings",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                GlassPrimaryButton(
                    text = "Grant Permission",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScanDashboardCard(
    scanProgress: ScanProgressInfo,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onCancelScan: () -> Unit
) {
    val colors = LocalAppColors.current
    val isRunning = scanProgress.state.isRunning
    val isPaused = scanProgress.state.isPaused

    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlassIconRing(
                icon = when {
                    scanProgress.state == ScanState.COMPLETED -> AppIcons.Check
                    else -> AppIcons.ScanningLibrary
                },
                size = 64.dp,
                iconSize = 30.dp
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            Text(
                text = when {
                    isRunning -> if (scanProgress.phase != com.example.photo.model.ScanPhase.IDLE) scanProgress.phase.displayName else "Scanning Device Library..."
                    isPaused -> "Scan Paused"
                    scanProgress.state == ScanState.COMPLETED -> "Library Scan Complete"
                    scanProgress.state == ScanState.NO_IMAGES_FOUND -> "No Screenshots Found"
                    scanProgress.state == ScanState.CANCELLED -> "Scan Cancelled"
                    scanProgress.state == ScanState.FAILED -> "Scan Failed"
                    else -> "Ready to Scan"
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = scanProgress.statusMessage,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary
                ),
                textAlign = TextAlign.Center
            )

            if (scanProgress.currentFileName != null && isRunning) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = scanProgress.currentFileName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = colors.textPrimary
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // Progress Bar
            if (isRunning || isPaused) {
                LinearProgressIndicator(
                    progress = { scanProgress.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = colors.textPrimary,
                    trackColor = colors.surfaceElevated
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${(scanProgress.progressFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
            }

            // Stats Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                ScanStatItem(label = "Discovered", value = scanProgress.totalDiscovered.toString())
                ScanStatItem(label = "Processed", value = scanProgress.imagesProcessed.toString())
                ScanStatItem(label = "Pending", value = scanProgress.pendingAnalysis.toString())
                ScanStatItem(label = "Duplicates", value = scanProgress.duplicateImages.toString())
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                when {
                    isRunning -> {
                        GlassSecondaryButton(
                            text = "Pause",
                            onClick = onPauseScan
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        GlassSecondaryButton(
                            text = "Cancel",
                            onClick = onCancelScan,
                            isDestructive = true
                        )
                    }
                    isPaused -> {
                        GlassPrimaryButton(
                            text = "Resume",
                            onClick = onResumeScan
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        GlassSecondaryButton(
                            text = "Cancel",
                            onClick = onCancelScan,
                            isDestructive = true
                        )
                    }
                    else -> {
                        GlassPrimaryButton(
                            text = if (scanProgress.state == ScanState.COMPLETED) "Rescan Device" else "Start Scan",
                            icon = AppIcons.ScanningLibrary,
                            onClick = onStartScan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanStatItem(label: String, value: String) {
    val colors = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = colors.textSecondary
            )
        )
    }
}

private fun checkPermissionsGranted(context: Context, permissions: Array<String>): Boolean {
    return permissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    context.startActivity(intent)
}
