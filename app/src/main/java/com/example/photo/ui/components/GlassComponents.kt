package com.example.photo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassChevronBorder
import com.example.photo.ui.theme.GlassIconRingBorder
import com.example.photo.ui.theme.GlassIconRingFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary

/**
 * 42.dp Circular Leading Icon Container with hairline border.
 */
@Composable
fun GlassIconRing(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    tint: Color = LocalAppColors.current.textPrimary
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.iconRingFill)
            .border(1.dp, colors.iconRingBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 42.dp Flat Translucent Pastel Circular Icon Badge with Zero Glow:
 * - Confines accent color strictly inside the 42.dp circle
 * - Background fill: accentColor.copy(alpha = 0.14f)
 * - 1.dp border: accentColor.copy(alpha = 0.32f)
 * - Icon stroke tint: accentColor.copy(alpha = 0.90f) in Dark/AMOLED, crisp accentColor in Light mode
 * - ZERO outer glow, blur halo, or drop shadow
 */
@Composable
fun PastelIconRing(
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp
) {
    val colors = LocalAppColors.current
    val fillAlpha = 0.14f
    val borderAlpha = 0.32f
    val iconTint = if (colors.isDark) accentColor.copy(alpha = 0.90f) else accentColor

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = fillAlpha))
            .border(1.dp, accentColor.copy(alpha = borderAlpha), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 40.dp Neutral Frosted Glass Action Icon Button:
 * Used for top bar Search and Settings icons, matching the neutral glass aesthetic.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    contentDescription: String? = null
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.iconRingFill)
            .border(1.dp, colors.iconRingBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 24.dp Circular Trailing Action Indicator with subtle hairline border and thin right chevron.
 */
@Composable
fun GlassChevronRing(
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color.Transparent)
            .border(1.dp, colors.chevronBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(12.dp)
        )
    }
}

/**
 * AMOLED Liquid Glass List & Settings Row Card:
 * - Corner Radius 22.dp (AppRadii.cardLarge)
 * - Neutral frosted glass fill + specular top-lit 1.dp rim border
 * - Leading neutral monochrome 42.dp icon ring
 * - Center title (15.sp SemiBold) + subtitle (12.sp Normal)
 * - Trailing 24.dp chevron ring
 */
@Composable
fun GlassSettingsCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconRing(
                icon = icon,
                size = 42.dp,
                iconSize = 20.dp,
                tint = colors.textPrimary
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(10.dp))
                trailingContent()
            }
        }
    }
}

/**
 * Bento Metric Card with 20.dp Corner Radius, Neutral Frosted Fill & Specular Rim Border.
 */
@Composable
fun GlassBentoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppRadii.card,
    content: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(14.dp)
    ) {
        content()
    }
}

/**
 * General purpose Frosted Glass Card with 22.dp Corner Radius & Specular Rim Border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppRadii.cardLarge,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp)
    ) {
        content()
    }
}

/**
 * Flat Top App Bar with Center-Aligned Title & Thin Back Arrow.
 */
@Composable
fun GlassTopBar(
    title: String,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .background(colors.background)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Center Title
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 56.dp)
        )

        // Left Navigation
        if (onBackClick != null) {
            Box(
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = AppIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Right Actions
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

/**
 * Custom Monochrome Pill Toggle Switch:
 * Active track: primary foreground with background thumb.
 * Inactive track: subtle cardFill with 1.dp border and secondary thumb.
 */
@Composable
fun GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val trackBg by animateColorAsState(
        targetValue = if (checked) colors.textPrimary else colors.cardFill,
        animationSpec = tween(200),
        label = "toggleTrackBg"
    )

    val thumbBg by animateColorAsState(
        targetValue = if (checked) colors.background else colors.textSecondary,
        animationSpec = tween(200),
        label = "toggleThumbBg"
    )

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = tween(200),
        label = "toggleThumbOffset"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackBg)
            .then(
                if (!checked) Modifier.border(1.dp, colors.border, CircleShape) else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbBg)
        )
    }
}

/**
 * Monochrome Glass Chip / Pill (for discovered topics and tags):
 * CircleShape, cardFill, 1.dp border,
 * horizontal = 14.dp, vertical = 8.dp padding.
 */
@Composable
fun GlassPill(
    text: String,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val colors = LocalAppColors.current
    val bg = if (isSelected) {
        if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    } else {
        if (!colors.isDark) Color(0x0A000000) else colors.cardFill
    }
    val contentColor = if (isSelected) {
        if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0A)
    } else {
        if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
    }
    val border = if (isSelected) {
        if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    } else {
        if (!colors.isDark) Color(0x1F000000) else colors.border
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(14.dp)
                    .padding(end = 4.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor
            )
        )
    }
}

/**
 * Primary Action Pill Button with dynamic high-contrast fill:
 * - Dark & AMOLED Mode: #FFFFFF background with #000000 contentColor (for BOTH Icon & Text).
 * - Light Mode: #0A0A0A background with #FFFFFF contentColor (for BOTH Icon & Text).
 * Prevents invisible text bugs on white buttons and spans a comfortable width with 8.dp icon-label spacing.
 */
@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = LocalAppColors.current
    val containerColor = colors.primaryButtonFill
    val contentColor = colors.primaryButtonContent

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.38f),
            disabledContentColor = contentColor.copy(alpha = 0.38f)
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 13.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            )
        }
    }
}

/**
 * Secondary Action Pill Button with hairline border and translucent fill.
 */
@Composable
fun GlassSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    val colors = LocalAppColors.current
    val contentColor = if (isDestructive) Color(0xFFF87171) else colors.textPrimary
    val borderColor = if (isDestructive) Color(0x44F87171) else colors.border

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = contentColor,
            containerColor = colors.cardFill
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
            )
        }
    }
}
