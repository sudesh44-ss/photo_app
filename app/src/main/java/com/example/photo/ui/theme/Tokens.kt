package com.example.photo.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Neutral frosted glass gradient fills:
 * - Dark / AMOLED: Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x08FFFFFF)))
 * - Light Mode: Brush.verticalGradient(listOf(Color(0xCCFFFFFF), Color(0x99F1F3F6)))
 */
fun cardGlassBrush(isDark: Boolean): Brush = if (isDark) {
    Brush.verticalGradient(
        listOf(
            Color(0x14FFFFFF),
            Color(0x08FFFFFF)
        )
    )
} else {
    Brush.verticalGradient(
        listOf(
            Color(0xCCFFFFFF),
            Color(0x99F1F3F6)
        )
    )
}

/**
 * Specular top-lit 1.dp rim border gradients:
 * - Dark / AMOLED: Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color(0x14FFFFFF), Color(0x22FFFFFF)))
 * - Light Mode: Brush.verticalGradient(listOf(Color(0x26000000), Color(0x10000000)))
 */
fun cardBorderBrush(isDark: Boolean): Brush = if (isDark) {
    Brush.verticalGradient(
        listOf(
            Color(0x38FFFFFF),
            Color(0x14FFFFFF),
            Color(0x22FFFFFF)
        )
    )
} else {
    Brush.verticalGradient(
        listOf(
            Color(0x26000000),
            Color(0x10000000)
        )
    )
}

/**
 * Standard spacing tokens for AMOLED Liquid Glass layout.
 */
object AppSpacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val cardGap: Dp = 10.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp
    val bottomNavHeight: Dp = 64.dp
    val bottomNavMargin: Dp = 12.dp
    val bottomScrollPadding: Dp = 156.dp
    val subScreenBottomPadding: Dp = 32.dp
}

/**
 * Standard corner radius tokens.
 */
object AppRadii {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val card: Dp = 20.dp
    val cardLarge: Dp = 22.dp
    val xl: Dp = 24.dp
    val pill: Dp = 999.dp
}

/**
 * Centralized semantic color tokens for surfaces, borders, chips, buttons, and overlays.
 */
@Immutable
data class AppColors(
    val background: Color = AmoledBackground,
    val surfaceElevated: Color = GlassSurfaceElevated,
    val cardFill: Color = GlassCardFill,
    val iconRingFill: Color = GlassIconRingFill,
    val iconRingBorder: Color = GlassIconRingBorder,
    val border: Color = GlassBorder,
    val borderSubtle: Color = GlassBorderSubtle,
    val chevronBorder: Color = GlassChevronBorder,
    val textPrimary: Color = TextPrimary,
    val textSecondary: Color = TextSecondary,
    val textMuted: Color = TextMuted,
    val chipBackground: Color = GlassCardFill,
    val chipContent: Color = TextPrimary,
    val navBarBackground: Color = FloatingNavBackground,
    val navBarBorder: Color = FloatingNavBorder,
    val primaryButtonFill: Color = Color.White,
    val primaryButtonContent: Color = Color(0xFF000000),
    val isAmoled: Boolean = true,
    val isDark: Boolean = true,
    val cardFillBrush: Brush = cardGlassBrush(isDark),
    val cardBorderBrush: Brush = cardBorderBrush(isDark),
    val innerSubCardSurface: Color = surfaceElevated,
    val iconTint: Color = textPrimary,
    val glassCardSurface: Color = cardFill,
    val glassBorder: Color = border,
    val glassSurface: Color = surfaceElevated
)

val LocalAppColors = staticCompositionLocalOf {
    AppColors()
}

val LocalGlassColors = LocalAppColors
