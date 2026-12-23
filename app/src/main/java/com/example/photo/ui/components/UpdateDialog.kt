package com.example.photo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.engine.update.GitHubUpdateManager
import com.example.photo.engine.update.UpdateUiState
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors

/**
 * Theme-aware Liquid Glass modal window for checking, downloading, and installing
 * GitHub Releases APK updates cleanly across Light, Dark, and AMOLED Black modes.
 */
@Composable
fun UpdateDialog(
    uiState: UpdateUiState,
    onUpdateNowClick: () -> Unit,
    onInstallApkClick: () -> Unit,
    onRequestInstallPermissionClick: () -> Unit,
    onRetryCheckClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onDismissClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val surfaceBg = if (colors.isDark) Color(0xFF101318) else Color(0xFFFFFFFF)
    val surfaceBorder = if (colors.isDark) Color(0x33FFFFFF) else Color(0x1F000000)
    val panelBg = if (colors.isDark) Color(0xFF171C24) else Color(0xFFF3F4F6)
    val accentGreen = if (colors.isDark) Color(0xFF22C55E) else Color(0xFF15803D)
    val shape = RoundedCornerShape(24.dp)

    Dialog(
        onDismissRequest = {
            if (uiState !is UpdateUiState.Downloading) {
                onDismissClick()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = uiState !is UpdateUiState.Downloading,
            dismissOnClickOutside = uiState !is UpdateUiState.Downloading,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect {
            if (window != null) {
                window.setDimAmount(if (colors.isDark) 0.72f else 0.45f)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    runCatching {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.setBackgroundBlurRadius(GlimpseGlassTokens.WINDOW_BLUR_RADIUS_PX)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(shape)
                .background(surfaceBg, shape)
                .border(1.dp, surfaceBorder, shape)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlassIconRing(
                        icon = AppIcons.Download,
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = if (uiState is UpdateUiState.UpdateAvailable || uiState is UpdateUiState.ReadyToInstall) {
                            accentGreen
                        } else {
                            colors.textPrimary
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = when (uiState) {
                            is UpdateUiState.Checking -> "Checking for Updates"
                            is UpdateUiState.UpToDate -> "You're Up to Date"
                            is UpdateUiState.UpdateAvailable -> "New Update Available"
                            is UpdateUiState.Downloading -> "Downloading Update"
                            is UpdateUiState.ReadyToInstall -> {
                                if (uiState.needsInstallPermission) "Permission Required" else "Update Ready to Install"
                            }
                            is UpdateUiState.Error -> "Update Check Failed"
                            UpdateUiState.Idle -> "App Update"
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = when (uiState) {
                            is UpdateUiState.Checking -> "Current v${uiState.currentVersion}"
                            is UpdateUiState.UpToDate -> "Version v${uiState.currentVersion} is the latest"
                            is UpdateUiState.UpdateAvailable ->
                                "v${uiState.currentVersion} → v${uiState.release.versionName} • ${GitHubUpdateManager.formatSizeMb(uiState.release.apkSizeBytes)}"
                            is UpdateUiState.Downloading ->
                                "v${uiState.release.versionName} • ${GitHubUpdateManager.formatSizeMb(uiState.totalBytes)}"
                            is UpdateUiState.ReadyToInstall ->
                                "v${uiState.release.versionName} • Downloaded"
                            is UpdateUiState.Error -> "Current v${uiState.currentVersion}"
                            UpdateUiState.Idle -> ""
                        }
                        if (sub.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = if (uiState is UpdateUiState.UpdateAvailable) accentGreen else colors.textSecondary,
                                    fontWeight = if (uiState is UpdateUiState.UpdateAvailable) FontWeight.Medium else FontWeight.Normal
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Body Content
                when (uiState) {
                    is UpdateUiState.Checking -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Contacting GitHub Releases...",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }

                    is UpdateUiState.UpToDate -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = accentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Glimpse v${uiState.currentVersion} matches the latest release on GitHub.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }

                    is UpdateUiState.UpdateAvailable -> {
                        Text(
                            text = "What's New (${uiState.release.releaseName})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val blocks = androidx.compose.runtime.remember(uiState.release.releaseNotes) {
                            parseChangelog(uiState.release.releaseNotes)
                        }
                        val codeBg = if (colors.isDark) Color(0x26FFFFFF) else Color(0x14000000)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp, max = 210.dp)
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .border(1.dp, surfaceBorder, RoundedCornerShape(AppRadii.card))
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                blocks.forEachIndexed { idx, block ->
                                    when (block) {
                                        is ChangelogBlock.Heading -> {
                                            Text(
                                                text = formatInlineMarkdown(block.text, boldColor = colors.textPrimary, codeBgColor = codeBg),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accentGreen
                                                ),
                                                modifier = Modifier.padding(top = if (idx == 0) 0.dp else 6.dp)
                                            )
                                        }
                                        is ChangelogBlock.Bullet -> {
                                            Row(verticalAlignment = Alignment.Top) {
                                                Text(
                                                    text = "• ",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 13.sp,
                                                        lineHeight = 19.sp,
                                                        color = colors.textSecondary
                                                    )
                                                )
                                                Text(
                                                    text = formatInlineMarkdown(block.text, boldColor = colors.textPrimary, codeBgColor = codeBg),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 13.sp,
                                                        lineHeight = 19.sp,
                                                        color = colors.textSecondary
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        is ChangelogBlock.Paragraph -> {
                                            Text(
                                                text = formatInlineMarkdown(block.text, boldColor = colors.textPrimary, codeBgColor = codeBg),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 13.sp,
                                                    lineHeight = 19.sp,
                                                    color = colors.textSecondary
                                                )
                                            )
                                        }
                                        is ChangelogBlock.Image -> Unit
                                    }
                                }
                            }
                        }
                    }

                    is UpdateUiState.Downloading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading ${uiState.release.apkAssetName}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${uiState.progressPercent}%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentGreen
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (uiState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = accentGreen,
                                trackColor = if (colors.isDark) Color(0x33FFFFFF) else Color(0x1F000000),
                                strokeCap = StrokeCap.Round
                            )
                            if (uiState.totalBytes > 0L) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${GitHubUpdateManager.formatSizeMb(uiState.downloadedBytes)} / ${GitHubUpdateManager.formatSizeMb(uiState.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                )
                            }
                        }
                    }

                    is UpdateUiState.ReadyToInstall -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = if (uiState.needsInstallPermission) {
                                    "Allow \"Install unknown apps\" for Glimpse in system settings. Installation will resume automatically when you return."
                                } else {
                                    "The update package (${uiState.release.apkAssetName}) has finished downloading and is ready to install."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }

                    is UpdateUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(panelBg)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = uiState.message,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }

                    UpdateUiState.Idle -> Unit
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (uiState) {
                        is UpdateUiState.Checking -> {
                            SecondaryDialogPill(
                                label = "Close",
                                onClick = onDismissClick
                            )
                        }

                        is UpdateUiState.UpToDate -> {
                            SecondaryDialogPill(
                                label = "Check Again",
                                onClick = onRetryCheckClick
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            PrimaryDialogPill(
                                label = "Close",
                                onClick = onDismissClick
                            )
                        }

                        is UpdateUiState.UpdateAvailable -> {
                            SecondaryDialogPill(
                                label = "Not Now",
                                onClick = onDismissClick
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            PrimaryDialogPill(
                                label = "Update Now",
                                onClick = onUpdateNowClick
                            )
                        }

                        is UpdateUiState.Downloading -> {
                            SecondaryDialogPill(
                                label = "Cancel",
                                onClick = onCancelDownloadClick
                            )
                        }

                        is UpdateUiState.ReadyToInstall -> {
                            SecondaryDialogPill(
                                label = "Not Now",
                                onClick = onDismissClick
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            if (uiState.needsInstallPermission) {
                                PrimaryDialogPill(
                                    label = "Allow & Install",
                                    onClick = onRequestInstallPermissionClick
                                )
                            } else {
                                PrimaryDialogPill(
                                    label = "Install Now",
                                    onClick = onInstallApkClick
                                )
                            }
                        }

                        is UpdateUiState.Error -> {
                            SecondaryDialogPill(
                                label = "Close",
                                onClick = onDismissClick
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            PrimaryDialogPill(
                                label = "Retry",
                                onClick = onRetryCheckClick
                            )
                        }

                        UpdateUiState.Idle -> {
                            PrimaryDialogPill(
                                label = "Close",
                                onClick = onDismissClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryDialogPill(
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.primaryButtonFill, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryButtonContent
            )
        )
    }
}

@Composable
private fun SecondaryDialogPill(
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val border = if (colors.isDark) Color(0x2EFFFFFF) else Color(0x1F000000)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
        )
    }
}
