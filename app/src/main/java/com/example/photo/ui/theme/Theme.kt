package com.example.photo.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.photo.model.ThemeMode

// Light Liquid Glass Color Scheme (Soft Off-White #F4F5F7)
private val LightLiquidGlassColorScheme = lightColorScheme(
    primary = LightTextPrimary,
    onPrimary = Color.White,
    primaryContainer = LightGlassSurfaceElevated,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightGlassCardFill,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightTextPrimary,
    onTertiary = Color.White,
    background = LightCanvasBackground,
    onBackground = LightTextPrimary,
    surface = LightCanvasBackground,
    onSurface = LightTextPrimary,
    surfaceVariant = LightGlassCardFill,
    onSurfaceVariant = LightTextSecondary,
    outline = LightGlassBorder,
    outlineVariant = LightGlassIconRingBorder,
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    error = StatusError,
    onError = Color.White
)

// Dark Liquid Glass Color Scheme (Rich Dark Slate/Charcoal #131518 - NOT Pure Black)
private val DarkLiquidGlassColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = DarkGlassSurfaceElevated,
    onPrimaryContainer = Color.White,
    secondary = DarkTextSecondary,
    onSecondary = Color.Black,
    secondaryContainer = DarkGlassCardFill,
    onSecondaryContainer = Color.White,
    tertiary = Color.White,
    onTertiary = Color.Black,
    background = DarkCanvasBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCanvasBackground,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkGlassCardFill,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkGlassBorder,
    outlineVariant = DarkGlassIconRingBorder,
    surfaceContainer = DarkGlassCardFill,
    surfaceContainerLow = DarkCanvasBackground,
    surfaceContainerHigh = DarkGlassSurfaceElevated,
    surfaceContainerHighest = DarkGlassSurfaceElevated,
    error = StatusError,
    onError = Color.White
)

// AMOLED Liquid Glass Color Scheme (Pure Pitch Black #000000)
private val AmoledLiquidGlassColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = AmoledGlassSurfaceElevated,
    onPrimaryContainer = Color.White,
    secondary = AmoledTextSecondary,
    onSecondary = Color.Black,
    secondaryContainer = AmoledGlassCardFill,
    onSecondaryContainer = Color.White,
    tertiary = Color.White,
    onTertiary = Color.Black,
    background = AmoledCanvasBackground,
    onBackground = AmoledTextPrimary,
    surface = AmoledCanvasBackground,
    onSurface = AmoledTextPrimary,
    surfaceVariant = AmoledGlassCardFill,
    onSurfaceVariant = AmoledTextSecondary,
    outline = AmoledGlassBorder,
    outlineVariant = AmoledGlassIconRingBorder,
    surfaceContainer = Color(0xFF0F0F11),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF141416),
    surfaceContainerHighest = Color(0xFF141416),
    error = StatusError,
    onError = Color.White
)

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.AMOLED }

@Composable
fun PhotoTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED,
    content: @Composable () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemInDark
    }

    val isAmoled = when (themeMode) {
        ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemInDark
        else -> false
    }

    val colorScheme: ColorScheme = when {
        !isDark -> LightLiquidGlassColorScheme
        themeMode == ThemeMode.DARK -> DarkLiquidGlassColorScheme
        else -> AmoledLiquidGlassColorScheme
    }

    val appColors = when {
        !isDark -> AppColors(
            background = LightCanvasBackground,
            surfaceElevated = LightGlassSurfaceElevated,
            cardFill = LightGlassCardFill,
            iconRingFill = LightGlassIconRingFill,
            iconRingBorder = LightGlassIconRingBorder,
            border = LightGlassBorder,
            borderSubtle = LightGlassBorderSubtle,
            chevronBorder = LightGlassChevronBorder,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textMuted = LightTextMuted,
            chipBackground = LightGlassCardFill,
            chipContent = LightTextPrimary,
            navBarBackground = LightFloatingNavBackground,
            navBarBorder = LightFloatingNavBorder,
            primaryButtonFill = Color(0xFF0A0A0A),
            primaryButtonContent = Color.White,
            isAmoled = false,
            isDark = false
        )
        themeMode == ThemeMode.DARK -> AppColors(
            background = DarkCanvasBackground,
            surfaceElevated = DarkGlassSurfaceElevated,
            cardFill = DarkGlassCardFill,
            iconRingFill = DarkGlassIconRingFill,
            iconRingBorder = DarkGlassIconRingBorder,
            border = DarkGlassBorder,
            borderSubtle = DarkGlassBorderSubtle,
            chevronBorder = DarkGlassChevronBorder,
            textPrimary = DarkTextPrimary,
            textSecondary = DarkTextSecondary,
            textMuted = DarkTextMuted,
            chipBackground = DarkGlassCardFill,
            chipContent = DarkTextPrimary,
            navBarBackground = DarkFloatingNavBackground,
            navBarBorder = DarkFloatingNavBorder,
            primaryButtonFill = Color.White,
            primaryButtonContent = Color(0xFF000000),
            isAmoled = false,
            isDark = true
        )
        else -> AppColors(
            background = AmoledCanvasBackground,
            surfaceElevated = AmoledGlassSurfaceElevated,
            cardFill = AmoledGlassCardFill,
            iconRingFill = AmoledGlassIconRingFill,
            iconRingBorder = AmoledGlassIconRingBorder,
            border = AmoledGlassBorder,
            borderSubtle = AmoledGlassBorderSubtle,
            chevronBorder = AmoledGlassChevronBorder,
            textPrimary = AmoledTextPrimary,
            textSecondary = AmoledTextSecondary,
            textMuted = AmoledTextMuted,
            chipBackground = AmoledGlassCardFill,
            chipContent = AmoledTextPrimary,
            navBarBackground = AmoledFloatingNavBackground,
            navBarBorder = AmoledFloatingNavBorder,
            primaryButtonFill = Color.White,
            primaryButtonContent = Color(0xFF000000),
            isAmoled = true,
            isDark = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                // Dynamically update window background drawable to eliminate wallpaper bleed
                window.setBackgroundDrawable(ColorDrawable(colorScheme.background.toArgb()))

                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalAppColors provides appColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
