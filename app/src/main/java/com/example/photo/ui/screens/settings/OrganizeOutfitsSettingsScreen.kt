package com.example.photo.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.runtime.Composable
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository

@Composable
fun OrganizeOutfitsSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    GallerySettingsScaffold(
        title = "Organize your outfits",
        subtitle = "The Outfits collection automatically finds clothes you wear and uses AI to generate a browsable wardrobe.",
        onBackClick = onBackClick
    ) {
        GallerySettingsCard {
            GalleryToggleRow(
                title = "Organize your outfits",
                icon = Icons.Rounded.Checkroom,
                checked = settings.organizeOutfitsEnabled,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_ORGANIZE_OUTFITS, it) }
            )
        }
    }
}
