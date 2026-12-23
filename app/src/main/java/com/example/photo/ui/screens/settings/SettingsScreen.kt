package com.example.photo.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.BuildConfig
import com.example.photo.engine.cloud.GooglePhotosBridge
import com.example.photo.engine.cloud.GooglePhotosStatus
import com.example.photo.engine.diagnostics.CrashReportManager
import com.example.photo.engine.update.GitHubReleaseInfo
import com.example.photo.engine.update.UpdateUiState
import com.example.photo.model.ThemeMode
import com.example.photo.ui.components.GlassSettingsCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.GooglePhotosImportProgressPill
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SettingsSectionItem(
    val key: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

val settingsSections = listOf(
    SettingsSectionItem(
        key = "scanning",
        title = "Scanning & Library",
        description = "Media access, auto-detect, folder filters, scan status",
        icon = AppIcons.ScanningLibrary
    ),
    SettingsSectionItem(
        key = "intelligence",
        title = "Intelligence & Classification",
        description = "Analysis mode, dynamic discovery, multi-category rules",
        icon = AppIcons.IntelligenceClassification
    ),
    SettingsSectionItem(
        key = "categories",
        title = "Categories & Organization",
        description = "Category rules, hierarchy, hiding, merging, collections",
        icon = AppIcons.CategoriesOrganization
    ),
    SettingsSectionItem(
        key = "search",
        title = "Search & Suggestions",
        description = "Smart search, OCR text indexing, topic filters, history",
        icon = AppIcons.SearchSuggestions
    ),
    SettingsSectionItem(
        key = "privacy",
        title = "Privacy & Security",
        description = "Local-only verification, biometric lock, OCR data purge",
        icon = AppIcons.PrivacySecurity
    ),
    SettingsSectionItem(
        key = "performance",
        title = "Performance & Battery",
        description = "Battery-aware processing, concurrency, background jobs",
        icon = AppIcons.PerformanceBattery
    ),
    SettingsSectionItem(
        key = "appearance",
        title = "Appearance & Display",
        description = "Theme, grid density, screen wake & photo auto-rotate",
        icon = AppIcons.AppearanceDisplay
    ),
    SettingsSectionItem(
        key = "accessibility",
        title = "Accessibility",
        description = "Shake to arrange People & gesture accessibility options",
        icon = Icons.Outlined.AccessibilityNew
    ),
    SettingsSectionItem(
        key = "storage",
        title = "Data & Storage",
        description = "Cache sizes, index rebuild, metadata export & reset",
        icon = AppIcons.DataStorage
    ),
    SettingsSectionItem(
        key = "backup",
        title = "Backup & Restore",
        description = "Export and restore categories, metadata, and preferences",
        icon = AppIcons.BackupRestore
    ),
    SettingsSectionItem(
        key = "about",
        title = "About & Diagnostics",
        description = "Version numbers, engine pipeline, privacy diagnostics",
        icon = AppIcons.AboutDiagnostics
    ),
    SettingsSectionItem(
        key = "photos_view",
        title = "Photos view",
        description = "Stacking, dates, featured photos, shimmer & other apps",
        icon = Icons.Outlined.GridView
    ),
    SettingsSectionItem(
        key = "photo_grid_playback",
        title = "Photo grid playback",
        description = "Auto-play videos and motion photos in the grid",
        icon = Icons.Outlined.PlayCircle
    ),
    SettingsSectionItem(
        key = "memories",
        title = "Memories",
        description = "Hide people & dates, memory types, creations & music",
        icon = AppIcons.Sparkles
    ),
    SettingsSectionItem(
        key = "organize_outfits",
        title = "Organize your outfits",
        description = "Automatically find clothes and build a browsable wardrobe",
        icon = AppIcons.Sparkle
    )
)

/**
 * AMOLED Liquid Glass Root Settings Screen:
 * - 10-item layout with center-aligned "Settings" header
 * - 42.dp icon rings with 1.5.dp monochrome line icons
 * - Clean uncluttered cards without trailing badges
 * - Pure #000000 canvas
 * - bottom content padding = 96.dp anti-overlap
 */
@Composable
fun SettingsScreen(
    currentThemeMode: ThemeMode,
    isSmartSidebarEnabled: Boolean = false,
    ytVideoExperienceEnabled: Boolean = true,
    onToggleYtVideoExperience: (Boolean) -> Unit = {},
    isReelsFeedEnabled: Boolean = false,
    onToggleReelsFeed: (Boolean) -> Unit = {},
    googlePhotosImportMessage: String? = null,
    availableUpdate: GitHubReleaseInfo? = null,
    updateUiState: UpdateUiState = UpdateUiState.Idle,
    onSectionClick: (String) -> Unit,
    onSmartSidebarClick: () -> Unit = {},
    onImportGooglePhotosClick: () -> Unit = {},
    onAppUpdateClick: () -> Unit = {},
    onBugReportClick: () -> Unit = {},
    notificationsSummary: String = "All alerts active",
    onNotificationsClick: () -> Unit = {},
    isDevelopmentEnabled: Boolean = false,
    onDevelopmentClick: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var googlePhotosStatus by remember { mutableStateOf(GooglePhotosBridge.inspectStatus(context)) }
    var permissionsSnapshot by remember { mutableStateOf(AppPermissionsSnapshot.capture(context)) }
    val crashLogsVersion by CrashReportManager.reportsVersionFlow.collectAsState()
    var bugReportCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(crashLogsVersion) {
        bugReportCount = withContext(Dispatchers.IO) {
            CrashReportManager.getReportCount(context)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                googlePhotosStatus = GooglePhotosBridge.inspectStatus(context)
                permissionsSnapshot = AppPermissionsSnapshot.capture(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val trimmedQuery = searchQuery.trim()
    val isFiltering = isSearchActive && trimmedQuery.isNotEmpty()

    BackHandler(enabled = isSearchActive) {
        searchQuery = ""
        keyboardController?.hide()
        isSearchActive = false
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    fun matchesQuery(title: String, subtitle: String, keywords: String = ""): Boolean {
        if (!isFiltering) return true
        val q = trimmedQuery.lowercase()
        return title.lowercase().contains(q) ||
            subtitle.lowercase().contains(q) ||
            keywords.lowercase().contains(q)
    }

    val showGooglePhotos = matchesQuery(
        "Google Photos",
        "cloud backup sync connect backblaze b2 import account",
        "cloud backup b2 photos gmail"
    )
    val showYtPlayer = matchesQuery(
        "YouTube-style video player",
        "Use Up Next feed, folder chips & mini-player for videos",
        "video player yt pip mini"
    )
    val showReelsFeed = matchesQuery(
        "Enable Reels-Style Video Feed",
        "Show short vertical feed entry icon for local video browsing",
        "reels short vertical video"
    )
    val filteredSections = remember(settingsSections, trimmedQuery, isFiltering, currentThemeMode) {
        settingsSections.filter { section ->
            val extraKeywords = when (section.key) {
                "appearance" -> "theme dark light amoled greeting emoji name font grid"
                "search" -> "ocr text index smart search suggestions"
                "intelligence" -> "face biometric clustering diagnostics rebuild face clusters ai accuracy"
                "categories" -> "category rules hierarchy merging organize outfits wardrobe"
                "privacy" -> "lock biometric fingerprint vault ocr purge security"
                "scanning" -> "scan library media folder auto-detect"
                "about" -> "version diagnostics legal privacy policy licenses github social"
                "backup" -> "export restore backup json"
                else -> section.key
            }
            val sub = if (section.key == "appearance") {
                "Theme: ${currentThemeMode.displayName} • Viewer display"
            } else {
                section.description
            }
            matchesQuery(section.title, sub, extraKeywords)
        }
    }
    val extensionsManager = remember(context) { com.example.photo.engine.extensions.ExtensionManager.getInstance(context) }
    val activeExtensionsCount by extensionsManager.activeCount.collectAsState()
    val showNotifications = matchesQuery(
        "Notifications",
        notificationsSummary,
        "alerts bell badge sound"
    )
    val showPermissions = matchesQuery(
        "Permissions",
        "Photos, Manage Media, Camera & Battery",
        "access storage delete camera battery"
    )
    val showDevelopment = isDevelopmentEnabled && matchesQuery(
        "Development",
        "AI models, extraction pipelines & engine architecture",
        "dev debug models"
    )
    val showSmartSidebar = matchesQuery(
        "Smart Sidebar",
        "Floating edge shortcut bar for quick screenshot search",
        "floating edge overlay"
    )
    val showAppUpdate = matchesQuery(
        "App Update",
        "GitHub Releases version check download install",
        "update release apk version"
    )
    val showBugReport = matchesQuery(
        "Bug Report",
        "Crash & Issue Logs • 100% on-device diagnostics",
        "crash logs error report"
    )
    val showExtensions = matchesQuery(
        "Extensions",
        "Manage optional add-ons & plugins",
        "extensions plugins addons modules"
    )
    val totalMatches = (if (showGooglePhotos) 1 else 0) +
        (if (showExtensions) 1 else 0) +
        (if (showYtPlayer) 1 else 0) +
        (if (showReelsFeed) 1 else 0) +
        filteredSections.size +
        (if (showNotifications) 1 else 0) +
        (if (showPermissions) 1 else 0) +
        (if (showDevelopment) 1 else 0) +
        (if (showSmartSidebar) 1 else 0) +
        (if (showAppUpdate) 1 else 0) +
        (if (showBugReport) 1 else 0)

    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Animated expandable top bar (Default: [<] Settings [🔍] -> Expanded: [<] [ Search settings... × ])
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0x18FFFFFF) else Color(0x0E000000))
                    .border(1.dp, colors.border, CircleShape)
                    .clickable {
                        if (isSearchActive) {
                            searchQuery = ""
                            keyboardController?.hide()
                            isSearchActive = false
                        } else {
                            onBackClick()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            AnimatedContent(
                targetState = isSearchActive,
                transitionSpec = {
                    if (targetState) {
                        (expandHorizontally(
                            expandFrom = Alignment.End,
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                        ) + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
                    } else {
                        fadeIn(tween(180)) togetherWith
                            (shrinkHorizontally(
                                shrinkTowards = Alignment.End,
                                animationSpec = tween(220)
                            ) + fadeOut(tween(150)))
                    }
                },
                modifier = Modifier.weight(1f),
                label = "settings_search_bar"
            ) { expanded ->
                if (!expanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0x18FFFFFF) else Color(0x0E000000))
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { isSearchActive = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search settings",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (colors.isDark) Color(0x1FFFFFFF) else Color(0xFFF1F2F6))
                            .border(1.dp, colors.border, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search settings...",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        color = colors.textSecondary.copy(alpha = 0.7f)
                                    )
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.textPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }
            }
        }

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
            if (isFiltering) {
                item(key = "search_results_caption") {
                    Text(
                        text = if (totalMatches > 0) {
                            "Results matching \"$trimmedQuery\""
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        ),
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                    )
                }
            }

            if (isFiltering && totalMatches == 0) {
                item(key = "search_empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No settings found",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                color = colors.textSecondary
                            )
                        )
                    }
                }
            }

            if (showGooglePhotos) item(key = "connected_services_google_photos") {
                GooglePhotosConnectedCard(
                    status = googlePhotosStatus,
                    importMessage = googlePhotosImportMessage,
                    onImportPhotosClick = onImportGooglePhotosClick,
                    onCloudSettingsClick = {
                        if (!GooglePhotosBridge.openCloudMediaSettings(context)) {
                            Toast.makeText(context, "Cloud Media settings not available on this OS version", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenGooglePhotosClick = {
                        if (!GooglePhotosBridge.openGooglePhotosApp(context)) {
                            Toast.makeText(context, "Google Photos app is not installed", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            val sectionsByKey = settingsSections.associateBy { it.key }
            val filteredKeys = filteredSections.map { it.key }.toSet()

            fun hasSection(key: String): Boolean = key in filteredKeys

            val showGroup1 = hasSection("appearance") || hasSection("photos_view") ||
                showYtPlayer || showReelsFeed || hasSection("memories")
            val showGroup2 = hasSection("scanning") || hasSection("intelligence") ||
                hasSection("categories") || hasSection("search")
            val showGroup3 = showSmartSidebar || showExtensions || showNotifications || hasSection("accessibility")
            val showGroup4 = hasSection("privacy") || showPermissions || hasSection("storage") ||
                hasSection("backup") || hasSection("performance") || showDevelopment
            val showGroup5 = showAppUpdate || showBugReport || hasSection("about")

            // GROUP 1: Appearance & Experience
            if (showGroup1) {
                if (!isFiltering) item(key = "header_group_1") { SettingsGroupHeader("Appearance & Experience") }
                if (hasSection("appearance")) {
                    val s = sectionsByKey.getValue("appearance")
                    item(key = s.key) {
                        GlassSettingsCard(
                            title = s.title,
                            subtitle = "Theme: ${currentThemeMode.displayName} • Greeting, grid & viewer",
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
                if (hasSection("photos_view")) {
                    val s = sectionsByKey.getValue("photos_view")
                    item(key = "photos_and_grid_view") {
                        GlassSettingsCard(
                            title = "Photos & Grid View",
                            subtitle = "Stacking, dates, shimmer, grid auto-play & other apps",
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
                if (showYtPlayer) item(key = "youtube_style_video_player") {
                    GlassSettingsCard(
                        title = "YouTube-style video player & mini-window",
                        subtitle = "Collapsible watch screen, floating mini-player & Up Next queue",
                        icon = Icons.Outlined.OndemandVideo,
                        onClick = { onSectionClick("youtube_player_settings") },
                        trailingContent = {
                            GlassToggle(
                                checked = ytVideoExperienceEnabled,
                                onCheckedChange = onToggleYtVideoExperience
                            )
                        }
                    )
                }
                if (showReelsFeed) item(key = "enable_reels_style_feed") {
                    GlassSettingsCard(
                        title = "Enable Reels-Style Video Feed",
                        subtitle = "Show short vertical feed entry icon for local video browsing",
                        icon = Icons.Outlined.VideoLibrary,
                        onClick = { onToggleReelsFeed(!isReelsFeedEnabled) },
                        trailingContent = {
                            GlassToggle(
                                checked = isReelsFeedEnabled,
                                onCheckedChange = onToggleReelsFeed
                            )
                        }
                    )
                }
                if (hasSection("memories")) {
                    val s = sectionsByKey.getValue("memories")
                    item(key = s.key) {
                        GlassSettingsCard(
                            title = "Memories & Stories",
                            subtitle = s.description,
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
            }

            // GROUP 2: Smart Engine & Library
            if (showGroup2) {
                if (!isFiltering) item(key = "header_group_2") { SettingsGroupHeader("Smart Engine & Library") }
                listOf("scanning", "intelligence", "categories", "search").forEach { key ->
                    if (hasSection(key)) {
                        val s = sectionsByKey.getValue(key)
                        item(key = s.key) {
                            GlassSettingsCard(
                                title = s.title,
                                subtitle = if (key == "categories") {
                                    "Category rules, hierarchy, merging & organize outfits"
                                } else {
                                    s.description
                                },
                                icon = s.icon,
                                onClick = { onSectionClick(s.key) }
                            )
                        }
                    }
                }
            }

            // GROUP 3: Controls & Tools
            if (showGroup3) {
                if (!isFiltering) item(key = "header_group_3") { SettingsGroupHeader("Controls & Tools") }
                if (showSmartSidebar) item(key = "smart_sidebar") {
                    GlassSettingsCard(
                        title = "Smart Sidebar",
                        subtitle = if (isSmartSidebarEnabled) {
                            "Active • Floating edge shortcut bar for quick screenshot search"
                        } else {
                            "Floating edge shortcut bar for quick screenshot search"
                        },
                        icon = AppIcons.Sparkles,
                        onClick = onSmartSidebarClick
                    )
                }
                if (showNotifications) item(key = "notifications_row") {
                    GlassSettingsCard(
                        title = "Notifications",
                        subtitle = notificationsSummary,
                        icon = Icons.Rounded.NotificationsNone,
                        onClick = onNotificationsClick
                    )
                }
                if (showExtensions) item(key = "extensions_row") {
                    GlassSettingsCard(
                        title = "Extensions",
                        subtitle = "Manage optional add-ons & plugins",
                        icon = Icons.Rounded.Extension,
                        onClick = { onSectionClick("extensions") },
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (activeExtensionsCount > 0) Color(0xFF22C55E).copy(alpha = 0.16f)
                                        else colors.surfaceElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (activeExtensionsCount > 0) Color(0xFF22C55E).copy(alpha = 0.4f)
                                        else colors.border,
                                        CircleShape
                                    )
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "$activeExtensionsCount Active",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (activeExtensionsCount > 0) Color(0xFF22C55E) else colors.textSecondary
                                    )
                                )
                            }
                        }
                    )
                }
                if (hasSection("accessibility")) {
                    val s = sectionsByKey.getValue("accessibility")
                    item(key = s.key) {
                        GlassSettingsCard(
                            title = s.title,
                            subtitle = s.description,
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
            }

            // GROUP 4: Privacy, Storage & System
            if (showGroup4) {
                if (!isFiltering) item(key = "header_group_4") { SettingsGroupHeader("Privacy, Storage & System") }
                if (hasSection("privacy")) {
                    val s = sectionsByKey.getValue("privacy")
                    item(key = s.key) {
                        GlassSettingsCard(
                            title = s.title,
                            subtitle = s.description,
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
                if (showPermissions) item(key = "permissions_row") {
                    GlassSettingsCard(
                        title = "Permissions",
                        subtitle = "${permissionsSnapshot.summaryText()} • Photos, Manage Media, Camera & Battery",
                        icon = AppIcons.PrivacySecurity,
                        onClick = { onSectionClick("permissions") }
                    )
                }
                listOf("storage", "backup", "performance").forEach { key ->
                    if (hasSection(key)) {
                        val s = sectionsByKey.getValue(key)
                        item(key = s.key) {
                            GlassSettingsCard(
                                title = s.title,
                                subtitle = s.description,
                                icon = s.icon,
                                onClick = { onSectionClick(s.key) }
                            )
                        }
                    }
                }
                if (showDevelopment) item(key = "development") {
                    GlassSettingsCard(
                        title = "Development",
                        subtitle = "AI models, extraction pipelines & engine architecture",
                        icon = Icons.Outlined.Code,
                        onClick = onDevelopmentClick
                    )
                }
            }

            // GROUP 5: App & Support
            if (showGroup5) {
                if (!isFiltering) item(key = "header_group_5") { SettingsGroupHeader("App & Support") }
                if (showAppUpdate) item(key = "app_update") {
                    val updateSubtitle = when {
                        updateUiState is UpdateUiState.Checking -> "Checking GitHub Releases..."
                        updateUiState is UpdateUiState.Downloading ->
                            "Downloading v${updateUiState.release.versionName} (${updateUiState.progressPercent}%)"
                        availableUpdate != null -> "New version v${availableUpdate.versionName} available"
                        else -> "Current v${BuildConfig.VERSION_NAME} • Up to date"
                    }

                    GlassSettingsCard(
                        title = "App Update",
                        subtitle = updateSubtitle,
                        icon = AppIcons.Download,
                        onClick = onAppUpdateClick,
                        trailingContent = if (availableUpdate != null) {
                            {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF16A34A))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Update",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    )
                                }
                            }
                        } else null
                    )
                }
                if (showBugReport) item(key = "bug_report") {
                    GlassSettingsCard(
                        title = "Bug Report",
                        subtitle = if (bugReportCount > 0) {
                            "$bugReportCount saved log${if (bugReportCount == 1) "" else "s"} • Crash & Issue Logs"
                        } else {
                            "Crash & Issue Logs • 100% on-device diagnostics"
                        },
                        icon = Icons.Outlined.BugReport,
                        onClick = onBugReportClick,
                        trailingContent = if (bugReportCount > 0) {
                            {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "$bugReportCount",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    )
                                }
                            }
                        } else null
                    )
                }
                if (hasSection("about")) {
                    val s = sectionsByKey.getValue("about")
                    item(key = s.key) {
                        GlassSettingsCard(
                            title = s.title,
                            subtitle = s.description,
                            icon = s.icon,
                            onClick = { onSectionClick(s.key) }
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    val colors = LocalAppColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        ),
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun GooglePhotosConnectedCard(
    status: GooglePhotosStatus,
    importMessage: String?,
    onImportPhotosClick: () -> Unit,
    onCloudSettingsClick: () -> Unit,
    onOpenGooglePhotosClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(AppRadii.cardLarge)
    val badgeBg = when {
        status.isCloudProviderActive || status.isInstalled -> Color(0x2816A34A)
        else -> Color(0x20FFFFFF)
    }
    val badgeTextColor = when {
        status.isCloudProviderActive || status.isInstalled -> Color(0xFF4ADE80)
        else -> colors.textSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardFill)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0x18FFFFFF) else Color(0x0C000000))
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudQueue,
                    contentDescription = "Google Photos",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Google Photos",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = status.statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = badgeTextColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
                Text(
                    text = "Browse cloud albums & import offline into Glimpse via Android Cloud Picker",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                )
            }
        }

        if (!importMessage.isNullOrBlank()) {
            GooglePhotosImportProgressPill(
                message = importMessage,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primaryButtonFill)
                    .clickable(onClick = onImportPhotosClick)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = colors.primaryButtonContent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Import Photos",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = colors.primaryButtonContent,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0x16FFFFFF) else Color(0x0D000000))
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onCloudSettingsClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Cloud Media Settings",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            if (status.isInstalled) {
                Text(
                    text = "Open",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenGooglePhotosClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}
