package com.example.photo.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.viewmodel.MainViewModel

/**
 * AMOLED Liquid Glass Scanning & Library Settings Screen (Settings -> Scanning & Library).
 *
 * Implements:
 * - Scanning Preferences card (Auto-detect screenshots, Include non-screenshot images)
 * - Scan Execution card ("Trigger Deep Rescan")
 * - Library Overview section (Indexed, Screenshots, and Categories live metric cards)
 *   rendered directly below the Scan Execution card.
 */
@Composable
fun ScanningLibraryScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    val autoDetect by viewModel.autoDetectScreenshots.collectAsState()
    val includeNonScreenshots by viewModel.includeNonScreenshots.collectAsState()
    val autoIndexNotifications by viewModel.autoIndexNotifications.collectAsState()
    val notifyOnNewCategories by viewModel.notifyOnNewCategories.collectAsState()
    val notifyOnNewScreenshots by viewModel.notifyOnNewScreenshots.collectAsState()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }
    val activeItems by viewModel.activeItems.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val scanStageRates by viewModel.scanStageRates.collectAsState()

    val indexedCount = activeItems.size
    val screenshotsCount = remember(activeItems) { activeItems.count { it.isScreenshot } }
    val categoriesCount = remember(categories) { categories.count { !it.isHidden } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Scanning & Library",
            onBackClick = onBackClick
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.bottomScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
            modifier = Modifier.fillMaxSize()
        ) {
            // Scanning Preferences
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.cardLarge))
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(AppRadii.cardLarge))
                        .padding(AppSpacing.lg)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = "Scanning Preferences",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-detect new screenshots",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = "Automatically index new screenshots saved to device storage",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            GlassToggle(
                                checked = autoDetect,
                                onCheckedChange = { viewModel.setAutoDetectScreenshots(it) }
                            )
                        }
                        HorizontalDivider(color = colors.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Include non-screenshot images",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = "Also index camera photos and downloaded graphics during scan",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            GlassToggle(
                                checked = includeNonScreenshots,
                                onCheckedChange = { viewModel.setIncludeNonScreenshots(it) }
                            )
                        }
                    }
                }
            }

            // Smart Notifications
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.cardLarge))
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(AppRadii.cardLarge))
                        .padding(AppSpacing.lg)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = "Smart Notifications",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Index Notifications",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = "Alert when background indexing organizes screenshots or discovers folders",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            GlassToggle(
                                checked = autoIndexNotifications,
                                onCheckedChange = { enabled ->
                                    viewModel.setAutoIndexNotifications(enabled)
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                        HorizontalDivider(color = colors.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notify on New Categories",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = "Show alerts when a new smart category is auto-discovered",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            GlassToggle(
                                checked = autoIndexNotifications && notifyOnNewCategories,
                                onCheckedChange = { if (autoIndexNotifications) viewModel.setNotifyOnNewCategories(it) }
                            )
                        }
                        HorizontalDivider(color = colors.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notify on New Screenshots",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = "Summarize newly indexed screenshots and affected categories",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            GlassToggle(
                                checked = autoIndexNotifications && notifyOnNewScreenshots,
                                onCheckedChange = { if (autoIndexNotifications) viewModel.setNotifyOnNewScreenshots(it) }
                            )
                        }
                    }
                }
            }

            // Scan Execution
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.cardLarge))
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(AppRadii.cardLarge))
                        .padding(AppSpacing.lg)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Scan Execution",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            if (scanProgress.state.isActive || scanProgress.state == com.example.photo.model.ScanState.COMPLETED) {
                                val fallbackPending = com.example.photo.model.FullPipelineEtaEstimator.deriveStagePendingCounts(scanProgress)
                                val computedEtaSec = scanProgress.timeRemainingSeconds
                                    .takeIf { it > 0 }
                                    ?.toLong()
                                    ?: com.example.photo.model.FullPipelineEtaEstimator.computeTotalRemainingSeconds(
                                        pendingHash = fallbackPending.pendingHash,
                                        pendingOcr = fallbackPending.pendingOcr,
                                        pendingCategory = fallbackPending.pendingCategory,
                                        rates = scanStageRates,
                                        isCompleted = scanProgress.state == com.example.photo.model.ScanState.COMPLETED
                                    )
                                val badgeLabel = when {
                                    scanProgress.state == com.example.photo.model.ScanState.COMPLETED && scanProgress.pendingAnalysis <= 0 -> "00:00"
                                    scanProgress.state.isPaused && computedEtaSec > 0L ->
                                        "Paused · ${com.example.photo.model.ScanEtaCalculator.formatCountdownClock(computedEtaSec)}"
                                    scanProgress.state.isPaused -> "Paused"
                                    else -> com.example.photo.model.ScanEtaCalculator.formatCountdownClock(computedEtaSec.coerceAtLeast(1L))
                                }
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                        color = if (scanProgress.state.isPaused) Color(0xFFF59E0B) else Color(0xFF34D399)
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Re-indexes device images according to current filter rules.",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        GlassPrimaryButton(
                            text = "Trigger Deep Rescan",
                            icon = AppIcons.Refresh,
                            onClick = {
                                viewModel.startScan()
                                Toast.makeText(context, "Full rescan started", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Library Overview (directly below Scan Execution)
            item {
                LibraryOverviewSection(
                    indexedCount = indexedCount,
                    screenshotsCount = screenshotsCount,
                    categoriesCount = categoriesCount
                )
            }
        }
    }
}

/**
 * Library Overview Section:
 * Displays live metric cards for Indexed, Screenshots, and Categories.
 * Rendered directly below the Scan Execution card in Scanning & Library.
 */
@Composable
fun LibraryOverviewSection(
    indexedCount: Int,
    screenshotsCount: Int,
    categoriesCount: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Library Overview",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoStatCard(
                value = indexedCount.toString(),
                label = "Indexed",
                modifier = Modifier.weight(1f)
            )
            BentoStatCard(
                value = screenshotsCount.toString(),
                label = "Screenshots",
                modifier = Modifier.weight(1f)
            )
            BentoStatCard(
                value = categoriesCount.toString(),
                label = "Categories",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Bento Stat Card:
 * RoundedCornerShape(20.dp), neutral frosted glass fill, 1.dp specular rim border.
 * - In Light mode: crisp #FFFFFF card fill with Color(0x1F000000) border.
 * - In Dark/AMOLED mode: neutral frosted translucent fill with top-lit specular rim border.
 * Large bold metric number above 11.sp muted gray label.
 */
@Composable
fun BentoStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)
    val cardBorder = if (!colors.isDark) {
        BorderStroke(1.dp, Color(0x1F000000))
    } else {
        BorderStroke(1.dp, colors.cardBorderBrush)
    }
    val cardFillModifier = if (!colors.isDark) {
        Modifier.background(Color(0xFFFFFFFF))
    } else {
        Modifier.background(colors.cardFillBrush)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(cardFillModifier)
            .border(cardBorder, shape)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
