package com.example.photo.ui.screens.settings

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.GlimpsePlaybackService
import com.example.photo.engine.player.NanoPlaybackStateStore
import com.example.photo.engine.player.NanoWidgetThemeStyle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.widget.NanoMusicWidgetUpdater
import java.io.File

private val NanoCoralAccent = Color(0xFFFF5A5F)

/**
 * **Add Nano Music Widget** preview & launcher pinning screen matching `101489.jpg`:
 * - Interactive `2x1` Stadium Pill live preview with `Light | Dark` theme switcher
 * - Spinning Vinyl / Album Artwork disc + glowing coral Play/Pause control
 * - Direct OS Home Screen pin action via `AppWidgetManager.requestPinAppWidget()`
 */
@Composable
fun NanoMusicWidgetPreviewScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current

    val snapshot by NanoPlaybackStateStore.snapshotFlow.collectAsState()
    var selectedStyle by remember {
        mutableStateOf(NanoPlaybackStateStore.loadSnapshot(context).widgetThemeStyle)
    }
    var isWidgetPinned by remember { mutableStateOf(NanoMusicWidgetUpdater.hasPinnedWidget(context)) }

    LaunchedEffect(Unit) {
        NanoPlaybackStateStore.loadSnapshot(context)
        isWidgetPinned = NanoMusicWidgetUpdater.hasPinnedWidget(context)
    }

    val isPreviewDark = selectedStyle == NanoWidgetThemeStyle.DARK
    val artBitmap = remember(snapshot.artworkFilePath) {
        snapshot.artworkFilePath.takeIf { it.isNotBlank() && File(it).exists() }?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "nanoDiscSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "discRotation"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Add Nano Music Widget",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = AppSpacing.lg,
                vertical = AppSpacing.md
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Wallpaper Showcase + Interactive 2x1 Stadium Pill Preview
            item(key = "nano_preview_stage") {
                val stageBg = if (isPreviewDark) {
                    Brush.linearGradient(
                        listOf(Color(0xFF0A0B10), Color(0xFF171925), Color(0xFF0D0F16))
                    )
                } else {
                    Brush.linearGradient(
                        listOf(Color(0xFFE9ECF4), Color(0xFFF6F7FB), Color(0xFFE3E7F0))
                    )
                }
                val pillBg by animateColorAsState(
                    targetValue = if (isPreviewDark) Color(0xFF161618) else Color(0xFFF5F5F7),
                    animationSpec = tween(220),
                    label = "pillBg"
                )
                val pillBorder by animateColorAsState(
                    targetValue = if (isPreviewDark) Color(0x33FFFFFF) else Color(0x18000000),
                    animationSpec = tween(220),
                    label = "pillBorder"
                )
                val titleColor by animateColorAsState(
                    targetValue = if (isPreviewDark) Color(0xFFF5F5F7) else Color(0xFF141416),
                    animationSpec = tween(220),
                    label = "pillTitle"
                )
                val subtitleColor by animateColorAsState(
                    targetValue = if (isPreviewDark) Color(0xFF9E9EA8) else Color(0xFF6B6B76),
                    animationSpec = tween(220),
                    label = "pillSubtitle"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(stageBg)
                        .border(1.dp, colors.border, RoundedCornerShape(28.dp))
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = "2×1 HOME SCREEN PREVIEW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = subtitleColor,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )

                    // Stadium Pill Widget Replica (`101489.jpg`)
                    Row(
                        modifier = Modifier
                            .width(236.dp)
                            .height(74.dp)
                            .shadow(
                                elevation = if (isPreviewDark) 18.dp else 12.dp,
                                shape = RoundedCornerShape(50.dp),
                                ambientColor = if (isPreviewDark) Color.Black else Color(0x33000000),
                                spotColor = if (isPreviewDark) Color.Black else Color(0x33000000)
                            )
                            .clip(RoundedCornerShape(50.dp))
                            .background(pillBg)
                            .border(1.dp, pillBorder, RoundedCornerShape(50.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Circular Disc / Album Art
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isPreviewDark) Color(0xFF242429) else Color.White
                                )
                                .border(
                                    1.dp,
                                    if (isPreviewDark) Color(0x33FFFFFF) else Color(0x18000000),
                                    CircleShape
                                )
                                .graphicsLayer {
                                    rotationZ = if (snapshot.isPlaying) spinAngle else 0f
                                }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    GlimpsePlaybackService.cycleSourceFromWidget(context)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (artBitmap != null) {
                                Image(
                                    bitmap = artBitmap,
                                    contentDescription = "Track art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = "Vinyl disc",
                                    tint = NanoCoralAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = snapshot.title.ifBlank { "Glimpse Audio" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = titleColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = if (snapshot.isPlaying) "Playing" else snapshot.sourceLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = subtitleColor,
                                    fontSize = 11.sp
                                )
                            )
                        }

                        // Right Glowing Play/Pause Circle
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = CircleShape,
                                    ambientColor = NanoCoralAccent.copy(alpha = 0.65f),
                                    spotColor = NanoCoralAccent.copy(alpha = 0.75f)
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFF6B70), Color(0xFFFF3B4E))
                                    )
                                )
                                .border(1.dp, Color(0x40FFFFFF), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    GlimpsePlaybackService.togglePlayFromWidget(context)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Text(
                        text = "Tap the disc to cycle media • Tap Play to test live playback",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = subtitleColor,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            // 2. Light | Dark Pill Style Toggle (`101489.jpg`)
            item(key = "nano_theme_toggle") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.cardFill)
                        .border(BorderStroke(1.dp, colors.cardBorderBrush), RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Widget Theme Style",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NanoWidgetThemeStyle.entries.forEach { style ->
                            val isSelected = selectedStyle == style
                            val segmentBg = if (isSelected) colors.textPrimary else Color.Transparent
                            val segmentFg = if (isSelected) colors.background else colors.textSecondary
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(segmentBg)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedStyle = style
                                        NanoPlaybackStateStore.setWidgetThemeStyle(context, style)
                                        NanoMusicWidgetUpdater.requestUpdate(context)
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (style == NanoWidgetThemeStyle.LIGHT) {
                                        Icons.Rounded.LightMode
                                    } else {
                                        Icons.Rounded.DarkMode
                                    },
                                    contentDescription = null,
                                    tint = segmentFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = segmentFg,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 3. System Switcher & OEM Compatibility Summary
            item(key = "nano_info_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.cardFill)
                        .border(BorderStroke(1.dp, colors.cardBorderBrush), RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isWidgetPinned) Icons.Rounded.CheckCircle else Icons.Rounded.Widgets,
                            contentDescription = null,
                            tint = if (isWidgetPinned) Color(0xFF22C55E) else NanoCoralAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isWidgetPinned) {
                                "Pinned on Home Screen • Active MediaSession"
                            } else {
                                "System Media & Home Screen Integration"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    Text(
                        text = "Glimpse publishes a full Media3 MediaSession + MediaBrowser service with Lockscreen/Quick Settings artwork and cold-start resumption. Pinning this official 2×1 Nano Music Player gives instant home-screen playback even on OEM launchers that restrict system music pills.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            lineHeight = 18.sp
                        )
                    )
                }
            }
        }

        // Bottom Add Widget CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = 14.dp)
        ) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val launched = NanoMusicWidgetUpdater.pinToHomeScreen(context, selectedStyle)
                    if (launched) {
                        Toast.makeText(
                            context,
                            "Confirm in the system dialog to pin Nano Music Player",
                            Toast.LENGTH_SHORT
                        ).show()
                        isWidgetPinned = true
                    } else {
                        Toast.makeText(
                            context,
                            "Long-press Home screen -> Widgets -> Glimpse -> Nano Music Player",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NanoCoralAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isWidgetPinned) "Add another widget" else "Add widget",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                )
            }
        }
    }
}
