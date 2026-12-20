package com.example.photo.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository
import com.example.photo.ui.theme.LocalAppColors

@Composable
fun MemoriesSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onAddHiddenDateRange: (String) -> Unit,
    onRemoveHiddenDateRange: (String) -> Unit,
    onOpenHidePeople: () -> Unit,
    onOpenMemoryTypes: () -> Unit,
    onOpenNotifications: () -> Unit,
    onBackClick: () -> Unit
) {
    val colors = LocalAppColors.current
    var showHideDatesDialog by remember { mutableStateOf(false) }

    GallerySettingsScaffold(
        title = "Memories",
        subtitle = "Manage memories above the Photos view.",
        onBackClick = onBackClick
    ) {
        GallerySettingsCard {
            GalleryNavRow(
                title = "Hide people & pets",
                icon = Icons.Rounded.PersonOff,
                onClick = onOpenHidePeople
            )
            HorizontalDivider(color = colors.border)
            GalleryNavRow(
                title = "Hide dates",
                subtitle = if (settings.hiddenMemoryDateRanges.isEmpty()) "No dates hidden"
                else "${settings.hiddenMemoryDateRanges.size} date range(s) hidden",
                icon = Icons.Rounded.CalendarMonth,
                onClick = { showHideDatesDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        GallerySettingsCard {
            GalleryNavRow(
                title = "Memory types",
                subtitle = "Choose which memories to show above the Photos view",
                onClick = onOpenMemoryTypes
            )
            HorizontalDivider(color = colors.border)
            GalleryNavRow(
                title = "Notifications",
                onClick = onOpenNotifications
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Background music",
                subtitle = "Play background music in memories",
                checked = settings.memoriesBackgroundMusic,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_MEMORIES_BG_MUSIC, it) }
            )
        }
    }

    if (showHideDatesDialog) {
        var newDateInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHideDatesDialog = false },
            containerColor = if (colors.isDark) Color(0xFF1A1A1E) else Color.White,
            title = { Text("Hide dates", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newDateInput,
                        onValueChange = { newDateInput = it },
                        label = { Text("Date or range (e.g., 2024-05-12)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            if (newDateInput.isNotBlank()) {
                                onAddHiddenDateRange(newDateInput)
                                newDateInput = ""
                            }
                        }
                    ) { Text("Add Hidden Date") }
                    settings.hiddenMemoryDateRanges.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRemoveHiddenDateRange(entry) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(entry, color = colors.textPrimary, fontSize = 13.sp)
                            IconButton(onClick = { onRemoveHiddenDateRange(entry) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFE11D48))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHideDatesDialog = false }) { Text("Done") }
            }
        )
    }
}
