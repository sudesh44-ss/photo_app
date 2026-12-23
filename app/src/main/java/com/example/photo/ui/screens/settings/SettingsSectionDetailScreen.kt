package com.example.photo.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.photo.engine.vault.EncryptedVaultBackupManager
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.core.content.ContextCompat
import com.example.photo.engine.service.NotificationHelper
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Widgets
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.BuildConfig
import com.example.photo.R
import com.example.photo.data.GlimpseBackupManager
import com.example.photo.data.VaultLockTarget
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.security.BiometricUnlockHelper
import com.example.photo.engine.security.VaultAuthMode
import com.example.photo.engine.security.VaultPromptKind
import com.example.photo.engine.security.findFragmentActivity
import com.example.photo.model.ThemeMode
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassSecondaryButton
import com.example.photo.ui.components.GlassSettingsCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.VaultCredentialSetupDialog
import com.example.photo.ui.components.VaultMultiModeConfigSheet
import com.example.photo.ui.components.VaultPasscodeAction
import com.example.photo.ui.components.VaultPasscodeActionDialog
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
    onNavigateToHiddenVideos: () -> Unit = {},
    onNavigateToSpaceManager: () -> Unit = {},
    onOpenNanoMusicWidgetPreview: () -> Unit = {},
    onOpenYouTubePlayerSettings: () -> Unit = {},
    onOpenHeartEffectsSettings: () -> Unit = {},
    onOpenFontStyleSettings: () -> Unit = {},
    onOpenLanguageSettings: () -> Unit = {},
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
    val shakeToArrangePeople by viewModel.shakeToArrangePeople.collectAsState()
    val hasSeenPromptStudioIntro by viewModel.hasSeenPromptStudioIntro.collectAsState()
    val tripleTapPromptStudioEnabled by viewModel.tripleTapPromptStudioEnabled.collectAsState()
    val keepScreenOnWhenViewingPhotos by viewModel.keepScreenOnWhenViewingPhotos.collectAsState()
    val autoRotateWhenViewingPhotos by viewModel.autoRotateWhenViewingPhotos.collectAsState()
    val ambientLightEffectEnabled by viewModel.ambientLightEffectEnabled.collectAsState()
    val neonHeartRippleEnabled by viewModel.neonHeartRippleEnabled.collectAsState()
    val ytVideoExperienceEnabled by viewModel.ytVideoExperienceEnabled.collectAsState()
    val safeViewLockEnabled by viewModel.safeViewLockEnabled.collectAsState()
    val hideAppInRecents by viewModel.hideAppInRecents.collectAsState()
    val autoHideVaultInRecents by viewModel.autoHideVaultInRecents.collectAsState()
    val defaultStripShareMetadata by viewModel.defaultStripShareMetadata.collectAsState()
    val suspiciousModeEnabled by viewModel.suspiciousModeEnabled.collectAsState()
    val smartIntentExpiryEnabled by viewModel.smartIntentExpiryEnabled.collectAsState()
    val smartIntentExpiryWindowHours by viewModel.smartIntentExpiryWindowHours.collectAsState()
    val smartIntentExpiryAction by viewModel.smartIntentExpiryAction.collectAsState()
    val smartIntentEnabledCategories by viewModel.smartIntentEnabledCategories.collectAsState()
    val isDevelopmentEnabled by viewModel.isDevelopmentEnabled.collectAsState()

    val hiddenCategories by viewModel.hiddenCategories.collectAsState()
    val hiddenCollections by viewModel.hiddenCollections.collectAsState()
    val hiddenPhotos by viewModel.hiddenItems.collectAsState()
    val activeItems by viewModel.activeItems.collectAsState()
    val categories by viewModel.categories.collectAsState()

    val indexedCount = activeItems.size
    val screenshotsCount = remember(activeItems) { activeItems.count { it.isScreenshot } }
    val categoriesCount = remember(categories) { categories.count { !it.isHidden } }

    val vaultPrimaryAuthMode by viewModel.vaultPrimaryAuthMode.collectAsState()
    val vaultPinLengthPreference by viewModel.vaultPinLengthPreference.collectAsState()
    val vaultFingerprintEnabled by viewModel.vaultFingerprintEnabled.collectAsState()
    val vaultFaceScanEnabled by viewModel.vaultFaceScanEnabled.collectAsState()
    val vaultUseSamePassword by viewModel.vaultUseSamePassword.collectAsState()
    val vaultHasDecoyPassword by viewModel.vaultHasDecoyPassword.collectAsState()
    val vaultStatusSummary by viewModel.vaultStatusSummary.collectAsState()

    val hostActivity = remember(context) { context.findFragmentActivity() }
    val isFingerprintHardwareReady = remember(context) { BiometricUnlockHelper.isFingerprintAvailable(context) }
    val isFaceHardwareReady = remember(context) { BiometricUnlockHelper.isFaceScanAvailable(context) }
    val isDeviceSecure = remember(context) { BiometricUnlockHelper.isDeviceSecure(context) }

    var showVaultSettingsSheet by remember { mutableStateOf(false) }
    var setupCredentialMode by remember { mutableStateOf<VaultAuthMode?>(null) }
    var verifyDisableVaultLock by remember { mutableStateOf(false) }
    var activePasscodeAction by remember { mutableStateOf<VaultPasscodeAction?>(null) }
    var unlockTarget by remember { mutableStateOf<VaultLockTarget?>(null) }
    var pendingVaultNavigation by remember { mutableStateOf<(() -> Unit)?>(null) }

    val inlineCredentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    var showDiagnosticDialog by remember { mutableStateOf(false) }
    var showAccuracyDialog by remember { mutableStateOf(false) }

    val vaultBackupScope = rememberCoroutineScope()
    var showExportVaultDialog by remember { mutableStateOf(false) }
    var pendingRestoreVaultUri by remember { mutableStateOf<Uri?>(null) }
    var vaultBackupPassword by remember { mutableStateOf("") }
    var isVaultBackupBusy by remember { mutableStateOf(false) }
    val restoreVaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vaultBackupPassword = ""
            pendingRestoreVaultUri = uri
        }
    }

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

                    item(key = "theme_style_preset_card") {
                        val presetContext = LocalContext.current
                        remember(presetContext) {
                            com.example.photo.ui.theme.ThemePresetManager.ensureInitialized(presetContext); true
                        }
                        val activePreset by com.example.photo.ui.theme.ThemePresetManager.presetFlow.collectAsState()
                        val presetColors = LocalAppColors.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.cardLarge))
                                .background(presetColors.cardFillBrush)
                                .border(1.dp, presetColors.cardBorderBrush, RoundedCornerShape(AppRadii.cardLarge))
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Theme Style",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = presetColors.textPrimary
                                )
                            )
                            Text(
                                text = activePreset.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = presetColors.textSecondary
                                )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(presetColors.surfaceElevated)
                                    .border(1.dp, presetColors.border, CircleShape)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.example.photo.ui.theme.ThemePreset.entries.forEach { preset ->
                                    val selected = activePreset == preset
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (selected) presetColors.primaryButtonFill else Color.Transparent)
                                            .clickable {
                                                com.example.photo.ui.theme.ThemePresetManager.setPreset(presetContext, preset)
                                                if (preset == com.example.photo.ui.theme.ThemePreset.EDITORIAL) {
                                                    com.example.photo.ui.theme.AppFontManager.selectFont(
                                                        presetContext,
                                                        com.example.photo.ui.theme.AppFont.SYSTEM_DEFAULT
                                                    )
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset.displayName,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) presetColors.primaryButtonContent else presetColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        val fontContext = LocalContext.current
                        remember(fontContext) {
                            com.example.photo.ui.theme.AppFontManager.ensureInitialized(fontContext); true
                        }
                        val activeAppFont by com.example.photo.ui.theme.AppFontManager.selectedFontFlow.collectAsState()
                        GlassSettingsCard(
                            title = "Font Style",
                            subtitle = activeAppFont.displayName,
                            icon = androidx.compose.material.icons.Icons.Rounded.TextFields,
                            onClick = onOpenFontStyleSettings
                        )
                    }

                    item(key = "font_size_card") {
                        FontSizeCard()
                    }

                    item {
                        val langContext = LocalContext.current
                        remember(langContext) {
                            com.example.photo.ui.theme.AppLanguageManager.ensureInitialized(langContext); true
                        }
                        val activeLanguage by com.example.photo.ui.theme.AppLanguageManager.selectedLanguageFlow.collectAsState()
                        GlassSettingsCard(
                            title = "Language",
                            subtitle = activeLanguage.subtitleSummary,
                            icon = androidx.compose.material.icons.Icons.Rounded.Language,
                            onClick = onOpenLanguageSettings
                        )
                    }

                    item {
                        SettingsCard(title = "Photo Viewer") {
                            ToggleRow(
                                label = "Keep screen on when viewing photos",
                                description = "Prevent screen sleep while viewing photos",
                                checked = keepScreenOnWhenViewingPhotos,
                                onCheckedChange = { viewModel.setKeepScreenOnWhenViewingPhotos(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Auto-rotate when viewing photos",
                                description = "Rotate photos on device tilt even if system auto-rotate is off",
                                checked = autoRotateWhenViewingPhotos,
                                onCheckedChange = { viewModel.setAutoRotateWhenViewingPhotos(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            Spacer(modifier = Modifier.height(6.dp))
                            GlassSettingsCard(
                                title = "Like & Heart Effects",
                                subtitle = formatHeartEffectsSummary(
                                    ambientLightEnabled = ambientLightEffectEnabled,
                                    neonHeartRippleEnabled = neonHeartRippleEnabled
                                ),
                                icon = Icons.Outlined.FavoriteBorder,
                                onClick = onOpenHeartEffectsSettings,
                                trailingContent = {
                                    val anyActive = ambientLightEffectEnabled || neonHeartRippleEnabled
                                    SettingsStatusPillBadge(label = if (anyActive) "On" else "Off", active = anyActive)
                                }
                            )
                        }
                    }

                    item {
                        val greetContext = LocalContext.current
                        var showGreetIcon by remember {
                            mutableStateOf(
                                com.example.photo.ui.screens.home.GreetingProvider.isShowGreetingIconEnabled(greetContext)
                            )
                        }
                        var enableGreetAnim by remember {
                            mutableStateOf(
                                com.example.photo.ui.screens.home.GreetingProvider.isGreetingAnimationEnabled(greetContext)
                            )
                        }
                        var savedUserName by remember {
                            mutableStateOf(
                                com.example.photo.ui.screens.home.GreetingProvider.getUserName(greetContext)
                            )
                        }
                        var savedEmojiMode by remember {
                            mutableStateOf(
                                com.example.photo.ui.screens.home.GreetingProvider.getGreetingEmojiMode(greetContext)
                            )
                        }
                        var savedCustomEmoji by remember {
                            mutableStateOf(
                                com.example.photo.ui.screens.home.GreetingProvider.getCustomGreetingEmoji(greetContext)
                            )
                        }
                        var showNameDialog by remember { mutableStateOf(false) }
                        var showEmojiDialog by remember { mutableStateOf(false) }

                        if (showNameDialog) {
                            com.example.photo.ui.screens.home.GreetingNameEditDialog(
                                currentName = savedUserName,
                                onDismiss = { showNameDialog = false },
                                onSave = { newName ->
                                    com.example.photo.ui.screens.home.GreetingProvider.setUserName(greetContext, newName)
                                    savedUserName = newName
                                    showNameDialog = false
                                }
                            )
                        }

                        if (showEmojiDialog) {
                            com.example.photo.ui.screens.home.GreetingEmojiPickerDialog(
                                currentMode = savedEmojiMode,
                                currentCustomEmoji = savedCustomEmoji,
                                onDismiss = { showEmojiDialog = false },
                                onSave = { newMode, newEmoji ->
                                    com.example.photo.ui.screens.home.GreetingProvider.setGreetingEmojiMode(greetContext, newMode)
                                    com.example.photo.ui.screens.home.GreetingProvider.setCustomGreetingEmoji(greetContext, newEmoji)
                                    savedEmojiMode = newMode
                                    savedCustomEmoji = newEmoji
                                    showEmojiDialog = false
                                }
                            )
                        }

                        SettingsCard(title = "Home Greeting") {
                            GlassSettingsCard(
                                title = "Your Name",
                                subtitle = savedUserName.ifBlank { "Tap to set your name" },
                                icon = Icons.Outlined.Person,
                                onClick = { showNameDialog = true }
                            )
                            HorizontalDivider(color = colors.border)
                            GlassSettingsCard(
                                title = "Greeting Emoji",
                                subtitle = if (savedEmojiMode == com.example.photo.ui.screens.home.GreetingProvider.EMOJI_MODE_AUTO) {
                                    "Auto (Smart)"
                                } else {
                                    savedCustomEmoji
                                },
                                icon = Icons.Outlined.AutoAwesome,
                                onClick = { showEmojiDialog = true }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Show Greeting Icon / Image",
                                description = "Display time & mood illustration next to the greeting",
                                checked = showGreetIcon,
                                onCheckedChange = { enabled ->
                                    showGreetIcon = enabled
                                    com.example.photo.ui.screens.home.GreetingProvider
                                        .setShowGreetingIconEnabled(greetContext, enabled)
                                }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Greeting Expand Animation",
                                description = "Start with a large welcome greeting before shrinking smoothly",
                                checked = enableGreetAnim,
                                onCheckedChange = { enabled ->
                                    enableGreetAnim = enabled
                                    com.example.photo.ui.screens.home.GreetingProvider
                                        .setGreetingAnimationEnabled(greetContext, enabled)
                                }
                            )
                        }
                    }

                    item {
                        SettingsCard(title = "Home Screen Media Widget") {
                            GlassSettingsCard(
                                title = "Add Nano Music Widget",
                                subtitle = "Pin the 2×1 Light/Dark stadium pill audio controller to Home",
                                icon = Icons.Rounded.Widgets,
                                onClick = onOpenNanoMusicWidgetPreview
                            )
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
                                val shortName = mode.substringBefore(" (")
                                RadioOptionRow(
                                    label = mode,
                                    selected = analysisDepth == mode || analysisDepth.equals(shortName, ignoreCase = true),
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
                    item {
                        val helpImproveFaceAccuracy by viewModel.helpImproveFaceAccuracy.collectAsState()
                        val faceBackupExportLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.CreateDocument("application/json")
                        ) { uri ->
                            if (uri != null) {
                                viewModel.exportFaceLearningBackup(uri) { ok ->
                                    Toast.makeText(
                                        context,
                                        if (ok) "Face learning backup saved (zero photos exported)."
                                        else "Failed to export face learning backup.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        val faceBackupRestoreLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            if (uri != null) {
                                viewModel.importFaceLearningBackup(uri) { summary ->
                                    Toast.makeText(context, summary.toUserMessage(), Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        val anonExportLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.CreateDocument("application/json")
                        ) { uri ->
                            if (uri != null) {
                                viewModel.exportAnonymizedFaceDataset(uri) { count ->
                                    Toast.makeText(
                                        context,
                                        if (count >= 0) "Exported $count anonymized face pairs (no names or photos)."
                                        else "Failed to export anonymized dataset.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }

                        SettingsCard(title = "Face Learning Backup & Privacy") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        faceBackupExportLauncher.launch(
                                            com.example.photo.engine.ai.FaceBackupManager.suggestedBackupFileName()
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Backup Face Data", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        faceBackupRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Restore Face Data", maxLines = 1)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = colors.border)
                            val autoBackupPrefs = remember(context) {
                                context.getSharedPreferences(
                                    com.example.photo.engine.ai.AutoFaceBackupWorker.PREFS_NAME,
                                    android.content.Context.MODE_PRIVATE
                                )
                            }
                            var autoBackupEnabled by remember {
                                mutableStateOf(
                                    autoBackupPrefs.getBoolean(
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_ENABLED,
                                        false
                                    )
                                )
                            }
                            var autoBackupInterval by remember {
                                mutableStateOf(
                                    com.example.photo.engine.ai.AutoFaceBackupInterval.fromRaw(
                                        autoBackupPrefs.getString(
                                            com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_INTERVAL,
                                            null
                                        )
                                    )
                                )
                            }
                            var autoBackupFolderUri by remember {
                                mutableStateOf(
                                    autoBackupPrefs.getString(
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_FOLDER_URI,
                                        null
                                    )
                                )
                            }
                            var lastAutoBackupTime by remember {
                                mutableStateOf(
                                    autoBackupPrefs.getLong(
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_LAST_BACKUP_TIME,
                                        0L
                                    )
                                )
                            }
                            val autoBackupFolderLauncher = rememberLauncherForActivityResult(
                                contract = ActivityResultContracts.OpenDocumentTree()
                            ) { treeUri ->
                                if (treeUri != null) {
                                    runCatching {
                                        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                        context.contentResolver.takePersistableUriPermission(treeUri, flags)
                                    }
                                    val raw = treeUri.toString()
                                    autoBackupFolderUri = raw
                                    autoBackupPrefs.edit()
                                        .putString(com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_FOLDER_URI, raw)
                                        .apply()
                                    if (autoBackupEnabled) {
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.schedule(context, autoBackupInterval)
                                    }
                                }
                            }
                            ToggleRow(
                                label = "Auto-Backup Face Data",
                                description = com.example.photo.engine.ai.AutoFaceBackupWorker.formatStatusSubtitle(
                                    enabled = autoBackupEnabled,
                                    lastBackupTimeMs = lastAutoBackupTime
                                ),
                                checked = autoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    autoBackupEnabled = enabled
                                    autoBackupPrefs.edit()
                                        .putBoolean(com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_ENABLED, enabled)
                                        .apply()
                                    if (enabled) {
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.schedule(context, autoBackupInterval)
                                    } else {
                                        com.example.photo.engine.ai.AutoFaceBackupWorker.cancel(context)
                                    }
                                }
                            )
                            if (autoBackupEnabled) {
                                androidx.compose.foundation.lazy.LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    items(com.example.photo.engine.ai.AutoFaceBackupInterval.entries.size) { idx ->
                                        val option = com.example.photo.engine.ai.AutoFaceBackupInterval.entries[idx]
                                        val selected = option == autoBackupInterval
                                        val accent = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (selected) accent else colors.cardFill)
                                                .border(1.dp, if (selected) accent else colors.border, CircleShape)
                                                .clickable {
                                                    autoBackupInterval = option
                                                    autoBackupPrefs.edit()
                                                        .putString(
                                                            com.example.photo.engine.ai.AutoFaceBackupWorker.KEY_INTERVAL,
                                                            option.name
                                                        )
                                                        .apply()
                                                    com.example.photo.engine.ai.AutoFaceBackupWorker.schedule(context, option)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = option.label,
                                                color = if (selected) Color.White else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Backup Folder",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        )
                                        Text(
                                            text = if (autoBackupFolderUri.isNullOrBlank()) {
                                                "No folder selected"
                                            } else {
                                                "Rolling file: glimpse_face_backup_auto.json"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { autoBackupFolderLauncher.launch(null) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                                    ) {
                                        Text(if (autoBackupFolderUri.isNullOrBlank()) "Choose" else "Change", maxLines = 1)
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Help Improve Face Accuracy",
                                description = "Uploads anonymous numerical face pairs only — never photos, names, or paths.",
                                checked = helpImproveFaceAccuracy,
                                onCheckedChange = { viewModel.setHelpImproveFaceAccuracy(it) }
                            )
                            if (helpImproveFaceAccuracy) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = {
                                        anonExportLauncher.launch(
                                            com.example.photo.engine.ai.FaceBackupManager.suggestedAnonymizedFileName()
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Export Anonymized Dataset")
                                }
                            }
                        }
                    }

                    item(key = "intelligence_face_biometric_diagnostics") {
                        val isScanningFacesNow by viewModel.isScanningFaces.collectAsState()
                        var faceDiagSnapshot by remember {
                            mutableStateOf<com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics?>(null)
                        }
                        var faceModelStatus by remember {
                            mutableStateOf<com.example.photo.engine.ai.FaceModelDiagnosticStatus?>(null)
                        }
                        val diagContext = LocalContext.current
                        LaunchedEffect(isScanningFacesNow) {
                            val (d, m) = viewModel.loadFaceDiagnosticsSnapshot()
                            faceDiagSnapshot = d
                            faceModelStatus = m
                        }
                        if (faceDiagSnapshot != null || faceModelStatus != null) {
                            val shape = RoundedCornerShape(AppRadii.cardLarge)
                            val diag = faceDiagSnapshot ?: com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics()
                            val model = faceModelStatus
                            val warnCollapse = diag.hasCollapseWarning || (model?.collapseWarning == true)
                            val warnAmber = Color(0xFFF59E0B)
                            val blueAccent = Color(0xFF38BDF8)
                            val emeraldAccent = Color(0xFF22C55E)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(colors.cardFillBrush)
                                    .border(
                                        androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (warnCollapse) warnAmber.copy(alpha = 0.55f) else colors.border
                                        ),
                                        shape
                                    )
                                    .padding(AppSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Face,
                                        contentDescription = null,
                                        tint = if (warnCollapse) warnAmber else blueAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Face Biometric & Clustering Diagnostics",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    )
                                }
                                if (model != null) {
                                    Text(
                                        text = "${model.modelPath} • Shape ${model.inputShape} (${model.inputDataType}, ${if (model.isChannelsFirstNchw) "NCHW" else "NHWC"}) -> ${model.outputDim}D • Synthetic cos=${String.format(java.util.Locale.US, "%.2f", model.syntheticCosine)}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = colors.textSecondary,
                                            fontSize = 11.5.sp
                                        )
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AboutStatusPill(
                                        label = "Intra Avg: ${String.format(java.util.Locale.US, "%.2f", diag.avgIntraClusterSimilarity)}",
                                        tint = emeraldAccent
                                    )
                                    AboutStatusPill(
                                        label = "Inter Avg: ${String.format(java.util.Locale.US, "%.2f", diag.avgInterClusterSimilarity)}",
                                        tint = if (diag.hasCollapseWarning) warnAmber else blueAccent
                                    )
                                    AboutStatusPill(
                                        label = "${diag.clusterCount} People",
                                        tint = colors.textSecondary
                                    )
                                }
                                if (warnCollapse) {
                                    Text(
                                        text = "Warning: Inter-cluster similarity exceeds 0.45 or embedding variance collapsed. Run Clean Rebuild to re-extract 5-point 112x112 embeddings.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = warnAmber,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.cleanRebuildFaceClusters()
                                        Toast.makeText(
                                            diagContext,
                                            "Rebuilding face clusters with 5-point Complete-Linkage...",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    enabled = !isScanningFacesNow,
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, blueAccent.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Restore,
                                        contentDescription = null,
                                        tint = blueAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isScanningFacesNow) "Rebuilding Face Clusters..." else "Clean Rebuild Face Clusters",
                                        color = blueAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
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
                    item {
                        val outfitPrefs = LocalContext.current.getSharedPreferences("glimpse_outfits_prefs", Context.MODE_PRIVATE)
                        var organizeOutfitsEnabled by remember {
                            mutableStateOf(outfitPrefs.getBoolean("organize_outfits_enabled", false))
                        }
                        SettingsCard(title = "Wardrobe Discovery") {
                            ToggleRow(
                                label = "Organize your outfits",
                                description = "Automatically find clothes and build a browsable wardrobe",
                                checked = organizeOutfitsEnabled,
                                onCheckedChange = { enabled ->
                                    organizeOutfitsEnabled = enabled
                                    outfitPrefs.edit().putBoolean("organize_outfits_enabled", enabled).apply()
                                }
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
                        val hiddenPhotosCount = hiddenPhotos.count { !it.isVideo }
                        val hiddenVideosCount = hiddenPhotos.count { it.isVideo }

                        SettingsCard(title = "Hidden Content") {
                            GlassSettingsCard(
                                title = "Hidden Folders",
                                subtitle = "$hiddenFoldersCount hidden folders",
                                icon = AppIcons.FolderLock,
                                onClick = {
                                    if (viewModel.isVaultTargetLocked(VaultLockTarget.FOLDERS)) {
                                        pendingVaultNavigation = onNavigateToHiddenFolders
                                        unlockTarget = VaultLockTarget.FOLDERS
                                    } else {
                                        onNavigateToHiddenFolders()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Hidden Photos",
                                subtitle = com.example.photo.engine.vault.VideoHideRepository.formatHiddenCountLabel(
                                    count = hiddenPhotosCount,
                                    singular = "hidden photo",
                                    plural = "hidden photos"
                                ),
                                icon = AppIcons.VisibilityOff,
                                onClick = {
                                    if (viewModel.isVaultTargetLocked(VaultLockTarget.PHOTOS)) {
                                        pendingVaultNavigation = onNavigateToHiddenPhotos
                                        unlockTarget = VaultLockTarget.PHOTOS
                                    } else {
                                        onNavigateToHiddenPhotos()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Hidden Videos",
                                subtitle = com.example.photo.engine.vault.VideoHideRepository.formatHiddenCountLabel(
                                    count = hiddenVideosCount,
                                    singular = "hidden video",
                                    plural = "hidden videos"
                                ),
                                icon = Icons.Rounded.VideocamOff,
                                onClick = {
                                    if (viewModel.isVaultTargetLocked(VaultLockTarget.PHOTOS)) {
                                        pendingVaultNavigation = onNavigateToHiddenVideos
                                        unlockTarget = VaultLockTarget.PHOTOS
                                    } else {
                                        onNavigateToHiddenVideos()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            val isVaultProtected =
                                vaultPrimaryAuthMode != VaultAuthMode.NONE || vaultFingerprintEnabled
                            GlassSettingsCard(
                                title = "Vault & App Lock",
                                subtitle = "$vaultStatusSummary • Screen Lock, Pattern, PIN, Password, Biometric",
                                icon = AppIcons.Lock,
                                leadingIconContent = {
                                    Crossfade(
                                        targetState = isVaultProtected,
                                        animationSpec = tween(durationMillis = 200),
                                        label = "vault_lock_icon"
                                    ) { protected ->
                                        if (protected) {
                                            Icon(
                                                imageVector = AppIcons.Lock,
                                                contentDescription = "Protected",
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lock_open),
                                                contentDescription = "Unlocked",
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = { showVaultSettingsSheet = true }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Fingerprint Unlock",
                                subtitle = if (isFingerprintHardwareReady) {
                                    "Use Fingerprint via BiometricPrompt alongside Primary Lock"
                                } else {
                                    "Enroll a Fingerprint in Android Settings to enable"
                                },
                                icon = Icons.Outlined.Fingerprint,
                                accentColor = Color(0xFF10B981),
                                checked = vaultFingerprintEnabled,
                                onCheckedChange = { enable ->
                                    if (!enable) {
                                        viewModel.setVaultFingerprintEnabled(false)
                                    } else if (!isFingerprintHardwareReady) {
                                        Toast.makeText(context, "No Fingerprint enrolled on this device", Toast.LENGTH_SHORT).show()
                                    } else {
                                        BiometricUnlockHelper.requestVaultAuthentication(
                                            context = context,
                                            activity = hostActivity,
                                            kind = VaultPromptKind.FINGERPRINT,
                                            title = "Enable Fingerprint Unlock",
                                            subtitle = "Touch the fingerprint sensor to confirm",
                                            fallbackButtonText = "Cancel",
                                            onLaunchKeyguardCredentialIntent = { inlineCredentialLauncher.launch(it) },
                                            onFallbackRequested = {},
                                            onSuccess = {
                                                viewModel.setVaultFingerprintEnabled(true)
                                                Toast.makeText(context, "Fingerprint unlock enabled", Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Face Scan Unlock",
                                subtitle = if (isFaceHardwareReady || isDeviceSecure) {
                                    "Use Face Unlock (with graceful fallback to Primary Lock)"
                                } else {
                                    "Configure Face Unlock or Screen Lock in Android Settings"
                                },
                                icon = Icons.Outlined.Face,
                                accentColor = Color(0xFF38BDF8),
                                checked = vaultFaceScanEnabled,
                                onCheckedChange = { enable ->
                                    if (!enable) {
                                        viewModel.setVaultFaceScanEnabled(false)
                                    } else {
                                        BiometricUnlockHelper.requestVaultAuthentication(
                                            context = context,
                                            activity = hostActivity,
                                            kind = VaultPromptKind.FACE_SCAN,
                                            title = "Enable Face Scan Unlock",
                                            subtitle = "Look at the front camera to confirm Face Unlock",
                                            fallbackButtonText = "Cancel",
                                            onLaunchKeyguardCredentialIntent = { inlineCredentialLauncher.launch(it) },
                                            onFallbackRequested = {},
                                            onSuccess = {
                                                viewModel.setVaultFaceScanEnabled(true)
                                                Toast.makeText(context, "Face Scan unlock enabled", Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            SafeViewToggleCard(
                                checked = safeViewLockEnabled,
                                onCheckedChange = { viewModel.setSafeViewLockEnabled(it) }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Hide from Recents",
                                subtitle = "Remove Glimpse from Android Overview / Recents switcher & block Recents thumbnail capture",
                                icon = AppIcons.VisibilityOff,
                                accentColor = Color(0xFF10B981),
                                checked = hideAppInRecents,
                                onCheckedChange = { enabled ->
                                    viewModel.setHideAppInRecents(enabled)
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Auto-Hide Vault in Recents",
                                subtitle = "Automatically exclude Glimpse from Recents & lock Vault when leaving Hidden Folders, Photos, or Videos",
                                icon = AppIcons.FolderLock,
                                accentColor = Color(0xFFF59E0B),
                                checked = autoHideVaultInRecents,
                                onCheckedChange = { enabled ->
                                    viewModel.setAutoHideVaultInRecents(enabled)
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Remove Metadata on Share",
                                subtitle = "Default 'Remove Metadata' toggle ON in the Share Sheet to strip GPS location, camera info & timestamps",
                                icon = Icons.Outlined.GpsOff,
                                accentColor = Color(0xFF10B981),
                                checked = defaultStripShareMetadata,
                                onCheckedChange = { enabled ->
                                    viewModel.setDefaultStripShareMetadata(enabled)
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            PrivacyRecentsStealthToggleCard(
                                title = "Suspicious Mode",
                                subtitle = "Deep-scan media for hidden data, anomalies & alert with exact file location",
                                icon = Icons.Outlined.Security,
                                accentColor = Color(0xFFEF4444),
                                checked = suspiciousModeEnabled,
                                onCheckedChange = { enabled ->
                                    viewModel.setSuspiciousModeEnabled(enabled)
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            SmartIntentExpirySettingsCard(
                                enabled = smartIntentExpiryEnabled,
                                windowHours = smartIntentExpiryWindowHours,
                                actionId = smartIntentExpiryAction,
                                enabledCategories = smartIntentEnabledCategories,
                                onToggleEnabled = { viewModel.setSmartIntentExpiryEnabled(it) },
                                onSelectWindowHours = { viewModel.setSmartIntentExpiryWindowHours(it) },
                                onSelectAction = { viewModel.setSmartIntentExpiryAction(it) },
                                onToggleCategory = { catId, checked ->
                                    viewModel.setSmartIntentCategoryEnabled(catId, checked)
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Export Encrypted Vault (.glimpsevault)",
                                subtitle = "XChaCha20-Poly1305 AEAD • Documents/Glimpse_Backup",
                                icon = Icons.Outlined.EnhancedEncryption,
                                onClick = {
                                    vaultBackupPassword = ""
                                    showExportVaultDialog = true
                                }
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            GlassSettingsCard(
                                title = "Restore from .glimpsevault",
                                subtitle = "Decrypt & restore hidden folders, photos & videos",
                                icon = Icons.Outlined.Restore,
                                onClick = {
                                    restoreVaultPickerLauncher.launch(arrayOf("*/*"))
                                }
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
                        LaunchedEffect(Unit) {
                            viewModel.refreshSpaceManagerSnapshot()
                        }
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
                                    viewModel.refreshSpaceManagerSnapshot()
                                    Toast.makeText(context, "Thumbnail cache cleared", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        item {
                            var hasInstantMedia by remember(context) {
                                mutableStateOf(
                                    com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(context)
                                )
                            }
                            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                            DisposableEffect(lifecycleOwner, context) {
                                val observer = LifecycleEventObserver { _, event ->
                                    if (event == Lifecycle.Event.ON_RESUME) {
                                        hasInstantMedia = com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(context)
                                    }
                                }
                                lifecycleOwner.lifecycle.addObserver(observer)
                                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                            }
                            SettingsCard(title = "Media Trash & Delete") {
                                GlassSettingsCard(
                                    title = "Instant Delete Without Popups",
                                    subtitle = if (hasInstantMedia) {
                                        "Media management granted — trash & delete run in one tap"
                                    } else {
                                        "Grant Android Media Management access to skip repetitive 'Allow Glimpse to trash' prompts"
                                    },
                                    icon = AppIcons.Trash,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                com.example.photo.engine.storage.MediaStorageManager.createManageMediaSettingsIntent(context)
                                            )
                                        }
                                    },
                                    trailingContent = {
                                        SettingsStatusPillBadge(
                                            label = if (hasInstantMedia) "On" else "Allow",
                                            active = hasInstantMedia
                                        )
                                    }
                                )
                            }
                        }
                    }

                    item {
                        val spaceSnapshot by viewModel.spaceManagerSnapshot.collectAsState()
                        val freeableText = com.example.photo.engine.storage.SpaceManagerEngine
                            .formatSpaceSize(spaceSnapshot.totalFreeableBytes)
                        val cardShape = RoundedCornerShape(20.dp)
                        val badgeTint = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(colors.cardFillBrush)
                                .border(1.dp, colors.cardBorderBrush, cardShape)
                                .clickable(onClick = onNavigateToSpaceManager)
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(badgeTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.DataStorage,
                                    contentDescription = null,
                                    tint = badgeTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Space Manager",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                                Text(
                                    text = "Analyze storage, compress 3+ MB photos & clean duplicates",
                                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(badgeTint.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "$freeableText freeable",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = badgeTint
                                    )
                                )
                            }
                            Icon(
                                imageVector = AppIcons.ChevronRight,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    item {
                        SmartIntentExpirySettingsCard(
                            enabled = smartIntentExpiryEnabled,
                            windowHours = smartIntentExpiryWindowHours,
                            actionId = smartIntentExpiryAction,
                            enabledCategories = smartIntentEnabledCategories,
                            onToggleEnabled = { viewModel.setSmartIntentExpiryEnabled(it) },
                            onSelectWindowHours = { viewModel.setSmartIntentExpiryWindowHours(it) },
                            onSelectAction = { viewModel.setSmartIntentExpiryAction(it) },
                            onToggleCategory = { catId, checked ->
                                viewModel.setSmartIntentCategoryEnabled(catId, checked)
                            }
                        )
                    }

                    item {
                        GlassSettingsCard(
                            title = "Ghost Clipboard Screenshot",
                            subtitle = "Capture screen straight to Clipboard without cluttering Gallery (also in Quick Settings)",
                            icon = Icons.Outlined.ContentCopy,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            context,
                                            com.example.photo.engine.capture.GhostCaptureActivity::class.java
                                        )
                                    )
                                }
                            }
                        )
                    }

                    item {
                        LaunchedEffect(Unit) {
                            viewModel.refreshExternalBackupSummary()
                        }
                        val haptics = LocalHapticFeedback.current
                        val externalBackupSummary by viewModel.externalBackupSummary.collectAsState()
                        var isExternalBackingUp by remember { mutableStateOf(false) }
                        var isExternalRestoring by remember { mutableStateOf(false) }
                        val pickBackupLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            if (uri != null) {
                                runCatching {
                                    context.contentResolver.takePersistableUriPermission(
                                        uri,
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                }
                                isExternalRestoring = true
                                viewModel.restoreBackupFromSource(uri.toString()) { success ->
                                    isExternalRestoring = false
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Toast.makeText(
                                        context,
                                        if (success) "Backup restored (People, albums & settings)"
                                        else "Invalid or unreadable Glimpse backup file",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }

                        val amberAccent = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                        val amberBg = if (colors.isDark) Color(0xFFFBBF24).copy(alpha = 0.13f) else Color(0xFFFEF3C7)
                        val amberBorder = if (colors.isDark) Color(0xFFFBBF24).copy(alpha = 0.32f) else Color(0xFFF59E0B).copy(alpha = 0.40f)
                        val noticeShape = RoundedCornerShape(14.dp)

                        SettingsCard(title = "Backup & Uninstall Protection") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(noticeShape)
                                    .background(amberBg)
                                    .border(1.dp, amberBorder, noticeShape)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.InfoSquare,
                                    contentDescription = null,
                                    tint = amberAccent,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Text(
                                    text = "Uninstalling Glimpse clears private app data unless you keep app data or save a backup first.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textPrimary,
                                        lineHeight = 18.sp
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(AppSpacing.md))

                            val summary = externalBackupSummary
                            val lastBackupLabel = if (summary != null && summary.exists && summary.timestampMs > 0L) {
                                "${summary.formattedDate} • ${GlimpseBackupManager.formatByteSize(summary.sizeBytes)}"
                            } else {
                                "No backup saved yet"
                            }
                            StorageRow(label = "Last Backup", size = lastBackupLabel)
                            StorageRow(
                                label = "Uninstall-Safe Location",
                                size = summary?.displayPath ?: GlimpseBackupManager.EXTERNAL_BACKUP_DISPLAY_PATH
                            )
                            if (summary != null && summary.exists && summary.hasRestorableContent) {
                                StorageRow(
                                    label = "Saved Snapshot",
                                    size = "${summary.namedPeopleCount} named people · ${summary.customCollectionsCount} albums"
                                )
                            }

                            Spacer(modifier = Modifier.height(AppSpacing.md))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                GlassPrimaryButton(
                                    text = if (isExternalBackingUp) "Backing Up..." else "Back Up Now",
                                    icon = AppIcons.BackupRestore,
                                    enabled = !isExternalBackingUp && !isExternalRestoring,
                                    onClick = {
                                        isExternalBackingUp = true
                                        viewModel.createExternalBackupNow { result ->
                                            isExternalBackingUp = false
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val sizeTxt = GlimpseBackupManager.formatByteSize(result.sizeBytes)
                                            Toast.makeText(
                                                context,
                                                if (result.success) "Backup saved ($sizeTxt) to ${result.displayPath}"
                                                else "Failed to write external backup",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )

                                GlassSecondaryButton(
                                    text = if (isExternalRestoring) "Restoring..." else "Restore Backup",
                                    icon = AppIcons.Refresh,
                                    enabled = !isExternalBackingUp && !isExternalRestoring,
                                    onClick = {
                                        if (summary?.exists == true) {
                                            isExternalRestoring = true
                                            viewModel.restoreBackupFromSource(summary.sourceUriString) { success ->
                                                isExternalRestoring = false
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (success) {
                                                    Toast.makeText(
                                                        context,
                                                        "Backup restored successfully",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                } else {
                                                    pickBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                                }
                                            }
                                        } else {
                                            pickBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            GlassSecondaryButton(
                                text = "Encrypted .glimpsebackup & Selective Restore",
                                icon = AppIcons.BackupRestore,
                                onClick = { viewModel.navigateTo(com.example.photo.navigation.Screen.BackupRestore) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            GlassSecondaryButton(
                                text = "Choose Backup File (.json)",
                                icon = AppIcons.Document,
                                enabled = !isExternalBackingUp && !isExternalRestoring,
                                onClick = {
                                    pickBackupLauncher.launch(arrayOf("application/json", "*/*"))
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color.White)
                                    .border(
                                        width = 1.dp,
                                        color = if (!colors.isDark) Color(0x1A000000) else colors.border,
                                        shape = RoundedCornerShape(22.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.splash_logo_custom),
                                    contentDescription = "Glimpse",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(76.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Glimpse",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    color = colors.textSecondary
                                )
                            )

                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        AboutSectionHeader(title = "System & Engine Info")
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            AboutRowCard(
                                title = "Application Version",
                                subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                icon = AppIcons.AboutDiagnostics,
                                iconTint = Color(0xFF38BDF8),
                                trailingContent = {
                                    AboutStatusPill(label = "Current", tint = Color(0xFF38BDF8))
                                }
                            )
                            AboutRowCard(
                                title = "Android SDK Level",
                                subtitle = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                                icon = Icons.Outlined.Code,
                                iconTint = Color(0xFF818CF8),
                                trailingContent = {
                                    Text(
                                        text = "API ${Build.VERSION.SDK_INT}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary
                                        )
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Intelligence Pipeline",
                                subtitle = "Local On-Device Engine",
                                icon = Icons.Outlined.AutoAwesome,
                                iconTint = Color(0xFFF59E0B),
                                trailingContent = {
                                    Text(
                                        text = "Verified",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF22C55E)
                                        )
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Privacy Guarantee",
                                subtitle = "Local Only (No Cloud AI)",
                                icon = Icons.Outlined.PrivacyTip,
                                iconTint = Color(0xFF22C55E),
                                trailingContent = {
                                    AboutStatusPill(label = "● Guaranteed", tint = Color(0xFF22C55E))
                                }
                            )
                            AboutRowCard(
                                title = "View Diagnostic Report",
                                subtitle = "Inspect system state & internal debug logs",
                                icon = Icons.Outlined.Description,
                                iconTint = Color(0xFF60A5FA),
                                onClick = { showDiagnosticDialog = true },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val haptic = LocalHapticFeedback.current
                        var buildTapCount by remember { mutableIntStateOf(0) }
                        var lastBuildTapMs by remember { mutableLongStateOf(0L) }
                        var buildFeedbackMessage by remember { mutableStateOf<String?>(null) }

                        LaunchedEffect(buildFeedbackMessage) {
                            if (buildFeedbackMessage != null) {
                                kotlinx.coroutines.delay(2200L)
                                buildFeedbackMessage = null
                            }
                        }

                        val buildCardShape = RoundedCornerShape(20.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(buildCardShape)
                                .background(colors.cardFillBrush)
                                .border(1.dp, colors.cardBorderBrush, buildCardShape)
                                .clickable {
                                    val nowMs = SystemClock.elapsedRealtime()
                                    val outcome = DevelopmentRegistry.evaluateBuildTap(
                                        currentTapCount = buildTapCount,
                                        lastTapElapsedMs = lastBuildTapMs,
                                        nowElapsedMs = nowMs,
                                        isAlreadyEnabled = isDevelopmentEnabled
                                    )
                                    buildTapCount = outcome.newTapCount
                                    lastBuildTapMs = nowMs
                                    if (outcome.unlockedNow) {
                                        viewModel.setDevelopmentEnabled(true)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    } else if (outcome.newTapCount in 3..5) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    outcome.feedbackMessage?.let { msg ->
                                        buildFeedbackMessage = msg
                                    }
                                }
                                .padding(horizontal = AppSpacing.lg, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Build no.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = DevelopmentRegistry.ENGINE_BUILD_NUMBER,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDevelopmentEnabled) Color(0xFF22C55E) else colors.textSecondary
                                )
                            )
                        }

                        AnimatedVisibility(
                            visible = buildFeedbackMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            val unlockedAccent = isDevelopmentEnabled
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (unlockedAccent) Color(0xFF16A34A).copy(alpha = 0.16f)
                                            else colors.surfaceElevated
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (unlockedAccent) Color(0xFF22C55E).copy(alpha = 0.45f) else colors.border,
                                            shape = CircleShape
                                        )
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = buildFeedbackMessage.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (unlockedAccent) Color(0xFF22C55E) else colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }

                        // Legal & Privacy, Connect, and centered dynamic footer
                        val aboutContext = LocalContext.current
                        var activeLegalDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

                        activeLegalDialog?.let { (dialogTitle, dialogBody) ->
                            AlertDialog(
                                onDismissRequest = { activeLegalDialog = null },
                                containerColor = colors.surfaceElevated,
                                title = {
                                    Text(
                                        text = dialogTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    )
                                },
                                text = {
                                    Text(
                                        text = dialogBody,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = colors.textSecondary,
                                            lineHeight = 20.sp
                                        )
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { activeLegalDialog = null },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.primaryButtonFill,
                                            contentColor = colors.primaryButtonContent
                                        )
                                    ) {
                                        Text("Close")
                                    }
                                }
                            )
                        }

                        fun openAboutExternalUrl(url: String, label: String) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                aboutContext.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(
                                    aboutContext,
                                    "$label link is unavailable right now.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        AboutSectionHeader(title = "Legal & Privacy")
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            AboutRowCard(
                                title = "Privacy Policy",
                                subtitle = "How your local data is protected",
                                icon = Icons.Outlined.PrivacyTip,
                                iconTint = Color(0xFF22C55E),
                                onClick = {
                                    activeLegalDialog = "Privacy Policy" to
                                        "Glimpse processes photos, videos, OCR text, and face recognition 100% on-device. No personal media is uploaded to cloud servers unless you explicitly connect your own cloud vault."
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Terms & Conditions",
                                subtitle = "User agreement and guidelines",
                                icon = Icons.Outlined.Description,
                                iconTint = Color(0xFF60A5FA),
                                onClick = {
                                    activeLegalDialog = "Terms & Conditions" to
                                        "Glimpse is provided as a local-first media gallery and assistant. You retain full ownership and control over all photos, videos, and backups stored on your device."
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Open Source Licenses",
                                subtitle = "Third-party libraries used in Glimpse",
                                icon = Icons.Outlined.Code,
                                iconTint = Color(0xFF818CF8),
                                onClick = {
                                    activeLegalDialog = "Open Source Licenses" to
                                        "Glimpse uses Jetpack Compose, AndroidX Media3, Coil, ML Kit, ONNX Runtime, and Material Icons under their respective Apache 2.0 / MIT licenses."
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        AboutSectionHeader(title = "Connect & Website")
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val tileShape = RoundedCornerShape(16.dp)
                                // Box 1: Official Website
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(tileShape)
                                        .background(colors.cardFillBrush)
                                        .border(1.dp, colors.cardBorderBrush, tileShape)
                                        .clickable {
                                            openAboutExternalUrl("https://glimpse.sudeshcreation.shop", "Official Website")
                                        }
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(if (colors.isDark) Color.White.copy(alpha = 0.92f) else colors.surfaceElevated)
                                                .border(1.dp, colors.border.copy(alpha = 0.45f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = androidx.compose.ui.res.painterResource(com.example.photo.R.drawable.ic_social_website),
                                                contentDescription = null,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            tint = colors.textSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Official Website",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "glimpse.sudeshcreation.shop",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.sp,
                                            color = colors.textSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Box 2: GitHub Repository
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(tileShape)
                                        .background(colors.cardFillBrush)
                                        .border(1.dp, colors.cardBorderBrush, tileShape)
                                        .clickable {
                                            openAboutExternalUrl("https://github.com/sudesh44-ss/photo_app", "GitHub Repository")
                                        }
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(if (colors.isDark) Color.White.copy(alpha = 0.92f) else colors.surfaceElevated)
                                                .border(1.dp, colors.border.copy(alpha = 0.45f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = androidx.compose.ui.res.painterResource(com.example.photo.R.drawable.ic_social_github),
                                                contentDescription = null,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            tint = colors.textSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "GitHub Repository",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "github.com/sudesh44-ss/photo_app",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.sp,
                                            color = colors.textSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            AboutRowCard(
                                title = "Portfolio Website",
                                subtitle = "sudeshcreation.shop",
                                iconRes = com.example.photo.R.drawable.ic_social_website,
                                onClick = {
                                    openAboutExternalUrl("https://sudeshcreation.shop/", "Portfolio Website")
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "GitHub Profile",
                                subtitle = "github.com/sudesh44-ss",
                                iconRes = com.example.photo.R.drawable.ic_social_github,
                                onClick = {
                                    openAboutExternalUrl("https://github.com/sudesh44-ss", "GitHub Profile")
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Email",
                                subtitle = "cybersudesh@gmail.com • Support & feedback",
                                iconRes = com.example.photo.R.drawable.ic_social_gmail,
                                onClick = {
                                    val emailIntent = android.content.Intent(
                                        android.content.Intent.ACTION_SENDTO,
                                        android.net.Uri.parse("mailto:cybersudesh@gmail.com")
                                    )
                                    try {
                                        context.startActivity(emailIntent)
                                    } catch (_: android.content.ActivityNotFoundException) {
                                        Toast.makeText(context, "Email: cybersudesh@gmail.com", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        AboutSectionHeader(title = "Social Media")
                        var activeQrModal by remember { mutableStateOf<com.example.photo.ui.components.SocialQrData?>(null) }
                        activeQrModal?.let { qrData ->
                            com.example.photo.ui.components.SocialQrDialog(
                                data = qrData,
                                onOpenUrl = { url -> openAboutExternalUrl(url, qrData.title) },
                                onDismiss = { activeQrModal = null }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            AboutRowCard(
                                title = "Instagram",
                                subtitle = "@sudesh_surywanshi_ • Tap icon for QR",
                                iconRes = com.example.photo.R.drawable.ic_social_instagram,
                                onClick = { openAboutExternalUrl("https://www.instagram.com/sudesh_surywanshi_", "Instagram") },
                                onIconClick = {
                                    activeQrModal = com.example.photo.ui.components.SocialQrData(
                                        title = "Instagram",
                                        subtitle = "Follow for updates",
                                        handle = "@sudesh_surywanshi_",
                                        url = "https://www.instagram.com/sudesh_surywanshi_",
                                        iconRes = com.example.photo.R.drawable.ic_social_instagram,
                                        qrRes = com.example.photo.R.drawable.qr_instagram
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "X (Twitter)",
                                subtitle = "@sudeshsurywansh • News & announcements",
                                iconRes = com.example.photo.R.drawable.ic_social_x,
                                onClick = { openAboutExternalUrl("https://x.com/sudeshsurywansh", "X") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "YouTube",
                                subtitle = "@sudeshsurywanshi • Tutorials & walkthroughs",
                                iconRes = com.example.photo.R.drawable.ic_social_youtube,
                                onClick = { openAboutExternalUrl("https://www.youtube.com/@sudeshsurywanshi", "YouTube") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "YouTube (Sudesh Creation)",
                                subtitle = "@sudeshcreation • Releases & showcases",
                                iconRes = com.example.photo.R.drawable.ic_social_youtube,
                                onClick = { openAboutExternalUrl("https://youtube.com/@sudeshcreation", "YouTube") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "LinkedIn",
                                subtitle = "in/sudeshsurywanshi",
                                iconRes = com.example.photo.R.drawable.ic_social_linkedin,
                                onClick = { openAboutExternalUrl("https://www.linkedin.com/in/sudeshsurywanshi/", "LinkedIn") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Pinterest",
                                subtitle = "@officialsudeshsurywanshi",
                                iconRes = com.example.photo.R.drawable.ic_social_pinterest,
                                onClick = { openAboutExternalUrl("https://in.pinterest.com/officialsudeshsurywanshi/", "Pinterest") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        AboutSectionHeader(title = "Community")
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            AboutRowCard(
                                title = "Telegram Community",
                                subtitle = "@sudeshsurywanshi • Tap icon for QR",
                                iconRes = com.example.photo.R.drawable.ic_social_telegram,
                                onClick = { openAboutExternalUrl("https://t.me/sudeshsurywanshi", "Telegram Community") },
                                onIconClick = {
                                    activeQrModal = com.example.photo.ui.components.SocialQrData(
                                        title = "Telegram",
                                        subtitle = "Community & updates",
                                        handle = "@sudeshsurywanshi",
                                        url = "https://t.me/sudeshsurywanshi",
                                        iconRes = com.example.photo.R.drawable.ic_social_telegram,
                                        qrRes = com.example.photo.R.drawable.qr_telegram
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            AboutRowCard(
                                title = "Discord Server",
                                subtitle = "Join discussion channels & support",
                                iconRes = com.example.photo.R.drawable.ic_social_discord,
                                onClick = { openAboutExternalUrl("https://discord.com/users/887549328057593857", "Discord Server") },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Glimpse • Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textSecondary.copy(alpha = 0.85f)
                                )
                            )
                            val fullSha256 = remember(context) { readAppSignatureSha256(context) }
                            if (fullSha256 != null) {
                                val shortSha256 = remember(fullSha256) {
                                    if (fullSha256.length > 20) {
                                        "${fullSha256.take(11)}…${fullSha256.takeLast(8)}"
                                    } else fullSha256
                                }
                                val copiedMsg = stringResource(R.string.about_signature_copied)
                                val sigHaptics = LocalHapticFeedback.current
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f), CircleShape)
                                        .border(1.dp, colors.border.copy(alpha = 0.8f), CircleShape)
                                        .clickable {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                            clipboard?.setPrimaryClip(
                                                android.content.ClipData.newPlainText("App Signature (SHA-256)", fullSha256)
                                            )
                                            sigHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.about_signature_label, shortSha256),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = stringResource(R.string.about_copy_signature_cd),
                                        tint = colors.textSecondary.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Made with ❤️ by Sudesh",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary.copy(alpha = 0.9f)
                                )
                            )
                        }
                    }
                }

                "accessibility" -> {
                    item {
                        SettingsCard(title = "Gestures & Quick Actions") {
                            ToggleRow(
                                label = "Shake to Arrange",
                                description = "Shake device on the People screen to sort faces alphabetically by name",
                                checked = shakeToArrangePeople,
                                onCheckedChange = { viewModel.setShakeToArrangePeople(it) }
                            )
                            HorizontalDivider(color = colors.border)
                            ToggleRow(
                                label = "Triple-Tap Image to Extract AI Prompt",
                                description = if (hasSeenPromptStudioIntro) {
                                    "Quickly triple-tap any photo in the viewer to extract its style prompt in Prompt Studio"
                                } else {
                                    "Visit Prompt Studio once from Discover or More ⋮ to unlock this quick-send gesture"
                                },
                                checked = tripleTapPromptStudioEnabled && hasSeenPromptStudioIntro,
                                onCheckedChange = { enabled ->
                                    if (hasSeenPromptStudioIntro) {
                                        viewModel.setTripleTapPromptStudioEnabled(enabled)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Open Prompt Studio once first to enable Triple-Tap Quick-Send",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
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
        com.example.photo.ui.components.GlimpseAlertDialog(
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
        com.example.photo.ui.components.GlimpseAlertDialog(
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
        VaultMultiModeConfigSheet(
            primaryAuthMode = vaultPrimaryAuthMode,
            pinLengthPreference = vaultPinLengthPreference,
            fingerprintEnabled = vaultFingerprintEnabled,
            faceScanEnabled = vaultFaceScanEnabled,
            useSamePassword = vaultUseSamePassword,
            hasDecoyPassword = vaultHasDecoyPassword,
            onSelectScreenLock = {
                viewModel.enableVaultScreenLock()
            },
            onOpenSetupMode = { targetMode ->
                showVaultSettingsSheet = false
                setupCredentialMode = targetMode
            },
            onVerifyCurrentBeforeDisable = {
                showVaultSettingsSheet = false
                if (vaultPrimaryAuthMode.requiresCustomCredential) {
                    verifyDisableVaultLock = true
                } else {
                    viewModel.disableAllVaultLocks()
                    Toast.makeText(context, "Vault Lock disabled", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleFingerprint = { enabled ->
                viewModel.setVaultFingerprintEnabled(enabled)
            },
            onToggleFaceScan = { enabled ->
                viewModel.setVaultFaceScanEnabled(enabled)
            },
            onToggleUseSamePassword = { viewModel.setVaultUseSamePassword(it) },
            onOpenDecoyAction = {
                showVaultSettingsSheet = false
                activePasscodeAction = if (vaultHasDecoyPassword) {
                    VaultPasscodeAction.CHANGE_DECOY
                } else {
                    VaultPasscodeAction.SET_DECOY
                }
            },
            onDismiss = { showVaultSettingsSheet = false }
        )
    }

    setupCredentialMode?.let { targetMode ->
        VaultCredentialSetupDialog(
            mode = targetMode,
            initialPinLength = vaultPinLengthPreference,
            requiresCurrentVerification = vaultPrimaryAuthMode.requiresCustomCredential,
            onVerifyCurrent = { current ->
                viewModel.matchesAnyPrimaryVaultPassword(current)
            },
            onSaveCredential = { secret, savedMode ->
                viewModel.setVaultCredential(secret, savedMode)
                Toast.makeText(context, "${savedMode.displayName} saved", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { setupCredentialMode = null }
        )
    }

    if (verifyDisableVaultLock) {
        VaultUnlockDialog(
            target = VaultLockTarget.FOLDERS,
            onUnlockAttempt = { attempt ->
                viewModel.matchesAnyPrimaryVaultPassword(attempt)
            },
            onUnlockSuccess = {
                verifyDisableVaultLock = false
                viewModel.disableAllVaultLocks()
                Toast.makeText(context, "Vault Lock disabled", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { verifyDisableVaultLock = false }
        )
    }

    activePasscodeAction?.let { action ->
        VaultPasscodeActionDialog(
            action = action,
            onValidateNewPasscode = { act, candidate ->
                if (act == VaultPasscodeAction.SET_DECOY || act == VaultPasscodeAction.CHANGE_DECOY) {
                    if (viewModel.matchesAnyPrimaryVaultPassword(candidate)) {
                        "Decoy PIN must differ from Primary Vault PIN"
                    } else null
                } else null
            },
            onConfirmSet = { newPasscode ->
                when (action) {
                    VaultPasscodeAction.SET_UNIFIED -> viewModel.setVaultUnifiedPassword(newPasscode)
                    VaultPasscodeAction.SET_FOLDERS -> viewModel.setVaultFoldersPassword(newPasscode)
                    VaultPasscodeAction.SET_PHOTOS -> viewModel.setVaultPhotosPassword(newPasscode)
                    VaultPasscodeAction.SET_DECOY -> viewModel.setVaultDecoyPassword(newPasscode)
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
                    VaultPasscodeAction.CHANGE_DECOY -> {
                        if (viewModel.removeVaultDecoyPassword(current)) {
                            viewModel.setVaultDecoyPassword(newPasscode)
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
                    VaultPasscodeAction.REMOVE_DECOY -> viewModel.removeVaultDecoyPassword(current)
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
                val targetNav = pendingVaultNavigation
                unlockTarget = null
                pendingVaultNavigation = null
                if (targetNav != null) {
                    targetNav()
                } else {
                    when (target) {
                        VaultLockTarget.FOLDERS -> onNavigateToHiddenFolders()
                        VaultLockTarget.PHOTOS -> onNavigateToHiddenPhotos()
                    }
                }
            },
            onDismiss = {
                unlockTarget = null
                pendingVaultNavigation = null
            }
        )
    }

    if (showExportVaultDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { if (!isVaultBackupBusy) showExportVaultDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Export Encrypted Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter a backup password (4+ chars). Encrypted with PBKDF2-HMAC-SHA256 + XChaCha20-Poly1305.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = vaultBackupPassword,
                        onValueChange = { vaultBackupPassword = it },
                        label = { Text("Backup Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = vaultBackupPassword.length >= 4 && !isVaultBackupBusy,
                    onClick = {
                        isVaultBackupBusy = true
                        val pw = vaultBackupPassword
                        vaultBackupScope.launch {
                            val res = EncryptedVaultBackupManager.exportEncryptedVault(context, pw)
                            isVaultBackupBusy = false
                            showExportVaultDialog = false
                            vaultBackupPassword = ""
                            res.onSuccess { info ->
                                Toast.makeText(
                                    context,
                                    "Saved ${info.fileName} (${info.itemCount} items, ${info.folderCount} folders)",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(if (isVaultBackupBusy) "Encrypting..." else "Export .glimpsevault")
                }
            },
            dismissButton = {
                TextButton(enabled = !isVaultBackupBusy, onClick = { showExportVaultDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val restoreUri = pendingRestoreVaultUri
    if (restoreUri != null) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { if (!isVaultBackupBusy) pendingRestoreVaultUri = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Restore Encrypted Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the password used to encrypt this .glimpsevault archive.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = vaultBackupPassword,
                        onValueChange = { vaultBackupPassword = it },
                        label = { Text("Archive Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = vaultBackupPassword.isNotBlank() && !isVaultBackupBusy,
                    onClick = {
                        isVaultBackupBusy = true
                        val pw = vaultBackupPassword
                        vaultBackupScope.launch {
                            val res = EncryptedVaultBackupManager.restoreEncryptedVault(context, restoreUri, pw)
                            isVaultBackupBusy = false
                            pendingRestoreVaultUri = null
                            vaultBackupPassword = ""
                            res.onSuccess { info ->
                                viewModel.refreshLibrary()
                                Toast.makeText(
                                    context,
                                    "Restored ${info.restoredItemsCount} vault items & ${info.restoredFoldersCount} hidden folders",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Wrong password or invalid file", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(if (isVaultBackupBusy) "Decrypting..." else "Restore Vault")
                }
            },
            dismissButton = {
                TextButton(enabled = !isVaultBackupBusy, onClick = { pendingRestoreVaultUri = null }) {
                    Text("Cancel")
                }
            }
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
private fun PrivacyRecentsStealthToggleCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (!colors.isDark) Color(0xFFF8F9FA) else Color(0x14FFFFFF))
            .border(1.dp, if (!colors.isDark) Color(0x14000000) else Color(0x26FFFFFF), shape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (checked) accentColor.copy(alpha = 0.18f) else colors.cardFill)
                .border(
                    1.dp,
                    if (checked) accentColor.copy(alpha = 0.45f) else colors.border,
                    RoundedCornerShape(14.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accentColor else colors.textPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            )
        }
        GlassToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SafeViewToggleCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (!colors.isDark) Color(0xFFF8F9FA) else Color(0x14FFFFFF))
            .border(1.dp, if (!colors.isDark) Color(0x14000000) else Color(0x26FFFFFF), shape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (checked) Color(0xFF0284C7).copy(alpha = 0.18f) else colors.cardFill)
                .border(
                    1.dp,
                    if (checked) Color(0xFF38BDF8).copy(alpha = 0.45f) else colors.border,
                    RoundedCornerShape(14.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ScreenLockPortrait,
                contentDescription = null,
                tint = if (checked) Color(0xFF38BDF8) else colors.textPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Safe-View Screen Lock",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
            )
            Text(
                text = "Show lock button in media viewer header to block swiping & app exit until unlocked",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            )
        }
        GlassToggle(checked = checked, onCheckedChange = onCheckedChange)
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

@Composable
private fun SettingsStatusPillBadge(label: String, active: Boolean) {
    val colors = LocalAppColors.current
    val pillBg = if (active) Color(0xFF0EA5E9).copy(alpha = 0.22f) else colors.surfaceElevated
    val pillBorder = if (active) Color(0xFF38BDF8).copy(alpha = 0.55f) else colors.border
    val pillText = if (active) Color(0xFF38BDF8) else colors.textMuted
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(1.dp, pillBorder, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = pillText
            )
        )
    }
}

@Composable
private fun AboutSectionHeader(title: String) {
    val colors = LocalAppColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        ),
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun AboutStatusPill(
    label: String,
    tint: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        )
    }
}

@Composable
private fun AboutRowCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    @androidx.annotation.DrawableRes iconRes: Int? = null,
    iconTint: Color = Color(0xFF38BDF8),
    onClick: (() -> Unit)? = null,
    onIconClick: (() -> Unit)? = null,
    trailingContent: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(16.dp)
    val badgeBg = if (iconRes != null) {
        if (colors.isDark) Color.White.copy(alpha = 0.92f) else colors.surfaceElevated
    } else {
        iconTint.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, cardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg)
                .border(1.dp, colors.border.copy(alpha = 0.45f), CircleShape)
                .then(if (onIconClick != null) Modifier.clickable(onClick = onIconClick) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = title,
                    modifier = Modifier.size(22.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailingContent()
    }
}

private fun readAppSignatureSha256(context: Context): String? {
    return runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return null
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(certBytes)
        digest.joinToString(":") { b -> "%02X".format(b) }
    }.getOrNull()
}
