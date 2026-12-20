package com.example.photo.ui.screens.settings

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository
import com.example.photo.ui.theme.LocalAppColors

@Composable
fun MemoryTypesSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onOpenCreations: () -> Unit,
    onBackClick: () -> Unit
) {
    val colors = LocalAppColors.current
    GallerySettingsScaffold(
        title = "Memory types",
        subtitle = "Select which types of memories you want to see featured above your Photos view",
        onBackClick = onBackClick
    ) {
        GallerySettingsCard {
            GalleryToggleRow(
                title = "Time-based memories",
                subtitle = "Photos from featured days and previous years",
                checked = settings.memoryTypeTimeBased,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_MEM_TYPE_TIME_BASED, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Themed memories",
                subtitle = "Photos about people, places, and things",
                checked = settings.memoryTypeThemed,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_MEM_TYPE_THEMED, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Interactive memories",
                subtitle = "Enjoy games, quizzes, and other interactive photo experiences",
                checked = settings.memoryTypeInteractive,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_MEM_TYPE_INTERACTIVE, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryNavRow(
                title = "Creations",
                onClick = onOpenCreations
            )
        }
    }
}
