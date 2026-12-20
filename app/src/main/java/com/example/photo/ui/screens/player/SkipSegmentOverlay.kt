package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.SkipSegmentType
import com.example.photo.engine.player.VideoSkipSegment
import kotlinx.coroutines.delay

object SkipSegmentPolicy {
    const val IGNORE_DIM_TIMEOUT_MS: Long = 6_000L
    const val IGNORED_PILL_ALPHA: Float = 0.48f

    fun segmentUniqueKey(seg: VideoSkipSegment): String =
        "${seg.type.name}:${seg.startMs}:${seg.endMs}"

    fun shouldAutoSkip(
        segment: VideoSkipSegment?,
        autoSkipIntroOutroEnabled: Boolean,
        alreadyAutoSkippedKeys: Set<String>,
        autoSkipSponsorsEnabled: Boolean = false
    ): Boolean {
        if (segment == null) return false
        val typeAllowed = when (segment.type) {
            SkipSegmentType.INTRO, SkipSegmentType.OUTRO -> autoSkipIntroOutroEnabled
            SkipSegmentType.SPONSOR -> autoSkipSponsorsEnabled
            SkipSegmentType.MUSIC -> false
        }
        if (!typeAllowed) return false
        return segmentUniqueKey(segment) !in alreadyAutoSkippedKeys
    }
}

/**
 * Floating Frosted Liquid Glass Pill (`Skip Intro ⏭`, `Skip Music ⏭`, `Skip Outro ⏭`) anchored
 * cleanly at the bottom-right above the player seekbar:
 * - Slides in smoothly (`fadeIn + slideInHorizontally`) when playback enters a segment.
 * - Softens to `48%` opacity after `6s` if ignored so faces & subtitles remain unobstructed.
 * - Tapping seeks immediately to `segment.endMs` with crisp haptic feedback; tapping `✕` dismisses it.
 */
@Composable
fun SkipSegmentOverlay(
    segment: VideoSkipSegment?,
    visible: Boolean,
    onSkipClick: (VideoSkipSegment) -> Unit,
    onDismissClick: (VideoSkipSegment) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val segmentKey = segment?.let { SkipSegmentPolicy.segmentUniqueKey(it) }
    var isDimmedByTimeout by remember(segmentKey) { mutableStateOf(false) }

    LaunchedEffect(segmentKey, visible) {
        if (segmentKey != null && visible) {
            isDimmedByTimeout = false
            delay(SkipSegmentPolicy.IGNORE_DIM_TIMEOUT_MS)
            isDimmedByTimeout = true
        } else {
            isDimmedByTimeout = false
        }
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = if (isDimmedByTimeout) SkipSegmentPolicy.IGNORED_PILL_ALPHA else 1f,
        animationSpec = tween(350),
        label = "skipPillIdleAlpha"
    )

    AnimatedVisibility(
        visible = visible && segment != null,
        enter = fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 2 },
        exit = fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 2 },
        modifier = modifier
    ) {
        val activeSeg = segment ?: return@AnimatedVisibility
        val accentTint = when (activeSeg.type) {
            SkipSegmentType.INTRO -> Color(0xFF60A5FA)
            SkipSegmentType.MUSIC -> Color(0xFFC084FC)
            SkipSegmentType.OUTRO -> Color(0xFF34D399)
            SkipSegmentType.SPONSOR -> Color(0xFFF59E0B)
        }

        Row(
            modifier = Modifier
                .graphicsLayer { alpha = animatedAlpha }
                .clip(CircleShape)
                .background(Color(0xE8101015))
                .border(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentTint.copy(alpha = 0.65f), Color.White.copy(alpha = 0.25f))
                    ),
                    shape = CircleShape
                )
                .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipClick(activeSeg)
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = activeSeg.type.pillLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = activeSeg.type.pillLabel,
                    tint = accentTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(Color.White.copy(alpha = 0.20f))
            )

            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onDismissClick(activeSeg) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss skip pill",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
