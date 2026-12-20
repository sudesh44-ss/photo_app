package com.example.photo.ui.screens.viewer

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class LoupeCropWindow(
    val srcOffset: IntOffset,
    val srcSize: IntSize
)

object LoupeMath {
    const val LOUPE_DIAMETER_DP: Float = 144f
    const val LOUPE_OFFSET_ABOVE_DP: Float = 84f
    const val LOUPE_ZOOM_FACTOR: Float = 2.5f

    fun computeLoupeCenter(
        touchX: Float,
        touchY: Float,
        loupeDiameterPx: Float,
        offsetAbovePx: Float,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Offset {
        val radius = loupeDiameterPx * 0.5f
        val safeMaxX = (containerWidthPx - radius - 8f).coerceAtLeast(radius + 8f)
        val safeMaxY = (containerHeightPx - radius - 8f).coerceAtLeast(radius + 8f)
        val cx = touchX.coerceIn(radius + 8f, safeMaxX)
        // Float 84dp cleanly above finger, flipping below only near the very top edge
        val rawCy = touchY - offsetAbovePx - radius
        val cy = if (rawCy < radius + 8f) {
            (touchY + offsetAbovePx + radius).coerceIn(radius + 8f, safeMaxY)
        } else {
            rawCy.coerceIn(radius + 8f, safeMaxY)
        }
        return Offset(cx, cy)
    }

    /**
     * Maps container touch coordinates `(touchX, touchY)` under `ContentScale.Fit` into an
     * exact `[srcOffset, srcSize]` crop region on the source bitmap for crystal-clear `zoomFactor` magnification.
     */
    fun computeCropWindow(
        touchX: Float,
        touchY: Float,
        containerW: Float,
        containerH: Float,
        bmpWidth: Int,
        bmpHeight: Int,
        lensDiameterPx: Float,
        zoomFactor: Float = LOUPE_ZOOM_FACTOR
    ): LoupeCropWindow {
        val safeBmpW = bmpWidth.coerceAtLeast(1)
        val safeBmpH = bmpHeight.coerceAtLeast(1)
        val scaleToFit = minOf(containerW.coerceAtLeast(1f) / safeBmpW, containerH.coerceAtLeast(1f) / safeBmpH)
        val drawnW = safeBmpW * scaleToFit
        val drawnH = safeBmpH * scaleToFit
        val leftPad = (containerW - drawnW) * 0.5f
        val topPad = (containerH - drawnH) * 0.5f

        val imgTouchX = ((touchX - leftPad) / scaleToFit).coerceIn(0f, safeBmpW.toFloat())
        val imgTouchY = ((touchY - topPad) / scaleToFit).coerceIn(0f, safeBmpH.toFloat())

        val spanPx = (lensDiameterPx / (scaleToFit * zoomFactor)).roundToInt()
            .coerceIn(16, minOf(safeBmpW, safeBmpH).coerceAtLeast(16))
        val halfSpan = spanPx / 2f

        val srcW = spanPx.coerceAtMost(safeBmpW)
        val srcH = spanPx.coerceAtMost(safeBmpH)
        val maxX = (safeBmpW - srcW).coerceAtLeast(0)
        val maxY = (safeBmpH - srcH).coerceAtLeast(0)
        val srcX = (imgTouchX - halfSpan).roundToInt().coerceIn(0, maxX)
        val srcY = (imgTouchY - halfSpan).roundToInt().coerceIn(0, maxY)
        return LoupeCropWindow(
            srcOffset = IntOffset(srcX, srcY),
            srcSize = IntSize(srcW, srcH)
        )
    }
}

/**
 * Floating `2.5x` Quick-Loupe Magnifier (`144.dp` circular optical lens positioned `84.dp` above
 * the user's fingertip) rendering direct pixel-cropped `Canvas.drawImage(...)` samples from a
 * software-safe `ARGB_8888` [Bitmap] so hardware bitmap issues never cause solid black circles.
 */
@Composable
fun QuickLoupeOverlay(
    enabled: Boolean,
    sourceBitmap: Bitmap?,
    onDeactivate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val diameterPx = with(density) { LoupeMath.LOUPE_DIAMETER_DP.dp.toPx() }
    val offsetAbovePx = with(density) { LoupeMath.LOUPE_OFFSET_ABOVE_DP.dp.toPx() }

    val safeImageBitmap = remember(sourceBitmap) {
        sourceBitmap?.let { raw ->
            runCatching {
                val usable = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                    raw.config == Bitmap.Config.HARDWARE
                ) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    raw
                }
                usable?.asImageBitmap()
            }.getOrNull()
        }
    }

    var activeTouch by remember(enabled) { mutableStateOf<Offset?>(null) }

    AnimatedVisibility(
        visible = enabled,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            // Full-surface live touch & drag tracking (zero slop delay; lift finger to hide lens)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            activeTouch = down.position
                            do {
                                val event = awaitPointerEvent()
                                val first = event.changes.firstOrNull()
                                if (first != null && first.pressed) {
                                    first.consume()
                                    activeTouch = first.position
                                } else {
                                    break
                                }
                            } while (event.changes.any { it.pressed })
                            activeTouch = null
                        }
                    }
            )

            // Top instructional prompt when finger is lifted
            if (activeTouch == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90E1016))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (safeImageBitmap != null) {
                            "Touch & drag anywhere for 2.5× Magnifier"
                        } else {
                            "Loading high-res image for Magnifier..."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            // Live 2.5x Circular Glass Loupe floating 84dp above touch
            val touch = activeTouch
            val imgBmp = safeImageBitmap
            if (touch != null && imgBmp != null) {
                val center = LoupeMath.computeLoupeCenter(
                    touchX = touch.x,
                    touchY = touch.y,
                    loupeDiameterPx = diameterPx,
                    offsetAbovePx = offsetAbovePx,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH
                )
                val crop = LoupeMath.computeCropWindow(
                    touchX = touch.x,
                    touchY = touch.y,
                    containerW = containerW,
                    containerH = containerH,
                    bmpWidth = imgBmp.width,
                    bmpHeight = imgBmp.height,
                    lensDiameterPx = diameterPx,
                    zoomFactor = LoupeMath.LOUPE_ZOOM_FACTOR
                )
                val radiusPx = diameterPx * 0.5f

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (center.x - radiusPx).roundToInt(),
                                (center.y - radiusPx).roundToInt()
                            )
                        }
                        .size(LoupeMath.LOUPE_DIAMETER_DP.dp)
                        .shadow(16.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0B0F))
                        .border(2.dp, Color.White.copy(alpha = 0.95f), CircleShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawImage(
                            image = imgBmp,
                            srcOffset = crop.srcOffset,
                            srcSize = crop.srcSize,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                        )
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        drawLine(
                            Color.White.copy(alpha = 0.65f),
                            Offset(c.x - 8.dp.toPx(), c.y),
                            Offset(c.x + 8.dp.toPx(), c.y),
                            strokeWidth = 1.2.dp.toPx()
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.65f),
                            Offset(c.x, c.y - 8.dp.toPx()),
                            Offset(c.x, c.y + 8.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                }
            }

            // Explicit Frosted Liquid Glass Exit Pill (`Magnifier 2.5x • Tap to Exit X`)
            Surface(
                shape = CircleShape,
                color = Color(0xEB0E1016),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDeactivate)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ZoomIn,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Magnifier 2.5× • Tap to Exit",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Magnifier",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
