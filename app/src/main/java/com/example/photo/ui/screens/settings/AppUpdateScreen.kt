package com.example.photo.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.BuildConfig
import com.example.photo.engine.update.GitHubReleaseInfo
import com.example.photo.engine.update.GitHubUpdateManager
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.engine.update.UpdateUiState
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatLastCheckedLabel(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return "Never checked"
    val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
    return when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> {
            val mins = (diffMs / 60_000L).toInt().coerceAtLeast(1)
            if (mins == 1) "1 minute ago" else "$mins minutes ago"
        }
        diffMs < 86_400_000L -> {
            val hrs = (diffMs / 3_600_000L).toInt().coerceAtLeast(1)
            if (hrs == 1) "1 hour ago" else "$hrs hours ago"
        }
        else -> SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(timestampMs))
    }
}

internal fun formatDownloadSpeedLabel(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    return if (bytesPerSec >= 1024L * 1024L) {
        String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
    } else {
        String.format(Locale.US, "%d KB/s", (bytesPerSec / 1024L).coerceAtLeast(1L))
    }
}

internal fun formatPublishedDateLabel(isoTimestamp: String?): String? {
    if (isoTimestamp.isNullOrBlank()) return null
    val rawDate = isoTimestamp.substringBefore('T').trim()
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rawDate)
        if (parsed != null) SimpleDateFormat("MMM d, yyyy", Locale.US).format(parsed) else rawDate
    }.getOrDefault(rawDate)
}

/**
 * Full-page Frosted Liquid Glass App Update screen (`Settings -> App Update`),
 * replacing the legacy modal popup with live GitHub Releases inspection, release notes,
 * APK download & install progress, graceful empty-release state, and update channel toggles.
 */
@Composable
fun AppUpdateScreen(
    uiState: UpdateUiState,
    availableUpdate: GitHubReleaseInfo?,
    autoCheckEnabled: Boolean,
    includePreReleaseEnabled: Boolean,
    lastCheckedAtMs: Long,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleIncludePreRelease: (Boolean) -> Unit,
    onCheckForUpdatesClick: () -> Unit,
    onDownloadAndInstallClick: () -> Unit,
    onInstallApkClick: () -> Unit,
    onRequestInstallPermissionClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f
    val accentGreen = if (isDarkSurface) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val accentBlue = if (isDarkSurface) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val accentAmber = if (isDarkSurface) Color(0xFFFBBF24) else Color(0xFFD97706)
    val channelLabel = if (includePreReleaseEnabled) "Beta Channel" else "Stable Channel"

    val activeRelease: GitHubReleaseInfo? = when (uiState) {
        is UpdateUiState.UpdateAvailable -> uiState.release
        is UpdateUiState.Downloading -> uiState.release
        is UpdateUiState.ReadyToInstall -> uiState.release
        is UpdateUiState.UpToDate -> uiState.release
        is UpdateUiState.Error -> uiState.release
        else -> availableUpdate
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "App Update",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = 8.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Version & Live GitHub Releases Status Card
            item(key = "hero_version_card") {
                val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, cardShape)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        GlassIconRing(
                            icon = when (uiState) {
                                is UpdateUiState.UpdateAvailable,
                                is UpdateUiState.Downloading,
                                is UpdateUiState.ReadyToInstall -> Icons.Rounded.SystemUpdate
                                is UpdateUiState.Error -> Icons.Rounded.WifiOff
                                else -> AppIcons.Download
                            },
                            size = 52.dp,
                            iconSize = 24.dp,
                            tint = when (uiState) {
                                is UpdateUiState.UpdateAvailable,
                                is UpdateUiState.Downloading,
                                is UpdateUiState.ReadyToInstall -> accentGreen
                                is UpdateUiState.Error -> accentAmber
                                else -> accentBlue
                            }
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Glimpse",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = accentBlue.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.38f))
                                ) {
                                    Text(
                                        text = channelLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = accentBlue,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Installed version v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

                    // Live Status Banner + Primary Action
                    when (uiState) {
                        is UpdateUiState.Checking -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.surfaceElevated)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp,
                                    color = accentBlue
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Checking GitHub Releases...",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = "Looking up ${UpdateConfig.GITHUB_OWNER}/${UpdateConfig.GITHUB_REPO}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    )
                                }
                            }
                        }

                        is UpdateUiState.UpdateAvailable -> {
                            val rel = uiState.release
                            val dateLabel = formatPublishedDateLabel(rel.publishedAt)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentGreen.copy(alpha = 0.12f))
                                    .border(1.dp, accentGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NewReleases,
                                        contentDescription = null,
                                        tint = accentGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "New Update Available • v${rel.versionName}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = accentGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                val metaParts = buildList {
                                    add(rel.tagName)
                                    if (!dateLabel.isNullOrBlank()) add(dateLabel)
                                    if (rel.apkSizeBytes > 0L) add(GitHubUpdateManager.formatSizeMb(rel.apkSizeBytes))
                                    if (rel.isPreRelease) add("Pre-release")
                                }.joinToString(" • ")
                                Text(
                                    text = metaParts,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                )
                            }

                            Button(
                                onClick = onDownloadAndInstallClick,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentGreen,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = "Download & Install Update",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        is UpdateUiState.Downloading -> {
                            val totalStr = GitHubUpdateManager.formatSizeMb(uiState.totalBytes)
                            val doneStr = GitHubUpdateManager.formatSizeMb(uiState.downloadedBytes)
                            val speedStr = formatDownloadSpeedLabel(uiState.speedBytesPerSec)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.surfaceElevated)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Downloading v${uiState.release.versionName}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = "${uiState.progressPercent}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = accentGreen,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (uiState.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = accentGreen,
                                    trackColor = colors.border
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$doneStr / $totalStr",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = colors.textSecondary,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    if (speedStr.isNotBlank()) {
                                        Text(
                                            text = speedStr,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = accentBlue,
                                                fontWeight = FontWeight.Medium,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onCancelDownloadClick,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Text("Cancel Download", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        is UpdateUiState.ReadyToInstall -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentGreen.copy(alpha = 0.12f))
                                    .border(1.dp, accentGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (uiState.needsInstallPermission) {
                                        "Allow App Installs Required"
                                    } else {
                                        "Update Ready to Install • v${uiState.release.versionName}"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = accentGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = if (uiState.needsInstallPermission) {
                                        "Grant permission to install packages from Glimpse, then tap Install APK."
                                    } else {
                                        "APK verified and ready via Android Package Installer."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                )
                            }

                            Button(
                                onClick = {
                                    if (uiState.needsInstallPermission) onRequestInstallPermissionClick()
                                    else onInstallApkClick()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentGreen,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = if (uiState.needsInstallPermission) "Allow App Installs" else "Install APK",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        is UpdateUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentAmber.copy(alpha = 0.12f))
                                    .border(1.dp, accentAmber.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Couldn't Reach GitHub Releases",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = accentAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                )
                            }

                            Button(
                                onClick = onCheckForUpdatesClick,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Check Again", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        is UpdateUiState.UpToDate,
                        UpdateUiState.Idle -> {
                            val isNoReleasesYet = (uiState as? UpdateUiState.UpToDate)?.noPublishedReleases == true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentGreen.copy(alpha = 0.10f))
                                    .border(1.dp, accentGreen.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isNoReleasesYet) Icons.Rounded.CloudDone else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = accentGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "You're on the Latest Build (v${BuildConfig.VERSION_NAME})",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = if (isNoReleasesYet) {
                                            "No public releases published on GitHub yet"
                                        } else {
                                            "Your installation matches the latest GitHub release"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    )
                                }
                            }

                            Button(
                                onClick = onCheckForUpdatesClick,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Check for Updates", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // 2. Release Notes / Changelog Card
            item(key = "release_notes_card") {
                val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, cardShape)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (activeRelease != null) "What's New • ${activeRelease.releaseName}" else "What's New • v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val relDate = formatPublishedDateLabel(activeRelease?.publishedAt)
                        if (!relDate.isNullOrBlank()) {
                            Text(
                                text = relDate,
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

                    val rawNotes = activeRelease?.releaseNotes ?: buildString {
                        appendLine("• Unified Pro Video Player with Hardware/Software decoder switching, Audio & Subtitles suite, and 12s auto-hide HUD.")
                        appendLine("• On-Device AI Face Clustering with pinned My Face slot, hold-to-merge gestures, and complete offline search.")
                        appendLine("• Non-destructive Photo & Video Editors, Encrypted Portable Backup & Restore, and Frosted Liquid Glass UI.")
                    }.trim()
                    RichReleaseNotesContent(rawNotes = rawNotes)
                }
            }

            // 3. Update Preferences & GitHub Releases Card
            item(key = "update_preferences_card") {
                val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, cardShape)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Update Preferences",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Auto-check for updates",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Quietly check GitHub Releases in the background on launch",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            )
                        }
                        GlassToggle(
                            checked = autoCheckEnabled,
                            onCheckedChange = onToggleAutoCheck
                        )
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Include pre-release / beta builds",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Opt in to early beta builds alongside stable GitHub releases",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            )
                        }
                        GlassToggle(
                            checked = includePreReleaseEnabled,
                            onCheckedChange = onToggleIncludePreRelease
                        )
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Last checked",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 12.5.sp
                            )
                        )
                        Text(
                            text = formatLastCheckedLabel(lastCheckedAtMs),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .clickable {
                                val targetUrl = activeRelease?.htmlUrl?.takeIf { it.isNotBlank() }
                                    ?: UpdateConfig.RELEASES_PAGE_URL
                                val opened = runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                    true
                                }.getOrDefault(false)
                                if (!opened) {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "View Releases on GitHub",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "https://github.com/${UpdateConfig.GITHUB_OWNER}/${UpdateConfig.GITHUB_REPO}/releases",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = accentBlue,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open GitHub Releases",
                            tint = accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

internal sealed interface RichNoteBlock {
    data class Heading(val text: String) : RichNoteBlock
    data class Bullet(val text: String, val isSubBullet: Boolean) : RichNoteBlock
    data class Paragraph(val text: String) : RichNoteBlock
    data class CodeBlock(val code: String) : RichNoteBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TextAlign>,
        val rows: List<List<String>>
    ) : RichNoteBlock
}

private val APP_UPDATE_HTML_IMG_REGEX =
    """<img[^>]+src=["'](https?://[^"']+)["'][^>]*>""".toRegex(RegexOption.IGNORE_CASE)
private val APP_UPDATE_MD_IMG_REGEX =
    """!\[.*?]\((https?://[^)\s]+)\)""".toRegex()
private val APP_UPDATE_BR_REGEX = """<br\s*/?>""".toRegex(RegexOption.IGNORE_CASE)
private val APP_UPDATE_HTML_TAG_REGEX = """<[^>]+>""".toRegex()
private val APP_UPDATE_INLINE_REGEX =
    """`([^`]+)`|\*\*((?:(?!\*\*).)+)\*\*|(?<!\*)\*([^*\n]+)\*(?!\*)|\[([^\]]+)]\((https?://[^)\s]+)\)""".toRegex()
private val APP_UPDATE_TABLE_SEP_CELL = """^:?-+:?$""".toRegex()

internal fun isMarkdownTableSeparatorLine(line: String): Boolean {
    val cells = splitMarkdownTableRow(line)
    return cells.isNotEmpty() && cells.all { it.matches(APP_UPDATE_TABLE_SEP_CELL) }
}

internal fun splitMarkdownTableRow(line: String): List<String> {
    val trimmed = line.trim()
    if (!trimmed.contains('|')) return emptyList()
    val stripped = trimmed.removePrefix("|").removeSuffix("|")
    return stripped.split('|').map { it.trim() }
}

private fun parseColumnAlignment(separatorCell: String): TextAlign = when {
    separatorCell.startsWith(":") && separatorCell.endsWith(":") -> TextAlign.Center
    separatorCell.endsWith(":") -> TextAlign.End
    else -> TextAlign.Start
}

/** Parses GitHub release Markdown into structured blocks (headings, bullets, tables, code blocks) and preview URLs. */
internal fun parseRichReleaseNotes(rawBody: String): Pair<List<RichNoteBlock>, List<String>> {
    val blocks = mutableListOf<RichNoteBlock>()
    val imageUrls = mutableListOf<String>()

    val normalized = rawBody.replace(APP_UPDATE_BR_REGEX, "\n")
    val lines = normalized.lines()
    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code blocks (``` ... ```)
        if (trimmed.startsWith("```")) {
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++ // consume closing fence
            if (codeLines.isNotEmpty()) {
                blocks.add(RichNoteBlock.CodeBlock(codeLines.joinToString("\n")))
            }
            continue
        }

        // Markdown tables: header row | separator row (:---) | 1+ body rows
        if (trimmed.startsWith("|") && i + 1 < lines.size && isMarkdownTableSeparatorLine(lines[i + 1])) {
            val headers = splitMarkdownTableRow(trimmed)
            val alignments = splitMarkdownTableRow(lines[i + 1]).map(::parseColumnAlignment)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size) {
                val rowTrim = lines[i].trim()
                if (!rowTrim.startsWith("|") || rowTrim.isEmpty()) break
                val cells = splitMarkdownTableRow(rowTrim)
                if (cells.isNotEmpty()) {
                    rows.add(
                        List(headers.size) { col -> cells.getOrElse(col) { "" } }
                    )
                }
                i++
            }
            if (headers.isNotEmpty() && rows.isNotEmpty()) {
                blocks.add(RichNoteBlock.Table(headers, alignments, rows))
            }
            continue
        }

        val htmlImgs = APP_UPDATE_HTML_IMG_REGEX.findAll(trimmed).map { it.groupValues[1] }.toList()
        val mdImgs = APP_UPDATE_MD_IMG_REGEX.findAll(trimmed).map { it.groupValues[1] }.toList()
        if (htmlImgs.isNotEmpty() || mdImgs.isNotEmpty()) {
            imageUrls.addAll(htmlImgs)
            imageUrls.addAll(mdImgs)
            val rest = trimmed
                .replace(APP_UPDATE_HTML_IMG_REGEX, "")
                .replace(APP_UPDATE_MD_IMG_REGEX, "")
                .replace(APP_UPDATE_HTML_TAG_REGEX, "")
                .trim()
            if (rest.isNotEmpty()) {
                blocks.add(RichNoteBlock.Paragraph(rest))
            }
            i++
            continue
        }

        if (trimmed.matches("""^(-{3,}|\*{3,})$""".toRegex())) {
            i++
            continue
        }

        val cleaned = trimmed.replace(APP_UPDATE_HTML_TAG_REGEX, "").trim()
        if (cleaned.isEmpty()) {
            i++
            continue
        }

        when {
            cleaned.startsWith("#") -> {
                val h = cleaned.replace("""^#+\s*""".toRegex(), "").trim()
                if (h.isNotEmpty()) blocks.add(RichNoteBlock.Heading(h))
            }
            rawLine.startsWith("  - ") || rawLine.startsWith("  * ") ||
                cleaned.startsWith("o ") || cleaned.startsWith("◦ ") -> {
                val text = cleaned
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("o ")
                    .removePrefix("◦ ")
                    .trim()
                if (text.isNotEmpty()) blocks.add(RichNoteBlock.Bullet(text, isSubBullet = true))
            }
            cleaned.startsWith("- ") || cleaned.startsWith("* ") || cleaned.startsWith("• ") -> {
                val text = cleaned
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .trim()
                if (text.isNotEmpty()) blocks.add(RichNoteBlock.Bullet(text, isSubBullet = false))
            }
            else -> {
                blocks.add(RichNoteBlock.Paragraph(cleaned))
            }
        }
        i++
    }
    return blocks to imageUrls.distinct()
}

private fun formatInlineMarkdown(
    text: String,
    boldColor: Color,
    codeBgColor: Color,
    baseBold: Boolean = false
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in APP_UPDATE_INLINE_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val codeGroup = match.groups[1]?.value
        val boldGroup = match.groups[2]?.value
        val italicGroup = match.groups[3]?.value
        val linkLabel = match.groups[4]?.value
        when {
            codeGroup != null -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                        color = boldColor,
                        fontWeight = if (baseBold) FontWeight.Bold else FontWeight.Medium
                    )
                )
                append(" $codeGroup ")
                pop()
            }
            boldGroup != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor))
                append(formatInlineMarkdown(boldGroup, boldColor, codeBgColor, baseBold = true))
                pop()
            }
            italicGroup != null -> {
                pushStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
                append(formatInlineMarkdown(italicGroup, boldColor, codeBgColor, baseBold = baseBold))
                pop()
            }
            linkLabel != null -> {
                pushStyle(
                    SpanStyle(
                        color = boldColor,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                    )
                )
                append(linkLabel)
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

@Composable
private fun MarkdownTableCard(
    table: RichNoteBlock.Table,
    boldColor: Color,
    textColor: Color,
    codeBg: Color,
    headerBgOverride: Color? = null,
    surfaceBgOverride: Color? = null,
    borderColorOverride: Color? = null
) {
    val colors = LocalAppColors.current
    val headerBg = headerBgOverride ?: if (colors.isDark) Color(0x1EFFFFFF) else Color(0x0D000000)
    val surfaceBg = surfaceBgOverride ?: colors.surfaceElevated.copy(alpha = 0.55f)
    val borderColor = borderColorOverride ?: colors.border.copy(alpha = 0.85f)
    val dividerColor = borderColorOverride?.copy(alpha = 0.5f) ?: colors.border.copy(alpha = 0.6f)
    val useHorizontalScroll = table.headers.size > 3
    val colWeights = remember(table.headers) {
        if (table.headers.size == 2) listOf(1.15f, 1f) else List(table.headers.size) { 1f }
    }

    val tableContent: @Composable () -> Unit = {
        Column(modifier = if (useHorizontalScroll) Modifier else Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                table.headers.forEachIndexed { colIndex, header ->
                    val align = table.alignments.getOrElse(colIndex) { TextAlign.Start }
                    val cellMod = if (useHorizontalScroll) {
                        Modifier.width(150.dp).padding(end = 8.dp)
                    } else {
                        Modifier.weight(colWeights[colIndex]).padding(end = 8.dp)
                    }
                    Text(
                        text = formatInlineMarkdown(header, boldColor, codeBg, baseBold = true),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = boldColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = align
                        ),
                        modifier = cellMod
                    )
                }
            }
            table.rows.forEach { row ->
                HorizontalDivider(color = dividerColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    row.forEachIndexed { colIndex, cell ->
                        val align = table.alignments.getOrElse(colIndex) { TextAlign.Start }
                        val cellMod = if (useHorizontalScroll) {
                            Modifier.width(150.dp).padding(end = 8.dp)
                        } else {
                            Modifier.weight(colWeights[colIndex]).padding(end = 8.dp)
                        }
                        Text(
                            text = formatInlineMarkdown(cell, boldColor, codeBg),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = textColor,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                textAlign = align
                            ),
                            modifier = cellMod
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(surfaceBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        if (useHorizontalScroll) {
            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                tableContent()
            }
        } else {
            tableContent()
        }
    }
}

@Composable
internal fun RichReleaseNotesContent(
    rawNotes: String,
    headingColor: Color? = null,
    boldColor: Color? = null,
    textColor: Color? = null,
    codeBgOverride: Color? = null,
    tableHeaderBgOverride: Color? = null,
    tableSurfaceBgOverride: Color? = null,
    borderColorOverride: Color? = null,
    showImages: Boolean = true
) {
    val colors = LocalAppColors.current
    val resolvedBold = boldColor ?: colors.textPrimary
    val resolvedHeading = headingColor ?: resolvedBold
    val resolvedText = textColor ?: colors.textSecondary
    val (blocks, imageUrls) = remember(rawNotes) { parseRichReleaseNotes(rawNotes) }
    val codeBg = codeBgOverride ?: if (colors.isDark) Color(0x26FFFFFF) else Color(0x14000000)
    val resolvedBorder = borderColorOverride ?: colors.border.copy(alpha = 0.6f)
    var fullscreenImageUrl by remember { mutableStateOf<String?>(null) }

    fullscreenImageUrl?.let { url ->
        Dialog(
            onDismissRequest = { fullscreenImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xDD000000))
                    .clickable { fullscreenImageUrl = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = "Release preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is RichNoteBlock.Heading -> {
                    Text(
                        text = formatInlineMarkdown(block.text, resolvedHeading, codeBg, baseBold = true),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = resolvedHeading,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(
                            top = if (index == 0) 2.dp else 10.dp,
                            bottom = 2.dp
                        )
                    )
                }
                is RichNoteBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (block.isSubBullet) 24.dp else 12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (block.isSubBullet) "◦" else "•",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = resolvedText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier.width(12.dp)
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, resolvedBold, codeBg),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = resolvedText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is RichNoteBlock.Paragraph -> {
                    Text(
                        text = formatInlineMarkdown(block.text, resolvedBold, codeBg),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = resolvedText,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    )
                }
                is RichNoteBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(codeBg)
                            .border(1.dp, resolvedBorder, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = resolvedBold,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        )
                    }
                }
                is RichNoteBlock.Table -> {
                    MarkdownTableCard(
                        table = block,
                        boldColor = resolvedBold,
                        textColor = resolvedText,
                        codeBg = codeBg,
                        headerBgOverride = tableHeaderBgOverride,
                        surfaceBgOverride = tableSurfaceBgOverride,
                        borderColorOverride = borderColorOverride
                    )
                }
            }
        }

        if (showImages && imageUrls.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Previews",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                imageUrls.forEach { imgUrl ->
                    var failed by remember(imgUrl) { mutableStateOf(false) }
                    var naturalRatio by remember(imgUrl) { mutableStateOf<Float?>(null) }
                    if (!failed) {
                        val effectiveRatio = (naturalRatio ?: (16f / 9f)).coerceIn(0.42f, 3.0f)
                        val isPortrait = effectiveRatio < 0.95f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isPortrait) {
                                        Modifier.padding(horizontal = 24.dp)
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (isPortrait) {
                                            Modifier.heightIn(max = 380.dp).aspectRatio(effectiveRatio)
                                        } else {
                                            Modifier.fillMaxWidth().aspectRatio(effectiveRatio)
                                        }
                                    )
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                                    .clickable { fullscreenImageUrl = imgUrl },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = imgUrl,
                                    contentDescription = "Release screenshot preview",
                                    contentScale = ContentScale.Fit,
                                    onSuccess = { state ->
                                        val size = state.painter.intrinsicSize
                                        if (size.width > 0f && size.height > 0f) {
                                            naturalRatio = size.width / size.height
                                        }
                                    },
                                    onError = { failed = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
