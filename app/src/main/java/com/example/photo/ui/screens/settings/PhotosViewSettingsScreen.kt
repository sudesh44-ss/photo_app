package com.example.photo.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

@Composable
internal fun GallerySettingsScaffold(
    title: String,
    subtitle: String? = null,
    onBackClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp
                )
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = 4.dp)
        ) {
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.textSecondary,
                        lineHeight = 20.sp
                    ),
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }
            content()
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
internal fun GallerySettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFill)
            .border(1.dp, colors.border, shape)
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
internal fun GalleryToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                )
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        lineHeight = 17.sp
                    )
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun GalleryNavRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                )
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        lineHeight = 17.sp
                    )
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary
        )
    }
}

@Composable
fun PhotosViewSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onToggleOtherAppFolder: (String, Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    val colors = LocalAppColors.current
    var showCustomizeByAppDialog by remember { mutableStateOf(false) }

    GallerySettingsScaffold(title = "Photos view", onBackClick = onBackClick) {
        GallerySettingsCard {
            GalleryToggleRow(
                title = "Stack similar photos",
                subtitle = "Automatically group similar photos that were taken together.",
                checked = settings.stackSimilarPhotos,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_STACK_SIMILAR_PHOTOS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Show dates in grid",
                checked = settings.showDatesInGrid,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_SHOW_DATES_IN_GRID, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Feature photos",
                subtitle = "Automatically enlarge photos in your grid to highlight notable moments",
                checked = settings.featurePhotos,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_FEATURE_PHOTOS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Show shimmer",
                subtitle = "Outlines people or objects in your photos that you can take action on.",
                checked = settings.showShimmer,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_SHOW_SHIMMER, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Show motion preview",
                subtitle = "Auto-play a preview when swiping through motion photos.",
                checked = settings.showMotionPreview,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_SHOW_MOTION_PREVIEW, it) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Content from other apps",
            style = MaterialTheme.typography.titleSmall.copy(
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )

        GallerySettingsCard {
            GalleryToggleRow(
                title = "Show content from other apps",
                checked = settings.showContentFromOtherApps,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_SHOW_OTHER_APPS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Only show backed-up content",
                subtitle = "See photos from other apps that are backed up or are waiting to be backed up",
                checked = settings.onlyShowBackedUpContent,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_ONLY_BACKED_UP, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Hide clutter from other apps",
                subtitle = "Photos like screenshots, GIFs, and memes are hidden after they are backed up",
                checked = settings.hideClutterFromOtherApps,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_HIDE_CLUTTER_OTHER_APPS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryNavRow(
                title = "Customize by app",
                subtitle = if (settings.disabledOtherAppFolders.isEmpty()) "All apps visible"
                else "${settings.disabledOtherAppFolders.size} hidden",
                onClick = { showCustomizeByAppDialog = true }
            )
        }
    }

    if (showCustomizeByAppDialog) {
        val knownFolders = remember { listOf("WhatsApp", "Telegram", "Instagram", "Snapchat", "Downloads", "Screenshots") }
        AlertDialog(
            onDismissRequest = { showCustomizeByAppDialog = false },
            containerColor = if (colors.isDark) Color(0xFF1A1A1E) else Color.White,
            title = { Text("Customize by app", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    knownFolders.forEach { folder ->
                        val enabled = folder !in settings.disabledOtherAppFolders
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleOtherAppFolder(folder, !enabled) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(folder, color = colors.textPrimary, fontSize = 14.sp)
                            Switch(checked = enabled, onCheckedChange = { onToggleOtherAppFolder(folder, it) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomizeByAppDialog = false }) { Text("Done") }
            }
        )
    }
}
