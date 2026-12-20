package com.example.photo.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.photo.ui.theme.LocalAppColors

/**
 * Global High-Legibility Frosted Liquid Glass Surface Tokens & Dialog Primitives:
 * Prevents underlying photo thumbnails, dates, and grid captions from bleeding through
 * modal overlays (`Person -> Add a name`, `Rename`, `Delete`, `Cloud`, `Settings`).
 */
object GlimpseGlassTokens {
    val DarkDialogContainer = Color(0xFF16161A).copy(alpha = 0.95f)
    val LightDialogContainer = Color(0xFFF8F9FA).copy(alpha = 0.96f)

    val DarkSheetContainer = Color(0xFF0E0F13).copy(alpha = 0.96f)
    val LightSheetContainer = Color(0xFFF8F9FA).copy(alpha = 0.97f)

    val DarkDialogBorder = Color.White.copy(alpha = 0.16f)
    val LightDialogBorder = Color.Black.copy(alpha = 0.10f)

    val DarkScrim = Color.Black.copy(alpha = 0.72f)
    val LightScrim = Color.Black.copy(alpha = 0.45f)

    val DarkInputContainer = Color.White.copy(alpha = 0.07f)
    val LightInputContainer = Color.Black.copy(alpha = 0.05f)

    val DarkSecondaryButtonFill = Color.White.copy(alpha = 0.10f)
    val LightSecondaryButtonFill = Color.Black.copy(alpha = 0.07f)

    const val WINDOW_BLUR_RADIUS_PX = 48

    fun dialogContainerColor(isDark: Boolean): Color =
        if (isDark) DarkDialogContainer else LightDialogContainer

    fun sheetContainerColor(isDark: Boolean): Color =
        if (isDark) DarkSheetContainer else LightSheetContainer

    fun dialogBorderColor(isDark: Boolean): Color =
        if (isDark) DarkDialogBorder else LightDialogBorder

    fun dialogScrimColor(isDark: Boolean): Color =
        if (isDark) DarkScrim else LightScrim
}

@Composable
fun glimpseGlassTextFieldColors(): TextFieldColors {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val container = if (isDark) GlimpseGlassTokens.DarkInputContainer else GlimpseGlassTokens.LightInputContainer
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        focusedBorderColor = if (isDark) Color.White.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.36f),
        unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f),
        focusedPlaceholderColor = if (isDark) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.48f),
        unfocusedPlaceholderColor = if (isDark) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.48f),
        cursorColor = colors.textPrimary
    )
}

@Composable
fun GlimpseSecondaryDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color? = null
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val fill = if (isDark) GlimpseGlassTokens.DarkSecondaryButtonFill else GlimpseGlassTokens.LightSecondaryButtonFill
    val resolvedText = textColor ?: if (isDark) Color.White.copy(alpha = 0.88f) else Color(0xFF1F2937)
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            contentColor = resolvedText
        ),
        border = BorderStroke(
            1.dp,
            if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = resolvedText
        )
    }
}

/**
 * Drop-in high-legibility replacement for Material 3 `AlertDialog` with:
 * - Android 12+ (`API 31+`) real window backdrop blur (`setBackgroundBlurRadius(48)`)
 * - High-contrast darkened scrim (`0.72f` Dark / `0.45f` Light)
 * - Rich obsidian/alabaster frosted glass fill (`0.94f` Dark / `0.95f` Light) + specular top sheen
 * - `imePadding()` so keyboards never overlap `Cancel` / `Save`
 */
@Composable
fun GlimpseAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color? = null,
    tonalElevation: Dp = 0.dp,
    iconContentColor: Color? = null,
    titleContentColor: Color? = null,
    textContentColor: Color? = null,
    properties: DialogProperties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false
    )
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val surfaceFill = if (containerColor != null && containerColor.alpha >= 0.90f) {
        containerColor
    } else {
        GlimpseGlassTokens.dialogContainerColor(isDark)
    }
    val effectiveDarkSurface = surfaceFill.luminance() < 0.38f
    val borderColor = GlimpseGlassTokens.dialogBorderColor(effectiveDarkSurface)
    val scrimColor = GlimpseGlassTokens.dialogScrimColor(isDark)
    val resolvedTitleFallback = if (effectiveDarkSurface) Color.White else colors.textPrimary
    val resolvedBodyFallback = if (effectiveDarkSurface) Color(0xFFD4D4D8) else colors.textSecondary
    val topSheenBrush = if (effectiveDarkSurface) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f),
                Color.Transparent
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.60f),
                Color.Transparent
            )
        )
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside,
            securePolicy = properties.securePolicy,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (window != null) {
                window.setDimAmount(if (isDark) 0.72f else 0.45f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.attributes = window.attributes.apply {
                            blurBehindRadius = GlimpseGlassTokens.WINDOW_BLUR_RADIUS_PX
                        }
                        window.setBackgroundBlurRadius(GlimpseGlassTokens.WINDOW_BLUR_RADIUS_PX)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier
                    .widthIn(min = 280.dp, max = 420.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .border(1.dp, borderColor, shape),
                shape = shape,
                color = surfaceFill,
                tonalElevation = tonalElevation,
                shadowElevation = 24.dp
            ) {
                Box(modifier = Modifier.background(topSheenBrush)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 20.dp)
                    ) {
                        if (icon != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                icon()
                            }
                        }
                        if (title != null) {
                            CompositionLocalProvider(LocalContentColor provides (titleContentColor ?: resolvedTitleFallback)) {
                                ProvideTextStyle(
                                    MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = titleContentColor ?: resolvedTitleFallback
                                    )
                                ) {
                                    title()
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        if (text != null) {
                            CompositionLocalProvider(LocalContentColor provides (textContentColor ?: resolvedBodyFallback)) {
                                ProvideTextStyle(
                                    MaterialTheme.typography.bodyMedium.copy(
                                        color = textContentColor ?: resolvedBodyFallback
                                    )
                                ) {
                                    text()
                                }
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dismissButton != null) {
                                dismissButton()
                            }
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}
