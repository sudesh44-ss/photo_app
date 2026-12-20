package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.VideoSmartPlaybackAssist
import kotlin.math.abs

/**
 * Right thumb-zone Haptic Edge-Dial Scrubber (`±1s..±30s`) cleanly isolated inside a compact
 * vertical grip along the right edge without conflicting with Brightness/Volume vertical zones.
 */
@Composable
fun ThumbZoneEdgeDialOverlay(
    visible: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onCommitSeekMs: (Long) -> Unit,
    onInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val pxPerSec = with(density) { 14.dp.toPx() }

    var isDialActive by remember { mutableStateOf(false) }
    var cumulativeDyPx by remember { mutableFloatStateOf(0f) }
    var activeDeltaMs by remember { mutableLongStateOf(0L) }
    var basePositionMs by remember { mutableLongStateOf(0L) }
    var lastHapticSec by remember { mutableLongStateOf(0L) }

    Row(
        modifier = modifier.padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = isDialActive,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val previewTargetMs = (basePositionMs + activeDeltaMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
            val deltaLabel = VideoSmartPlaybackAssist.formatSeekDeltaLabel(activeDeltaMs)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xDE101218))
                    .border(1.dp, Color(0x47FFFFFF), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = deltaLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = if (activeDeltaMs >= 0L) Color(0xFF38BDF8) else Color(0xFFFBBF24),
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = formatCompactTimeMs(previewTargetMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFFE4E4E7),
                        fontSize = 11.sp
                    )
                )
            }
        }

        // Dedicated Rotary Wheel Grip
        Box(
            modifier = Modifier
                .width(if (isDialActive) 44.dp else 26.dp)
                .height(148.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (isDialActive) Color(0xDF14161E) else Color(0x66121318))
                .border(
                    width = 1.dp,
                    color = if (isDialActive) Color(0xFF38BDF8).copy(alpha = 0.72f) else Color(0x2EFFFFFF),
                    shape = RoundedCornerShape(22.dp)
                )
                .pointerInput(currentPositionMs, durationMs) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            onInteraction()
                            isDialActive = true
                            cumulativeDyPx = 0f
                            activeDeltaMs = 0L
                            lastHapticSec = 0L
                            basePositionMs = currentPositionMs
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            onInteraction()
                            cumulativeDyPx += dragAmount
                            val nextDelta = VideoSmartPlaybackAssist.mapWheelDragToSeekDeltaMs(
                                cumulativeDyPx = cumulativeDyPx,
                                pxPerSecond = pxPerSec
                            )
                            activeDeltaMs = nextDelta
                            val nextSec = nextDelta / 1_000L
                            if (nextSec != lastHapticSec) {
                                lastHapticSec = nextSec
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragCancel = {
                            isDialActive = false
                            cumulativeDyPx = 0f
                            activeDeltaMs = 0L
                        },
                        onDragEnd = {
                            onInteraction()
                            val target = (basePositionMs + activeDeltaMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
                            if (abs(activeDeltaMs) >= 1_000L) {
                                onCommitSeekMs(target)
                            }
                            isDialActive = false
                            cumulativeDyPx = 0f
                            activeDeltaMs = 0L
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val phaseShift = (cumulativeDyPx % 28f)
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp)) {
                val count = 9
                val stepY = size.height / count.toFloat()
                val centerY = size.height / 2f
                for (i in 0..count) {
                    val y = (i * stepY + phaseShift).coerceIn(4f, size.height - 4f)
                    val isCenter = abs(y - centerY) < stepY * 0.65f
                    val tickHalfWidth = if (isCenter) size.width * 0.34f else size.width * 0.22f
                    val tickColor = if (isCenter && isDialActive) Color(0xFF38BDF8) else Color.White.copy(alpha = if (isCenter) 0.85f else 0.35f)
                    drawLine(
                        color = tickColor,
                        start = Offset(size.width / 2f - tickHalfWidth, y),
                        end = Offset(size.width / 2f + tickHalfWidth, y),
                        strokeWidth = if (isCenter) 4f else 2.2f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
fun AutoRewindResumeToastPill(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xDE101218))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay,
                contentDescription = null,
                tint = Color(0xFF7DD3FC),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Rewound 3s for context",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )
        }
    }
}

private fun formatCompactTimeMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val hours = mins / 60L
    val remMins = mins % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, remMins, secs)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", remMins, secs)
    }
}
