package com.example.photo.ui.screens.backup

import android.widget.Toast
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.photo.data.BackupMetadata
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
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.ui.viewmodel.MainViewModel

/**
 * Dedicated Backup & Restore Center for exporting/importing app intelligence metadata.
 * AMOLED Liquid Glass Refactored.
 */
@Composable
fun BackupRestoreScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var isBackingUp by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var latestBackup by remember { mutableStateOf<BackupMetadata?>(null) }

    LaunchedEffect(Unit) {
        latestBackup = viewModel.getLatestBackupMetadata()
    }

    var includeCategories by remember { mutableStateOf(true) }
    var includeCollections by remember { mutableStateOf(true) }
    var includeAnalysisMetadata by remember { mutableStateOf(true) }
    var includeUserSettings by remember { mutableStateOf(true) }

    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Backup & Restore",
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
            // Status Card
            item {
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        GlassIconRing(
                            icon = AppIcons.BackupRestore,
                            size = 56.dp,
                            iconSize = 28.dp
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        Text(
                            text = "Metadata Backup Status",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = if (latestBackup != null) {
                                val sizeKb = latestBackup!!.sizeBytes / 1024
                                "Last Backup: ${latestBackup!!.formattedDate} (${sizeKb} KB)"
                            } else {
                                "No backup archives created on this device yet"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.xs))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = AppIcons.Folder,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Offline JSON format (original image files excluded)",
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                            )
                        }

                        if (isBackingUp || isRestoring) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBackingUp) "Exporting metadata to internal storage..." else "Restoring metadata from archive...",
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                            )
                        }
                    }
                }
            }

            // Backup Scope Checklist
            item {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, shape)
                        .padding(AppSpacing.lg)
                ) {
                    Column {
                        Text(
                            text = "Included in Backup Archive",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        GlassCheckRow(label = "Categories & Hierarchy", checked = includeCategories, onToggle = { includeCategories = it })
                        GlassCheckRow(label = "Collections & Favorites", checked = includeCollections, onToggle = { includeCollections = it })
                        GlassCheckRow(label = "Analysis Metadata & Tags", checked = includeAnalysisMetadata, onToggle = { includeAnalysisMetadata = it })
                        GlassCheckRow(label = "App Settings & Themes", checked = includeUserSettings, onToggle = { includeUserSettings = it })
                    }
                }
            }

            // Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    GlassPrimaryButton(
                        text = "Create Backup",
                        icon = AppIcons.BackupRestore,
                        onClick = {
                            isBackingUp = true
                            viewModel.createBackup { result ->
                                isBackingUp = false
                                latestBackup = result
                                Toast.makeText(context, "Backup saved (${result.sizeBytes} bytes)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !isBackingUp && !isRestoring,
                        modifier = Modifier.weight(1f)
                    )

                    GlassSecondaryButton(
                        text = "Restore",
                        icon = AppIcons.Refresh,
                        onClick = {
                            isRestoring = true
                            viewModel.restoreBackup { success ->
                                isRestoring = false
                                if (success) {
                                    Toast.makeText(context, "Metadata restored successfully", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "No backup file found to restore", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isBackingUp && !isRestoring && latestBackup != null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCheckRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.sm))
            .clickable { onToggle(!checked) }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (checked) colors.textPrimary else colors.textSecondary
            )
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.dp, if (checked) colors.textPrimary else colors.border, CircleShape)
                .background(if (checked) colors.textPrimary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = colors.background,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
