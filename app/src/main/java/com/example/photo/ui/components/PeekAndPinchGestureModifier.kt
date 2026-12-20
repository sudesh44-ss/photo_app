package com.example.photo.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure multi-touch arbitration outcomes separating 2-finger stationary hold (Peek)
 * from 2-finger pinch/spread (Grid Zoom) without interfering with 1-finger long-press.
 */
enum class TwoFingerGestureDecision {
    UNDECIDED,
    PINCH_ZOOM,
    STATIONARY_PEEK
}

object PeekPinchArbitrator {
    const val HOLD_TIMEOUT_MS: Long = 160L
    const val PINCH_SPAN_DELTA_DP: Float = 24f

    fun classifyMotion(
        initialSpanPx: Float,
        currentSpanPx: Float,
        pinchSpanThresholdPx: Float,
        elapsedHoldMs: Long,
        holdTimeoutMs: Long = HOLD_TIMEOUT_MS,
        pinchEnabled: Boolean = true,
        peekEnabled: Boolean = true
    ): TwoFingerGestureDecision {
        val spanDelta = abs(currentSpanPx - initialSpanPx)
        if (pinchEnabled && spanDelta > pinchSpanThresholdPx) {
            return TwoFingerGestureDecision.PINCH_ZOOM
        }
        if (peekEnabled && elapsedHoldMs >= holdTimeoutMs && spanDelta <= pinchSpanThresholdPx) {
            return TwoFingerGestureDecision.STATIONARY_PEEK
        }
        return TwoFingerGestureDecision.UNDECIDED
    }
}

/**
 * Unified zero-conflict 2-finger gesture arbitrator on media grids:
 * 1. Leaves 1-finger taps, vertical scroll, and 1-finger long-press (~350ms) drag-select untouched.
 * 2. When 2 fingers spread/pinch (`spanDelta > 24.dp`), smoothly runs timeline column zoom (`2`..`6`).
 * 3. When 2 fingers hold stationary (`spanDelta <= 24.dp` for `160ms`), hit-tests the midpoint
 *    against `gridState.layoutInfo.visibleItemsInfo` to pop open `TwoFingerPeekOverlay`, tracks
 *    downward slide onto `Select`/`Share`/`Hide`/`Delete`, and closes/executes on release.
 */
fun Modifier.peekAndPinchGridGestures(
    gridState: LazyGridState,
    peekEnabled: Boolean = true,
    peekController: TwoFingerPeekController? = null,
    itemResolver: ((slotIndex: Int) -> PeekMediaPayload?)? = null,
    pinchEnabled: Boolean = false,
    onPinchProgress: (Float) -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onPinchEnd: () -> Unit = {}
): Modifier = composed {
    if (!peekEnabled && !pinchEnabled) return@composed this

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val latestPeekEnabled by rememberUpdatedState(peekEnabled && peekController != null && itemResolver != null)
    val latestPinchEnabled by rememberUpdatedState(pinchEnabled)
    val latestItemResolver by rememberUpdatedState(itemResolver)
    val latestOnProgress by rememberUpdatedState(onPinchProgress)
    val latestOnZoomIn by rememberUpdatedState(onZoomIn)
    val latestOnZoomOut by rememberUpdatedState(onZoomOut)
    val latestOnPinchEnd by rememberUpdatedState(onPinchEnd)

    var gridCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    this
        .onGloballyPositioned { coords ->
            gridCoordinates = coords
        }
        .pointerInput(gridState, peekController) {
            val pinchSpanSlopPx = with(density) { PeekPinchArbitrator.PINCH_SPAN_DELTA_DP.dp.toPx() }

            awaitEachGesture {
                var twoFingerDownTimeMs = -1L
                var initialSpanPx = 0f
                var pinchAnchorSpanPx = 0f
                var initialMidpoint = Offset.Zero
                var decision = TwoFingerGestureDecision.UNDECIDED

                try {
                    while (true) {
                        val event = if (
                            decision == TwoFingerGestureDecision.UNDECIDED &&
                            twoFingerDownTimeMs > 0L &&
                            latestPeekEnabled
                        ) {
                            val elapsed = (System.currentTimeMillis() - twoFingerDownTimeMs).coerceAtLeast(0L)
                            val remaining = (PeekPinchArbitrator.HOLD_TIMEOUT_MS - elapsed).coerceAtLeast(1L)
                            val timedEvent = withTimeoutOrNull(remaining) {
                                awaitPointerEvent(PointerEventPass.Initial)
                            }
                            if (timedEvent == null) {
                                // 160ms stationary hold elapsed cleanly -> hit-test target item
                                val hitIndex = findGridItemIndex(
                                    visibleItems = gridState.layoutInfo.visibleItemsInfo,
                                    position = initialMidpoint,
                                    allowNearestFallback = false
                                )
                                val payload = if (hitIndex != null) latestItemResolver?.invoke(hitIndex) else null
                                val controller = peekController
                                if (payload != null && controller != null) {
                                    decision = TwoFingerGestureDecision.STATIONARY_PEEK
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    controller.beginPeek(payload)
                                    gridCoordinates?.takeIf { it.isAttached }?.let { coords ->
                                        controller.updatePointerInRoot(coords.localToRoot(initialMidpoint))
                                    }
                                    continue
                                } else {
                                    // Empty space / header; reset timer state so pinch remains possible
                                    twoFingerDownTimeMs = -1L
                                    continue
                                }
                            }
                            timedEvent
                        } else {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }

                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            when (decision) {
                                TwoFingerGestureDecision.PINCH_ZOOM -> {
                                    latestOnProgress(1f)
                                    latestOnPinchEnd()
                                }
                                TwoFingerGestureDecision.STATIONARY_PEEK -> {
                                    val ran = peekController?.finishPeekGesture()
                                    if (ran != null) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                                TwoFingerGestureDecision.UNDECIDED -> Unit
                            }
                            break
                        }

                        if (decision == TwoFingerGestureDecision.STATIONARY_PEEK) {
                            val activeLocalPos = if (pressed.size >= 2) {
                                (pressed[0].position + pressed[1].position) * 0.5f
                            } else {
                                pressed[0].position
                            }
                            gridCoordinates?.takeIf { it.isAttached }?.let { coords ->
                                val newlyEntered = peekController?.updatePointerInRoot(
                                    coords.localToRoot(activeLocalPos)
                                )
                                if (newlyEntered != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }

                        if (pressed.size >= 2) {
                            val p0 = pressed[0].position
                            val p1 = pressed[1].position
                            val span = hypot(p0.x - p1.x, p0.y - p1.y).coerceAtLeast(1f)
                            val midpoint = (p0 + p1) * 0.5f

                            if (twoFingerDownTimeMs < 0L) {
                                twoFingerDownTimeMs = System.currentTimeMillis()
                                initialSpanPx = span
                                pinchAnchorSpanPx = span
                                initialMidpoint = midpoint
                            }

                            if (decision == TwoFingerGestureDecision.UNDECIDED) {
                                val nextDecision = PeekPinchArbitrator.classifyMotion(
                                    initialSpanPx = initialSpanPx,
                                    currentSpanPx = span,
                                    pinchSpanThresholdPx = pinchSpanSlopPx,
                                    elapsedHoldMs = System.currentTimeMillis() - twoFingerDownTimeMs,
                                    pinchEnabled = latestPinchEnabled,
                                    peekEnabled = latestPeekEnabled
                                )
                                when (nextDecision) {
                                    TwoFingerGestureDecision.PINCH_ZOOM -> {
                                        decision = TwoFingerGestureDecision.PINCH_ZOOM
                                        pinchAnchorSpanPx = span
                                    }
                                    TwoFingerGestureDecision.STATIONARY_PEEK -> {
                                        val hitIndex = findGridItemIndex(
                                            visibleItems = gridState.layoutInfo.visibleItemsInfo,
                                            position = midpoint,
                                            allowNearestFallback = false
                                        )
                                        val payload = if (hitIndex != null) latestItemResolver?.invoke(hitIndex) else null
                                        val controller = peekController
                                        if (payload != null && controller != null) {
                                            decision = TwoFingerGestureDecision.STATIONARY_PEEK
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            controller.beginPeek(payload)
                                            gridCoordinates?.takeIf { it.isAttached }?.let { coords ->
                                                controller.updatePointerInRoot(coords.localToRoot(midpoint))
                                            }
                                        }
                                    }
                                    TwoFingerGestureDecision.UNDECIDED -> Unit
                                }
                            }

                            if (decision == TwoFingerGestureDecision.PINCH_ZOOM && pinchAnchorSpanPx > 1f) {
                                val scale = span / pinchAnchorSpanPx
                                latestOnProgress(scale)
                                when {
                                    scale >= 1.28f -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnZoomIn()
                                        pinchAnchorSpanPx = span
                                    }
                                    scale <= 0.78f -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnZoomOut()
                                        pinchAnchorSpanPx = span
                                    }
                                }
                                pressed.forEach { it.consume() }
                            } else if (decision == TwoFingerGestureDecision.STATIONARY_PEEK) {
                                event.changes.forEach { it.consume() }
                            }
                        } else {
                            // Only 1 finger touching now (before Peek triggered)
                            twoFingerDownTimeMs = -1L
                            if (decision == TwoFingerGestureDecision.PINCH_ZOOM) {
                                decision = TwoFingerGestureDecision.UNDECIDED
                                initialSpanPx = 0f
                                pinchAnchorSpanPx = 0f
                                latestOnProgress(1f)
                                latestOnPinchEnd()
                            }
                        }
                    }
                } finally {
                    if (decision == TwoFingerGestureDecision.STATIONARY_PEEK) {
                        peekController?.dismiss()
                    }
                }
            }
        }
}
