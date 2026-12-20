package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class ZoomPanSnapshot(
    val zoomScale: Float,
    val panX: Float,
    val panY: Float
)

/**
 * Feature 5 (Part A - Batch 3): Live Playing Video Pinch-to-Zoom (`1.0x – 5.0x`) & Bounded Pan Math + Reset Pill.
 */
object ZoomableVideoMath {
    const val MIN_ZOOM: Float = 1.0f
    const val MAX_ZOOM: Float = 5.0f

    fun applyPinchAndPan(
        currentZoom: Float,
        currentPanX: Float,
        currentPanY: Float,
        zoomChange: Float,
        panChangeX: Float,
        panChangeY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): ZoomPanSnapshot {
        val nextZoom = (currentZoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (nextZoom <= 1.01f) {
            return ZoomPanSnapshot(zoomScale = 1.0f, panX = 0f, panY = 0f)
        }
        val maxPanX = (viewportWidthPx * (nextZoom - 1f) * 0.5f).coerceAtLeast(0f)
        val maxPanY = (viewportHeightPx * (nextZoom - 1f) * 0.5f).coerceAtLeast(0f)
        return ZoomPanSnapshot(
            zoomScale = nextZoom,
            panX = (currentPanX + panChangeX).coerceIn(-maxPanX, maxPanX),
            panY = (currentPanY + panChangeY).coerceIn(-maxPanY, maxPanY)
        )
    }

    fun formatZoomPillLabel(zoomScale: Float): String =
        String.format(Locale.US, "%.1fx • Reset", zoomScale.coerceIn(MIN_ZOOM, MAX_ZOOM))
}

/**
 * Floating top-left Frosted Liquid Glass `2.4x • Reset` pill rendered whenever `zoomScale > 1.01f`
 * during active pinch-to-zoom video playback.
 */
@Composable
fun ZoomableResetPill(
    zoomScale: Float,
    visible: Boolean,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && zoomScale > 1.01f,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE00C0E14))
                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .clickable(onClick = onResetClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CenterFocusStrong,
                contentDescription = "Reset video zoom",
                tint = Color(0xFF7DD3FC),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = ZoomableVideoMath.formatZoomPillLabel(zoomScale),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                )
            )
        }
    }
}
