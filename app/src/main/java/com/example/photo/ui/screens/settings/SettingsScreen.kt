package com.example.photo.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.BuildConfig
import com.example.photo.engine.update.GitHubReleaseInfo
import com.example.photo.engine.update.UpdateUiState
import com.example.photo.model.ThemeMode
import com.example.photo.ui.components.GlassSettingsCard
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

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
        description = "System, Light, Dark, AMOLED Black, grid density",
        icon = AppIcons.AppearanceDisplay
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
    availableUpdate: GitHubReleaseInfo? = null,
    updateUiState: UpdateUiState = UpdateUiState.Idle,
    onSectionClick: (String) -> Unit,
    onAppUpdateClick: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        GlassTopBar(
            title = "Settings",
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
            items(settingsSections, key = { it.key }) { section ->
                val subtitle = if (section.key == "appearance") {
                    "Theme: ${currentThemeMode.displayName}"
                } else {
                    section.description
                }

                GlassSettingsCard(
                    title = section.title,
                    subtitle = subtitle,
                    icon = section.icon,
                    onClick = { onSectionClick(section.key) }
                )
            }

            item(key = "app_update") {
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
        }
    }
}
