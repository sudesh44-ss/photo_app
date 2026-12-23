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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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

    val context = LocalContext.current
    remember(context) {
        AppFontManager.ensureInitialized(context)
        ThemePresetManager.ensureInitialized(context)
        true
    }
    val activePreset by ThemePresetManager.presetFlow.collectAsState()
    val isEditorial = activePreset == ThemePreset.EDITORIAL

    val colorScheme: ColorScheme = when {
        isEditorial && !isDark -> lightColorScheme(
            primary = Color(0xFF1C1917),
            onPrimary = Color(0xFFF6F0E4),
            primaryContainer = Color(0xFFE9E0CE),
            onPrimaryContainer = Color(0xFF1C1917),
            secondary = Color(0xFFE69F78),
            onSecondary = Color(0xFF1C1917),
            tertiary = Color(0xFF6EE7B7),
            onTertiary = Color(0xFF1C1917),
            background = Color(0xFFF1EADC),
            onBackground = Color(0xFF1C1917),
            surface = Color(0xFFF1EADC),
            onSurface = Color(0xFF1C1917),
            surfaceVariant = Color(0xFFF8F3E8),
            onSurfaceVariant = Color(0xFF57534E),
            outline = Color(0x1F1C1917),
            outlineVariant = Color(0x141C1917),
            surfaceContainer = Color(0xFFF8F3E8),
            surfaceContainerLow = Color(0xFFF1EADC),
            surfaceContainerHigh = Color(0xFFFFFDF8),
            surfaceContainerHighest = Color(0xFFFFFDF8),
            error = StatusError,
            onError = Color.White
        )
        isEditorial && isDark -> darkColorScheme(
            primary = Color(0xFFF5EFE6),
            onPrimary = Color(0xFF0E0E0C),
            primaryContainer = Color(0xFF1E1D19),
            onPrimaryContainer = Color(0xFFF5EFE6),
            secondary = Color(0xFFE69F78),
            onSecondary = Color(0xFF0E0E0C),
            tertiary = Color(0xFF6EE7B7),
            onTertiary = Color(0xFF0E0E0C),
            background = Color(0xFF0E0E0C),
            onBackground = Color(0xFFF5EFE6),
            surface = Color(0xFF0E0E0C),
            onSurface = Color(0xFFF5EFE6),
            surfaceVariant = Color(0xFF161614),
            onSurfaceVariant = Color(0xFFB8B0A2),
            outline = Color(0x1AFFFFFF),
            outlineVariant = Color(0x12FFFFFF),
            surfaceContainer = Color(0xFF161614),
            surfaceContainerLow = Color(0xFF0E0E0C),
            surfaceContainerHigh = Color(0xFF1E1D19),
            surfaceContainerHighest = Color(0xFF24231E),
            error = StatusError,
            onError = Color.White
        )
        !isDark -> LightLiquidGlassColorScheme
        themeMode == ThemeMode.DARK -> DarkLiquidGlassColorScheme
        else -> AmoledLiquidGlassColorScheme
    }

    val appColors = when {
        isEditorial && !isDark -> AppColors(
            background = Color(0xFFF1EADC),
            surfaceElevated = Color(0xFFFFFDF8),
            cardFill = Color(0xFFF8F3E8),
            iconRingFill = Color(0xFFE9E0CE),
            iconRingBorder = Color(0x1F1C1917),
            border = Color(0x1F1C1917),
            borderSubtle = Color(0x141C1917),
            chevronBorder = Color(0x241C1917),
            textPrimary = Color(0xFF1C1917),
            textSecondary = Color(0xFF57534E),
            textMuted = Color(0xFF78716C),
            chipBackground = Color(0xFFE9E0CE),
            chipContent = Color(0xFF1C1917),
            navBarBackground = Color(0xEAF1EADC),
            navBarBorder = Color(0x1F1C1917),
            primaryButtonFill = Color(0xFF1C1917),
            primaryButtonContent = Color(0xFFF6F0E4),
            isAmoled = false,
            isDark = false
        )
        isEditorial && isDark -> AppColors(
            background = Color(0xFF0E0E0C),
            surfaceElevated = Color(0xFF1E1D19),
            cardFill = Color(0xFF161614),
            iconRingFill = Color(0xFF201F1B),
            iconRingBorder = Color(0x1AFFFFFF),
            border = Color(0x1AFFFFFF),
            borderSubtle = Color(0x12FFFFFF),
            chevronBorder = Color(0x22FFFFFF),
            textPrimary = Color(0xFFF5EFE6),
            textSecondary = Color(0xFFB8B0A2),
            textMuted = Color(0xFF847C6F),
            chipBackground = Color(0xFF1E1D19),
            chipContent = Color(0xFFF5EFE6),
            navBarBackground = Color(0xE60E0E0C),
            navBarBorder = Color(0x1AFFFFFF),
            primaryButtonFill = Color(0xFFF5EFE6),
            primaryButtonContent = Color(0xFF0E0E0C),
            isAmoled = false,
            isDark = true
        )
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

    val selectedAppFont by AppFontManager.selectedFontFlow.collectAsState()
    val selectedFontScale by AppFontManager.fontScaleFlow.collectAsState()
    val dynamicTypography = remember(context, selectedAppFont, selectedFontScale, isEditorial) {
        val base = buildGlimpseTypography(
            fontFamily = AppFontManager.resolveFontFamily(context, selectedAppFont),
            fontScale = selectedFontScale
        )
        if (isEditorial && selectedAppFont == AppFont.SYSTEM_DEFAULT) {
            val serif = androidx.compose.ui.text.font.FontFamily.Serif
            base.copy(
                displayLarge = base.displayLarge.copy(fontFamily = serif),
                displayMedium = base.displayMedium.copy(fontFamily = serif),
                displaySmall = base.displaySmall.copy(fontFamily = serif),
                headlineLarge = base.headlineLarge.copy(fontFamily = serif),
                headlineMedium = base.headlineMedium.copy(fontFamily = serif),
                headlineSmall = base.headlineSmall.copy(fontFamily = serif),
                titleLarge = base.titleLarge.copy(fontFamily = serif)
            )
        } else {
            base
        }
    }

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalAppColors provides appColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = dynamicTypography,
            content = content
        )
    }
}
