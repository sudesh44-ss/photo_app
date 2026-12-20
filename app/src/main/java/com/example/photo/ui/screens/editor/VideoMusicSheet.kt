package com.example.photo.ui.screens.editor

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.MusicMoodFilter
import com.example.photo.engine.editor.VideoAudioTrackSpec
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Expandable half-to-full-screen Music picker sheet (100476.jpg & 100477.jpg)
 * with On-Device MediaStore audio query, system picker launcher, mood filters,
 * and Original Video vs Music volume balance controls.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoMusicSheet(
    selectedTrack: VideoAudioTrackSpec?,
    originalVolume: Float,
    musicVolume: Float,
    pickedDeviceTracks: List<VideoAudioTrackSpec>,
    accentColor: Color,
    onLaunchDeviceAudioPicker: () -> Unit,
    onSelectTrack: (VideoAudioTrackSpec) -> Unit,
    onRemoveTrack: () -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    var selectedMood by remember { mutableStateOf(MusicMoodFilter.ALL) }
    var mediaStoreTracks by remember { mutableStateOf<List<VideoAudioTrackSpec>>(emptyList()) }

    LaunchedEffect(Unit) {
        mediaStoreTracks = queryDeviceAudioTracks(context)
    }

    val combinedTracks = remember(pickedDeviceTracks, mediaStoreTracks) {
        (pickedDeviceTracks + mediaStoreTracks + VideoEditorState.builtInMoodTracks)
            .distinctBy { it.uriString ?: it.id }
    }
    val visibleTracks = remember(combinedTracks, selectedMood) {
        if (selectedMood == MusicMoodFilter.ALL) combinedTracks
        else combinedTracks.filter { it.mood == selectedMood || it.isOnDevice }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = if (isDarkSurface) Color(0xFF12161E) else Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Music",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                )
                if (selectedTrack != null) {
                    TextButton(onClick = onRemoveTrack) {
                        Text("Remove Track", color = Color(0xFFEF4444), fontSize = 13.sp)
                    }
                }
            }

            // Leading "On device" outlined pill + horizontal Mood Filter pills (100476.jpg)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "on_device_picker") {
                    OutlinedButton(
                        onClick = onLaunchDeviceAudioPicker,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, accentColor),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "On device",
                            color = accentColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                items(MusicMoodFilter.entries, key = { it.name }) { mood ->
                    val isSelected = mood == selectedMood
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) colors.textPrimary else colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable { selectedMood = mood }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isSelected && mood == MusicMoodFilter.ALL) "✓ ${mood.label}" else mood.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) colors.background else colors.textPrimary
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            // Original Video vs Music Volume mixer when a track is attached
            if (selectedTrack != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Video Audio ${(originalVolume * 100).roundToInt()}%  •  Music ${(musicVolume * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Video", color = colors.textSecondary, fontSize = 11.sp)
                            Slider(
                                value = originalVolume.coerceIn(0f, 1.5f),
                                onValueChange = onOriginalVolumeChange,
                                valueRange = 0f..1.5f,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Music", color = colors.textSecondary, fontSize = 11.sp)
                            Slider(
                                value = musicVolume.coerceIn(0f, 1f),
                                onValueChange = onMusicVolumeChange,
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                        }
                    }
                }
            }

            // Color-coded Track Rows (100477.jpg)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 520.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleTracks, key = { it.uriString ?: it.id }) { track ->
                    val isPicked = selectedTrack?.id == track.id
                    val tileColor = Color(track.accentColorArgb)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isPicked) accentColor.copy(alpha = 0.14f) else colors.cardFill)
                            .border(
                                width = 1.dp,
                                color = if (isPicked) accentColor else colors.border,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectTrack(track) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tileColor.copy(alpha = if (isDarkSurface) 0.24f else 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (track.isOnDevice) Icons.Rounded.LibraryMusic else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = tileColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} • ${track.genre} • ${track.formattedDuration}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isPicked) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected track",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun queryDeviceAudioTracks(context: Context): List<VideoAudioTrackSpec> = withContext(Dispatchers.IO) {
    val results = mutableListOf<VideoAudioTrackSpec>()
    try {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 5000"
        } else {
            null
        }
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext() && results.size < 25) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: continue
                val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "On device"
                val durMs = cursor.getLong(durCol).coerceAtLeast(1_000L)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                results.add(
                    VideoAudioTrackSpec(
                        id = "ms_audio_$id",
                        title = title,
                        artist = artist,
                        durationSec = (durMs / 1000L).toInt(),
                        mood = MusicMoodFilter.ALL,
                        genre = "Local",
                        accentColorArgb = 0xFF34D399L,
                        uriString = uri.toString(),
                        isOnDevice = true
                    )
                )
            }
        }
    } catch (_: SecurityException) {
    } catch (_: Exception) {
    }
    results
}
