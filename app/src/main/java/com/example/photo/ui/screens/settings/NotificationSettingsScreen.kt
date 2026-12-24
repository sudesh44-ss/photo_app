package com.example.photo.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.data.BadgeMode
import com.example.photo.data.NotificationPreferences
import com.example.photo.data.NotificationToggleKey
import com.example.photo.engine.service.NotificationHelper
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * Full Frosted Liquid Glass Notification Settings Screen across Light & AMOLED Dark modes.
 * Controls master switch, system notification permission state, granular alert categories,
 * unread bell badge dot, and OS notification channel settings.
 */
@Composable
fun NotificationSettingsScreen(
    preferences: NotificationPreferences,
    onToggleChange: (NotificationToggleKey, Boolean) -> Unit,
    onBadgeModeChange: (BadgeMode) -> Unit = { mode ->
        onToggleChange(NotificationToggleKey.BADGE_DOT, mode != BadgeMode.OFF)
    },
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalAppColors.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f

    var systemNotificationsEnabled by remember {
        mutableStateOf(isSystemNotificationsEnabled(context))
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        systemNotificationsEnabled = isSystemNotificationsEnabled(context)
        if (!systemNotificationsEnabled) {
            openSystemNotificationSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemNotificationsEnabled = isSystemNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val masterEnabled = preferences.masterEnabled
    val categoryAlpha = if (masterEnabled) 1f else 0.48f

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Notifications",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.bottomScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!systemNotificationsEnabled) {
                item(key = "system_permission_warning") {
                    val warningAccent = if (isDarkSurface) Color(0xFFF59E0B) else Color(0xFFD97706)
                    val warnShape = RoundedCornerShape(AppRadii.cardLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(warnShape)
                            .background(warningAccent.copy(alpha = if (isDarkSurface) 0.14f else 0.10f))
                            .border(1.dp, warningAccent.copy(alpha = 0.40f), warnShape)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(warningAccent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = warningAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "System Notifications Blocked",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = "Allow notifications in Android Settings to receive scan and memory alerts.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openSystemNotificationSettings(context)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = warningAccent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Enable",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }

            // 1. Master Switch Card
            item(key = "master_notification_control") {
                NotificationSectionCard(title = "Master Control") {
                    NotificationToggleRow(
                        title = "Allow Notifications",
                        subtitle = if (masterEnabled) {
                            "Receive in-app and system alerts for new activity"
                        } else {
                            "All Glimpse notifications and alerts are paused"
                        },
                        checked = masterEnabled,
                        enabled = true,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.MASTER, it) }
                    )
                }
            }

            // 2. Alert Categories Card
            item(key = "notification_categories") {
                NotificationSectionCard(
                    title = "Alert Categories",
                    modifier = Modifier.alpha(categoryAlpha)
                ) {
                    NotificationToggleRow(
                        title = "New People Detected",
                        subtitle = "Alerts when new face clusters are ready to name",
                        checked = preferences.newPeopleEnabled && preferences.peopleAndMoments,
                        enabled = masterEnabled,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.NEW_PEOPLE, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    NotificationToggleRow(
                        title = "Scan & AI Indexing",
                        subtitle = "Progress updates during library discovery & categorization",
                        checked = preferences.scanProgressEnabled && preferences.autoOrganization,
                        enabled = masterEnabled,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.SCAN_PROGRESS, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    NotificationToggleRow(
                        title = "Moments & Highlights",
                        subtitle = "Daily memory summaries and suggested collections",
                        checked = preferences.momentsEnabled && preferences.peopleAndMoments,
                        enabled = masterEnabled,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.MOMENTS, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    NotificationToggleRow(
                        title = "Storage & Compression Tips",
                        subtitle = "Alerts for large 3+ MB photos & duplicate cleanup",
                        checked = preferences.storageTipsEnabled && preferences.duplicatesAndCleanup,
                        enabled = masterEnabled,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.STORAGE_TIPS, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    NotificationToggleRow(
                        title = "Cloud Sync & Backups",
                        subtitle = "Google Drive sync status and backup confirmations",
                        checked = preferences.cloudBackupEnabled && preferences.importsAndExports,
                        enabled = masterEnabled,
                        onCheckedChange = { onToggleChange(NotificationToggleKey.CLOUD_BACKUP, it) }
                    )
                }
            }

            // 2b. Playful Reminders & Glimpse Special Mode Card
            item(key = "playful_reminders_section") {
                var playfulEnabled by remember(context) {
                    mutableStateOf(com.example.photo.engine.notifications.PlayfulNotificationPrefs.isPlayfulEnabled(context))
                }
                var specialModeEnabled by remember(context) {
                    mutableStateOf(com.example.photo.engine.notifications.PlayfulNotificationPrefs.isSpecialModeEnabled(context))
                }
                NotificationSectionCard(
                    title = "Playful Reminders",
                    modifier = Modifier.alpha(categoryAlpha)
                ) {
                    NotificationToggleRow(
                        title = "Playful Reminders",
                        subtitle = "Occasional friendly single-line nudges (quiet 10 PM – 9 AM)",
                        checked = playfulEnabled,
                        enabled = masterEnabled,
                        onCheckedChange = { enabled ->
                            playfulEnabled = enabled
                            com.example.photo.engine.notifications.PlayfulNotificationPrefs.setPlayfulEnabled(context, enabled)
                            if (enabled) {
                                com.example.photo.engine.notifications.PlayfulReminderWorker.schedule(context)
                            }
                        }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    NotificationToggleRow(
                        title = "Glimpse Special Mode",
                        subtitle = "Unlocks more frequent witty, naraz, savage & filmy notifications.",
                        checked = specialModeEnabled && playfulEnabled,
                        enabled = masterEnabled && playfulEnabled,
                        onCheckedChange = { enabled ->
                            specialModeEnabled = enabled
                            com.example.photo.engine.notifications.PlayfulNotificationPrefs.setSpecialModeEnabled(context, enabled)
                        }
                    )
                }
            }

            // 3. Badge Style Card (Dot | Count | Off + Live Mini-Preview)
            item(key = "notification_badge_style") {
                val activeBadgeMode = preferences.badgeMode
                val accentColor = if (isDarkSurface) Color(0xFF38BDF8) else Color(0xFF0284C7)

                NotificationSectionCard(title = "Badge Style") {
                    Text(
                        text = "Choose how unread alerts appear on the Home bell icon and supported Android launcher app icons.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BadgeMode.entries.forEach { mode ->
                            val selected = activeBadgeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (selected) accentColor else Color.Transparent)
                                    .clickable { onBadgeModeChange(mode) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (selected) Color.White else colors.textSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Live Mini-Preview (In-App Bell + App Launcher Badge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceElevated.copy(alpha = 0.72f))
                            .border(1.dp, colors.border.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Preview (${activeBadgeMode.label})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = when (activeBadgeMode) {
                                    BadgeMode.DOT -> "Subtle glowing accent dot on bell & launcher"
                                    BadgeMode.COUNT -> "Exact unread count (1–99+) on bell & launcher"
                                    BadgeMode.OFF -> "Unread dots and launcher counts hidden"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Mini Home Bell Preview
                            Box(contentAlignment = Alignment.TopEnd) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.cardFill)
                                        .border(1.dp, colors.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Bell,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                when (activeBadgeMode) {
                                    BadgeMode.DOT -> Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp, end = 2.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(accentColor)
                                    )
                                    BadgeMode.COUNT -> Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 16.dp)
                                            .height(16.dp)
                                            .clip(CircleShape)
                                            .background(accentColor)
                                            .border(1.dp, Color.White, CircleShape)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "3",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                    BadgeMode.OFF -> Unit
                                }
                            }
                        }
                    }
                }
            }

            // 4. System Notification Channels Shortcut Card
            item(key = "notification_display_and_os") {
                NotificationSectionCard(title = "System") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { openSystemNotificationSettings(context) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "System Notification Channels",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = "Sound, vibration, lock-screen & Android banner settings",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        )
        Spacer(modifier = Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp,
                    color = colors.textSecondary
                )
            )
        }
        GlassToggle(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange(it) }
        )
    }
}

private fun isSystemNotificationsEnabled(context: Context): Boolean = try {
    NotificationManagerCompat.from(context).areNotificationsEnabled()
} catch (_: Exception) {
    NotificationHelper.hasNotificationPermission(context)
}

private fun openSystemNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
