package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.hypot

/**
 * Non-blocking two-finger pinch gesture detector:
 * ONLY consumes events when `event.changes.count { it.pressed } >= 2`.
 * Single-finger scrolling, fast-scroll drag, taps, and long-press drag-selection remain 100% untouched.
 */
fun Modifier.twoFingerPinchZoom(
    enabled: Boolean = true,
    onPinchProgress: (Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onPinchEnd: () -> Unit = {}
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnProgress by rememberUpdatedState(onPinchProgress)
    val latestOnZoomIn by rememberUpdatedState(onZoomIn)
    val latestOnZoomOut by rememberUpdatedState(onZoomOut)
    val latestOnEnd by rememberUpdatedState(onPinchEnd)

    if (!latestEnabled) return@composed this

    this.pointerInput(Unit) {
        awaitEachGesture {
            var initialSpan = 0f
            var isPinching = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    if (isPinching) {
                        latestOnProgress(1f)
                        latestOnEnd()
                    }
                    break
                }

                if (pressed.size >= 2) {
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = hypot(p0.x - p1.x, p0.y - p1.y).coerceAtLeast(1f)

                    if (!isPinching) {
                        isPinching = true
                        initialSpan = span
                    } else if (initialSpan > 1f) {
                        val scale = span / initialSpan
                        latestOnProgress(scale)
                        when {
                            scale >= 1.28f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnZoomIn()
                                initialSpan = span
                            }
                            scale <= 0.78f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnZoomOut()
                                initialSpan = span
                            }
                        }
                    }
                    pressed.forEach { it.consume() }
                } else if (isPinching) {
                    isPinching = false
                    initialSpan = 0f
                    latestOnProgress(1f)
                    latestOnEnd()
                }
            }
        }
    }
}

/**
 * Date / Month / Year calendar group header (`591014ba...jpg`, `100520.jpg`, `100519.jpg`)
 * with 15.sp SemiBold date label on left and 24.dp circular Group-Select (`✓`) button on right.
 */
@Composable
fun TimelineCalendarHeader(
    title: String,
    allGroupSelected: Boolean,
    partialGroupSelected: Boolean = false,
    onToggleGroupSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            )
        )

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    when {
                        allGroupSelected -> colors.primaryButtonFill
                        partialGroupSelected -> colors.primaryButtonFill.copy(alpha = 0.28f)
                        else -> Color.Transparent
                    }
                )
                .border(
                    width = 1.5.dp,
                    color = when {
                        allGroupSelected -> if (!colors.isDark) Color(0xFF111114) else colors.primaryButtonFill
                        !colors.isDark -> Color(0xFF3C3C43)
                        else -> colors.textSecondary.copy(alpha = 0.65f)
                    },
                    shape = CircleShape
                )
                .clickable(onClick = onToggleGroupSelect),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = if (allGroupSelected) "Deselect $title" else "Select $title",
                tint = when {
                    allGroupSelected -> colors.primaryButtonContent
                    !colors.isDark -> Color(0xFF3C3C43)
                    else -> colors.textSecondary.copy(alpha = 0.85f)
                },
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Subtle transient HUD pill showing the active timeline zoom tier (`Day View`, `Month View`, etc.)
 * briefly while pinching.
 */
@Composable
fun TimelineZoomModeBadge(
    visible: Boolean,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = if (colors.isDark) Color(0xEB14161D) else colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 6.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
