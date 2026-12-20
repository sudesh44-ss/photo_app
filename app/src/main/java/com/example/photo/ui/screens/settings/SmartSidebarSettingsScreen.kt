package com.example.photo.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.data.SidebarEdgeSide
import com.example.photo.data.SmartSidebarConfig
import com.example.photo.engine.service.SmartSidebarService
import com.example.photo.ui.components.GlassCard
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.viewmodel.MainViewModel

@Composable
fun SmartSidebarSettingsScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalAppColors.current
    val config by viewModel.smartSidebarConfig.collectAsState()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var pendingEnableOnResume by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = Settings.canDrawOverlays(context)
                hasOverlayPermission = granted
                if (granted && pendingEnableOnResume) {
                    pendingEnableOnResume = false
                    viewModel.setSmartSidebarEnabled(true)
                    SmartSidebarService.start(context)
                } else if (!granted && config.isEnabled) {
                    viewModel.setSmartSidebarEnabled(false)
                    SmartSidebarService.stop(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Smart Sidebar",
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
            // Top Phone Illustration Preview
            item(key = "preview") {
                SidebarPreviewCard(config = config)
            }

            // Master Toggle
            item(key = "master_toggle") {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Smart sidebar",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                                Text(
                                    text = if (!hasOverlayPermission) {
                                        "Requires \"Display over other apps\" permission"
                                    } else if (config.isEnabled) {
                                        "Active along ${config.edgeSide.displayName.lowercase()}"
                                    } else {
                                        "Show floating edge shortcut over any app"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                )
                            }
                            GlassToggle(
                                checked = config.isEnabled && hasOverlayPermission,
                                onCheckedChange = { wantEnabled ->
                                    if (wantEnabled) {
                                        if (Settings.canDrawOverlays(context)) {
                                            hasOverlayPermission = true
                                            viewModel.setSmartSidebarEnabled(true)
                                            SmartSidebarService.start(context)
                                        } else {
                                            pendingEnableOnResume = true
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                        }
                                    } else {
                                        pendingEnableOnResume = false
                                        viewModel.setSmartSidebarEnabled(false)
                                        SmartSidebarService.stop(context)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Show Recent Screenshots
            item(key = "recent_toggle") {
                SidebarToggleRowCard(
                    title = "Show recent screenshots",
                    subtitle = "Display your latest 4 cached screenshots inside the expanded sidebar",
                    checked = config.showRecentScreenshots,
                    onCheckedChange = { viewModel.setSmartSidebarShowRecents(it) }
                )
            }

            // Auto-hide in Fullscreen
            item(key = "fullscreen_toggle") {
                SidebarToggleRowCard(
                    title = "Auto-hide in fullscreen",
                    subtitle = "Temporarily hide the edge indicator during landscape videos and games",
                    checked = config.autoHideInFullscreen,
                    onCheckedChange = { viewModel.setSmartSidebarAutoHideFullscreen(it) }
                )
            }

            // Idle Opacity Slider
            item(key = "opacity_slider") {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Opacity of indicator bar when idle",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = "${config.idleOpacityPercent}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PastelSkyCyan
                                )
                            )
                        }

                        Slider(
                            value = config.clampedIdleOpacity,
                            onValueChange = { value ->
                                viewModel.setSmartSidebarIdleOpacity(value)
                            },
                            valueRange = SmartSidebarConfig.MIN_IDLE_OPACITY..SmartSidebarConfig.MAX_IDLE_OPACITY,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = PastelSkyCyan,
                                inactiveTrackColor = colors.border
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Transparent (15%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                            )
                            Text(
                                text = "Opaque (95%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }
                }
            }

            // Edge Side Selector
            item(key = "edge_selector") {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Screen Edge Position",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SidebarEdgeSide.values().forEach { side ->
                                val selected = config.edgeSide == side
                                val shape = RoundedCornerShape(AppRadii.pill)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(
                                            if (selected) colors.textPrimary else colors.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) colors.textPrimary else colors.border,
                                            shape
                                        )
                                        .clickable { viewModel.setSmartSidebarEdgeSide(side) }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = side.displayName,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) colors.background else colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarPreviewCard(config: SmartSidebarConfig) {
    val colors = LocalAppColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "smart_sidebar_live_demo")
    val timeline by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "smart_sidebar_timeline"
    )

    // 0.00..0.24: glowing touch swipe inward from edge
    // 0.16..0.44: floating Frosted Glass mini-panel expands inward
    // 0.44..0.78: holds expanded with 4 mini screenshot tiles
    // 0.78..1.00: collapses smoothly back to edge indicator bar
    val swipeFrac = when {
        timeline < 0.24f -> FastOutSlowInEasing.transform((timeline / 0.24f).coerceIn(0f, 1f))
        timeline < 0.44f -> 1f
        else -> 0f
    }
    val touchGlowAlpha = when {
        timeline < 0.24f -> (timeline / 0.12f).coerceIn(0f, 1f)
        timeline < 0.36f -> (1f - (timeline - 0.24f) / 0.12f).coerceIn(0f, 1f)
        else -> 0f
    }
    val expandFrac = when {
        timeline < 0.16f -> 0f
        timeline < 0.44f -> FastOutSlowInEasing.transform(((timeline - 0.16f) / 0.28f).coerceIn(0f, 1f))
        timeline < 0.78f -> 1f
        else -> 1f - FastOutSlowInEasing.transform(((timeline - 0.78f) / 0.22f).coerceIn(0f, 1f))
    }

    GlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 2.dp.toPx()
                    val radius = 19.dp.toPx()
                    val isLeft = config.edgeSide == SidebarEdgeSide.LEFT

                    // Outer Phone Frame
                    drawRoundRect(
                        color = if (colors.isDark) Color.White.copy(alpha = 0.28f) else colors.textPrimary.copy(alpha = 0.24f),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = Size(size.width - strokeW, size.height - strokeW),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = strokeW)
                    )
                    // Inner screen surface
                    val pad = 6.dp.toPx()
                    drawRoundRect(
                        color = if (colors.isDark) Color.White.copy(alpha = 0.05f) else Color(0xFF0F172A).copy(alpha = 0.90f),
                        topLeft = Offset(pad, pad),
                        size = Size(size.width - pad * 2f, size.height - pad * 2f),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )

                    // Expanded Frosted Liquid Glass Mini-Panel (animates inward from active edge)
                    val maxDockW = 46.dp.toPx()
                    val dockW = lerp(4.dp.toPx(), maxDockW, expandFrac)
                    val dockH = lerp(44.dp.toPx(), 108.dp.toPx(), expandFrac)
                    val edgeMargin = 8.dp.toPx()
                    val dockX = if (isLeft) edgeMargin else size.width - edgeMargin - dockW
                    val dockY = (size.height - dockH) / 2f

                    if (expandFrac > 0.03f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF1F2937).copy(alpha = 0.92f * expandFrac),
                                    Color(0xFF0F172A).copy(alpha = 0.94f * expandFrac)
                                )
                            ),
                            topLeft = Offset(dockX, dockY),
                            size = Size(dockW, dockH),
                            cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())
                        )
                        drawRoundRect(
                            color = PastelSkyCyan.copy(alpha = 0.55f * expandFrac),
                            topLeft = Offset(dockX, dockY),
                            size = Size(dockW, dockH),
                            cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        // Reveal 4 miniature screenshot preview tiles (or shortcut pills if recent previews toggled off)
                        if (expandFrac > 0.45f) {
                            val tileAlpha = ((expandFrac - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            val tileW = (dockW - 10.dp.toPx()).coerceAtLeast(6.dp.toPx())
                            val tileH = if (config.showRecentScreenshots) 16.dp.toPx() else 12.dp.toPx()
                            val gap = 4.dp.toPx()
                            val startY = dockY + 8.dp.toPx()
                            val tileAccents = listOf(
                                Color(0xFF38BDF8),
                                Color(0xFFA78BFA),
                                Color(0xFF34D399),
                                Color(0xFFFBBF24)
                            )
                            val count = if (config.showRecentScreenshots) 4 else 3
                            for (i in 0 until count) {
                                val ty = startY + i * (tileH + gap)
                                if (ty + tileH <= dockY + dockH - 6.dp.toPx()) {
                                    drawRoundRect(
                                        color = tileAccents[i % tileAccents.size].copy(alpha = 0.36f * tileAlpha),
                                        topLeft = Offset(dockX + 5.dp.toPx(), ty),
                                        size = Size(tileW, tileH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = 0.28f * tileAlpha),
                                        topLeft = Offset(dockX + 5.dp.toPx(), ty),
                                        size = Size(tileW, tileH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                        style = Stroke(width = 0.8.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    // Edge indicator pill (live idle opacity reacts immediately to slider)
                    val barW = 4.dp.toPx()
                    val barH = 44.dp.toPx()
                    val barX = if (isLeft) 5.dp.toPx() else size.width - barW - 5.dp.toPx()
                    val barY = (size.height - barH) / 2f
                    val idleAlpha = (config.clampedIdleOpacity * (1f - expandFrac * 0.72f)).coerceIn(0.08f, 1f)
                    drawRoundRect(
                        color = PastelSkyCyan.copy(alpha = idleAlpha),
                        topLeft = Offset(barX, barY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )

                    // Glowing inward swipe gesture dot + halo
                    if (touchGlowAlpha > 0.02f) {
                        val cy = size.height / 2f
                        val startX = if (isLeft) 7.dp.toPx() else size.width - 7.dp.toPx()
                        val endX = if (isLeft) 42.dp.toPx() else size.width - 42.dp.toPx()
                        val touchX = lerp(startX, endX, swipeFrac)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    PastelSkyCyan.copy(alpha = 0.65f * touchGlowAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(touchX, cy),
                                radius = 14.dp.toPx()
                            ),
                            radius = 14.dp.toPx(),
                            center = Offset(touchX, cy)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.92f * touchGlowAlpha),
                            radius = 4.dp.toPx(),
                            center = Offset(touchX, cy)
                        )
                    }
                }
            }

            Text(
                text = "Swipe inward from the indicator bar on the screen to bring up the smart sidebar.",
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
private fun SidebarToggleRowCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                )
            }
            GlassToggle(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}
