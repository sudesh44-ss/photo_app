package com.example.photo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hardware-friendly Liquid Glass styling modifiers engineered for 120FPS scrolling:
 * - Zero live `Modifier.blur()` overdraw inside `LazyColumn` / `LazyVerticalGrid` / `HorizontalPager`.
 * - Static floating toolbars and docks use `CompositingStrategy.Offscreen` so alpha/clipping caches on GPU.
 * - Scrollable glass cards use lightweight translucent multi-stop gradients + 1.dp hairline borders.
 */
object FrostedGlassStyleConfig {
    const val USES_LIVE_BLUR_IN_SCROLL_CARDS: Boolean = false
    val DEFAULT_BORDER_WIDTH: Dp = 1.dp
}

fun Modifier.staticFrostedGlassBar(
    shape: Shape = RoundedCornerShape(28.dp),
    containerColor: Color,
    borderColor: Color,
    borderWidth: Dp = FrostedGlassStyleConfig.DEFAULT_BORDER_WIDTH
): Modifier = this
    .graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    .clip(shape)
    .background(containerColor, shape)
    .border(borderWidth, borderColor, shape)

fun Modifier.scrollSafeGlassCard(
    shape: Shape = RoundedCornerShape(22.dp),
    topTint: Color,
    bottomTint: Color,
    borderColor: Color,
    borderWidth: Dp = FrostedGlassStyleConfig.DEFAULT_BORDER_WIDTH
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(topTint, bottomTint)
        ),
        shape = shape
    )
    .border(borderWidth, borderColor, shape)
