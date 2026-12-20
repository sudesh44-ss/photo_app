package com.example.photo.ui.screens.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.photo.ui.components.GlassCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

@Composable
fun YouTubePlayerSettingsScreen(
    ytVideoExperienceEnabled: Boolean,
    onToggleYtVideoExperience: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "YouTube-Style Player",
            onBackClick = onBackClick
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.subScreenBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "yt_demo_preview") {
                YouTubePlayerAnimatedPreviewCard(enabled = ytVideoExperienceEnabled)
            }

            item(key = "yt_master_toggle") {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "YouTube-style video player & mini-window",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (ytVideoExperienceEnabled) {
                                    "Active for all local & folder video playback"
                                } else {
                                    "Off — videos open in classic single-screen player"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                        GlassToggle(
                            checked = ytVideoExperienceEnabled,
                            onCheckedChange = onToggleYtVideoExperience
                        )
                    }
                }
            }

            item(key = "yt_highlights") {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Included Capabilities",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        YouTubePerkRow(
                            icon = Icons.Outlined.SmartDisplay,
                            title = "Collapsible Watch Screen",
                            subtitle = "Swipe down on the playing 16:9 player to browse your gallery without pausing"
                        )
                        HorizontalDivider(color = colors.border)
                        YouTubePerkRow(
                            icon = Icons.Outlined.PictureInPictureAlt,
                            title = "Floating Mini-Player",
                            subtitle = "Drag & corner-snap the floating window anywhere while navigating tabs"
                        )
                        HorizontalDivider(color = colors.border)
                        YouTubePerkRow(
                            icon = Icons.Outlined.QueuePlayNext,
                            title = "Up Next Video Queue",
                            subtitle = "Filterable folder chips & sequential auto-play queue below the watch stage"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubePlayerAnimatedPreviewCard(enabled: Boolean) {
    val colors = LocalAppColors.current
    val transition = rememberInfiniteTransition(label = "yt_mini_phone_demo")
    val timeline by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "yt_timeline"
    )

    // 0.00..0.32: Expanded watch stage + Up Next queue
    // 0.32..0.54: Smooth collapse downward into floating mini-player
    // 0.54..0.80: Floating mini-player docked near bottom while gallery peeks
    // 0.80..1.00: Smooth expand back into Watch stage
    val collapseFraction = when {
        timeline < 0.32f -> 0f
        timeline < 0.54f -> FastOutSlowInEasing.transform(((timeline - 0.32f) / 0.22f).coerceIn(0f, 1f))
        timeline < 0.80f -> 1f
        else -> 1f - FastOutSlowInEasing.transform(((timeline - 0.80f) / 0.20f).coerceIn(0f, 1f))
    }

    GlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(216.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 2.dp.toPx()
                    val outerRadius = 20.dp.toPx()
                    drawRoundRect(
                        color = if (colors.isDark) Color.White.copy(alpha = 0.28f) else colors.textPrimary.copy(alpha = 0.24f),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = Size(size.width - strokeW, size.height - strokeW),
                        cornerRadius = CornerRadius(outerRadius, outerRadius),
                        style = Stroke(width = strokeW)
                    )
                    val screenPad = 6.dp.toPx()
                    val screenW = size.width - screenPad * 2f
                    val screenH = size.height - screenPad * 2f
                    drawRoundRect(
                        color = if (colors.isDark) Color(0xFF0A0D14) else Color(0xFF111827),
                        topLeft = Offset(screenPad, screenPad),
                        size = Size(screenW, screenH),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                    )

                    // Background gallery thumbnail grid visible when player collapses into mini-window
                    val gridAlpha = if (enabled) (collapseFraction * 0.85f).coerceIn(0f, 0.85f) else 0.72f
                    val cellGap = 4.dp.toPx()
                    val gridPad = screenPad + 7.dp.toPx()
                    val cols = 3
                    val cellW = (screenW - 14.dp.toPx() - cellGap * (cols - 1)) / cols
                    for (r in 0 until 4) {
                        for (c in 0 until cols) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = gridAlpha * 0.12f),
                                topLeft = Offset(
                                    x = gridPad + c * (cellW + cellGap),
                                    y = screenPad + 16.dp.toPx() + r * (cellW + cellGap)
                                ),
                                size = Size(cellW, cellW),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }
                    }

                    // Bottom nav pill silhouette
                    val navW = screenW - 22.dp.toPx()
                    val navH = 11.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        topLeft = Offset(screenPad + 11.dp.toPx(), size.height - screenPad - navH - 6.dp.toPx()),
                        size = Size(navW, navH),
                        cornerRadius = CornerRadius(navH / 2f, navH / 2f)
                    )

                    if (enabled) {
                        // Watch stage sheet background (fades as it collapses to mini-player)
                        val sheetAlpha = (1f - collapseFraction).coerceIn(0f, 1f)
                        if (sheetAlpha > 0.02f) {
                            drawRoundRect(
                                color = Color(0xFF0E131E).copy(alpha = sheetAlpha),
                                topLeft = Offset(screenPad, screenPad),
                                size = Size(screenW, screenH),
                                cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                            )
                        }

                        // Up Next queue rows below 16:9 watch stage
                        val queueAlpha = ((1f - collapseFraction * 1.4f)).coerceIn(0f, 1f)
                        if (queueAlpha > 0.02f) {
                            val queueStartY = screenPad + 84.dp.toPx() + collapseFraction * 20.dp.toPx()
                            for (i in 0 until 3) {
                                val rowY = queueStartY + i * 32.dp.toPx()
                                // Thumb
                                drawRoundRect(
                                    color = Color(0xFF38BDF8).copy(alpha = 0.24f * queueAlpha),
                                    topLeft = Offset(screenPad + 8.dp.toPx(), rowY),
                                    size = Size(34.dp.toPx(), 22.dp.toPx()),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                // Title + meta lines
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.45f * queueAlpha),
                                    topLeft = Offset(screenPad + 47.dp.toPx(), rowY + 4.dp.toPx()),
                                    size = Size(54.dp.toPx(), 4.dp.toPx()),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f * queueAlpha),
                                    topLeft = Offset(screenPad + 47.dp.toPx(), rowY + 12.dp.toPx()),
                                    size = Size(36.dp.toPx(), 3.dp.toPx()),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }
                        }

                        // Morphing Video Player Surface: Top 16:9 -> Bottom-Right Floating Mini-Player
                        val expandedX = screenPad + 2.dp.toPx()
                        val expandedY = screenPad + 8.dp.toPx()
                        val expandedW = screenW - 4.dp.toPx()
                        val expandedH = 66.dp.toPx()

                        val miniW = 58.dp.toPx()
                        val miniH = 34.dp.toPx()
                        val miniX = size.width - screenPad - miniW - 7.dp.toPx()
                        val miniY = size.height - screenPad - miniH - 24.dp.toPx()

                        val curX = lerp(expandedX, miniX, collapseFraction)
                        val curY = lerp(expandedY, miniY, collapseFraction)
                        val curW = lerp(expandedW, miniW, collapseFraction)
                        val curH = lerp(expandedH, miniH, collapseFraction)
                        val curRadius = lerp(6.dp.toPx(), 9.dp.toPx(), collapseFraction)

                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF0284C7), Color(0xFF7C3AED)),
                                start = Offset(curX, curY),
                                end = Offset(curX + curW, curY + curH)
                            ),
                            topLeft = Offset(curX, curY),
                            size = Size(curW, curH),
                            cornerRadius = CornerRadius(curRadius, curRadius)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.38f),
                            topLeft = Offset(curX, curY),
                            size = Size(curW, curH),
                            cornerRadius = CornerRadius(curRadius, curRadius),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        // Play triangle inside player
                        val cx = curX + curW / 2f
                        val cy = curY + curH / 2f
                        val triR = lerp(8.dp.toPx(), 5.dp.toPx(), collapseFraction)
                        val playPath = Path().apply {
                            moveTo(cx - triR * 0.4f, cy - triR * 0.6f)
                            lineTo(cx + triR * 0.7f, cy)
                            lineTo(cx - triR * 0.4f, cy + triR * 0.6f)
                            close()
                        }
                        drawPath(path = playPath, color = Color.White.copy(alpha = 0.92f))

                        // Active red/cyan progress strip along bottom of video card
                        val progFrac = ((timeline * 2.2f) % 1f).coerceIn(0.15f, 0.95f)
                        drawRoundRect(
                            color = Color(0xFF38BDF8),
                            topLeft = Offset(curX + 3.dp.toPx(), curY + curH - 3.5.dp.toPx()),
                            size = Size((curW - 6.dp.toPx()) * progFrac, 2.dp.toPx()),
                            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                        )
                    } else {
                        // Classic fullscreen video placeholder when feature is turned OFF
                        val boxW = screenW - 14.dp.toPx()
                        val boxH = 82.dp.toPx()
                        val boxX = screenPad + 7.dp.toPx()
                        val boxY = (size.height - boxH) / 2f
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.14f),
                            topLeft = Offset(boxX, boxY),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }
            }

            Text(
                text = "Collapsible watch screen, floating mini-player, and Up Next queue.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    lineHeight = 17.sp
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = AppSpacing.md)
            )
        }
    }
}

@Composable
private fun YouTubePerkRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(1.dp, colors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            )
        }
    }
}
