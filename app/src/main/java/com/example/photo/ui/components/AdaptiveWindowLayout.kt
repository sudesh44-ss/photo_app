package com.example.photo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared responsive multi-window & floating freeform layout sizing utilities.
 * Keeps Glimpse crisp inside OEM Smart Sidebar floating windows (~280-410.dp).
 */
object AdaptiveWindowMetrics {
    const val COMPACT_FREEFORM_WIDTH_DP = 390
    const val VERY_NARROW_FREEFORM_WIDTH_DP = 320
    const val MEDIUM_FREEFORM_WIDTH_DP = 410

    fun isCompactFloatingWindow(widthDp: Int): Boolean =
        widthDp < COMPACT_FREEFORM_WIDTH_DP

    fun adaptiveGridColumns(preferredColumns: Int, widthDp: Int): Int = when {
        widthDp < VERY_NARROW_FREEFORM_WIDTH_DP -> preferredColumns.coerceIn(1, 2)
        widthDp < COMPACT_FREEFORM_WIDTH_DP -> preferredColumns.coerceIn(2, 3)
        else -> preferredColumns.coerceAtLeast(1)
    }

    fun adaptiveCardColumns(widthDp: Int, preferredColumns: Int = 2): Int = when {
        widthDp < VERY_NARROW_FREEFORM_WIDTH_DP -> 1
        else -> preferredColumns.coerceAtLeast(1)
    }

    fun floatingNavOuterPaddingDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 6 else 12

    fun floatingNavPillPaddingDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 4 else 6

    fun floatingNavLabelSp(widthDp: Int): Float =
        if (isCompactFloatingWindow(widthDp)) 10f else 10.5f

    fun floatingNavIconSizeDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 18 else 20

    fun topBarActionButtonSizeDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 36 else 40

    fun topBarActionIconSizeDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 18 else 20

    fun topBarActionSpacingDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 5 else 8

    fun topBarHorizontalPaddingDp(widthDp: Int): Int =
        if (isCompactFloatingWindow(widthDp)) 14 else 20
}

@Composable
fun rememberScreenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
fun rememberAdaptiveGridColumns(preferredColumns: Int): Int =
    AdaptiveWindowMetrics.adaptiveGridColumns(preferredColumns, rememberScreenWidthDp())

@Composable
fun rememberAdaptiveCardColumns(preferredColumns: Int = 2): Int =
    AdaptiveWindowMetrics.adaptiveCardColumns(rememberScreenWidthDp(), preferredColumns)

@Composable
fun rememberIsCompactFreeform(): Boolean =
    AdaptiveWindowMetrics.isCompactFloatingWindow(rememberScreenWidthDp())

internal fun Dp.toWholeDpInt(): Int = value.toInt()
