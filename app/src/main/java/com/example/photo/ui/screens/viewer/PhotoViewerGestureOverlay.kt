package com.example.photo.ui.screens.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object TripleTapGestureDefaults {
    const val MULTI_TAP_WINDOW_MS: Long = 260L
    const val DOUBLE_TAP_ZOOM_SCALE: Float = 2.5f
    const val SPARKLE_DURATION_MS: Int = 420
}

/**
 * Non-blocking 1-Tap / 2-Tap / Double-Tap-Hold Momentary Zoom / 3-Tap gesture disambiguation modifier:
 * - **1 Tap:** Toggles top/bottom HUD chrome cleanly (or wakes lock pill / stops slideshow).
 * - **2 Taps:** Toggles `1x <-> 2.5x` zoom cleanly (or wait 260ms if triple-tap is enabled).
 * - **Double-Tap + Hold & Vertical Drag:** Smoothly activates momentary quick-zoom (`2.2x`, draggable `1.0x–4.5x`)
 *   while held and snaps cleanly back to `1.0x` on finger release — completely separate from stationary
 *   single-finger long-press subject sticker lifting (`103444.jpg` vs `103445.jpg`).
 * - **3 Taps (only when [isTripleTapEnabled] is `true`):** Cancels zoom toggle and fires [onTripleTap]
 *   immediately to launch `Prompt Studio` auto-extract.
 */
fun Modifier.viewerMultiTapGesture(
    key1: Any?,
    key2: Any?,
    isTripleTapEnabled: Boolean,
    onSingleTap: (Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit,
    onTripleTap: (Offset) -> Unit,
    onMomentaryZoomStart: ((Offset) -> Unit)? = null,
    onMomentaryZoomDrag: ((dragDeltaY: Float) -> Unit)? = null,
    onMomentaryZoomEnd: (() -> Unit)? = null
): Modifier = pointerInput(key1, key2, isTripleTapEnabled) {
    val touchSlopPx = viewConfiguration.touchSlop
    val tapHoldTimeoutMs = viewConfiguration.longPressTimeoutMillis
    val windowMs = TripleTapGestureDefaults.MULTI_TAP_WINDOW_MS

    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = false)
        val firstUp = awaitSingleTapUp(
            pointerId = firstDown.id,
            downPos = firstDown.position,
            touchSlopPx = touchSlopPx,
            maxHoldMs = tapHoldTimeoutMs
        ) ?: return@awaitEachGesture

        // Wait up to 260ms for 2nd tap down
        val secondDown = withTimeoutOrNull(windowMs) {
            awaitNextSingleFingerDown()
        }
        if (secondDown == null) {
            onSingleTap(firstUp)
            return@awaitEachGesture
        }

        // Distinguish quick 2nd tap release vs. Double-Tap + Hold & Drag momentary zoom (`103445.jpg`)
        val holdThresholdMs = 200L
        val secondDeadline = System.currentTimeMillis() + holdThresholdMs
        var quickReleasePos: Offset? = null
        var enteredMomentaryZoom = false
        var lastY = secondDown.position.y

        while (true) {
            val rem = (secondDeadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val ev = withTimeoutOrNull(rem) {
                awaitPointerEvent(PointerEventPass.Main)
            }
            if (ev == null) {
                // Finger stayed down >= 200ms on 2nd tap -> enter Momentary Quick-Zoom!
                enteredMomentaryZoom = true
                break
            }
            val activeCount = ev.changes.count { it.pressed }
            if (activeCount > 1) {
                return@awaitEachGesture
            }
            val ch = ev.changes.firstOrNull { it.id == secondDown.id } ?: continue
            val dy = ch.position.y - secondDown.position.y
            val dist = kotlin.math.hypot((ch.position.x - secondDown.position.x).toDouble(), dy.toDouble()).toFloat()
            if (ch.changedToUp()) {
                quickReleasePos = ch.position
                break
            }
            if (dist > touchSlopPx && onMomentaryZoomStart != null) {
                enteredMomentaryZoom = true
                lastY = ch.position.y
                break
            }
        }

        if (enteredMomentaryZoom && onMomentaryZoomStart != null) {
            onMomentaryZoomStart(secondDown.position)
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                val pressed = ev.changes.filter { it.pressed }
                if (pressed.isEmpty() || pressed.size > 1) break
                val ch = pressed.firstOrNull { it.id == secondDown.id } ?: pressed.first()
                val dyDelta = ch.position.y - lastY
                lastY = ch.position.y
                if (dyDelta != 0f) {
                    onMomentaryZoomDrag?.invoke(dyDelta)
                }
                ch.consume()
            }
            onMomentaryZoomEnd?.invoke()
            return@awaitEachGesture
        }

        val secondUp = quickReleasePos ?: return@awaitEachGesture

        if (!isTripleTapEnabled) {
            onDoubleTap(secondUp)
            return@awaitEachGesture
        }

        // Triple-tap enabled: wait up to 260ms for a 3rd tap down before committing 2x zoom
        val thirdDown = withTimeoutOrNull(windowMs) {
            awaitNextSingleFingerDown()
        }
        if (thirdDown == null) {
            onDoubleTap(secondUp)
            return@awaitEachGesture
        }

        val thirdUp = awaitSingleTapUp(
            pointerId = thirdDown.id,
            downPos = thirdDown.position,
            touchSlopPx = touchSlopPx,
            maxHoldMs = tapHoldTimeoutMs
        )
        if (thirdUp != null) {
            onTripleTap(thirdUp)
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitSingleTapUp(
    pointerId: PointerId,
    downPos: Offset,
    touchSlopPx: Float,
    maxHoldMs: Long
): Offset? {
    val deadline = System.currentTimeMillis() + maxHoldMs
    while (true) {
        val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
        val event = withTimeoutOrNull(remaining) {
            awaitPointerEvent(PointerEventPass.Main)
        } ?: return null

        val activeCount = event.changes.count { it.pressed }
        if (activeCount > 1) return null

        val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
        val dist = hypot((change.position.x - downPos.x).toDouble(), (change.position.y - downPos.y).toDouble()).toFloat()
        if (dist > touchSlopPx) return null

        if (change.changedToUp()) {
            return change.position
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitNextSingleFingerDown(): androidx.compose.ui.input.pointer.PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val pressed = event.changes.filter { it.pressed }
        if (pressed.size > 1) return null
        val down = pressed.firstOrNull()
        if (down != null && !down.previousPressed) {
            return down
        }
    }
}

/**
 * Subtle Frosted corner sparkle pulse confirming a valid **3-Tap Quick-Send** to `Prompt Studio`.
 */
@Composable
fun CornerSparklePulseOverlay(
    pulseTrigger: Int,
    accentColor: Color = Color(0xFF38BDF8),
    modifier: Modifier = Modifier
) {
    if (pulseTrigger <= 0) return
    val progress = remember(pulseTrigger) { Animatable(0f) }

    LaunchedEffect(pulseTrigger) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = TripleTapGestureDefaults.SPARKLE_DURATION_MS)
        )
    }

    val p = progress.value
    if (p in 0.01f..0.99f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val cornerCenter = Offset(size.width - 36.dp.toPx(), 42.dp.toPx())
            val alpha = (1f - p).coerceIn(0f, 1f)
            val radius = (18f + 44f * p).dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f * alpha),
                        accentColor.copy(alpha = 0.45f * alpha),
                        Color.Transparent
                    ),
                    center = cornerCenter,
                    radius = radius
                ),
                radius = radius,
                center = cornerCenter
            )

            for (i in 0 until 6) {
                val angle = i * (Math.PI / 3.0) + p * 0.65
                val dist = (10f + 26f * p).dp.toPx()
                val pt = Offset(
                    cornerCenter.x + (cos(angle) * dist).toFloat(),
                    cornerCenter.y + (sin(angle) * dist).toFloat()
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * alpha),
                    radius = (3.2f * (1f - p * 0.5f)).dp.toPx(),
                    center = pt
                )
            }
        }
    }
}
