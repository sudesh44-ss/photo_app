package com.example.photo.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.photo.ui.theme.LocalAppColors

internal const val NAV_TOOLTIP_AUTO_DISMISS_MS = 1400L

/**
 * Icon-only navigation slot with `combinedClickable` tap + long-press haptic feedback
 * and an anchored AMOLED `#000000` Frosted Liquid Glass / Light high-contrast tooltip `Popup`
 * centered directly above the pressed icon.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NavIconWithLongPressTooltip(
    label: String,
    @DrawableRes iconRes: Int,
    contentDescription: String,
    isSelected: Boolean,
    iconSize: Dp,
    iconTint: Color,
    containerBackground: Color,
    isTooltipVisible: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    slotHeight: Dp = 44.dp,
    slotShape: Shape = CircleShape
) {
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val tooltipOffsetY = -with(density) { 46.dp.roundToPx() }

    val tooltipTransitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(isTooltipVisible) {
        tooltipTransitionState.targetState = isTooltipVisible
    }

    Box(
        modifier = modifier
            .height(slotHeight)
            .clip(slotShape)
            .background(containerBackground, slotShape)
            .semantics { selected = isSelected }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
                onDoubleClick = onDoubleClick?.let { callback ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        callback()
                    }
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )

        if (tooltipTransitionState.currentState || tooltipTransitionState.targetState) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, tooltipOffsetY),
                properties = PopupProperties(
                    focusable = false,
                    clippingEnabled = false
                )
            ) {
                AnimatedVisibility(
                    visibleState = tooltipTransitionState,
                    enter = fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.85f,
                        animationSpec = tween(150)
                    ),
                    exit = fadeOut(tween(150)) + scaleOut(
                        targetScale = 0.90f,
                        animationSpec = tween(150)
                    )
                ) {
                    val tooltipFill = if (colors.isDark) Color(0xEB0E0E11) else Color(0xF21C1C1E)
                    val tooltipBorder: Brush = if (colors.isDark) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.12f)
                            )
                        )
                    } else {
                        SolidColor(Color(0x26000000))
                    }

                    Box(
                        modifier = Modifier
                            .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(tooltipFill, CircleShape)
                            .border(width = 1.dp, brush = tooltipBorder, shape = CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
