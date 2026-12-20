package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToLong

object FineScrubMath {
    const val FINE_MODE_UPWARD_THRESHOLD_DP: Float = 48f
    const val FINE_SCRUB_MULTIPLIER: Float = 0.10f
    const val FILMSTRIP_FRAME_COUNT: Int = 7
    const val FILMSTRIP_STEP_MS: Long = 500L

    fun isFineModeTriggered(upwardDragDp: Float): Boolean =
        upwardDragDp >= FINE_MODE_UPWARD_THRESHOLD_DP

    fun computeScrubDeltaMs(
        dxPx: Float,
        canvasWidthPx: Float,
        durationMs: Long,
        isFineMode: Boolean
    ): Long {
        if (canvasWidthPx <= 0f || durationMs <= 0L) return 0L
        // Full-width horizontal swipe covers 90s (or full duration if shorter);
        // fine mode reduces sensitivity to 10x precision (0.10f).
        val fullSwipeSpanMs = durationMs.coerceAtMost(90_000L).toFloat()
        val multiplier = if (isFineMode) FINE_SCRUB_MULTIPLIER else 1.0f
        return ((dxPx / canvasWidthPx) * fullSwipeSpanMs * multiplier).roundToLong()
    }

    fun buildFilmstripTimestamps(centerPositionMs: Long, durationMs: Long): List<Long> {
        val half = FILMSTRIP_FRAME_COUNT / 2
        val maxPos = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        return (-half..half).map { idx ->
            (centerPositionMs + idx * FILMSTRIP_STEP_MS).coerceIn(0L, maxPos)
        }
    }

    fun formatPreciseTimestampMs(positionMs: Long): String {
        val clamped = positionMs.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val mins = (clamped % 3_600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%03d", hours, mins, secs, millis)
        } else {
            String.format(Locale.US, "%02d:%02d.%03d", mins, secs, millis)
        }
    }
}

/**
 * YouTube-Style `10x` Precision Fine-Scrubbing 7-Frame Filmstrip Overlay
 * with millisecond readout (`MM:SS.mmm`) when user drags upward `> 48.dp` while scrubbing.
 */
@Composable
fun FineScrubbingOverlay(
    visible: Boolean,
    isFineMode: Boolean,
    scrubPositionMs: Long,
    durationMs: Long,
    frameProvider: (Long) -> ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val filmstripTimestamps = remember(scrubPositionMs, durationMs) {
        FineScrubMath.buildFilmstripTimestamps(scrubPositionMs, durationMs)
    }

    AnimatedVisibility(
        visible = visible && isFineMode,
        enter = fadeIn() + slideInVertically { it / 4 },
        exit = fadeOut() + slideOutVertically { it / 4 },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xE60B0C10))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8).copy(alpha = 0.20f))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "10x Fine Scrub",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFBAE6FD),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Text(
                    text = FineScrubMath.formatPreciseTimestampMs(scrubPositionMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                filmstripTimestamps.forEachIndexed { idx, tsMs ->
                    val isCenter = idx == filmstripTimestamps.size / 2
                    val thumb = frameProvider(tsMs)
                    val frameShape = RoundedCornerShape(if (isCenter) 9.dp else 7.dp)
                    Box(
                        modifier = Modifier
                            .weight(if (isCenter) 1.25f else 1f)
                            .height(if (isCenter) 50.dp else 40.dp)
                            .clip(frameShape)
                            .background(Color(0xFF14151B))
                            .border(
                                width = if (isCenter) 1.75.dp else 0.75.dp,
                                color = if (isCenter) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.16f),
                                shape = frameShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.28f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (isCenter) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(50.dp)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.9f))
                            )
                        }
                    }
                }
            }
        }
    }
}
