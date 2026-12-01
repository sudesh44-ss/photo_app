package com.example.photo.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.photo.engine.service.NotificationHelper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.VaultLockTarget
import com.example.photo.model.ThemeMode
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassSecondaryButton
import com.example.photo.ui.components.GlassSettingsCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.VaultPasscodeAction
import com.example.photo.ui.components.VaultPasscodeActionDialog
import com.example.photo.ui.components.VaultPasscodeSettingsSheet
import com.example.photo.ui.components.VaultUnlockDialog
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.DividerSubtle
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.ui.viewmodel.MainViewModel
import java.util.Locale

/**
 * Detailed configuration screen for settings sections, backed by persistent AppPreferences and MediaRepository.
 * AMOLED Liquid Glass Refactored.
 */
@Composable
fun SettingsSectionDetailScreen(
    sectionKey: String,
    viewModel: MainViewModel,
    onNavigateToBackup: () -> Unit,
    onNavigateToHiddenFolders: () -> Unit = {},
    onNavigateToHiddenPhotos: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    val themeMode by viewModel.themeMode.collectAsState()
    val gridColumns by viewModel.gridColumns.collectAsState()
    val autoDetect by viewModel.autoDetectScreenshots.collectAsState()
    val includeNonScreenshots by viewModel.includeNonScreenshots.collectAsState()
    val autoIndexNotifications by viewModel.autoIndexNotifications.collectAsState()
    val notifyOnNewCategories by viewModel.notifyOnNewCategories.collectAsState()
    val notifyOnNewScreenshots by viewModel.notifyOnNewScreenshots.collectAsState()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* preference already saved gracefully regardless of grant result */ }
    val ocrSearchEnabled by viewModel.ocrSearchEnabled.collectAsState()
    val topicSearchEnabled by viewModel.topicSearchEnabled.collectAsState()
    val analysisDepth by viewModel.analysisDepth.collectAsState()
    val multiCategory by viewModel.multiCategoryEnabled.collectAsState()
    val learnCorrections by viewModel.learnFromCorrections.collectAsState()
    val allowSimilarityLearning by viewModel.allowSimilarityLearning.collectAsState()
    val reviewUncertain by viewModel.reviewUncertainClassifications.collectAsState()
    val batterySaver by viewModel.batterySaverMode.collectAsState()
    val chargeOnly by viewModel.analyzeWhileChargingOnly.collectAsState()
    val pauseLowBattery by viewModel.pauseOnLowBattery.collectAsState()

    val hiddenCategories by viewModel.hiddenCategories.collectAsState()
    val hiddenCollections by viewModel.hiddenCollections.collectAsState()
    val hiddenPhotos by viewModel.hiddenItems.collectAsState()
    val activeItems by viewModel.activeItems.collectAsState()
    val categories by viewModel.categories.collectAsState()

    val indexedCount = activeItems.size
    val screenshotsCount = remember(activeItems) { activeItems.count { it.isScreenshot } }
    val categoriesCount = remember(categories) { categories.count { !it.isHidden } }

    val vaultUseSamePassword by viewModel.vaultUseSamePassword.collectAsState()
    val vaultHasUnifiedPassword by viewModel.vaultHasUnifiedPassword.collectAsState()
    val vaultHasFoldersPassword by viewModel.vaultHasFoldersPassword.collectAsState()
    val vaultHasPhotosPassword by viewModel.vaultHasPhotosPassword.collectAsState()
    val vaultStatusSummary by viewModel.vaultStatusSummary.collectAsState()

    var showVaultSettingsSheet by remember { mutableStateOf(false) }
    var activePasscodeAction by remember { mutableStateOf<VaultPasscodeAction?>(null) }
    var unlockTarget by remember { mutableStateOf<VaultLockTarget?>(null) }

    var showDiagnosticDialog by remember { mutableStateOf(false) }
    var showAccuracyDialog by remember { mutableStateOf(false) }

    val sectionInfo = remember(sectionKey) {
        settingsSections.find { it.key == sectionKey } ?: settingsSections.first()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = sectionInfo.title,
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
            when (sectionKey) {
                "appearance" -> {
                    item {
                        SettingsCard(title = "Theme Selection") {
                            ThemeMode.values().forEach { mode ->
                                val modeIcon = when (mode) {
                                    ThemeMode.SYSTEM -> AppIcons.ThemeSystem
                                    ThemeMode.LIGHT -> AppIcons.ThemeLight
                                    ThemeMode.DARK -> AppIcons.ThemeDark
                                    ThemeMode.AMOLED -> AppIcons.ThemeAmoled
                                }
                                RadioOptionRow(
                                    label = mode.displayName,
                                    selected = themeMode == mode,
                                    onSelect = { viewModel.setThemeMode(mode) },
                                    leadingIcon = modeIcon
                                )
                            }
                        }
                    }

                    item {
                        val colors = LocalAppColors.current
                        SettingsCard(title = "Grid Layout Density") {
                            Text(
                                text = "Number of columns in library and viewer grids:",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    Triple(2, "2 Cols", AppIcons.Grid2),
                                    Triple(3, "3 Cols", AppIcons.Grid3),
                                    Triple(4, "4 Cols", AppIcons.Grid4)
                                ).forEach { (cols, label, gridIcon) ->
                                    val isSelected = gridColumns == cols
                                    val pillBg = if (isSelected) colors.textPrimary else colors.cardFill
                                    val pillBorder = if (isSelected) colors.textPrimary else colors.border
                                    val pillFg = if (isSelected) colors.background else colors.textPrimary

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable { viewModel.setGridColumns(cols) }
                                            .padding(vertical = 10.dp, horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = gridIcon,
                                                contentDescription = null,
                                                tint = pillFg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    color = pillFg,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "scanning" -> {
                    item {
                        SettingsCard(title = "Scanning Preferences") {
                            ToggleRow(
                                label = "Auto-detect new screenshots",
                                description = "Automatically index new screenshots saved to device storage",
                                checked = autoDetect,
                                onCheckedChange = { viewModel.setAutoDetectScreenshots(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Include non-screenshot images",
                                description = "Also index camera photos and downloaded graphics during scan",
                                checked = includeNonScreenshots,
                                onCheckedChange = { viewModel.setIncludeNonScreenshots(it) }
                            )
                        }
                    }

                    item {
                        SettingsCard(title = "Smart Notifications") {
                            ToggleRow(
                                label = "Auto-Index Notifications",
                                description = "Alert when background indexing organizes screenshots or discovers folders",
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
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Notify on New Categories",
                                description = "Show alerts when a new smart category is auto-discovered",
                                checked = autoIndexNotifications && notifyOnNewCategories,
                                onCheckedChange = { if (autoIndexNotifications) viewModel.setNotifyOnNewCategories(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Notify on New Screenshots",
                                description = "Summarize newly indexed screenshots and affected categories",
                                checked = autoIndexNotifications && notifyOnNewScreenshots,
                                onCheckedChange = { if (autoIndexNotifications) viewModel.setNotifyOnNewScreenshots(it) }
                            )
                        }
                    }

                    item {
                        SettingsCard(title = "Scan Execution") {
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

                    item {
                        LibraryOverviewSection(
                            indexedCount = indexedCount,
                            screenshotsCount = screenshotsCount,
                            categoriesCount = categoriesCount
                        )
                    }
                }

                "intelligence" -> {
                    item {
                        SettingsCard(title = "Analysis Configuration") {
                            Text(
                                text = "Target Analysis Depth:",
                                style = MaterialTheme.typography.titleSmall.copy(color = colors.textPrimary)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            listOf("Quick (Title & OCR)", "Balanced (Standard)", "Deep (Full concepts)").forEach { mode ->
                                RadioOptionRow(
                                    label = mode,
                                    selected = analysisDepth == mode,
                                    onSelect = { viewModel.setAnalysisDepth(mode) }
                                )
                            }
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Multiple categories per image",
                                description = "Allow screenshots to belong to secondary related topics",
                                checked = multiCategory,
                                onCheckedChange = { viewModel.setMultiCategoryEnabled(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Learn from user corrections",
                                description = "Adapt future categorization based on your manual edits",
                                checked = learnCorrections,
                                onCheckedChange = { viewModel.setLearnFromCorrections(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Propagate to similar screenshots",
                                description = "Apply verified corrections to near-duplicate or high-similarity images (>=88% cosine)",
                                checked = allowSimilarityLearning,
                                onCheckedChange = { viewModel.setAllowSimilarityLearning(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Flag uncertain classifications",
                                description = "Highlight images with low confidence or conflicting evidence for manual review",
                                checked = reviewUncertain,
                                onCheckedChange = { viewModel.setReviewUncertainClassifications(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAccuracyDialog = true },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Accuracy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val count = viewModel.reEvaluateClassifications(batchSize = 20)
                                        Toast.makeText(context, if (count > 0) "Re-evaluated $count images" else "All classifications up to date", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Re-evaluate")
                                }
                            }
                        }
                    }
                }

                "categories" -> {
                    item {
                        SettingsCard(title = "Category Rules & Organization") {
                            Text(
                                text = "Categories are discovered dynamically from your library. Predefined categories are never hardcoded.",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            ToggleRow(
                                label = "Preserve user manual categorizations",
                                description = "Never override categories assigned by user",
                                checked = true,
                                onCheckedChange = {}
                            )
                        }
                    }
                }

                "search" -> {
                    item {
                        SettingsCard(title = "Search Capabilities") {
                            ToggleRow(
                                label = "OCR Text Search",
                                description = "Match queries against visible text extracted from screenshots",
                                checked = ocrSearchEnabled,
                                onCheckedChange = { viewModel.setOcrSearchEnabled(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Topic / Concept Search",
                                description = "Match conceptual topics and related tags",
                                checked = topicSearchEnabled,
                                onCheckedChange = { viewModel.setTopicSearchEnabled(it) }
                            )
                        }
                    }

                    item {
                        SettingsCard(title = "Search History") {
                            Text(
                                text = "Manage locally saved search terms and suggestions.",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            OutlinedButton(
                                onClick = {
                                    viewModel.clearSearchHistory()
                                    Toast.makeText(context, "Search history cleared", Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                            ) {
                                Text("Clear Search History")
                            }
                        }
                    }
                }

                "privacy" -> {
                    item {
                        SettingsCard(title = "Local-Only Verification") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.PrivacySecurity,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "100% On-Device Privacy Guaranteed",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.surfaceElevated)
                                        .border(1.dp, colors.border, CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Verified",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 11.sp
                                            )
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Your images, OCR text, and metadata never leave this device. The application contains zero cloud endpoints or remote telemetry.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    lineHeight = 18.sp
                                )
                            )
                        }
                    }

                    item {
                        val hiddenFoldersCount = hiddenCategories.size + hiddenCollections.size
                        val hiddenPhotosCount = hiddenPhotos.size

                        SettingsCard(title = "Hidden Content") {
                            GlassSettingsCard(
                                title = "Hidden Folders",
                                subtitle = "$hiddenFoldersCount hidden folders",
                                icon = AppIcons.FolderLock,
                                onClick = {
                                    if (viewModel.isVaultTargetLocked(VaultLockTarget.FOLDERS)) {
                                        unlockTarget = VaultLockTarget.FOLDERS
                                    } else {
                                        onNavigateToHiddenFolders()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Hidden Photos",
                                subtitle = "$hiddenPhotosCount hidden photos",
                                icon = AppIcons.VisibilityOff,
                                onClick = {
                                    if (viewModel.isVaultTargetLocked(VaultLockTarget.PHOTOS)) {
                                        unlockTarget = VaultLockTarget.PHOTOS
                                    } else {
                                        onNavigateToHiddenPhotos()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Vault Passcode Lock",
                                subtitle = vaultStatusSummary,
                                icon = AppIcons.Lock,
                                onClick = { showVaultSettingsSheet = true }
                            )
                        }
                    }

                    item {
                        var purgeConfirm by remember { mutableStateOf(false) }

                        SettingsCard(title = "Data Purge Controls") {
                            OutlinedButton(
                                onClick = { purgeConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33F87171)),
                                shape = CircleShape
                            ) {
                                Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Clear All OCR & Analysis Data")
                            }
                        }

                        if (purgeConfirm) {
                            ConfirmationDialog(
                                title = "Purge Analysis Data?",
                                message = "This will erase all cached OCR text and intelligence classifications. Original screenshot images will NOT be deleted.",
                                confirmLabel = "Purge Data",
                                isDestructive = true,
                                onConfirm = {
                                    viewModel.clearAnalysisAndOcrData()
                                    purgeConfirm = false
                                    Toast.makeText(context, "Analysis and OCR data cleared", Toast.LENGTH_SHORT).show()
                                },
                                onDismiss = { purgeConfirm = false }
                            )
                        }
                    }
                }

                "performance" -> {
                    item {
                        SettingsCard(title = "Battery & Thermal Rules") {
                            ToggleRow(
                                label = "Analyze while charging only",
                                description = "Defer heavier analysis pipelines until the device is plugged in",
                                checked = chargeOnly,
                                onCheckedChange = { viewModel.setAnalyzeWhileChargingOnly(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Pause on low battery (< 20%)",
                                description = "Automatically stop background scanning when battery is low",
                                checked = pauseLowBattery,
                                onCheckedChange = { viewModel.setPauseOnLowBattery(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Battery Saver Mode",
                                description = "Limits CPU concurrency during image analysis",
                                checked = batterySaver,
                                onCheckedChange = { viewModel.setBatterySaverMode(it) }
                            )
                        }
                    }
                }

                "storage" -> {
                    item {
                        val metrics = viewModel.getStorageMetrics()
                        SettingsCard(title = "Actual Storage Breakdown") {
                            StorageRow(label = "Application Metadata & Prefs", size = metrics.formattedMetadataSize)
                            StorageRow(label = "OCR Text Content", size = metrics.formattedOcrSize)
                            StorageRow(label = "In-Memory Thumbnail Cache", size = metrics.formattedThumbnailSize)
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            GlassPrimaryButton(
                                text = "Clear Thumbnail Cache",
                                icon = AppIcons.Trash,
                                onClick = {
                                    viewModel.clearThumbnailCache()
                                    Toast.makeText(context, "Thumbnail cache cleared", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                "backup" -> {
                    item {
                        SettingsCard(title = "Backup & Restore Center") {
                            Text(
                                text = "Create offline backups of your categories, metadata, and tags.",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            GlassPrimaryButton(
                                text = "Open Backup & Restore Center",
                                icon = AppIcons.BackupRestore,
                                onClick = onNavigateToBackup,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                "about" -> {
                    item {
                        SettingsCard(title = "System & Engine Info") {
                            StorageRow(label = "Application Version", size = "1.0.0 (Build 1)")
                            StorageRow(label = "Android SDK Level", size = "API ${Build.VERSION.SDK_INT}")
                            StorageRow(label = "Intelligence Pipeline", size = "Local On-Device Engine")
                            StorageRow(label = "Privacy Guarantee", size = "Local Only (No Cloud AI)")
                            Spacer(modifier = Modifier.height(AppSpacing.md))

                            GlassPrimaryButton(
                                text = "View Diagnostic Report",
                                icon = AppIcons.AboutDiagnostics,
                                onClick = { showDiagnosticDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                else -> {
                    item {
                        SettingsCard(title = sectionInfo.title) {
                            Text(
                                text = "Configuration settings for ${sectionInfo.title}.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)
                            )
                        }
                    }
                }
            }
        }
    }

    // Diagnostic Report Dialog with Privacy Redaction Guarantee
    if (showDiagnosticDialog) {
        val report = remember { viewModel.generateDiagnosticReport() }
        val colors = LocalAppColors.current
        AlertDialog(
            onDismissRequest = { showDiagnosticDialog = false },
            title = { Text("Diagnostic Report", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary) },
            text = {
                Column {
                    Text(
                        text = "This report contains zero image file paths, personal image names, or extracted OCR text strings.",
                        style = MaterialTheme.typography.labelSmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Surface(
                        color = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                        shape = RoundedCornerShape(AppRadii.md),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        LazyColumn(modifier = Modifier.padding(8.dp)) {
                            item {
                                Text(
                                    text = report,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                GlassPrimaryButton(
                    text = "Share Report",
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Screenshot Assistant Diagnostics")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Diagnostics"))
                        showDiagnosticDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showDiagnosticDialog = false }) {
                    Text("Close", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    if (showAccuracyDialog) {
        val metrics = remember { viewModel.getAccuracyMetrics() }
        val colors = LocalAppColors.current
        AlertDialog(
            onDismissRequest = { showAccuracyDialog = false },
            title = { Text("Local AI Accuracy Metrics", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Total Classified: ${metrics.totalClassified}", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                    Text("Accuracy / Confirmed Rate: ${String.format(Locale.ROOT, "%.1f%%", metrics.overallAccuracyRate * 100)}", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    Text("User Corrections: ${metrics.userCorrectedCount} (${String.format(Locale.ROOT, "%.1f%%", metrics.userCorrectionRate * 100)})", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    Text("User Confirmed: ${metrics.userConfirmedCount} (${String.format(Locale.ROOT, "%.1f%%", metrics.userConfirmedRate * 100)})", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    Text("Low Confidence / Uncertain: ${metrics.lowConfidenceCount} (${String.format(Locale.ROOT, "%.1f%%", metrics.lowConfidenceRate * 100)})", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    Text("Active Adaptive Rules: ${metrics.activeRulesCount}", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    Text("Average Rule Weight: ${String.format(Locale.ROOT, "%.2f", metrics.averageRuleWeight)}", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccuracyDialog = false }) {
                    Text("Close", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    if (showVaultSettingsSheet) {
        VaultPasscodeSettingsSheet(
            useSamePassword = vaultUseSamePassword,
            hasUnifiedPassword = vaultHasUnifiedPassword,
            hasFoldersPassword = vaultHasFoldersPassword,
            hasPhotosPassword = vaultHasPhotosPassword,
            onToggleUseSamePassword = { viewModel.setVaultUseSamePassword(it) },
            onActionClick = { action ->
                activePasscodeAction = action
            },
            onDismiss = { showVaultSettingsSheet = false }
        )
    }

    activePasscodeAction?.let { action ->
        VaultPasscodeActionDialog(
            action = action,
            onConfirmSet = { newPasscode ->
                when (action) {
                    VaultPasscodeAction.SET_UNIFIED -> viewModel.setVaultUnifiedPassword(newPasscode)
                    VaultPasscodeAction.SET_FOLDERS -> viewModel.setVaultFoldersPassword(newPasscode)
                    VaultPasscodeAction.SET_PHOTOS -> viewModel.setVaultPhotosPassword(newPasscode)
                    else -> {}
                }
                Toast.makeText(context, "Passcode saved", Toast.LENGTH_SHORT).show()
            },
            onConfirmChange = { current, newPasscode ->
                val success = when (action) {
                    VaultPasscodeAction.CHANGE_UNIFIED -> {
                        if (viewModel.removeVaultUnifiedPassword(current)) {
                            viewModel.setVaultUnifiedPassword(newPasscode)
                            true
                        } else false
                    }
                    VaultPasscodeAction.CHANGE_FOLDERS -> {
                        if (viewModel.removeVaultFoldersPassword(current)) {
                            viewModel.setVaultFoldersPassword(newPasscode)
                            true
                        } else false
                    }
                    VaultPasscodeAction.CHANGE_PHOTOS -> {
                        if (viewModel.removeVaultPhotosPassword(current)) {
                            viewModel.setVaultPhotosPassword(newPasscode)
                            true
                        } else false
                    }
                    else -> false
                }
                if (success) {
                    Toast.makeText(context, "Passcode updated", Toast.LENGTH_SHORT).show()
                }
                success
            },
            onConfirmRemove = { current ->
                val success = when (action) {
                    VaultPasscodeAction.REMOVE_UNIFIED -> viewModel.removeVaultUnifiedPassword(current)
                    VaultPasscodeAction.REMOVE_FOLDERS -> viewModel.removeVaultFoldersPassword(current)
                    VaultPasscodeAction.REMOVE_PHOTOS -> viewModel.removeVaultPhotosPassword(current)
                    else -> false
                }
                if (success) {
                    Toast.makeText(context, "Passcode removed", Toast.LENGTH_SHORT).show()
                }
                success
            },
            onDismiss = { activePasscodeAction = null }
        )
    }

    unlockTarget?.let { target ->
        VaultUnlockDialog(
            target = target,
            onUnlockAttempt = { attempt ->
                viewModel.unlockVaultTarget(target, attempt)
            },
            onUnlockSuccess = {
                unlockTarget = null
                when (target) {
                    VaultLockTarget.FOLDERS -> onNavigateToHiddenFolders()
                    VaultLockTarget.PHOTOS -> onNavigateToHiddenPhotos()
                }
            },
            onDismiss = { unlockTarget = null }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(AppSpacing.lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = AppSpacing.sm)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
        GlassToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RadioOptionRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val colors = LocalAppColors.current
    val activeFg = colors.textPrimary
    val inactiveFg = colors.textSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.sm))
            .clickable(onClick = onSelect)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) activeFg else inactiveFg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (selected) activeFg else inactiveFg,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(AppSpacing.sm))

        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.dp, if (selected) activeFg else colors.border, CircleShape)
                .background(if (selected) activeFg else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.background)
                )
            }
        }
    }
}

@Composable
private fun StorageRow(label: String, size: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
        )
        Text(
            text = size,
            style = MaterialTheme.typography.bodySmall.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            )
        )
    }
}
