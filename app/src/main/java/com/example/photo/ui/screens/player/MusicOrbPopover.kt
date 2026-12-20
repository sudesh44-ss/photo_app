package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.player.YtOriginRoutePolicy
import com.example.photo.engine.player.YtVideoPlaybackController
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel

/**
 * Compact Frosted Liquid Glass mini-controller popover anchored cleanly beside the active
 * `GlobalMusicFloatingOrb` on Single-Tap:
 * - Track title + live progress bar (`tnum` elapsed / duration)
 * - `Previous`, `Play / Pause`, `Next` transport controls
 * - Optional `Video` button when the active audio stream came from a video (`cameFromVideoSource`)
 * - Quick `✕` Close pill to stop background music and hide the orb cleanly
 */
@Composable
fun MusicOrbPopover(
    visible: Boolean,
    dockSide: OrbDockSide,
    activeVideo: VideoMediaItem,
    controller: YtVideoPlaybackController,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val glassBg = if (colors.isDark) Color(0xEA121318) else Color(0xF5F7F9FC)
    val glassBorder = if (colors.isDark) Color(0x36FFFFFF) else Color(0x28000000)
    val accentBlue = Color(0xFF4285F4)
    val accentCyan = Color(0xFF38BDF8)

    val displayTitle = remember(activeVideo.filename) {
        activeVideo.filename.substringBeforeLast('.').ifBlank { activeVideo.filename }
    }
    val thumbModel = remember(activeVideo.id, activeVideo.uri, activeVideo.filePath) {
        MediaVideoThumbModel(activeVideo.id, activeVideo.uri, activeVideo.filePath)
    }

    val safeDuration = controller.durationMs.coerceAtLeast(activeVideo.durationMs).coerceAtLeast(1L)
    val progressFraction = (controller.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val origin = if (dockSide == OrbDockSide.LEFT) TransformOrigin(0f, 0.5f) else TransformOrigin(1f, 0.5f)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.88f, transformOrigin = origin),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.88f, transformOrigin = origin)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassBg,
            tonalElevation = 0.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .widthIn(min = 248.dp, max = 282.dp)
                .border(1.dp, glassBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0xFF1F222A) else Color(0xFFE5EAF2))
                            .border(1.dp, accentCyan.copy(alpha = 0.55f), CircleShape)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(thumbModel)
                                .size(128)
                                .build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "${YtOriginRoutePolicy.formatTimestamp(controller.positionMs)} / ${YtOriginRoutePolicy.formatTimestamp(safeDuration)}",
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textSecondary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0x1EFFFFFF) else Color(0x14000000))
                            .clickable {
                                onCollapse()
                                controller.closeAndRelease()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Stop Music Mode",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Thin live hairline progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0x28FFFFFF) else Color(0x1E000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(
                                Brush.horizontalGradient(listOf(accentCyan, accentBlue)),
                                CircleShape
                            )
                    )
                }

                // Transport buttons + optional Video switch-back pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OrbTransportIconButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = colors.textPrimary,
                            fill = if (colors.isDark) Color(0x18FFFFFF) else Color(0x10000000),
                            onClick = { controller.playPrevious() }
                        )

                        OrbTransportIconButton(
                            icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (controller.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            fill = accentBlue,
                            sizeDp = 36,
                            onClick = { controller.togglePlayPause() }
                        )

                        OrbTransportIconButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = colors.textPrimary,
                            fill = if (colors.isDark) Color(0x18FFFFFF) else Color(0x10000000),
                            onClick = { controller.playNext() }
                        )
                    }

                    if (controller.cameFromVideoSource) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (colors.isDark) Color(0x2438BDF8) else Color(0x1D0284C7)
                                )
                                .border(
                                    1.dp,
                                    accentCyan.copy(alpha = 0.50f),
                                    CircleShape
                                )
                                .clickable {
                                    onCollapse()
                                    controller.switchBackToVideoFromMusicOrb()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SmartDisplay,
                                contentDescription = "Watch Video",
                                tint = if (colors.isDark) accentCyan else Color(0xFF0369A1),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Video",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (colors.isDark) accentCyan else Color(0xFF0369A1),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbTransportIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    fill: Color,
    sizeDp: Int = 32,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size((sizeDp * 0.56f).dp)
        )
    }
}
