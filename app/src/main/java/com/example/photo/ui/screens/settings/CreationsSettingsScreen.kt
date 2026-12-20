package com.example.photo.ui.screens.settings

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository
import com.example.photo.ui.theme.LocalAppColors

@Composable
fun CreationsSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    val colors = LocalAppColors.current
    GallerySettingsScaffold(
        title = "Creations",
        subtitle = "Select the types of creations to be shown in your memories and create tab",
        onBackClick = onBackClick
    ) {
        GallerySettingsCard {
            GalleryToggleRow(
                title = "Animations",
                checked = settings.creationAnimations,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_ANIMATIONS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Cinematics",
                checked = settings.creationCinematics,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_CINEMATICS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Collages",
                checked = settings.creationCollages,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_COLLAGES, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Color Pops",
                checked = settings.creationColorPops,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_COLOR_POPS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Remix",
                checked = settings.creationRemix,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_REMIX, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Stylized photos",
                checked = settings.creationStylizedPhotos,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_CREATION_STYLIZED, it) }
            )
        }
    }
}
