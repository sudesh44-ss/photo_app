package com.example.photo.ui.screens.settings

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import com.example.photo.data.GalleryDisplaySettings
import com.example.photo.data.GalleryPreferencesRepository
import com.example.photo.ui.theme.LocalAppColors

@Composable
fun PhotoGridPlaybackSettingsScreen(
    settings: GalleryDisplaySettings,
    onToggle: (String, Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    val colors = LocalAppColors.current
    GallerySettingsScaffold(
        title = "Photo grid playback",
        subtitle = "Choose what items will automatically play in your photo grid. Recommended for a more seamless experience in the app.",
        onBackClick = onBackClick
    ) {
        GallerySettingsCard {
            GalleryToggleRow(
                title = "Videos",
                checked = settings.gridAutoPlayVideos,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_GRID_PLAYBACK_VIDEOS, it) }
            )
            HorizontalDivider(color = colors.border)
            GalleryToggleRow(
                title = "Motion photos",
                checked = settings.gridAutoPlayMotionPhotos,
                onCheckedChange = { onToggle(GalleryPreferencesRepository.KEY_GRID_PLAYBACK_MOTION, it) }
            )
        }
    }
}
