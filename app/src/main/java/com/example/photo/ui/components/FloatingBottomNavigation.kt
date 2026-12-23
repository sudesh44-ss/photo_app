package com.example.photo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.navigation.MainTab
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

private val SplitPrimaryTabs = listOf(
    MainTab.HOME,
    MainTab.CATEGORIES,
    MainTab.SEARCH,
    MainTab.COLLECTIONS
)

/**
 * Two-Part Icon-Only Split Floating Capsule Bottom Navigation Bar:
 * 1. Left Primary Pill (`weight(1f)`, `56.dp`) housing `Home`, `Categories`, `Search`, `Collections` icons.
 * 2. Right Standalone Circle (`56.dp`) housing the morphing `Photos` Cloud Hub icon
 *    (Single-Tap -> Cloud Hub, Long-Press -> Account & B2 Switcher Sheet, Double-Tap -> Quick Cycle).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingBottomNavigation(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onSearchDoubleTap: (() -> Unit)? = null,
    activeCloudProvider: CloudProvider = CloudProvider.GOOGLE_PHOTOS,
    hasConnectedCloudAccount: Boolean = false,
    onPhotosLongPress: (() -> Unit)? = null,
    onPhotosDoubleTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current

    var activeTooltipTab by remember { mutableStateOf<MainTab?>(null) }
    var tooltipToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeTooltipTab, tooltipToken) {
        if (activeTooltipTab != null) {
            delay(NAV_TOOLTIP_AUTO_DISMISS_MS)
            activeTooltipTab = null
        }
    }

    val navSurfaceColor = if (colors.isDark) Color(0xEC0E0E11) else Color(0xFFF5F5F7)
    val navBorderBrush: Brush = if (colors.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    } else {
        SolidColor(Color(0x1A000000))
    }

    val isPhotosSelected = selectedTab == MainTab.PHOTOS
    val photosCircleFill by animateColorAsState(
        targetValue = when {
            activeCloudProvider == CloudProvider.BACKBLAZE_B2 && isPhotosSelected ->
                if (colors.isDark) Color(0xF20D1B2A) else Color(0xFFE0F2FE)
            isPhotosSelected && colors.isDark -> Color(0xF21B1C22)
            isPhotosSelected && !colors.isDark -> Color(0xFFE6E8EC)
            else -> navSurfaceColor
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "photosCircleFill"
    )
    val photosBorderBrush: Brush = when {
        hasConnectedCloudAccount && activeCloudProvider == CloudProvider.BACKBLAZE_B2 ->
            Brush.sweepGradient(
                colors = listOf(
                    Color(0xFF0EA5E9),
                    Color(0xFF38BDF8),
                    Color(0xFFE11D48),
                    Color(0xFF0EA5E9)
                )
            )
        hasConnectedCloudAccount && activeCloudProvider == CloudProvider.GOOGLE_PHOTOS ->
            Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFEA4335),
                    Color(0xFFFBBC05),
                    Color(0xFF34A853),
                    Color(0xFF4285F4),
                    Color(0xFFEA4335)
                )
            )
        isPhotosSelected && colors.isDark -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.48f),
                Color.White.copy(alpha = 0.20f)
            )
        )
        isPhotosSelected && !colors.isDark -> SolidColor(Color(0x33000000))
        else -> navBorderBrush
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.Center
    ) {
        val widthDp = maxWidth.toWholeDpInt()
        val isVeryNarrowFreeform = widthDp < 340
        val outerHorizontalPadding = if (isVeryNarrowFreeform) 10.dp else 14.dp
        val outerVerticalPadding = if (isVeryNarrowFreeform) 8.dp else 10.dp
        val splitGap = if (isVeryNarrowFreeform) 8.dp else 10.dp
        val barHeight = if (isVeryNarrowFreeform) 52.dp else 56.dp
        val slotHeight = if (isVeryNarrowFreeform) 40.dp else 44.dp
        val iconSize = if (isVeryNarrowFreeform) 20.dp else 22.dp
        val photosIconSize = if (isVeryNarrowFreeform) 22.dp else 24.dp

        val ambientAlpha = if (colors.isDark) 0.24f else 0.16f
        val ambientGlowBrush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF4285F4).copy(alpha = ambientAlpha),
                Color(0xFF34A853).copy(alpha = ambientAlpha * 0.90f),
                Color(0xFFFBBC05).copy(alpha = ambientAlpha * 0.85f),
                Color(0xFFEA4335).copy(alpha = ambientAlpha * 0.92f)
            )
        )
        val ambientVerticalFade = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                if (colors.isDark) Color(0xFF4285F4).copy(alpha = 0.10f) else Color(0xFF4285F4).copy(alpha = 0.06f),
                if (colors.isDark) Color(0xFF34A853).copy(alpha = 0.12f) else Color(0xFF34A853).copy(alpha = 0.08f),
                Color.Transparent
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val glowInsetX = outerHorizontalPadding.toPx() * 0.6f
                    val glowTop = outerVerticalPadding.toPx() * 0.35f
                    val glowWidth = (size.width - glowInsetX * 2f).coerceAtLeast(0f)
                    val glowHeight = (size.height - glowTop * 0.5f).coerceAtLeast(0f)
                    val radius = glowHeight * 0.5f
                    drawRoundRect(
                        brush = ambientGlowBrush,
                        topLeft = Offset(glowInsetX, glowTop),
                        size = Size(glowWidth, glowHeight),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        brush = ambientVerticalFade,
                        topLeft = Offset(glowInsetX * 0.5f, 0f),
                        size = Size((size.width - glowInsetX).coerceAtLeast(0f), size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
                .padding(horizontal = outerHorizontalPadding, vertical = outerVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(splitGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Left 4-Tab Icon-Only Pill: [ Home | Categories | Search | Collections ]
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight),
                shape = CircleShape,
                color = navSurfaceColor,
                border = BorderStroke(1.dp, navBorderBrush),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SplitPrimaryTabs.forEach { tab ->
                        val isTabSelected = tab == selectedTab
                        val iconTint by animateColorAsState(
                            targetValue = if (isTabSelected) colors.textPrimary else colors.textSecondary,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "splitIconTint_${tab.name}"
                        )
                        val activeInnerFill = if (colors.isDark) Color(0x1FFFFFFF) else Color(0xFFE6E8EC)
                        val containerBackground by animateColorAsState(
                            targetValue = if (isTabSelected) activeInnerFill else Color.Transparent,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "splitIconBg_${tab.name}"
                        )

                        NavIconWithLongPressTooltip(
                            label = tab.title,
                            iconRes = tab.iconRes,
                            contentDescription = tab.title,
                            isSelected = isTabSelected,
                            iconSize = iconSize,
                            iconTint = iconTint,
                            containerBackground = containerBackground,
                            isTooltipVisible = activeTooltipTab == tab,
                            slotHeight = slotHeight,
                            onClick = {
                                activeTooltipTab = null
                                onTabSelected(tab)
                            },
                            onDoubleClick = if (tab == MainTab.SEARCH && onSearchDoubleTap != null) {
                                {
                                    activeTooltipTab = null
                                    onSearchDoubleTap()
                                }
                            } else {
                                null
                            },
                            onLongClick = {
                                activeTooltipTab = tab
                                tooltipToken += 1
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Right Standalone Morphing Cloud Hub Circle: [ Photos <-> Backblaze B2 ]
            val photosInteraction = remember { MutableInteractionSource() }
            val ringRotationAngle = if (hasConnectedCloudAccount) {
                val infiniteTransition = rememberInfiniteTransition(label = "photos_ring_rotation")
                val angle by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 12000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "ring_angle"
                )
                angle
            } else {
                0f
            }
            Surface(
                modifier = Modifier
                    .size(barHeight)
                    .then(
                        if (hasConnectedCloudAccount) {
                            Modifier
                                .clip(CircleShape)
                                .drawWithContent {
                                    drawContent()
                                    val strokePx = 1.5.dp.toPx()
                                    rotate(degrees = ringRotationAngle) {
                                        drawCircle(
                                            brush = photosBorderBrush,
                                            radius = (size.minDimension - strokePx) * 0.5f,
                                            style = Stroke(width = strokePx)
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                    ),
                shape = CircleShape,
                color = photosCircleFill,
                border = if (hasConnectedCloudAccount) null else BorderStroke(1.dp, photosBorderBrush),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .combinedClickable(
                            interactionSource = photosInteraction,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                activeTooltipTab = null
                                onTabSelected(MainTab.PHOTOS)
                            },
                            onDoubleClick = onPhotosDoubleTap?.let { cycle ->
                                {
                                    activeTooltipTab = null
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    cycle()
                                }
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (onPhotosLongPress != null) {
                                    activeTooltipTab = null
                                    onPhotosLongPress()
                                } else {
                                    activeTooltipTab = MainTab.PHOTOS
                                    tooltipToken += 1
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = activeCloudProvider,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.72f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn())
                                .togetherWith(scaleOut(targetScale = 0.72f) + fadeOut())
                        },
                        label = "photosCloudIconMorph"
                    ) { provider ->
                        if (provider == CloudProvider.BACKBLAZE_B2) {
                            Image(
                                painter = painterResource(id = com.example.photo.R.drawable.ic_provider_backblaze_b2),
                                contentDescription = "Backblaze B2 Vault",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(photosIconSize)
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = MainTab.PHOTOS.iconRes),
                                contentDescription = MainTab.PHOTOS.title,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(photosIconSize)
                            )
                        }
                    }
                }
            }
        }
    }
}
